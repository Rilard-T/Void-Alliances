package com.voidalliances.core.fleet

import com.voidalliances.core.balance.BalanceConfig
import com.voidalliances.core.model.Biome
import com.voidalliances.core.model.Faction
import com.voidalliances.core.model.FlagshipNames
import com.voidalliances.core.model.FlagshipUpgrade
import com.voidalliances.core.model.GameErrorCode
import com.voidalliances.core.model.GameException
import com.voidalliances.core.model.GameState
import com.voidalliances.core.model.Planet
import com.voidalliances.core.model.PlayerProfile
import com.voidalliances.core.model.Resources
import com.voidalliances.core.model.ShipClass
import com.voidalliances.core.model.ShipTier
import com.voidalliances.core.model.ShipType
import com.voidalliances.core.model.TroopType
import com.voidalliances.core.server.LocalAuthoritativeServer
import kotlinx.coroutines.test.runTest
import kotlinx.serialization.json.Json
import kotlin.math.abs
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlin.test.fail

/**
 * Индивидуальные имена флагманов и апгрейд тира на планете остановки.
 *
 * Проверяем именно то, что ломалось в окне «ФЛОТ»: переименование одного
 * носителя не должно переименовывать все флагманы империи, имя обязано
 * переживать `MK1 -> MK2 -> MK3`, а списание — идти со склада планеты
 * остановки строго по разнице тиров. Всё детерминировано от состояния.
 */
class FlagshipNamesTest {

    private val now: Long = 1_700_000_000_000L
    private val carrier = ShipType(ShipClass.CARRIER, ShipTier.MK1)
    private val carrierMk2 = ShipType(ShipClass.CARRIER, ShipTier.MK2)

    private fun planet(
        id: String,
        name: String,
        orbit: Int,
        metal: Double = 50_000.0,
    ) = Planet(
        id = id,
        systemId = "sys_1",
        ownerId = "p1",
        name = name,
        biome = Biome.TERRAN,
        orbit = orbit,
        resources = Resources(metal = metal, gas = metal, crystals = metal),
        stationedFleet = mapOf(carrier to 1),
        garrison = mapOf(TroopType.INFANTRY to 20),
    )

    private fun state(): GameState = GameState(
        player = PlayerProfile(id = "p1", nickname = "Pilot", faction = Faction.AEGIS),
        planets = listOf(planet("pl_1", "Alpha", 1), planet("pl_2", "Beta", 2)),
        serverTimestamp = now,
    )

    private fun server(state: GameState = state()) =
        LocalAuthoritativeServer(clock = { now }, seed = state, balanceConfig = BalanceConfig.default())

    private suspend fun assertFailsWithGameException(block: suspend () -> Unit): GameException {
        try {
            block()
        } catch (error: GameException) {
            return error
        }
        fail("Ожидалась GameException, но операция завершилась успешно")
    }

    @Test
    fun `flagshipId is built from the stop planet and the ship type`() {
        assertEquals("pl_1:CARRIER_MK1", FlagshipNames.key("pl_1", carrier))
        assertEquals("pl_1", FlagshipNames.planetIdOf("pl_1:CARRIER_MK1"))
        assertNull(FlagshipNames.planetIdOf("CARRIER_MK1"))
    }

    @Test
    fun `renaming one flagship keeps every other flagship name untouched`() = runTest {
        val game = server()
        val first = FlagshipNames.key("pl_1", carrier)
        val second = FlagshipNames.key("pl_2", carrier)

        val afterFirst = game.renameFlagship(first, "  Аврора  ")
        assertEquals("Аврора", afterFirst.player.flagshipNames[first])
        assertNull(afterFirst.player.flagshipNames[second])
        assertEquals("Аврора", FlagshipNames.nameOf(afterFirst.player, "pl_1", carrier))

        val afterSecond = game.renameFlagship(second, "Сириус")
        assertEquals("Аврора", afterSecond.player.flagshipNames[first])
        assertEquals("Сириус", afterSecond.player.flagshipNames[second])
        assertEquals("Сириус", FlagshipNames.nameOf(afterSecond.player, "pl_2", carrier))
        assertTrue(
            FlagshipNames.nameOf(afterSecond.player, "pl_1", carrier) !=
                FlagshipNames.nameOf(afterSecond.player, "pl_2", carrier),
            "У разных флагманов должны быть разные имена, а не общее FLEET1",
        )
    }

    @Test
    fun `QA-01 hyphenated latin name saves per flagship and survives tier upgrade`() = runTest {
        val game = server()
        val first = FlagshipNames.key("pl_1", carrier)
        val second = FlagshipNames.key("pl_2", carrier)

        val after = game.renameFlagship(first, "  Echo-1  ")
        assertEquals("Echo-1", after.player.flagshipNames[first])
        assertEquals("Echo-1", FlagshipNames.nameOf(after.player, "pl_1", carrier))

        val secondPlanet = game.renameFlagship(second, "Нова-2")
        assertEquals("Echo-1", FlagshipNames.nameOf(secondPlanet.player, "pl_1", carrier))
        assertEquals("Нова-2", FlagshipNames.nameOf(secondPlanet.player, "pl_2", carrier))

        val upgraded = game.upgradeFlagship("pl_1", carrier)
        assertEquals("Echo-1", FlagshipNames.nameOf(upgraded.player, "pl_1", carrierMk2))
    }

