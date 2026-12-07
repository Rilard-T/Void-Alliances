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

    @Test
    fun `warpExitAngleRad uses galaxy vector and deterministic seed fallback on zero vector`() {
        val angleEast = OrbitalMotion.warpExitAngleRad(10.0, 5.0, 20.0, 5.0, seed = 1L)
        assertEquals(0.0, angleEast, 1e-9)

        val angleNorth = OrbitalMotion.warpExitAngleRad(10.0, 5.0, 10.0, 15.0, seed = 1L)
        assertEquals(kotlin.math.PI / 2.0, angleNorth, 1e-9)

        val zeroA1 = OrbitalMotion.warpExitAngleRad(5.0, 5.0, 5.0, 5.0, seed = 12345L)
        val zeroA2 = OrbitalMotion.warpExitAngleRad(5.0, 5.0, 5.0, 5.0, seed = 12345L)
        val zeroB = OrbitalMotion.warpExitAngleRad(5.0, 5.0, 5.0, 5.0, seed = 99999L)
        assertEquals(zeroA1, zeroA2, 1e-12)
        assertNotEquals(zeroA1, zeroB)
        assertEquals(true, zeroA1 >= 0.0 && zeroA1 < 2.0 * kotlin.math.PI)
        assertEquals(true, zeroB >= 0.0 && zeroB < 2.0 * kotlin.math.PI)
    }

    @Test
    fun `patrolPose is deterministic, inherits planet offset, orbits outside planet, and moves smoothly with unit tangent`() {
        val now = 1_700_000_000_000L
        val poseA1 = OrbitalMotion.patrolPose(2.5f, -0.1f, 1.2f, "station_p1", now)
        val poseA2 = OrbitalMotion.patrolPose(2.5f, -0.1f, 1.2f, "station_p1", now)
        assertEquals(poseA1, poseA2)

        val distFromCenter = kotlin.math.hypot((poseA1.x - 2.5f).toDouble(), (poseA1.z - 1.2f).toDouble())
        assertEquals(OrbitalMotion.DEFAULT_PATROL_ORBIT_RADIUS.toDouble(), distFromCenter, 1e-4)

        val fwdLen = kotlin.math.sqrt(
            (poseA1.forwardX * poseA1.forwardX +
                poseA1.forwardY * poseA1.forwardY +
                poseA1.forwardZ * poseA1.forwardZ).toDouble()
        )
        assertEquals(1.0, fwdLen, 1e-4)

        // Inheriting planet offset shifts the orbit identically without altering forward direction.
        val shifted = OrbitalMotion.patrolPose(4.5f, 0.9f, -1.8f, "station_p1", now)
        assertEquals(poseA1.x + 2.0f, shifted.x, 1e-4f)
        assertEquals(poseA1.y + 1.0f, shifted.y, 1e-4f)
        assertEquals(poseA1.z - 3.0f, shifted.z, 1e-4f)
        assertEquals(poseA1.forwardX, shifted.forwardX, 1e-4f)

        // Smooth orbital progression over time.
        val later = OrbitalMotion.patrolPose(2.5f, -0.1f, 1.2f, "station_p1", now + 2_000L)
        assertNotEquals(poseA1.x, later.x)
        assertNotEquals(poseA1.z, later.z)
    }

    @Test
    fun `patrolPose advances at the configured slow angular speed`() {
        // 1.7e12 мс — это 80 000 с внутри суточного цикла, далеко от wrap.
        val now = 1_700_000_000_000L
        val dtMs = 5_000L
        val centerX = 2.5f
        val centerZ = 1.2f
        val first = OrbitalMotion.patrolPose(centerX, -0.1f, centerZ, "station_p1", now)
        val next = OrbitalMotion.patrolPose(centerX, -0.1f, centerZ, "station_p1", now + dtMs)
        val a0 = kotlin.math.atan2((first.z - centerZ).toDouble(), (first.x - centerX).toDouble())
        val a1 = kotlin.math.atan2((next.z - centerZ).toDouble(), (next.x - centerX).toDouble())
        var delta = a1 - a0
        if (delta > Math.PI) delta -= 2.0 * Math.PI
        if (delta < -Math.PI) delta += 2.0 * Math.PI
        val expected = OrbitalMotion.PATROL_ANGULAR_SPEED * (dtMs / 1000.0)
        assertEquals(expected, delta, 1e-4)
        // Припаркованный флот не должен обгонять планету на её орбите.
        assertEquals(true, OrbitalMotion.PATROL_ANGULAR_SPEED <= OrbitalMotion.ANGULAR_SPEED)
    }
}
