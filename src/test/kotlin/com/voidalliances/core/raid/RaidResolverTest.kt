package com.voidalliances.core.raid

import com.voidalliances.core.balance.BalanceConfig
import com.voidalliances.core.economy.Economy
import com.voidalliances.core.model.Biome
import com.voidalliances.core.model.BuildingSlot
import com.voidalliances.core.model.BuildingType
import com.voidalliances.core.model.GameErrorCode
import com.voidalliances.core.model.GameException
import com.voidalliances.core.model.Planet
import com.voidalliances.core.model.Resources
import com.voidalliances.core.model.ShipClass
import com.voidalliances.core.model.ShipTier
import com.voidalliances.core.model.ShipType
import com.voidalliances.core.model.TroopType
import com.voidalliances.core.server.GameStateSeed
import com.voidalliances.core.server.LocalAuthoritativeServer
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

class RaidResolverTest {

    private var now: Long = 1_700_000_000_000L

    private val carrier = ShipType(ShipClass.CARRIER, ShipTier.MK1)
    private val interceptor = ShipType(ShipClass.INTERCEPTOR, ShipTier.MK1)

    private fun outpost(
        id: String = "planet_outpost",
        systemId: String = "system_vega",
        hqLevel: Int = 0,
        garrison: Map<TroopType, Int> = mapOf(TroopType.INFANTRY to 4),
        fleet: Map<ShipType, Int> = emptyMap(),
        turretLevel: Int = 0,
        resources: Resources = Resources(
            metal = 20_000.0,
            gas = 10_000.0,
            crystals = 2_000.0,
            serverTimestamp = now
        )
    ) = Planet(
        id = id,
        systemId = systemId,
        ownerId = "player_local",
        name = "Outpost",
        biome = Biome.BARREN,
        orbit = 3,
        resources = resources,
        slots = buildList {
            if (hqLevel > 0) add(BuildingSlot(slotId = 0, type = BuildingType.HQ, level = hqLevel))
            if (turretLevel > 0) {
                add(
                    BuildingSlot(
                        slotId = BuildingSlot.ORBITAL_SLOT_ID,
                        type = BuildingType.ORBITAL_DEFENSE,
                        level = turretLevel
                    )
                )
            }
        },
        garrison = garrison,
        stationedFleet = fleet
    )

    // ---------------------------------------------------------------------------------------------
    // Только внешние колонии
    // ---------------------------------------------------------------------------------------------

    @Test
    fun `home system planet is never raided`() {
        val home = outpost(id = "planet_home", systemId = "system_sol")
        assertNull(
            RaidResolver.resolve(home, homeSystemId = "system_sol", seed = 42L),
            "Родная система неприкосновенна: налёта нет"
        )
        assertNotNull(
            RaidResolver.resolve(outpost(), homeSystemId = "system_sol", seed = 42L),
            "Внешняя колония может быть ограблена"
        )
    }

    @Test
    fun `raid takes local stock and never captures the colony`() {
        val colony = outpost(hqLevel = 4)
        val outcome = assertNotNull(
            RaidResolver.resolve(colony, homeSystemId = "system_sol", seed = 7L)
        )
        assertTrue(outcome.looted.totalUnits > 0.0, "Слабую колонию налёт обирает")
        assertEquals(colony.garrison, outcome.colony.garrison)
        assertEquals(colony.ownerId, outcome.colony.ownerId)
        assertEquals(colony.hqLevel, outcome.colony.hqLevel)
    }

    // ---------------------------------------------------------------------------------------------
    // Параметры: 15% / 25%, 20% защиты, скидка ORBITAL_DEFENSE
    // ---------------------------------------------------------------------------------------------

    @Test
    fun `raid parameters match the final rules`() {
        val rules = RaidResolver.Rules()
        assertEquals(12 * 3_600_000L, rules.intervalMs, "Налёты не чаще раза в 12 часов")
        assertEquals(0.35, rules.chance)
        assertEquals(0.15, rules.lootShare)
        assertEquals(0.25, rules.lootShareBroken)
        assertEquals(0.20, rules.protectedStockShare, "20% текущего запаса неприкосновенны")
        assertEquals(
            0.15,
            RaidResolver.lootShare(broken = false, turretLevel = 0),
            1e-9
        )
        assertEquals(
            0.25,
            RaidResolver.lootShare(broken = true, turretLevel = 0),
            1e-9
        )
    }

    @Test
    fun `twenty percent of the stock is never looted`() {
        val colony = outpost(hqLevel = 1, resources = Resources(metal = 10_000.0, serverTimestamp = now))
        val rules = RaidResolver.Rules()
        val looted = RaidResolver.lootOf(colony, turretLevel = 0, broken = true, rules = rules)
        val protectedStock = 10_000.0 * rules.protectedStockShare
        assertTrue(
            looted.metal <= (colony.resources.metal - protectedStock) + 1e-6,
            "Грабёж не трогает несгораемый остаток склада"
        )
        assertEquals(10_000.0 * 0.8 * 0.25, looted.metal, 1e-6)
    }

