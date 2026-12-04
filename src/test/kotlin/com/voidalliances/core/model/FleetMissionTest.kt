package com.voidalliances.core.model

import kotlin.test.Test
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class FleetMissionTest {

    @Test
    fun `mission without troops has no ground assault force`() {
        val mission = FleetMission(
            missionId = "m1",
            ownerId = "p1",
            originPlanetId = "a",
            targetPlanetId = "b",
            missionType = MissionType.ATTACK,
            ships = emptyMap(),
            departureTime = 0L,
            arrivalTime = 1000L,
        )
        assertFalse(mission.hasGroundAssaultForce)
    }

    @Test
    fun `mission with troops has ground assault force`() {
        val mission = FleetMission(
            missionId = "m2",
            ownerId = "p1",
            originPlanetId = "a",
            targetPlanetId = "b",
            missionType = MissionType.ATTACK,
            troops = mapOf(TroopType.INFANTRY to 5),
            departureTime = 0L,
            arrivalTime = 1000L,
        )
        assertTrue(mission.hasGroundAssaultForce)
    }
}
