package com.voidalliances.core.render

import kotlin.math.abs
import kotlin.math.sqrt
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

/**
 * [V63f] Детерминированные проверки квадратичной кривой Безье облёта звезды
 * ([FleetTrajectory]).
 */
class FleetTrajectoryTest {

    @Test
    fun straightPathOutsideStarRadiusDoesNotBend() {
        val start = CameraVec(2.4f, 0.05f, 2.0f)
        val end = CameraVec(-1.8f, -0.05f, 2.2f)
        val starRadius = 0.55f

        val traj = FleetTrajectory.build(start, end, starRadius)
        assertFalse(traj.curved, "маршрут вне радиуса starRadius * 1.8 не должен изгибаться")

        for (i in 0..20) {
            val t = i / 20f
            val pt = traj.position(t)
            val linX = start.x + (end.x - start.x) * t
            val linY = start.y + (end.y - start.y) * t
            val linZ = start.z + (end.z - start.z) * t
            assertEquals(linX, pt.x, 1e-4f, "прямой путь не должен отклоняться по X на t=$t")
            assertEquals(linY, pt.y, 1e-4f, "прямой путь не должен отклоняться по Y на t=$t")
            assertEquals(linZ, pt.z, 1e-4f, "прямой путь не должен отклоняться по Z на t=$t")
        }
    }

    @Test
    fun pathThroughOriginAvoidsStarWithFullClearanceAndNoNaN() {
        val starRadius = 0.55f
        val safeRadius = starRadius * FleetTrajectory.STAR_AVOIDANCE_RADIUS_MULTIPLIER
        val cases = listOf(
            CameraVec(-3.0f, 0f, 0f) to CameraVec(3.0f, 0f, 0f),
            CameraVec(0f, 0f, -3.2f) to CameraVec(0f, 0f, 3.2f),
            CameraVec(-2.6f, 0.1f, -2.6f) to CameraVec(2.6f, -0.1f, 2.6f),
            CameraVec(-1.8f, 0f, 0f) to CameraVec(5.2f, 0f, 0f),
            CameraVec(-3.1f, 0f, 0.35f) to CameraVec(2.8f, 0f, -0.25f),
        )

        cases.forEach { (a, b) ->
            val traj = FleetTrajectory.build(a, b, starRadius)
            assertTrue(traj.curved, "маршрут $a -> $b через звезду обязан строить дугу")

            assertVecEquals(a, traj.position(0f), 1e-4f, "t=0 должен совпадать с A")
            assertVecEquals(b, traj.position(1f), 1e-4f, "t=1 должен совпадать с B")

            val minClearance = traj.minDistanceToOriginXZ(samples = 128)
            assertTrue(minClearance.isFinite(), "клиренс не может быть NaN/Inf")
            assertTrue(
                minClearance >= safeRadius,
                "дуга $a -> $b подошла ближе safeRadius ($safeRadius): min=$minClearance",
            )

            // Проверяем отсутствие NaN и единичную длину касательной на всей кривой.
            for (i in 0..32) {
                val t = i / 32f
                val p = traj.position(t)
                val tan = traj.tangent(t)
                assertFinite(p, "позиция на t=$t")
                assertFinite(tan, "касательная на t=$t")
                val tanLen = sqrt(tan.x * tan.x + tan.y * tan.y + tan.z * tan.z)
                assertEquals(1f, tanLen, 1e-3f, "касательная должна быть единичной на t=$t")
            }
        }
    }

    @Test
    fun tangentMatchesNumericalDerivativeAlongCurvedArc() {
        val a = CameraVec(-3.0f, 0.05f, 0.2f)
        val b = CameraVec(3.2f, -0.05f, -0.1f)
        val traj = FleetTrajectory.build(a, b, starRadius = 0.6f)
        assertTrue(traj.curved)

        val dt = 1e-3f
        for (i in 1..19) {
            val t = i / 20f
            val p0 = traj.position(t - dt)
            val p1 = traj.position(t + dt)
            val dx = p1.x - p0.x
            val dy = p1.y - p0.y
            val dz = p1.z - p0.z
            val len = sqrt(dx * dx + dy * dy + dz * dz)
            val num = CameraVec(dx / len, dy / len, dz / len)
            val analytic = traj.tangent(t)
            val dot = num.x * analytic.x + num.y * analytic.y + num.z * analytic.z
            assertTrue(dot > 0.999f, "касательная на t=$t разошлась с кривой: dot=$dot")
        }
    }

    @Test
    fun reversedRouteUsesSameSideForSmoothReturning() {
        val starRadius = 0.55f
        val pairs = listOf(
            CameraVec(-3.0f, 0f, 0f) to CameraVec(3.0f, 0f, 0f),
            CameraVec(-2.5f, 0f, 0.4f) to CameraVec(3.4f, 0f, 0.2f),
            CameraVec(0f, 0f, -2.8f) to CameraVec(0f, 0f, 2.8f),
        )
        pairs.forEach { (a, b) ->
            val forward = FleetTrajectory.build(a, b, starRadius)
            val backward = FleetTrajectory.build(b, a, starRadius)
            assertEquals(forward.curved, backward.curved)
            assertVecEquals(
                forward.control,
                backward.control,
                1e-3f,
                "контрольная точка P1 должна совпадать для A->B и B->A",
            )
            val midFwd = forward.position(0.35f)
            val midBack = backward.position(0.65f)
            assertVecEquals(midFwd, midBack, 1e-3f, "кривая RETURNING должна зеркально повторять дугу")
        }
    }

    @Test
    fun degenerateZeroLengthSegmentHasNoNaNAndValidTangent() {
        val p = CameraVec(0f, 0f, 0f)
        val traj = FleetTrajectory.build(p, p, starRadius = 0.55f)
        assertFalse(traj.curved)
        assertVecEquals(p, traj.position(0f), 1e-5f, "t=0")
        assertVecEquals(p, traj.position(0.5f), 1e-5f, "t=0.5")
        assertVecEquals(p, traj.position(1f), 1e-5f, "t=1")
        val tan = traj.tangent(0.5f)
        assertFinite(tan, "fallback tangent")
        val len = sqrt(tan.x * tan.x + tan.y * tan.y + tan.z * tan.z)
        assertEquals(1f, len, 1e-4f, "fallback tangent должен иметь единичную длину")
    }

    private fun assertFinite(v: CameraVec, label: String) {
        assertTrue(v.x.isFinite() && v.y.isFinite() && v.z.isFinite(), "$label содержит NaN/Inf: $v")
    }

    private fun assertVecEquals(expected: CameraVec, actual: CameraVec, eps: Float, msg: String) {
        assertTrue(
            abs(expected.x - actual.x) <= eps &&
                abs(expected.y - actual.y) <= eps &&
                abs(expected.z - actual.z) <= eps,
            "$msg: expected=$expected actual=$actual",
        )
    }
}
