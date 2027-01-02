package com.voidalliances.core.server

import com.voidalliances.core.economy.Economy
import com.voidalliances.core.fleet.FleetLoadout
import com.voidalliances.core.model.AnomalyType
import com.voidalliances.core.model.EmpireEventKind
import com.voidalliances.core.model.Faction
import com.voidalliances.core.model.FlagshipConditions
import com.voidalliances.core.model.GameState
import com.voidalliances.core.model.MissionStatus
import com.voidalliances.core.model.Resources
import com.voidalliances.core.model.ShipClass
import com.voidalliances.core.model.ShipTier
import com.voidalliances.core.model.ShipType
import com.voidalliances.core.model.SpaceAnomaly
import com.voidalliances.core.net.RaidAnomalyRequest
import kotlinx.coroutines.test.runTest
import kotlinx.serialization.decodeFromString
import kotlinx.serialization.encodeToString
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/**
 * [V70c] Физическая доставка ресурсных трофеев аномалий (MTL / GAS / CRY)
 * в трофейном трюме возвращающегося флота с зачислением строго при посадке.
 */
class AnomalyTrophyDeliveryTest {

    private var now: Long = 1_700_000_000_000L

    private val carrier = ShipType(ShipClass.CARRIER, ShipTier.MK1)
    private val interceptor = ShipType(ShipClass.INTERCEPTOR, ShipTier.MK1)
    private val fighter = ShipType(ShipClass.FIGHTER, ShipTier.MK1)
    private val cargo = ShipType(ShipClass.CARGO, ShipTier.MK1)

    private suspend fun advanceTo(game: LocalAuthoritativeServer, targetTime: Long) {
        now = targetTime
        game.getPlayerState()
    }

