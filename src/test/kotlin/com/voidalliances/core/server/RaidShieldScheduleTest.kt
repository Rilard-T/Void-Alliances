package com.voidalliances.core.server

import com.voidalliances.core.balance.BalanceConfig
import com.voidalliances.core.model.Biome
import com.voidalliances.core.model.BuildingSlot
import com.voidalliances.core.model.BuildingType
import com.voidalliances.core.model.EmpireEventKind
import com.voidalliances.core.model.GameState
import com.voidalliances.core.model.Planet
import com.voidalliances.core.model.Resources
import com.voidalliances.core.model.TroopType
import com.voidalliances.core.raid.ActiveRaid
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

/**
 * Щит новичка и расписание автоматических налётов.
 *
 * Пока щит действует, сервер не планирует и не запускает налёты; после снятия
 * или истечения щита расписание стартует заново с текущего момента — без
 * «залипания» и без пачки налётов задним числом за время защиты.
 */
class RaidShieldScheduleTest {

    private val hour = 3_600_000L
    private val t0 = 1_700_000_000_000L
    private val chunkMs = BalanceConfig.default().offline.chunkMs

    /** Быстрое расписание для тестов: налёт гарантированно раз в час. */
    private val fastRaids = BalanceConfig.RaidRules(intervalMs = hour, chance = 1.0)

    private fun outpost() = Planet(
        id = "planet_outpost",
        systemId = "system_vega",
        ownerId = "player_local",
        name = "Outpost",
        biome = Biome.BARREN,
        orbit = 3,
        resources = Resources(
            metal = 20_000.0,
            gas = 10_000.0,
            crystals = 2_000.0,
            serverTimestamp = t0,
        ),
        slots = listOf(BuildingSlot(slotId = 0, type = BuildingType.HQ, level = 1)),
        garrison = mapOf(TroopType.INFANTRY to 4),
    )

    /**
     * Мир с внешней колонией в `system_vega` (родная система — `system_sol`).
     * Уровень HQ всех своих планет задаётся, чтобы управлять правилом щита.
     */
    private fun seed(playerCreatedAt: Long, hqLevel: Int = 2): GameState =
        GameStateSeed.newGame(t0).let { base ->
            base.copy(
                planets = (base.planets + outpost()).map { planet ->
                    if (planet.ownerId != base.player.id) planet
                    else planet.copy(
                        slots = planet.slots.map { slot ->
                            if (slot.type == BuildingType.HQ) slot.copy(level = hqLevel) else slot
                        }
                    )
                },
                player = base.player.copy(createdAt = playerCreatedAt),
                serverTimestamp = t0,
            )
        }

    /** Сервер, который «догоняет» время с [t0] до момента, который отдают часы. */
    private fun serverAt(state: GameState, clock: () -> Long) = LocalAuthoritativeServer(
        clock = clock,
        seed = state,
        balanceConfig = BalanceConfig.default().copy(raids = fastRaids),
    )

    private fun GameState.raidEvents() = empireEvents.filter { it.kind == EmpireEventKind.PIRATE_RAID }

    private fun GameState.raidWarnings() =
        empireEvents.filter { it.kind == EmpireEventKind.PIRATE_RAID_WARNING }

    // ---------------------------------------------------------------------------------------------
    // Блокировка во время щита
    // ---------------------------------------------------------------------------------------------

    @Test
    fun `no automatic raids are planned while the rookie shield is active`() = runTest {
        // Старый аккаунт, но HQ 2 — щит действует по правилу уровня штаба.
        val game = serverAt(seed(playerCreatedAt = t0 - 30 * hour)) { t0 + 12 * hour }
        val state = game.state.value

        assertTrue(state.activeRaids.isEmpty(), "Под щитом нет обнаруженных налётов")
        assertTrue(state.raidEvents().isEmpty(), "Под щитом налёты не запускаются")
        assertTrue(state.raidWarnings().isEmpty(), "Под щитом нет и предупреждений")
        assertEquals(0, state.pirateRaidCount)
        // Якорь расписания двигается вместе с часами, а не копится в прошлом.
        assertEquals(state.serverTimestamp, state.lastPirateRaidAt, "Расписание не отстаёт за время щита")
    }

