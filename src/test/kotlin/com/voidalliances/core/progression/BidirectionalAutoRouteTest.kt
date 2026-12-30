package com.voidalliances.core.progression

import com.voidalliances.core.economy.Economy
import com.voidalliances.core.fleet.CargoRouteOps
import com.voidalliances.core.model.CargoAutoRoute
import com.voidalliances.core.model.GameState
import com.voidalliances.core.model.MissionStatus
import com.voidalliances.core.model.MissionType
import com.voidalliances.core.model.Resources
import com.voidalliances.core.model.ShipClass
import com.voidalliances.core.model.ShipTier
import com.voidalliances.core.model.ShipType
import com.voidalliances.core.server.GameStateSeed
import com.voidalliances.core.server.LocalAuthoritativeServer
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** [V66a-2] Двусторонние автомаршруты A <-> B, резерв склада и безопасный авторазворот. */
class BidirectionalAutoRouteTest {

    private var now: Long = 1_700_000_000_000L
    private val cargo = ShipType(ShipClass.CARGO, ShipTier.MK1)

    private data class Seed(val homeId: String, val colonyId: String, val state: GameState)

    private fun seed(
        homeShips: Map<ShipType, Int> = mapOf(cargo to 2),
        homeStock: Resources = Resources(metal = 5_000.0, gas = 5_000.0, crystals = 5_000.0),
        colonyStock: Resources = Resources(metal = 1_000.0)
    ): Seed {
        val base = GameStateSeed.newGame(now)
        val home = base.planets.first { it.ownerId == base.player.id }
        val colony = base.planets.first { it.ownerId == null && it.systemId == home.systemId }
        val state = base.copy(
            planets = base.planets.map { planet ->
                when (planet.id) {
                    home.id -> planet.copy(stationedFleet = homeShips, resources = homeStock)
                    colony.id -> planet.copy(ownerId = base.player.id, resources = colonyStock)
                    else -> planet
                }
            }
        )
        return Seed(home.id, colony.id, state)
    }

    private fun server(state: GameState) = LocalAuthoritativeServer(clock = { now }, seed = state)

    @Test
    fun `bidirectional route unloads at B and loads return cargo back to A`() = runTest {
        val base = seed()
        val game = server(base.state)
        val created = game.createBidirectionalCargoAutoRoute(
            fromPlanetId = base.homeId,
            toPlanetId = base.colonyId,
            metalAmount = 400.0,
            gasAmount = 0.0,
            crystalsAmount = 0.0,
            returnMetalAmount = 150.0
        )
        val route = created.player.cargoAutoRoutes.single()
        assertEquals(150.0, route.returnRequestedCargo.metal)
        assertEquals(150.0, route.returnCargo.metal)

        now += 1_000L
        val launched = game.getPlayerState()
        val activeRoute = launched.player.cargoAutoRoutes.single()
        val mission = assertNotNull(launched.mission(assertNotNull(activeRoute.activeMissionId)))
        assertEquals(400.0, mission.cargo.metal, 1e-6)
        val homeAfterLaunch = launched.planet(base.homeId)!!.resources.metal

        now = mission.arrivalTime + 1L
        val arrived = game.getPlayerState().mission(mission.missionId)
        assertEquals(MissionStatus.ARRIVED, assertNotNull(arrived).status)
        now = arrived!!.orbitEndsAt + 1L
        val delivered = game.getPlayerState()

        // B: выгружено 400, затем загружено 150 обратно -> 1000 + 400 - 150 = 1250.
        assertEquals(1_250.0, delivered.planet(base.colonyId)!!.resources.metal, 1e-6)
        val returning = delivered.fleets.single { it.missionId == mission.missionId }
        assertEquals(MissionStatus.RETURNING, returning.status)
        assertEquals(150.0, returning.cargo.metal, 1e-6)

        now = returning.arrivalTime + 1L
        val home = game.getPlayerState()
        assertEquals(null, home.mission(mission.missionId))
        // [V68] При minIntervalMs = 60 с автомаршрут может сразу запустить следующий цикл после возврата;
        // учитываем груз нового рейса, если он уже ушёл со склада A.
        val nextOutboundMetal = home.fleets.firstOrNull { it.originPlanetId == base.homeId }?.cargo?.metal ?: 0.0
        assertTrue(home.planet(base.homeId)!!.resources.metal + nextOutboundMetal >= homeAfterLaunch + 150.0 - 1e-6)
    }

