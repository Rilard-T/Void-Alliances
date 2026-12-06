package com.voidalliances.core.model

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotEquals

class OrbitalMotionTest {

    @Test
    fun `staticAnomalyPosition honors EventSpawnRules angle and stays stationary`() {
        val anomaly = SpaceAnomaly(
            id = "anm_pirate_1",
            systemId = "system_kepler",
            type = AnomalyType.PIRATE_AMBUSH,
            expiresAt = 2_000_000L,
            orbit = 3,
            angleRad = 1.25,
        )

        val p1 = OrbitalMotion.staticAnomalyPosition(index = 0, anomaly = anomaly)
        val p2 = OrbitalMotion.staticAnomalyPosition(index = 0, anomaly = anomaly)
        assertEquals(p1, p2)
        assertEquals(1.25, OrbitalMotion.staticAnomalyAngleRad(0, anomaly.id, anomaly.angleRad))
        assertEquals(OrbitalMotion.radius(3), OrbitalMotion.staticAnomalyRadius(0, anomaly.orbit, anomaly.angleRad))
        assertEquals(0.35f, p1.second)
    }

    @Test
    fun `staticAnomalyPosition separates seeded anomalies with default zero angle`() {
        val a1 = SpaceAnomaly(id = "seed_1", systemId = "system_kepler", type = AnomalyType.PIRATE_AMBUSH, expiresAt = 2_000_000L)
        val a2 = SpaceAnomaly(id = "seed_2", systemId = "system_kepler", type = AnomalyType.DERELICT_CRUISER, expiresAt = 2_000_000L)

        val p1 = OrbitalMotion.staticAnomalyPosition(index = 0, anomaly = a1)
        val p2 = OrbitalMotion.staticAnomalyPosition(index = 1, anomaly = a2)

        assertNotEquals(p1, p2)
        assertEquals(p1, OrbitalMotion.staticAnomalyPosition(index = 0, anomaly = a1))
    }

    @Test
    fun `staticClearedAnomalyPosition is deterministic and independent of time`() {
        val first = OrbitalMotion.staticClearedAnomalyPosition("anm_42")
        val second = OrbitalMotion.staticClearedAnomalyPosition("anm_42")
        assertEquals(first, second)
        assertEquals(0.35f, first.second)
    }
}
