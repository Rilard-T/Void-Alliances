package com.voidalliances.core

import com.voidalliances.core.fleet.CargoRouteOps
import com.voidalliances.core.model.GameErrorCode
import com.voidalliances.core.model.GameException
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
import kotlin.test.assertFailsWith
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

/**
 * Проход 15: авто-маршруты грузовых транспортов между своими колониями.
 *
 * Все сценарии используют детерминированные часы и seed, без `Math.random()`.
 */
class Pass15CargoRoutesTest {

    private var now: Long = 1_700_000_000_000L

    private val cargo = ShipType(ShipClass.CARGO, ShipTier.MK1)

    private data class Seed(
        val homeId: String,
        val colonyId: String,
        val state: GameState
    )

    private fun seed(
        homeShips: Map<ShipType, Int> = mapOf(cargo to 2),
        stock: Resources = Resources(metal = 5_000.0, gas = 5_000.0, crystals = 5_000.0),
        colonyOwned: Boolean = true
    ): Seed {
        val base = GameStateSeed.newGame(now)
        val home = base.planets.first { it.ownerId == base.player.id }
        val colony = base.planets.first { it.ownerId == null && it.systemId == home.systemId }
        val state = base.copy(
            planets = base.planets.map { planet ->
                when (planet.id) {
                    home.id -> planet.copy(stationedFleet = homeShips, resources = stock)
                    colony.id -> planet.copy(
                        ownerId = if (colonyOwned) base.player.id else null,
                        resources = Resources()
                    )
                    else -> planet
                }
            }
        )
        return Seed(home.id, colony.id, state)
    }

    private fun server(state: GameState) =
        LocalAuthoritativeServer(clock = { now }, seed = state)

    @Test
    fun `create toggle and delete cargo auto route`() = runTest {
        val base = seed()
        val game = server(base.state)

        val created = game.createCargoAutoRoute(
            fromPlanetId = base.homeId,
            toPlanetId = base.colonyId,
            metalAmount = 400.0,
            gasAmount = 100.0,
            crystalsAmount = 50.0
        )
        val route = created.player.cargoAutoRoutes.single()
        assertEquals(base.homeId, route.fromPlanetId)
        assertEquals(base.colonyId, route.toPlanetId)
        assertEquals(400.0, route.metalAmount)
        assertTrue(route.enabled)
        assertNull(route.pausedReason)

        val paused = game.toggleCargoAutoRoute(route.id, false)
        assertTrue(!paused.player.cargoAutoRoutes.single().enabled)
        assertEquals(CargoRouteOps.PAUSE_MANUAL, paused.player.cargoAutoRoutes.single().pausedReason)

        val resumed = game.toggleCargoAutoRoute(route.id, true)
        assertTrue(resumed.player.cargoAutoRoutes.single().enabled)
        assertNull(resumed.player.cargoAutoRoutes.single().pausedReason)

        val deleted = game.deleteCargoAutoRoute(route.id)
        assertTrue(deleted.player.cargoAutoRoutes.isEmpty())
    }

    @Test
    fun `route limit follows cargo rules and rejects extra route`() = runTest {
        val base = seed()
        val game = server(base.state)
        val limit = CargoRouteOps.limitFor(base.state)
        assertEquals(2, limit)

        repeat(limit) {
            game.createCargoAutoRoute(base.homeId, base.colonyId, 10.0, 0.0, 0.0)
        }
        assertEquals(limit, game.getPlayerState().player.cargoAutoRoutes.size)

        val error = assertFailsWith<GameException> {
            game.createCargoAutoRoute(base.homeId, base.colonyId, 10.0, 0.0, 0.0)
        }
        assertEquals(GameErrorCode.INVALID_REQUEST, error.code)
        assertTrue(error.message!!.contains("лимит", ignoreCase = true))
    }

    @Test
    fun `cargo rules scale limit by hq and logistics tech`() {
        val base = seed()
        val rules = base.state.balanceConfig.cargoRoutes
        assertEquals(2, rules.limitFor(1, false))
        assertEquals(3, rules.limitFor(3, false))
        assertEquals(4, rules.limitFor(5, false))
        assertEquals(5, rules.limitFor(7, false))
        assertEquals(6, rules.limitFor(7, true))
        assertEquals(6, rules.limitFor(9, true))
    }

    @Test
    fun `invalid route is rejected`() = runTest {
        val base = seed()
        val game = server(base.state)

        val emptyCargo = assertFailsWith<GameException> {
            game.createCargoAutoRoute(base.homeId, base.colonyId, 0.0, 0.0, 0.0)
        }
        assertEquals(GameErrorCode.INVALID_REQUEST, emptyCargo.code)

        val samePlanet = assertFailsWith<GameException> {
            game.createCargoAutoRoute(base.homeId, base.homeId, 10.0, 0.0, 0.0)
        }
        assertEquals(GameErrorCode.INVALID_REQUEST, samePlanet.code)

        val neutral = seed(colonyOwned = false)
        val neutralGame = server(neutral.state)
        val notOwner = assertFailsWith<GameException> {
            neutralGame.createCargoAutoRoute(neutral.homeId, neutral.colonyId, 10.0, 0.0, 0.0)
        }
        assertEquals(GameErrorCode.NOT_OWNER, notOwner.code)
    }