    @Test
    fun `combat anomaly holds trophies in returning cargo and credits storage strictly on landing without duplicating VC or XP`() = runTest {
        val base = GameStateSeed.newGame(now)
        val home = base.planet("planet_helios")!!
        val anomaly = SpaceAnomaly(
            id = "anom_v70c_combat",
            systemId = home.systemId,
            type = AnomalyType.PIRATE_AMBUSH,
            expiresAt = now + 60 * 60_000L,
            riskLevel = 1,
            stages = 1,
            guardFleet = mapOf(interceptor to 1),
            rewardResources = Resources(metal = 2_400.0, gas = 1_100.0, crystals = 320.0),
            guaranteedVoidCores = 12L,
            guardFaction = Faction.PIRATES
        )
        val seed = base.copy(
            anomalies = listOf(anomaly),
            planets = base.planets.map { planet ->
                if (planet.id == home.id) {
                    planet.copy(
                        stationedFleet = mapOf(carrier to 1, interceptor to 6, fighter to 4)
                    )
                } else {
                    planet
                }
            }
        )
        val game = LocalAuthoritativeServer(clock = { now }, seed = seed)
        val before = game.getPlayerState()
        val beforeHome = before.planet(home.id)!!
        val beforeVc = before.player.voidCores
        val beforeCommanderXp = before.player.commanderXp
        val beforeFlagshipXp = FlagshipConditions.of(before.player, home.id, carrier).veteranXp
        val prodPerSec = Economy.productionPerSecond(beforeHome, before.player.faction, before.balanceConfig, before.techTree)

        val launched = game.raidAnomaly(
            RaidAnomalyRequest(
                originPlanetId = home.id,
                anomalyId = anomaly.id,
                ships = mapOf(carrier to 1, interceptor to 6, fighter to 4)
            )
        )
        val outbound = launched.fleets.single()
        advanceTo(game, outbound.arrivalTime)
        val orbitEnds = game.getPlayerState().mission(outbound.missionId)!!.orbitEndsAt
        advanceTo(game, orbitEnds)

        val afterOrbit = game.getPlayerState()
        val afterOrbitHome = afterOrbit.planet(home.id)!!
        val report = afterOrbit.battleReports.last { it.planetId == anomaly.id }
        assertEquals(afterOrbit.player.id, report.winnerId)

        // 1) Сразу после орбиты склад НЕ получил трофеи (выросла только штатная добыча).
        val secToOrbit = ((afterOrbitHome.resources.serverTimestamp - beforeHome.resources.serverTimestamp) / 1000.0).coerceAtLeast(0.0)
        assertEquals(0.0, (afterOrbitHome.resources.metal - beforeHome.resources.metal) - prodPerSec.metal * secToOrbit, 1.0)
        assertEquals(0.0, (afterOrbitHome.resources.gas - beforeHome.resources.gas) - prodPerSec.gas * secToOrbit, 1.0)
        assertEquals(0.0, (afterOrbitHome.resources.crystals - beforeHome.resources.crystals) - prodPerSec.crystals * secToOrbit, 1.0)

        // 2) Трофеи лежат в cargo возвращающегося флота (без ограничения вместимостью CARGO).
        val returning = afterOrbit.fleets.single()
        assertEquals(MissionStatus.RETURNING, returning.status)
        assertTrue(returning.ships.keys.none { it.hull == ShipClass.CARGO })
        assertTrue(returning.cargo.totalUnits > FleetLoadout.cargoCapacity(returning.ships))
        assertEquals(report.lootedResources.metal, returning.cargo.metal, 1e-3)
        assertEquals(report.lootedResources.gas, returning.cargo.gas, 1e-3)
        assertEquals(report.lootedResources.crystals, returning.cargo.crystals, 1e-3)

        // 3) VC, опыт командира и опыт флагмана выданы сразу один раз.
        assertEquals(12L, afterOrbit.player.voidCores - beforeVc)
        val xpAfterOrbit = afterOrbit.player.commanderXp
        val flagshipXpAfterOrbit = FlagshipConditions.of(afterOrbit.player, home.id, carrier).veteranXp
        assertTrue(xpAfterOrbit > beforeCommanderXp)
        assertTrue(flagshipXpAfterOrbit > beforeFlagshipXp)

        // 4) При посадке дома склад вырастает ровно на трофеи, а VC и XP не дублируются.
        advanceTo(game, returning.arrivalTime)
        val afterLanding = game.getPlayerState()
        assertTrue(afterLanding.fleets.isEmpty())
        val landedHome = afterLanding.planet(home.id)!!
        val secToLanding = ((landedHome.resources.serverTimestamp - beforeHome.resources.serverTimestamp) / 1000.0).coerceAtLeast(0.0)
        assertEquals(report.lootedResources.metal, (landedHome.resources.metal - beforeHome.resources.metal) - prodPerSec.metal * secToLanding, 1.0)
        assertEquals(report.lootedResources.gas, (landedHome.resources.gas - beforeHome.resources.gas) - prodPerSec.gas * secToLanding, 1.0)
        assertEquals(report.lootedResources.crystals, (landedHome.resources.crystals - beforeHome.resources.crystals) - prodPerSec.crystals * secToLanding, 1.0)
        assertEquals(12L, afterLanding.player.voidCores - beforeVc)
        assertEquals(xpAfterOrbit, afterLanding.player.commanderXp)
        assertEquals(flagshipXpAfterOrbit, FlagshipConditions.of(afterLanding.player, home.id, carrier).veteranXp)
    }