    @Test
    fun `orbital defense reduces the loot share with a safe floor`() {
        val rules = RaidResolver.Rules()
        val without = RaidResolver.lootShare(broken = true, turretLevel = 0, rules = rules)
        val withTurrets = RaidResolver.lootShare(broken = true, turretLevel = 3, rules = rules)
        assertTrue(withTurrets < without, "Турели снижают долю вывоза")
        // Даже при огромной обороне грабёж не уходит в 0%.
        assertEquals(rules.minLootShare, RaidResolver.lootShare(broken = true, turretLevel = 100))
        assertEquals(0.25 * (1 - 3 * 0.05), withTurrets, 1e-9)
    }

    @Test
    fun `stationed fleet and turrets strengthen the defense`() {
        val bare = outpost()
        val armed = outpost(fleet = mapOf(carrier to 1, interceptor to 4), turretLevel = 2)
        assertTrue(
            RaidResolver.defenseOf(armed).total > RaidResolver.defenseOf(bare).total,
            "Корабли на планете и турели усиливают оборону"
        )
        val outcome = RaidResolver.resolveArrival(armed, raidPower = 1)
        assertTrue(outcome.repelled, "Слабая эскадра отбивается обороной")
        assertEquals(0.25 * (1 - 2 * 0.05), RaidResolver.lootShare(broken = true, turretLevel = 2), 1e-9)
    }

    // ---------------------------------------------------------------------------------------------
    // Лимит офлайн-сессии и детерминизм
    // ---------------------------------------------------------------------------------------------

    @Test
    fun `raids never happen more often than once in twelve hours`() {
        val rules = RaidResolver.Rules()
        val last = now
        assertNull(
            RaidResolver.nextInterval(last, last + 11 * 3_600_000L, rules),
            "Меньше 12 часов — налёта нет"
        )
        assertEquals(
            last + 12 * 3_600_000L,
            RaidResolver.nextInterval(last, last + 12 * 3_600_000L, rules),
            "Ровно через 12 часов — налёт возможен"
        )
        assertEquals(
            2,
            RaidResolver.Rules().maxPerOfflineSession,
            "Не больше двух налётов за офлайн-сессию"
        )
    }

    @Test
    fun `same seed gives the same raid`() {
        val colony = outpost()
        val first = assertNotNull(RaidResolver.resolve(colony, "system_sol", seed = 1234L))
        val second = assertNotNull(RaidResolver.resolve(colony, "system_sol", seed = 1234L))
        assertEquals(first.raidPower, second.raidPower)
        assertEquals(first.looted, second.looted)
        assertEquals(RaidResolver.seedFor(now, colony.id), RaidResolver.seedFor(now, colony.id))
    }

    @Test
    fun `raid waves scale with colony development`() {
        val seed = 99L
        val embryo = outpost(hqLevel = 1)
        val developed = outpost(
            hqLevel = 5,
            resources = Resources(serverTimestamp = now)
        ).copy(
            slots = (0..5).map { BuildingSlot(slotId = it, type = BuildingType.METAL_MINE, level = 4) } +
                BuildingSlot(slotId = 6, type = BuildingType.HQ, level = 5)
        )
        assertTrue(
            RaidResolver.raidPowerFor(developed, seed) > RaidResolver.raidPowerFor(embryo, seed),
            "Развитая колония притягивает более сильные волны налётов"
        )
    }

    // ---------------------------------------------------------------------------------------------
    // Видимые налёты: предупреждение и окно реакции
    // ---------------------------------------------------------------------------------------------

    @Test
    fun `visible raid warns before arrival and lets the player react`() {
        val rules = RaidResolver.Rules()
        val colony = outpost(hqLevel = 2)
        val raid = RaidResolver.plan(colony, now = now, seed = 5L, rules = rules)
        assertEquals(now + rules.warningLeadMs, raid.arrivesAt, "Окно реакции 30 минут")
        assertEquals(colony.id, raid.targetPlanetId)

        val defenseBefore = RaidResolver.defenseOf(colony)
        // Игрок успевает подкрепить гарнизон до прибытия налёта.
        val reinforced = colony.copy(
            garrison = colony.garrison + (TroopType.INFANTRY to 200)
        )
        val outcome = RaidResolver.resolveArrival(reinforced, raid.raidPower, rules)
        assertTrue(
            outcome.defense.total > defenseBefore.total,
            "Подкрепление в окне реакции усиливает оборону"
        )
        assertEquals(colony.id, outcome.planetId)
    }

