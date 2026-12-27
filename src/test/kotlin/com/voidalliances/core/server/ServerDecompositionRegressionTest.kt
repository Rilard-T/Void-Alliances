package com.voidalliances.core.server

import com.voidalliances.core.balance.BalanceConfig
import com.voidalliances.core.model.GameState
import com.voidalliances.core.model.MissionStatus
import com.voidalliances.core.model.MissionType
import com.voidalliances.core.model.ShipClass
import com.voidalliances.core.model.ShipTier
import com.voidalliances.core.model.ShipType
import com.voidalliances.core.net.LaunchFleetRequest
import kotlinx.coroutines.test.runTest
import kotlinx.serialization.encodeToString
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertTrue

/**
 * Точечные регрессионные тесты декомпозиции [LocalAuthoritativeServer] (AUD-05, Шаг 4):
 *  - живая прокидка [BalanceConfig] через `{ this.balanceConfig }` в обработчики и тик;
 *  - пофазный форсаж `collectMission` (`IN_TRANSIT -> ARRIVED -> RETURNING -> база`);
 *  - полная детерминированность [ServerTickResolver] и [MissionResolutionResolver].
 */
class ServerDecompositionRegressionTest {

    private val interceptor = ShipType(ShipClass.INTERCEPTOR, ShipTier.MK1)

    @Test
    fun liveApplyBalancePropagatesToFleetHandlerAndTickResolver() = runTest {
        var now = 1_700_000_000_000L
        val seed = GameStateSeed.newGame(now)
        val server = LocalAuthoritativeServer(clock = { now }, seed = seed)

        val origin = server.getPlayerState().ownedPlanets().first()
        val target = server.getPlayerState().planets.first { it.ownerId != seed.player.id }

        val custom = BalanceConfig.default().let { base ->
            base.copy(
                missions = base.missions.copy(
                    minTravelSeconds = 300L,
                    maxAnomalyTravelSeconds = 600L,
                )
            )
        }
        server.applyBalance(LocalAuthoritativeServer.DEFAULT_JSON.encodeToString(custom))

        val launched = server.launchFleet(
            LaunchFleetRequest(
                originPlanetId = origin.id,
                targetPlanetId = target.id,
                missionType = MissionType.SPY,
                ships = mapOf(interceptor to 1),
            )
        )
        val mission = launched.fleets.single()
        val travelSec = (mission.arrivalTime - mission.departureTime) / 1000L
        assertTrue(
            travelSec >= 300L,
            "Ожидалось время полёта >= 300с после applyBalance, получено $travelSec"
        )
    }

    @Test
    fun collectMissionStepsThroughTransitArrivedReturningAndLanding() = runTest {
        var now = 1_700_000_000_000L
        val baseSeed = GameStateSeed.newGame(now)
        val seed = baseSeed.copy(player = baseSeed.player.copy(voidCores = 5_000L))
        val server = LocalAuthoritativeServer(
            clock = { now },
            seed = seed,
            missionIdFactory = { "m_step_1" }
        )
        val initial = server.getPlayerState()
        val origin = initial.ownedPlanets().first()
        val initialInterceptors = origin.stationedFleet[interceptor] ?: 0
        val target = initial.planets.first { it.ownerId != seed.player.id }

        val launched = server.launchFleet(
            LaunchFleetRequest(
                originPlanetId = origin.id,
                targetPlanetId = target.id,
                missionType = MissionType.SPY,
                ships = mapOf(interceptor to 1),
            )
        )
        assertEquals(MissionStatus.IN_TRANSIT, launched.mission("m_step_1")?.status)

        // 1. IN_TRANSIT -> ARRIVED (орбитальная процедура)
        val arrived = server.collectMission("m_step_1")
        assertEquals(MissionStatus.ARRIVED, arrived.mission("m_step_1")?.status)

        // 2. ARRIVED -> RETURNING (отчёт разведки готов, флот летит назад)
        val returning = server.collectMission("m_step_1")
        assertEquals(MissionStatus.RETURNING, returning.mission("m_step_1")?.status)
        assertNotNull(returning.spyReports[target.id])

        // 3. RETURNING -> посадка на базу, корабль возвращается в stationedFleet
        val landed = server.collectMission("m_step_1")
        assertTrue(landed.fleets.isEmpty(), "После завершения RETURNING миссия должна закрыться")
        assertEquals(initialInterceptors, landed.planet(origin.id)?.stationedFleet?.get(interceptor))
    }

    @Test
    fun tickResolverProducesDeterministicSnapshotsAcrossIdenticalSeeds() = runTest {
        suspend fun runScenario(): GameState {
            var now = 1_700_000_000_000L
            var mid = 0
            var oid = 0
            val seed = GameStateSeed.newGame(now)
            val server = LocalAuthoritativeServer(
                clock = { now },
                seed = seed,
                missionIdFactory = { "m_${++mid}" },
                orderIdFactory = { "o_${++oid}" },
            )
            val init = server.getPlayerState()
            val origin = init.ownedPlanets().first()
            val target = init.planets.first { it.ownerId != seed.player.id }
            server.launchFleet(
                LaunchFleetRequest(
                    originPlanetId = origin.id,
                    targetPlanetId = target.id,
                    missionType = MissionType.SPY,
                    ships = mapOf(interceptor to 1),
                )
            )
            // Прокручиваем симуляцию детерминированными шагами до полного возврата.
            repeat(8) {
                now += 120_000L
                server.getPlayerState()
            }
            return server.getPlayerState()
        }

        val first = runScenario()
        val second = runScenario()

        assertEquals(first.serverTimestamp, second.serverTimestamp)
        assertEquals(first.planets, second.planets)
        assertEquals(first.fleets, second.fleets)
        assertEquals(first.spyReports, second.spyReports)
        assertEquals(first.pirateCitadels, second.pirateCitadels)
        assertEquals(first.player.stellarCredits, second.player.stellarCredits)
    }
}
