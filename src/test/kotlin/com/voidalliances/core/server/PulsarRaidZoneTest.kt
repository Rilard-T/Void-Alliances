package com.voidalliances.core.server

import com.voidalliances.core.economy.PlanetBuildingRules
import com.voidalliances.core.model.AnomalyType
import com.voidalliances.core.model.Biome
import com.voidalliances.core.model.BuildingType
import com.voidalliances.core.model.GalaxyRules
import com.voidalliances.core.model.GameErrorCode
import com.voidalliances.core.model.GameException
import com.voidalliances.core.model.HyperCheckpoint
import com.voidalliances.core.model.MissionType
import com.voidalliances.core.net.LaunchFleetRequest
import com.voidalliances.core.model.ShipClass
import com.voidalliances.core.model.ShipTier
import com.voidalliances.core.model.ShipType
import com.voidalliances.core.model.StarClass
import com.voidalliances.core.model.TroopType
import kotlinx.coroutines.runBlocking
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

class PulsarRaidZoneTest {

    private val now = 1_700_000_000_000L

    @Test
    fun `Vela X-1 and Cygni-PSR are PULSAR raid zones with 2 to 3 lifeless scorched debris`() {
        val state = GameStateSeed.newGame(now)
        val pulsars = state.systems.filter { it.starClass == StarClass.PULSAR }
        assertEquals(2, pulsars.size, "В галактике должно быть ровно 2 пульсарных системы")

        val vela = pulsars.firstOrNull { it.name == "Vela X-1" }
        val cygni = pulsars.firstOrNull { it.name == "Cygni-PSR" }
        assertTrue(vela != null, "Ожидалась пульсарная система Vela X-1")
        assertTrue(cygni != null, "Ожидалась пульсарная система Cygni-PSR")
        assertEquals(HyperCheckpoint.PIRATE_CITADEL, vela.checkpoint)
        assertTrue(GalaxyGenerator.isPirateFrontier(vela.id))
        assertTrue(GalaxyGenerator.isPirateFrontier(cygni.id))

        val allowedDebrisBiomes = setOf(Biome.CRYSTAL, Biome.VOLCANIC, Biome.BARREN)
        pulsars.forEach { system ->
            val debris = state.planets.filter { it.systemId == system.id }
            assertTrue(debris.size in 2..3, "${system.name}: ожидалось 2–3 обломка, получено ${debris.size}")
            debris.forEach { planet ->
                assertTrue(planet.isPulsarDebris, "${planet.id} должен иметь флаг isPulsarDebris")
                assertTrue(planet.biome in allowedDebrisBiomes, "${planet.id}: недопустимый биом ${planet.biome} в пульсаре")
                assertFalse(planet.isColonizable, "${planet.id} в пульсаре не должен колонизироваться")
                assertFalse(planet.isCapturable, "${planet.id} в пульсаре не должен захватываться")
                assertNull(planet.ownerId, "${planet.id} в пульсаре не должен иметь владельца")
                assertTrue(planet.slots.isEmpty(), "${planet.id} в пульсаре не должен иметь слотов застройки")
                assertTrue(PlanetBuildingRules.slotIds(planet).isEmpty())
                val blockReason = PlanetBuildingRules.newBuildingBlockReason(planet, BuildingType.HQ)
                assertTrue(
                    blockReason?.contains("Смертельный радиационный фон пульсара") == true,
                    "Непонятная причина запрета стройки: $blockReason"
                )
            }
            val activeAnomalies = state.anomalies.filter { it.systemId == system.id && it.isActiveAt(now) }
            assertTrue(activeAnomalies.isNotEmpty(), "В пульсарной системе ${system.name} должна быть активная рейдовая аномалия")
        }

        // Усиленный детерминированный шанс боевых и кристаллических аномалий.
        val pulsarWeights = GalaxyRules.anomalyWeights(StarClass.PULSAR, 0)
        val solWeights = GalaxyRules.anomalyWeights(StarClass.G, 0)
        assertTrue(pulsarWeights.getValue(AnomalyType.PIRATE_AMBUSH) > solWeights.getValue(AnomalyType.PIRATE_AMBUSH))
        assertTrue(pulsarWeights.getValue(AnomalyType.DERELICT_CRUISER) > solWeights.getValue(AnomalyType.DERELICT_CRUISER))
        assertTrue(pulsarWeights.getValue(AnomalyType.ASTEROID_CACHE) > solWeights.getValue(AnomalyType.ASTEROID_CACHE))
    }

    @Test
    fun `colonizing and attacking pulsar debris are rejected with clear Russian reason`() = runBlocking {
        val base = GameStateSeed.newGame(now)
        val home = base.planets.first { it.ownerId == base.player.id }
        val armedHome = home.copy(
            stationedFleet = home.stationedFleet + mapOf(
                ShipType(ShipClass.CARRIER, ShipTier.MK1) to 1,
                ShipType(ShipClass.INTERCEPTOR, ShipTier.MK1) to 3
            ),
            garrison = home.garrison + mapOf(TroopType.INFANTRY to 10)
        )
        val seeded = base.copy(planets = base.planets.map { if (it.id == home.id) armedHome else it })
        val server = LocalAuthoritativeServer(clock = { now }, seed = seeded)

        val pulsarSystem = seeded.systems.first { it.starClass == StarClass.PULSAR }
        val debris = seeded.planets.first { it.systemId == pulsarSystem.id }

        val colonizeError = assertFailsWith<GameException> {
            server.launchFleet(
                LaunchFleetRequest(
                    originPlanetId = home.id,
                    targetPlanetId = debris.id,
                    missionType = MissionType.COLONIZE,
                    ships = mapOf(ShipType(ShipClass.CARRIER, ShipTier.MK1) to 1),
                    troops = mapOf(TroopType.INFANTRY to 2)
                )
            )
        }
        assertEquals(GameErrorCode.INVALID_REQUEST, colonizeError.code)
        assertTrue(
            colonizeError.message?.contains("Смертельный радиационный фон пульсара") == true,
            "Неожиданное сообщение COLONIZE: ${colonizeError.message}"
        )

        val attackError = assertFailsWith<GameException> {
            server.launchFleet(
                LaunchFleetRequest(
                    originPlanetId = home.id,
                    targetPlanetId = debris.id,
                    missionType = MissionType.ATTACK,
                    ships = mapOf(ShipType(ShipClass.CARRIER, ShipTier.MK1) to 1),
                    troops = mapOf(TroopType.INFANTRY to 2)
                )
            )
        }
        assertEquals(GameErrorCode.INVALID_REQUEST, attackError.code)
        assertTrue(
            attackError.message?.contains("Смертельный радиационный фон пульсара") == true,
            "Неожиданное сообщение ATTACK: ${attackError.message}"
        )
    }
}