    // ---------------------------------------------------------------------------------------------
    // Щит новичка «Б + В»
    // ---------------------------------------------------------------------------------------------

    @Test
    fun `rookie shield follows HQ level and account age`() {
        val rules = BalanceConfig.RookieShieldRules()
        // HQ <= 3 — щит активен в любом возрасте.
        assertTrue(RookieShield.isActive(0L, now, hqLevel = 2, rules = rules))
        assertTrue(RookieShield.isActive(0L, now, hqLevel = 3, rules = rules))
        // Молодой аккаунт защищён, даже с HQ выше 3.
        assertTrue(
            RookieShield.isActive(now - 3_600_000L, now, hqLevel = 7, rules = rules),
            "Возраст аккаунта меньше 24 часов — щит активен"
        )
        // Старый аккаунт с HQ выше 3 — щита нет.
        assertFalse(
            RookieShield.isActive(now - 30 * 3_600_000L, now, hqLevel = 7, rules = rules)
        )
        // Ручное снятие отключает щит, но родная система всё равно в безопасности.
        assertFalse(RookieShield.isActive(0L, now, hqLevel = 1, disabledManually = true))
        assertNull(
            RaidResolver.resolve(
                outpost(id = "planet_home", systemId = "system_sol", hqLevel = 1),
                homeSystemId = "system_sol",
                seed = 1L,
                now = now,
                rookieShieldActive = false
            ),
            "Родная система неприкосновенна бессрочно"
        )
    }

    @Test
    fun `rookie shield blocks manual raids until disabled`() = runTest {
        val base = GameStateSeed.newGame(now)
        val game = LocalAuthoritativeServer(clock = { now }, seed = seedWithOutpost())
        val shielded = runCatching { game.pirateRaid("planet_outpost") }.exceptionOrNull() as? GameException
        assertEquals(
            GameErrorCode.ROOKIE_SHIELD_ACTIVE,
            shielded?.code,
            "Щит новичка блокирует налёты"
        )
        val state = game.setRookieShieldEnabled(false)
        assertTrue(state.player.rookieShieldDisabledManually)
        val raided = game.pirateRaid("planet_outpost")
        assertTrue(raided.empireEvents.any { it.planetId == "planet_outpost" })
        // Тумблер в профиле возвращает щит новичка.
        val restored = game.setRookieShieldEnabled(true)
        assertFalse(restored.player.rookieShieldDisabledManually)
        val blockedAgain = runCatching { game.pirateRaid("planet_outpost") }
            .exceptionOrNull() as? GameException
        assertEquals(
            GameErrorCode.ROOKIE_SHIELD_ACTIVE,
            blockedAgain?.code,
            "Щит можно вернуть тем же тумблером"
        )
        // Родная система после снятия щита тоже неприкосновенна.
        val home = runCatching {
            LocalAuthoritativeServer(clock = { now }, seed = state)
                .pirateRaid(state.planet("planet_helios")!!.id)
        }.exceptionOrNull() as? GameException
        assertEquals(GameErrorCode.INVALID_REQUEST, home?.code)
        assertEquals("player_local", base.player.id)
    }

    /** Сид с внешней колонией в соседней системе (родная — `system_sol`). */
    private fun seedWithOutpost() = GameStateSeed.newGame(now).let { base ->
        base.copy(
            planets = base.planets + outpost(),
            player = base.player.copy(createdAt = now - 30 * 3_600_000L)
        )
    }

    /** Склад игрока (для проверок в тестах). */
    private fun stock(state: com.voidalliances.core.model.GameState): Double =
        state.planets.filter { it.ownerId == state.player.id }.sumOf { it.resources.totalUnits }

    @Test
    fun `raid loot lands on the colony stock and is limited by the held share`() {
        val colony = outpost(hqLevel = 1)
        val expectedStock = stock(GameStateSeed.newGame(now).copy(planets = listOf(colony)))
        val outcome = assertNotNull(
            RaidResolver.resolve(colony, "system_sol", seed = 11L)
        )
        val storage = Economy.storageCapacity(colony)
        assertTrue(
            outcome.colony.resources.metal >= storage * RaidResolver.Rules().protectedStockShare,
            "Защищённая доля склада остаётся"
        )
        assertEquals(expectedStock - outcome.looted.totalUnits, outcome.colony.resources.totalUnits, 1e-6)
    }