    @Test
    fun `reservePercent keeps donor stock above reserve share of storage`() {
        val base = seed()
        val home = base.state.planet(base.homeId)!!
        val storage = Economy.storageCapacity(home)
        val route = CargoAutoRoute(
            id = "r1",
            fromPlanetId = base.homeId,
            toPlanetId = base.colonyId,
            metalAmount = 100_000.0,
            gasAmount = 100_000.0,
            crystalAmount = 100_000.0,
            reservePercent = 50
        )
        val stock = Resources(metal = 100_000.0, gas = 100_000.0, crystals = 100_000.0)
        val reserve = CargoRouteOps.capacityReserve(route, storage)
        val share = storage * 0.5
        assertEquals(share, reserve.metal, 1e-6)
        val load = CargoRouteOps.loadFor(route, stock, capacity = 1_000_000.0, storageCapacity = storage)
        assertEquals(100_000.0 - share, load.metal, 1e-6)
        // Склад не выгребается ниже резерва.
        assertTrue(stock.metal - load.metal >= share - 1e-6)
    }

    @Test
    fun `captured target pauses route and returns vessel with cargo intact`() = runTest {
        val base = seed()
        val game = server(base.state)
        val created = game.createBidirectionalCargoAutoRoute(
            fromPlanetId = base.homeId,
            toPlanetId = base.colonyId,
            metalAmount = 400.0,
            gasAmount = 0.0,
            crystalsAmount = 0.0
        )
        val routeId = created.player.cargoAutoRoutes.single().id
        now += 1_000L
        val launched = game.getPlayerState()
        val route = launched.player.cargoAutoRoutes.single()
        val mission = assertNotNull(launched.mission(assertNotNull(route.activeMissionId)))

        // Цель в пути сменила владельца.
        val hijacked = launched.copy(
            planets = launched.planets.map {
                if (it.id == base.colonyId) it.copy(ownerId = "player_rival") else it
            }
        )
        val enemyGame = LocalAuthoritativeServer(clock = { now }, seed = hijacked)
        enemyGame.getPlayerState()

        now = mission.arrivalTime + 1L
        val arrivedMission = assertNotNull(enemyGame.getPlayerState().mission(mission.missionId))
        now = arrivedMission.orbitEndsAt + 1L
        val reversed = enemyGame.getPlayerState()

        val pausedRoute = reversed.player.cargoAutoRoutes.single { it.id == routeId }
        assertTrue(pausedRoute.paused)
        assertTrue(!pausedRoute.enabled)
        assertEquals(CargoRouteOps.PAUSE_TARGET_CAPTURED, pausedRoute.pausedReason)
        // Врагу груз не отдан: на захваченной колонии только её исходный склад.
        assertEquals(1_000.0, reversed.planet(base.colonyId)!!.resources.metal, 1e-6)
        val returning = reversed.fleets.single { it.missionId == mission.missionId }
        assertEquals(MissionStatus.RETURNING, returning.status)
        assertEquals(400.0, returning.cargo.metal, 1e-6)
        assertEquals(base.homeId, returning.originPlanetId)
        assertTrue(reversed.empireEvents.any { it.title.contains("АВТОРАЗВОРОТ") })

        // Возврат домой с сохранённым грузом, маршрут остаётся на паузе.
        val homeBeforeReturn = reversed.planet(base.homeId)!!.resources.metal
        now = returning.arrivalTime + 1L
        val home = enemyGame.getPlayerState()
        assertTrue(home.planet(base.homeId)!!.resources.metal >= homeBeforeReturn + 400.0 - 1e-6)
        val stillPaused = home.player.cargoAutoRoutes.single { it.id == routeId }
        assertEquals(CargoRouteOps.PAUSE_TARGET_CAPTURED, stillPaused.pausedReason)
        assertNull(home.fleets.firstOrNull { it.missionId == mission.missionId })
    }

    @Test
    fun `route limit grows with commander level`() {
        val base = seed()
        assertEquals(2, CargoRouteOps.limitFor(base.state))
        val level5 = base.state.copy(
            player = base.state.player.copy(commanderXp = CommanderProgression.thresholdForLevel(5))
        )
        assertEquals(
            CommanderProgression.maxAutoRoutesForLevel(5),
            CargoRouteOps.limitFor(level5)
        )
        val level10 = base.state.copy(
            player = base.state.player.copy(commanderXp = CommanderProgression.thresholdForLevel(10))
        )
        assertEquals(10, CargoRouteOps.limitFor(level10))
        assertTrue(CargoRouteOps.limitFor(level10) > CargoRouteOps.limitFor(base.state))
    }

    @Test
    fun `route without return cargo stays empty shuttle`() = runTest {
        val base = seed()
        val game = server(base.state)
        game.createCargoAutoRoute(base.homeId, base.colonyId, 100.0, 0.0, 0.0)
        now += 1_000L
        val launched = game.getPlayerState()
        val mission = assertNotNull(
            launched.mission(assertNotNull(launched.player.cargoAutoRoutes.single().activeMissionId))
        )
        now = mission.arrivalTime + 1L
        val arrived = assertNotNull(game.getPlayerState().mission(mission.missionId))
        now = arrived.orbitEndsAt + 1L
        val delivered = game.getPlayerState()
        val returning = delivered.fleets.single { it.missionId == mission.missionId }
        assertEquals(0.0, returning.cargo.totalUnits, 1e-6)
    }
}