    @Test
    fun `peaceful anomaly with interceptor only hauls full loot home in cargo and credits strictly on landing`() = runTest {
        val base = GameStateSeed.newGame(now)
        val home = base.planet("planet_helios")!!
        val peaceful = SpaceAnomaly(
            id = "anom_v70c_peaceful",
            systemId = home.systemId,
            type = AnomalyType.ASTEROID_CACHE,
            expiresAt = now + 60 * 60_000L,
            riskLevel = 1,
            stages = 1,
            guardFleet = emptyMap(),
            rewardResources = Resources(metal = 1_500.0, gas = 750.0, crystals = 210.0),
            guaranteedVoidCores = 7L,
            guardFaction = Faction.PIRATES
        )
        assertTrue(peaceful.isPeaceful)
        val seed = base.copy(
            anomalies = listOf(peaceful),
            planets = base.planets.map { planet ->
                if (planet.id == home.id) planet.copy(stationedFleet = mapOf(interceptor to 1)) else planet
            }
        )
        val game = LocalAuthoritativeServer(clock = { now }, seed = seed)
        val before = game.getPlayerState()
        val beforeHome = before.planet(home.id)!!
        val beforeVc = before.player.voidCores
        val prodPerSec = Economy.productionPerSecond(beforeHome, before.player.faction, before.balanceConfig, before.techTree)

        val launched = game.raidAnomaly(
            RaidAnomalyRequest(
                originPlanetId = home.id,
                anomalyId = peaceful.id,
                ships = mapOf(interceptor to 1)
            )
        )
        val outbound = launched.fleets.single()
        advanceTo(game, outbound.arrivalTime)
        val orbitEnds = game.getPlayerState().mission(outbound.missionId)!!.orbitEndsAt
        advanceTo(game, orbitEnds)

        val afterOrbit = game.getPlayerState()
        val afterOrbitHome = afterOrbit.planet(home.id)!!
        val secToOrbit = ((afterOrbitHome.resources.serverTimestamp - beforeHome.resources.serverTimestamp) / 1000.0).coerceAtLeast(0.0)
        assertEquals(0.0, (afterOrbitHome.resources.metal - beforeHome.resources.metal) - prodPerSec.metal * secToOrbit, 1.0)
        assertEquals(0.0, (afterOrbitHome.resources.gas - beforeHome.resources.gas) - prodPerSec.gas * secToOrbit, 1.0)
        assertEquals(0.0, (afterOrbitHome.resources.crystals - beforeHome.resources.crystals) - prodPerSec.crystals * secToOrbit, 1.0)
        assertEquals(7L, afterOrbit.player.voidCores - beforeVc)

        val returning = afterOrbit.fleets.single()
        assertEquals(MissionStatus.RETURNING, returning.status)
        assertTrue(returning.ships.keys.none { it.hull == ShipClass.CARGO })
        assertTrue(returning.cargo.totalUnits > FleetLoadout.cargoCapacity(returning.ships))
        // [V71a] Одиночный перехватчик MK1 ограничен трофейным отсеком 250 ед. с пропорциональной обрезкой,
        // а VC зачисляются на 100%.
        assertEquals(250.0, returning.cargo.totalUnits, 1e-3)
        assertTrue(returning.cargo.metal > returning.cargo.gas && returning.cargo.gas > returning.cargo.crystals)

        val scoutEvent = afterOrbit.empireEvents.last { it.kind == EmpireEventKind.ANOMALY_SCOUTED }
        assertTrue(scoutEvent.detail.contains("НА БОРТУ"), scoutEvent.detail)
        assertTrue(scoutEvent.detail.contains("ОТСЕК ЗАПОЛНЕН"), scoutEvent.detail)
        assertTrue(scoutEvent.detail.contains("+7 VC"), scoutEvent.detail)

        val expectedMetal = returning.cargo.metal
        val expectedGas = returning.cargo.gas
        val expectedCrystals = returning.cargo.crystals

        advanceTo(game, returning.arrivalTime)
        val afterLanding = game.getPlayerState()
        assertTrue(afterLanding.fleets.isEmpty())
        val landedHome = afterLanding.planet(home.id)!!
        val secToLanding = ((landedHome.resources.serverTimestamp - beforeHome.resources.serverTimestamp) / 1000.0).coerceAtLeast(0.0)
        assertEquals(expectedMetal, (landedHome.resources.metal - beforeHome.resources.metal) - prodPerSec.metal * secToLanding, 1.0)
        assertEquals(expectedGas, (landedHome.resources.gas - beforeHome.resources.gas) - prodPerSec.gas * secToLanding, 1.0)
        assertEquals(expectedCrystals, (landedHome.resources.crystals - beforeHome.resources.crystals) - prodPerSec.crystals * secToLanding, 1.0)
        assertEquals(7L, afterLanding.player.voidCores - beforeVc)
    }