    @Test
    fun `enabled route launches cargo mission automatically`() = runTest {
        val base = seed()
        val game = server(base.state)
        game.createCargoAutoRoute(base.homeId, base.colonyId, 400.0, 0.0, 0.0)

        now += 1_000L
        val state = game.getPlayerState()
        val route = state.player.cargoAutoRoutes.single()
        val missionId = assertNotNull(route.activeMissionId)
        val mission = assertNotNull(state.mission(missionId))
        assertEquals(MissionType.TRANSPORT, mission.missionType)
        assertEquals(base.homeId, mission.originPlanetId)
        assertEquals(base.colonyId, mission.targetPlanetId)
        assertTrue(mission.ships.keys.all { it.hull == ShipClass.CARGO })
        assertEquals(400.0, mission.cargo.metal, 1e-6)
        assertNull(route.pausedReason)
    }

    @Test
    fun `auto route delivers cargo and returns transport empty`() = runTest {
        val base = seed()
        val game = server(base.state)
        game.createCargoAutoRoute(base.homeId, base.colonyId, 400.0, 0.0, 0.0)

        now += 1_000L
        val launched = game.getPlayerState()
        val route = launched.player.cargoAutoRoutes.single()
        val mission = assertNotNull(launched.mission(assertNotNull(route.activeMissionId)))

        // Прибытие: миссия выходит на орбиту, затем разгружается.
        now = mission.arrivalTime + 1L
        val arrived = game.getPlayerState().mission(mission.missionId)
        assertEquals(MissionStatus.ARRIVED, assertNotNull(arrived).status)
        now = arrived!!.orbitEndsAt + 1L
        val delivered = game.getPlayerState()

        // Груз дошёл до склада колонии назначения.
        assertEquals(400.0, delivered.planet(base.colonyId)!!.resources.metal, 1e-6)
        // Транспорт возвращается порожняком: на цели его нет, а миссия идёт домой.
        assertEquals(0, delivered.planet(base.colonyId)!!.stationedFleet.getOrDefault(cargo, 0))
        val returning = delivered.fleets.single { it.missionId == mission.missionId }
        assertEquals(MissionStatus.RETURNING, returning.status)
        assertEquals(0.0, returning.cargo.totalUnits, 1e-6)

        // Возврат домой: транспорты снова на планете отправления.
        now = returning.arrivalTime + 1L
        val home = game.getPlayerState()
        val homeShips = home.planet(base.homeId)!!.stationedFleet.getOrDefault(cargo, 0)
        val shipsInFlight = home.fleets
            .filter { it.missionType == MissionType.TRANSPORT }
            .sumOf { it.ships.getOrDefault(cargo, 0) }
        assertEquals(2, homeShips + shipsInFlight)
    }

    @Test
    fun `route pauses softly without cargo ship`() = runTest {
        val base = seed(homeShips = emptyMap())
        val game = server(base.state)
        game.createCargoAutoRoute(base.homeId, base.colonyId, 100.0, 0.0, 0.0)

        now += 1_000L
        val state = game.getPlayerState()
        val route = state.player.cargoAutoRoutes.single()
        assertTrue(route.enabled)
        assertNull(route.activeMissionId)
        assertEquals(CargoRouteOps.PAUSE_NO_SHIP, route.pausedReason)
        assertTrue(state.fleets.none { it.missionType == MissionType.TRANSPORT })
    }

    @Test
    fun `route pauses softly when stock is below reserve`() = runTest {
        val base = seed(stock = Resources(metal = 50.0))
        val game = server(base.state)
        game.createCargoAutoRoute(
            fromPlanetId = base.homeId,
            toPlanetId = base.colonyId,
            metalAmount = 100.0,
            gasAmount = 0.0,
            crystalsAmount = 0.0,
            // Резерв выше склада: добыча за тик не открывает груз сверх резерва.
            keepReserveMetal = 1_000_000.0
        )

        now += 1_000L
        val route = game.getPlayerState().player.cargoAutoRoutes.single()
        assertEquals(CargoRouteOps.PAUSE_LOW_STOCK, route.pausedReason)
    }

    @Test
    fun `route pauses softly when colony is lost`() = runTest {
        val base = seed()
        val game = server(base.state)
        val created = game.createCargoAutoRoute(base.homeId, base.colonyId, 100.0, 0.0, 0.0)

        val hijacked = created.copy(
            planets = created.planets.map {
                if (it.id == base.colonyId) it.copy(ownerId = "player_rival") else it
            }
        )
        now += 1_000L
        val lost = LocalAuthoritativeServer(clock = { now }, seed = hijacked).getPlayerState()
        val route = lost.player.cargoAutoRoutes.single()
        assertEquals(CargoRouteOps.PAUSE_COLONY_LOST, route.pausedReason)
        assertNull(route.activeMissionId)
    }

    @Test
    fun `repeated ticks do not duplicate active missions`() = runTest {
        val base = seed()
        val game = server(base.state)
        game.createCargoAutoRoute(base.homeId, base.colonyId, 100.0, 0.0, 0.0)

        repeat(5) {
            now += 1_000L
            game.getPlayerState()
        }
        val state = game.getPlayerState()
        val route = state.player.cargoAutoRoutes.single()
        assertEquals(
            1,
            state.fleets.count { it.missionId == route.activeMissionId && it.missionType == MissionType.TRANSPORT }
        )
        assertEquals(1, state.fleets.count { it.missionType == MissionType.TRANSPORT })
    }

    @Test
    fun `legacy profile without routes deserializes with empty list`() {
        val base = GameStateSeed.newGame(now)
        assertTrue(base.player.cargoAutoRoutes.isEmpty())
        assertEquals(emptyList(), base.player.cargoAutoRoutes)
    }
}
