package com.voidalliances.core.server

import com.voidalliances.core.model.FleetMission
import com.voidalliances.core.model.MissionStatus
import com.voidalliances.core.model.MissionType
import com.voidalliances.core.model.ShipClass
import com.voidalliances.core.model.ShipTier
import com.voidalliances.core.model.ShipType
import com.voidalliances.core.model.TroopType
import com.voidalliances.core.net.LaunchFleetRequest
import com.voidalliances.core.tutorial.PrologueTracker
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertTrue

/**
 * Проход 2: шаг 6 пролога после `DEPLOY` и ФОРСАЖ на орбите задания.
 */
class Pass27MissionFlowTest {

    private var now = 1_700_000_000_000L

    private val carrier = ShipType(ShipClass.CARRIER, ShipTier.MK1)

    @Test
    fun `deploy sets hasDispatchedFleet and closes prologue expedition step`() = runTest {
        val base = GameStateSeed.newGame(now)
        val second = base.planet("planet_helios")!!
            .copy(id = "planet_second", name = "Second Home", garrison = emptyMap(), stationedFleet = emptyMap())
        val game = LocalAuthoritativeServer(
            clock = { now },
            seed = base.copy(planets = base.planets + second),
        )

        val launched = game.launchFleet(
            LaunchFleetRequest(
                originPlanetId = "planet_helios",
                targetPlanetId = "planet_second",
                missionType = MissionType.DEPLOY,
                ships = mapOf(carrier to 1),
                troops = mapOf(TroopType.INFANTRY to 1),
            ),
        )

        assertTrue(launched.player.hasDispatchedFleet, "DEPLOY обязан поднять флаг вылета")
        assertTrue(PrologueTracker.stepDone(launched, "expedition_sent"), "Шаг 6 пролога должен закрыться")
    }

    @Test
    fun `boost on mission orbit finishes procedure and returns fleet home by timer`() = runTest {
        val base = GameStateSeed.newGame(now)
        val interceptor = ShipType(ShipClass.INTERCEPTOR, ShipTier.MK1)
        val orbitEndsAt = now + 180_000L
        val mission = FleetMission(
            missionId = "m_orbit_boost",
            ownerId = base.player.id,
            originPlanetId = "planet_helios",
            targetPlanetId = "planet_kepler",
            missionType = MissionType.SPY,
            ships = mapOf(interceptor to 1),
            departureTime = now - 120_000L,
            arrivalTime = now - 10_000L,
            status = MissionStatus.ARRIVED,
            orbitStartedAt = now - 10_000L,
            orbitEndsAt = orbitEndsAt,
        )
        val homeInterceptorsBefore = base.planet("planet_helios")!!.stationedFleet
            .getOrDefault(interceptor, 0)
        val game = LocalAuthoritativeServer(
            clock = { now },
            seed = base.copy(
                player = base.player.copy(voidCores = 10L),
                fleets = listOf(mission),
            ),
        )

        val boosted = game.collectMission(mission.missionId)
        val returned = boosted.mission(mission.missionId)

        // [V24-19] Орбитальная фаза закрыта: флот жив и идёт домой своим ходом.
        assertNotNull(returned, "Миссия должна остаться в списке как обратный рейс")
        assertEquals(MissionStatus.RETURNING, returned.status)
        assertTrue(
            returned.arrivalTime > now,
            "Обратный перелёт должен закончиться позже текущего момента, а не телепортировать флот",
        )
        assertEquals(
            homeInterceptorsBefore,
            boosted.planet("planet_helios")!!.stationedFleet.getOrDefault(interceptor, 0),
            "Флот не должен телепортироваться на домашнюю планету",
        )
    }
}