    @Test
    fun `when origin colony is lost during return fleet and anomaly trophies redirect and unload at nearest own colony`() = runTest {
        val base = GameStateSeed.newGame(now)
        val home = base.planet("planet_helios")!!
        val fallbackPlanet = base.planets.first { it.id != home.id && it.systemId == home.systemId }.copy(
            ownerId = base.player.id,
            resources = Resources(metal = 100.0, gas = 50.0, crystals = 25.0, serverTimestamp = now),
            stationedFleet = emptyMap(),
            slots = emptyList()
        )
        val peaceful = SpaceAnomaly(
            id = "anom_v70c_redirect",
            systemId = home.systemId,
            type = AnomalyType.GAS_ANOMALY,
            expiresAt = now + 60 * 60_000L,
            riskLevel = 1,
            stages = 1,
            guardFleet = emptyMap(),
            rewardResources = Resources(metal = 400.0, gas = 900.0, crystals = 150.0),
            guaranteedVoidCores = 4L,
            guardFaction = Faction.PIRATES
        )
        val seed = base.copy(
            anomalies = listOf(peaceful),
            planets = base.planets.map { planet ->
                when (planet.id) {
                    home.id -> planet.copy(stationedFleet = mapOf(cargo to 1))
                    fallbackPlanet.id -> fallbackPlanet
                    else -> planet
                }
            }
        )
        val game = LocalAuthoritativeServer(clock = { now }, seed = seed)
        val launched = game.raidAnomaly(
            RaidAnomalyRequest(
                originPlanetId = home.id,
                anomalyId = peaceful.id,
                ships = mapOf(cargo to 1)
            )
        )
        val outbound = launched.fleets.single()
        advanceTo(game, outbound.arrivalTime)
        val orbitEnds = game.getPlayerState().mission(outbound.missionId)!!.orbitEndsAt
        advanceTo(game, orbitEnds)

        val returningState = game.getPlayerState()
        val returning = returningState.fleets.single()
        assertEquals(MissionStatus.RETURNING, returning.status)
        assertEquals(900.0, returning.cargo.gas, 1e-3)

        // Родная колония захвачена врагом, пока флот возвращается домой с трофеями.
        val capturedHomeState = returningState.copy(
            planets = returningState.planets.map { planet ->
                if (planet.id == home.id) planet.copy(ownerId = "player_rival") else planet
            }
        )
        val fallbackBefore = capturedHomeState.planet(fallbackPlanet.id)!!
        val prodFallback = Economy.productionPerSecond(
            fallbackBefore,
            capturedHomeState.player.faction,
            capturedHomeState.balanceConfig,
            capturedHomeState.techTree
        )
        val redirectedServer = LocalAuthoritativeServer(clock = { now }, seed = capturedHomeState)

        // При прибытии к потерянному дому флот перенаправляется к ближайшей своей колонии, сохраняя cargo.
        advanceTo(redirectedServer, returning.arrivalTime)
        val redirectedState = redirectedServer.getPlayerState()
        val redirectedMission = redirectedState.fleets.single()
        assertEquals(fallbackPlanet.id, redirectedMission.originPlanetId)
        assertEquals(MissionStatus.RETURNING, redirectedMission.status)
        assertEquals(400.0, redirectedMission.cargo.metal, 1e-3)
        assertEquals(900.0, redirectedMission.cargo.gas, 1e-3)
        assertEquals(150.0, redirectedMission.cargo.crystals, 1e-3)

        // После перелёта на резервную колонию выгружаются и корабли, и все трофеи.
        advanceTo(redirectedServer, redirectedMission.arrivalTime)
        val finalState = redirectedServer.getPlayerState()
        assertTrue(finalState.fleets.isEmpty())
        val landedFallback = finalState.planet(fallbackPlanet.id)!!
        val secElapsed = ((landedFallback.resources.serverTimestamp - fallbackBefore.resources.serverTimestamp) / 1000.0).coerceAtLeast(0.0)
        assertEquals(1, landedFallback.stationedFleet[cargo])
        assertEquals(400.0, (landedFallback.resources.metal - fallbackBefore.resources.metal) - prodFallback.metal * secElapsed, 1.0)
        assertEquals(900.0, (landedFallback.resources.gas - fallbackBefore.resources.gas) - prodFallback.gas * secElapsed, 1.0)
        assertEquals(150.0, (landedFallback.resources.crystals - fallbackBefore.resources.crystals) - prodFallback.crystals * secElapsed, 1.0)

        val returnEvent = finalState.empireEvents.last { it.kind == EmpireEventKind.FLEET_RETURNED }
        assertEquals(fallbackPlanet.id, returnEvent.planetId)
        assertTrue(returnEvent.detail.contains("ТРОФЕИ ВЫГРУЖЕНЫ"), returnEvent.detail)
    }