    @Test
    fun `name normalization keeps letters digits space and hyphen only`() {
        assertEquals("Echo-1", FlagshipNames.normalize("Echo-1"))
        assertEquals("Аврора 2", FlagshipNames.normalize("Аврора@#$ 2"))
        // Слишком короткое после чистки — имя не принимается.
        assertNull(FlagshipNames.normalize("@@"))
    }

    @Test
    fun `blank name and foreign planet are rejected`() = runTest {
        val game = server()
        val blank = assertFailsWithGameException {
            game.renameFlagship(FlagshipNames.key("pl_1", carrier), "   ")
        }
        assertEquals(GameErrorCode.INVALID_REQUEST, blank.code)

        val foreign = assertFailsWithGameException {
            game.renameFlagship("pl_unknown:CARRIER_MK1", "Аврора")
        }
        assertEquals(GameErrorCode.NOT_FOUND, foreign.code)
    }

    @Test
    fun `name normalization is deterministic and length capped`() {
        assertEquals("Аврора", FlagshipNames.normalize("  Аврора \n"))
        assertNull(FlagshipNames.normalize(" A "))
        val long = FlagshipNames.normalize("A".repeat(80))
        assertNotNull(long)
        assertEquals(24, long.length)
        // Повторный вызов на том же входе даёт тот же результат.
        assertEquals(long, FlagshipNames.normalize("A".repeat(80)))
    }

    @Test
    fun `upgrade charges only the tier difference from the stop planet storage`() = runTest {
        val game = server()
        val planetId = "pl_1"
        val shipKey = FlagshipNames.key(planetId, carrier)
        game.renameFlagship(shipKey, "Аврора")

        val before = game.state.value.planet(planetId)!!.resources
        val flagshipsBefore = FleetLoadout.empireFlagshipCount(game.state.value)
        val cost = FlagshipUpgrade.cost(carrier, ShipTier.MK2)
        val after = game.upgradeFlagship(planetId, carrier)
        val planetAfter = after.planet(planetId)!!

        assertEquals(1, planetAfter.stationedFleet[carrierMk2] ?: 0)
        assertNull(planetAfter.stationedFleet[carrier])
        assertNear(before.metal - planetAfter.resources.metal, cost.metal)
        assertNear(before.gas - planetAfter.resources.gas, cost.gas)
        assertNear(before.crystals - planetAfter.resources.crystals, cost.crystals)
        // Второй флагман не появился — апгрейд не увеличивает лимит.
        assertEquals(flagshipsBefore, FleetLoadout.empireFlagshipCount(after))

        // Имя переехало на ключ нового тира и не потерялось.
        assertEquals("Аврора", FlagshipNames.nameOf(after.player, planetId, carrierMk2))
    }

    @Test
    fun `upgrade without enough resources is rejected and leaves the flagship unchanged`() = runTest {
        val poor = state().let { base ->
            base.copy(
                planets = base.planets.map {
                    if (it.id == "pl_1") it.copy(resources = Resources(metal = 10.0, gas = 0.0, crystals = 0.0))
                    else it
                },
            )
        }
        val game = server(poor)
        val error = assertFailsWithGameException { game.upgradeFlagship("pl_1", carrier) }
        assertEquals(GameErrorCode.INSUFFICIENT_RESOURCES, error.code)
        assertEquals(1, game.state.value.planet("pl_1")!!.stationedFleet[carrier] ?: 0)
    }

    @Test
    fun `same actions produce the same state twice`() = runTest {
        suspend fun play(): GameState {
            val game = server()
            game.renameFlagship(FlagshipNames.key("pl_1", carrier), "Аврора")
            game.renameFlagship(FlagshipNames.key("pl_2", carrier), "Сириус")
            return game.upgradeFlagship("pl_1", carrier)
        }
        assertEquals(play(), play())
    }

    @Test
    fun `legacy profile without per flagship names keeps working`() {
        val restored = Json.decodeFromString<PlayerProfile>(
            """{"id":"p1","nickname":"Pilot","faction":"AEGIS","flagshipName":"Аврора"}""",
        )
        assertTrue(restored.flagshipNames.isEmpty())
        assertTrue(restored.flagshipConditions.isEmpty())
        assertEquals("Аврора", FlagshipNames.nameOf(restored, "pl_1", carrier))
        assertEquals(FlagshipNames.DEFAULT, FlagshipNames.nameOf(PlayerProfile("p2", "X", faction = Faction.XYLAR), "pl_1", carrier))
    }

    private fun assertNear(actual: Double, expected: Double) {
        assertTrue(
            abs(actual - expected) < 0.001,
            "Ожидалось $expected, получено $actual",
        )
    }
}