    @Test
    fun `automatic raids exclude HQ0 colonies while dev raids still target them`() = runTest {
        val hq0 = outpost(id = "planet_unbuilt", systemId = "system_vega", hqLevel = 0)
        val hq1 = outpost(id = "planet_built", systemId = "system_vega", hqLevel = 1)

        // pickTarget пропускает колонии без HQ и возвращает null, если все колонии HQ 0.
        assertNull(
            RaidResolver.pickTarget(listOf(hq0), seed = 17L),
            "Колония с HQ == 0 не должна попадать в пул целей авто-налётов",
        )
        repeat(20) { idx ->
            assertEquals(
                hq1.id,
                RaidResolver.pickTarget(listOf(hq0, hq1), seed = 100L + idx)?.id,
                "Из смешанного пула авто-налёт выбирает только отстроенную колонию",
            )
        }

        // Серверное расписание авто-налётов при снятом щите пропускает HQ 0, но DEV-налёт работает.
        val hour = 3_600_000L
        var clockNow = now
        val fastRules = BalanceConfig.default().copy(
            raids = BalanceConfig.RaidRules(intervalMs = hour, chance = 1.0),
        )
        val stateWithHq0Only = GameStateSeed.newGame(now).let { base ->
            base.copy(
                planets = base.planets.map { p ->
                    if (p.ownerId != base.player.id) p
                    else p.copy(slots = p.slots.map { s -> if (s.type == BuildingType.HQ) s.copy(level = 4) else s })
                } + hq0,
                player = base.player.copy(createdAt = now - 48 * hour, rookieShieldDisabledManually = true),
                serverTimestamp = now,
            )
        }
        val game = LocalAuthoritativeServer(clock = { clockNow }, seed = stateWithHq0Only, balanceConfig = fastRules)
        clockNow += 6 * hour
        val afterAutoTick = game.getPlayerState()
        assertTrue(
            afterAutoTick.activeRaids.isEmpty() &&
                afterAutoTick.empireEvents.none { it.kind == com.voidalliances.core.model.EmpireEventKind.PIRATE_RAID },
            "Автоматические пиратские налёты не должны планироваться по колонии с HQ == 0",
        )

        // AdminTriggerRaidCommand (DEV-налёт) по-прежнему работает на HQ == 0 штатно.
        val afterDevTrigger = game.adminTriggerRaid(planetId = hq0.id, arrivalDelayMs = 60_000L)
        assertEquals(1, afterDevTrigger.activeRaids.size)
        assertEquals(hq0.id, afterDevTrigger.activeRaids.single().targetPlanetId)
        clockNow += 120_000L
        val afterDevArrival = game.getPlayerState()
        assertTrue(afterDevArrival.activeRaids.isEmpty(), "DEV-налёт по HQ == 0 должен штатно завершиться")
        assertTrue(
            afterDevArrival.empireEvents.any {
                it.kind == com.voidalliances.core.model.EmpireEventKind.PIRATE_RAID && it.planetId == hq0.id
            },
            "DEV-налёт должен оставить событие PIRATE_RAID для колонии HQ == 0",
        )
    }

    @Test
    fun `rookie shield lift warning triggers only when HQ threshold is sole active guard`() {
        val rules = BalanceConfig.RookieShieldRules(maxHqLevel = 3, durationMs = 24 * 3_600_000L)
        val oldAccount = now - 48 * 3_600_000L
        val youngAccount = now - 2 * 3_600_000L

        // Старый аккаунт, HQ 3 -> 4: щит держится только по HQ, апгрейд его снимет.
        assertTrue(
            RookieShield.willLiftOnHqUpgrade(
                playerCreatedAt = oldAccount,
                now = now,
                currentEmpireMaxHq = 3,
                targetHqLevel = 4,
                rules = rules,
            )
        )
        // HQ 2 -> 3: щит остаётся активным.
        assertFalse(
            RookieShield.willLiftOnHqUpgrade(
                playerCreatedAt = oldAccount,
                now = now,
                currentEmpireMaxHq = 2,
                targetHqLevel = 3,
                rules = rules,
            )
        )
        // Молодой аккаунт (<24ч): щит удержится по возрасту, предупреждать о снятии не нужно.
        assertFalse(
            RookieShield.willLiftOnHqUpgrade(
                playerCreatedAt = youngAccount,
                now = now,
                currentEmpireMaxHq = 3,
                targetHqLevel = 4,
                rules = rules,
            )
        )
        // Уже снятый вручную или уже HQ >= 4: щита уже нет.
        assertFalse(
            RookieShield.willLiftOnHqUpgrade(
                playerCreatedAt = oldAccount,
                now = now,
                currentEmpireMaxHq = 3,
                targetHqLevel = 4,
                disabledManually = true,
                rules = rules,
            )
        )
        assertFalse(
            RookieShield.willLiftOnHqUpgrade(
                playerCreatedAt = oldAccount,
                now = now,
                currentEmpireMaxHq = 4,
                targetHqLevel = 5,
                rules = rules,
            )
        )
    }
}