    @Test
    fun `saveSchemaVersion stays 2 and returning anomaly trophy mission round-trips through JSON and unloads cleanly`() = runTest {
        val base = GameStateSeed.newGame(now)
        val home = base.planet("planet_helios")!!
        val peaceful = SpaceAnomaly(
            id = "anom_v70c_json",
            systemId = home.systemId,
            type = AnomalyType.ASTEROID_CACHE,
            expiresAt = now + 60 * 60_000L,
            riskLevel = 1,
            stages = 1,
            guardFleet = emptyMap(),
            rewardResources = Resources(metal = 820.0, gas = 410.0, crystals = 95.0),
            guaranteedVoidCores = 3L,
            guardFaction = Faction.PIRATES
        )
        val seed = base.copy(
            anomalies = listOf(peaceful),
            planets = base.planets.map { planet ->
                if (planet.id == home.id) planet.copy(stationedFleet = mapOf(cargo to 1)) else planet
            }
        )
        val game = LocalAuthoritativeServer(clock = { now }, seed = seed)
        val launched = game.raidAnomaly(
            RaidAnomalyRequest(
                originPlanetId = home.id,
                anomalyId = peaceful.id,
                ships = mapOf(cargo to 1)
            )
        )
        val outbound = launched.fleets.single()
        advanceTo(game, outbound.arrivalTime)
        val orbitEnds = game.getPlayerState().mission(outbound.missionId)!!.orbitEndsAt
        advanceTo(game, orbitEnds)

        val inFlightState = game.getPlayerState()
        assertEquals(GameState.CURRENT_SAVE_SCHEMA_VERSION, inFlightState.saveSchemaVersion)
        assertEquals(2, inFlightState.saveSchemaVersion)

        val encoded = LocalAuthoritativeServer.DEFAULT_JSON.encodeToString(inFlightState)
        val decoded = LocalAuthoritativeServer.DEFAULT_JSON.decodeFromString<GameState>(encoded)
        assertEquals(2, decoded.saveSchemaVersion)
        val decodedMission = decoded.fleets.single()
        assertEquals(MissionStatus.RETURNING, decodedMission.status)
        assertEquals(820.0, decodedMission.cargo.metal, 1e-6)
        assertEquals(410.0, decodedMission.cargo.gas, 1e-6)
        assertEquals(95.0, decodedMission.cargo.crystals, 1e-6)

        val reloadedBeforeHome = decoded.planet(home.id)!!
        val prodPerSec = Economy.productionPerSecond(reloadedBeforeHome, decoded.player.faction, decoded.balanceConfig, decoded.techTree)
        val reloadedServer = LocalAuthoritativeServer(clock = { now }, seed = decoded)
        advanceTo(reloadedServer, decodedMission.arrivalTime)
        val landed = reloadedServer.getPlayerState()
        val landedHome = landed.planet(home.id)!!
        val secElapsed = ((landedHome.resources.serverTimestamp - reloadedBeforeHome.resources.serverTimestamp) / 1000.0).coerceAtLeast(0.0)
        assertEquals(820.0, (landedHome.resources.metal - reloadedBeforeHome.resources.metal) - prodPerSec.metal * secElapsed, 1.0)
        assertEquals(410.0, (landedHome.resources.gas - reloadedBeforeHome.resources.gas) - prodPerSec.gas * secElapsed, 1.0)
        assertEquals(95.0, (landedHome.resources.crystals - reloadedBeforeHome.resources.crystals) - prodPerSec.crystals * secElapsed, 1.0)
    }
}