    @Test
    fun `pending raid is dropped instead of resolving while the shield is active`() = runTest {
        var now = t0
        // Автоматический налёт был обнаружен до включения щита; под щитом он
        // не должен ни прибыть, ни списать склад.
        val pending = ActiveRaid(
            id = "raid_pre_shield",
            targetPlanetId = "planet_outpost",
            targetSystemId = "system_vega",
            arrivesAt = t0 + 5 * 60_000L,
            raidPower = 120,
        )
        val shielded = seed(playerCreatedAt = t0 - 30 * hour).copy(activeRaids = listOf(pending))
        val game = serverAt(shielded) { now }

        repeat(4) {
            now += chunkMs
            game.getPlayerState()
        }
        val state = game.state.value
        assertTrue(state.activeRaids.isEmpty(), "Под щитом налёт снимается, а не прибывает")
        assertTrue(state.raidEvents().isEmpty(), "Склад под щитом не трогается")
    }

    @Test
    fun `dev raid still arrives under the rookie shield`() = runTest {
        var now = t0
        val game = serverAt(seed(playerCreatedAt = t0 - 30 * hour)) { now }
        // Отладочный налёт должен доходить до прибытия даже под щитом.
        game.adminTriggerRaid(planetId = "planet_outpost", arrivalDelayMs = 60_000L)
        assertEquals(1, game.state.value.activeRaids.size)

        repeat(3) {
            now += chunkMs
            game.getPlayerState()
        }
        val state = game.state.value
        assertTrue(state.activeRaids.isEmpty(), "DEV-налёт отработал по прибытию")
        assertTrue(state.raidEvents().isNotEmpty(), "DEV-налёт не гаснет от щита")
    }

    // ---------------------------------------------------------------------------------------------
    // Корректный запуск после щита
    // ---------------------------------------------------------------------------------------------

    @Test
    fun `schedule restarts after the shield is lifted without backdated raids`() = runTest {
        var now = t0 + 12 * hour
        val game = serverAt(seed(playerCreatedAt = t0 - 30 * hour)) { now }
        assertTrue(game.state.value.raidEvents().isEmpty(), "За 12 часов щита налётов не было")

        val lifted = game.setRookieShieldEnabled(false)
        assertTrue(lifted.player.rookieShieldDisabledManually)
        val liftedAt = lifted.serverTimestamp

        // Три часа обычной игры десятью минутами за тик.
        repeat(18) {
            now += chunkMs
            game.getPlayerState()
        }
        val state = game.getPlayerState()

        val raids = state.raidEvents()
        assertTrue(raids.isNotEmpty(), "После снятия щита расписание снова работает")
        assertTrue(raids.all { it.timestamp >= liftedAt }, "Нет налётов задним числом за время щита")
        assertTrue(state.activeRaids.all { it.arrivesAt >= liftedAt })
        assertTrue(state.lastPirateRaidAt > liftedAt, "Расписание не залипает после щита")
    }

    @Test
    fun `expired-by-age shield resumes the schedule only after it ends`() = runTest {
        // HQ 7 — щит держится только возрастом аккаунта: он истекает через час
        // после старта сида, прямо посреди офлайн-догона.
        val state = seed(playerCreatedAt = t0 - 23 * hour, hqLevel = 7)
        val game = serverAt(state) { t0 + 12 * hour }
        val after = game.state.value

        val shieldEndsAt = (t0 - 23 * hour) + BalanceConfig.default().rookie.durationMs
        assertEquals(t0 + hour, shieldEndsAt)

        assertTrue(after.raidWarnings().none { it.timestamp < shieldEndsAt }, "Щит не пропускает угрозы")
        assertTrue(after.raidEvents().none { it.timestamp < shieldEndsAt }, "Щит не пропускает налёты")
        assertTrue(after.raidEvents().isNotEmpty(), "После окончания щита налёты возобновляются")
        assertTrue(after.lastPirateRaidAt > shieldEndsAt)
    }

    @Test
    fun `raid scheduling is not stuck once the world keeps ticking`() = runTest {
        var now = t0
        // Мир с HQ 7 и старым аккаунтом: щита нет с самого начала.
        val game = serverAt(seed(playerCreatedAt = t0 - 40 * hour, hqLevel = 7)) { now }
        repeat(18) {
            now += chunkMs
            game.getPlayerState()
        }
        val state = game.getPlayerState()
        assertTrue(state.raidEvents().isNotEmpty(), "Расписание не должно залипать навсегда")
        assertTrue(
            state.raidEvents().all { it.planetId == "planet_outpost" },
            "Налёты идут только по внешней колонии, а не по родной системе",
        )
        assertFalse(state.lastPirateRaidAt == 0L)
    }
}
