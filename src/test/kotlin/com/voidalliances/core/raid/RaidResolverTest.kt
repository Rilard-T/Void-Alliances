package com.voidalliances.core.raid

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
                add(BuildingSlot(slotId = BuildingSlot.ORBITAL_SLOT_ID, type = BuildingType.ORBITAL_DEFENSE, level = turretLevel))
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
    fun `manual raid rejects the home system planet`() = runTest {
        val game = LocalAuthoritativeServer(clock = { now }, seed = seedWithOutpost())
        val error = runCatching { game.pirateRaid("planet_helios") }.exceptionOrNull() as? GameException
        assertEquals(GameErrorCode.INVALID_REQUEST, error?.code)
    }

    // ---------------------------------------------------------------------------------------------
    // Склад вместо гарнизона
    // ---------------------------------------------------------------------------------------------

    @Test
    fun `raid takes resources and never halves the garrison`() {
        val colony = outpost()
        val outcome = assertNotNull(
            RaidResolver.resolve(colony, homeSystemId = "system_sol", seed = 7L)
        )
        assertTrue(outcome.looted.totalUnits > 0.0, "Слабую колонию налёт обирает")
        // Гарнизон и владелец не меняются: налёт не захватывает планету.
        assertEquals(colony.garrison, outcome.colony.garrison)
        assertEquals(colony.ownerId, outcome.colony.ownerId)
        // Защищённая доля склада остаётся нетронутой.
        val protectedShare = Economy.storageCapacity(colony) *
            RaidResolver.Rules().protectedStorageShare
        assertTrue(outcome.colony.resources.metal >= protectedShare)
        assertEquals(
            colony.resources.metal - outcome.looted.metal,
            outcome.colony.resources.metal,
            1e-6
        )
    }

    @Test
    fun `stationed fleet and turrets strengthen the defense`() {
        val bare = outpost()
        val armed = outpost(fleet = mapOf(carrier to 1, interceptor to 4), turretLevel = 2)
        assertTrue(
            RaidResolver.defenseOf(armed).total > RaidResolver.defenseOf(bare).total,
            "Корабли на планете и турели усиливают оборону"
        )
        val outcome = assertNotNull(
            RaidResolver.resolve(armed, homeSystemId = "system_sol", seed = 7L)
        )
        assertTrue(outcome.repelled, "Флагман и перехватчики отбивают налёт")
        assertEquals(0.0, outcome.looted.totalUnits, 1e-9)
        assertEquals(armed.resources, outcome.colony.resources)
    }

    @Test
    fun `turrets reduce the looted amount`() {
        val rules = RaidResolver.Rules()
        val bare = outpost()
        val guarded = outpost(turretLevel = 2)
        val bareLoot = RaidResolver.lootOf(bare, 0, rules)
        val guardedLoot = RaidResolver.lootOf(guarded, 2, rules)
        assertTrue(
            guardedLoot.totalUnits < bareLoot.totalUnits,
            "Орбитальная оборона снижает потери склада"
        )
    }

    // ---------------------------------------------------------------------------------------------
    // Детерминизм и лимит офлайн-сессии
    // ---------------------------------------------------------------------------------------------

    @Test
    fun `same seed gives the same raid`() {
        val colony = outpost()
        val first = assertNotNull(RaidResolver.resolve(colony, "system_sol", seed = 1234L))
        val second = assertNotNull(RaidResolver.resolve(colony, "system_sol", seed = 1234L))
        assertEquals(first, second)
        assertEquals(RaidResolver.seedFor(now, colony.id), RaidResolver.seedFor(now, colony.id))
    }

    @Test
    fun `offline session caps the number of raids`() = runTest {
        val game = LocalAuthoritativeServer(clock = { now }, seed = seedWithOutpost())
        val rules = RaidResolver.Rules()
        // Догоняем четыре часа офлайна кусками: сервер ограничивает dt за вызов.
        repeat(24) {
            now += 10 * 60_000L
            game.getPlayerState()
        }
        val state = game.getPlayerState()
        val raids = state.pirateRaidCount
        assertTrue(raids in 1..rules.maxPerOfflineSession, "Налётов за сессию: $raids")
        assertEquals(now, state.lastPirateRaidAt)
        assertEquals(
            4,
            state.planet("planet_outpost")!!.garrison.getOrDefault(TroopType.INFANTRY, 0),
            "Гарнизон не режется налётами"
        )
    }

    @Test
    fun `manual raid uses the same resolver as the passive one`() = runTest {
        val game = LocalAuthoritativeServer(clock = { now }, seed = seedWithOutpost())
        val before = game.getPlayerState().planet("planet_outpost")!!
        val expected = assertNotNull(
            RaidResolver.resolve(
                colony = before,
                homeSystemId = game.getPlayerState().homeSystemIdOf("player_local"),
                seed = RaidResolver.seedFor(now, before.id)
            )
        )
        val after = game.pirateRaid("planet_outpost")
        val colony = after.planet("planet_outpost")!!
        assertEquals(expected.colony.resources, colony.resources)
        assertEquals(before.garrison, colony.garrison)
        assertEquals(before.ownerId, colony.ownerId)
        assertTrue(after.empireEvents.any { it.planetId == "planet_outpost" })
    }

    /** Сид с внешней колонией в соседней системе (родная — `system_sol`). */
    private fun seedWithOutpost() = GameStateSeed.newGame(now).let { base ->
        base.copy(planets = base.planets + outpost())
    }
}
