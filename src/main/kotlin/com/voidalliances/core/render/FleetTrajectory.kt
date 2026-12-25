package com.voidalliances.core.render

import kotlin.math.abs
import kotlin.math.sqrt

/**
 * [V63f] Детерминированная визуальная траектория перелёта флота в 3D-сцене
 * системы с автоматическим облётом центральной звезды `(0, 0, 0)` по
 * квадратичной кривой Безье `B(t) = (1-t)^2 * A + 2*(1-t)*t * P1 + t^2 * B`.
 *
 * Чистая математика рендера без Android/GL и без влияния на таймеры `core`:
 * позиция корабля, его касательная (ориентация носа) и сегменты пунктирной
 * линии маршрута вычисляются одной и той же функцией.
 */
data class FleetTrajectory(
    val start: CameraVec,
    val control: CameraVec,
    val end: CameraVec,
    val curved: Boolean,
) {
    /** Точка на траектории `B(t)` при `t in [0f, 1f]`. */
    fun position(t: Float): CameraVec {
        val clamped = if (t.isFinite()) t.coerceIn(0f, 1f) else 0f
        val s = 1f - clamped
        val w0 = s * s
        val w1 = 2f * s * clamped
        val w2 = clamped * clamped
        return CameraVec(
            x = w0 * start.x + w1 * control.x + w2 * end.x,
            y = w0 * start.y + w1 * control.y + w2 * end.y,
            z = w0 * start.z + w1 * control.z + w2 * end.z,
        )
    }

    /** Запись точки `B(t)` в готовый буфер `FloatArray(>=3)` без аллокаций. */
    fun positionInto(t: Float, out: FloatArray) {
        val clamped = if (t.isFinite()) t.coerceIn(0f, 1f) else 0f
        val s = 1f - clamped
        val w0 = s * s
        val w1 = 2f * s * clamped
        val w2 = clamped * clamped
        out[0] = w0 * start.x + w1 * control.x + w2 * end.x
        out[1] = w0 * start.y + w1 * control.y + w2 * end.y
        out[2] = w0 * start.z + w1 * control.z + w2 * end.z
    }

    /** Ненормализованная производная `B'(t) = 2*(1-t)*(P1 - A) + 2*t*(B - P1)`. */
    fun rawTangent(t: Float): CameraVec {
        val clamped = if (t.isFinite()) t.coerceIn(0f, 1f) else 0f
        val s = 1f - clamped
        return CameraVec(
            x = 2f * s * (control.x - start.x) + 2f * clamped * (end.x - control.x),
            y = 2f * s * (control.y - start.y) + 2f * clamped * (end.y - control.y),
            z = 2f * s * (control.z - start.z) + 2f * clamped * (end.z - control.z),
        )
    }

    /**
     * Единичный вектор касательной для ориентации носа корабля с безопасным
     * фоллбэком на хорду `B - A` и далее на `+X`, если длина близка к нулю.
     */
    fun tangent(t: Float): CameraVec {
        val raw = rawTangent(t)
        val rawLen = length3(raw.x, raw.y, raw.z)
        if (rawLen > EPSILON) {
            return CameraVec(raw.x / rawLen, raw.y / rawLen, raw.z / rawLen)
        }
        val dx = end.x - start.x
        val dy = end.y - start.y
        val dz = end.z - start.z
        val chordLen = length3(dx, dy, dz)
        if (chordLen > EPSILON) {
            return CameraVec(dx / chordLen, dy / chordLen, dz / chordLen)
        }
        return FALLBACK_FORWARD
    }

    /** Приближённая длина хорды `|B - A|` в 3D (для шага пунктира). */
    fun chordLength(): Float = length3(end.x - start.x, end.y - start.y, end.z - start.z)

    /** Минимальное расстояние кривой до центра звезды `(0, 0)` в плоскости XZ. */
    fun minDistanceToOriginXZ(samples: Int = 64): Float {
        val steps = samples.coerceAtLeast(2)
        var minDist = Float.MAX_VALUE
        for (i in 0..steps) {
            val pt = position(i.toFloat() / steps.toFloat())
            val d = sqrt(pt.x * pt.x + pt.z * pt.z)
            if (d < minDist) minDist = d
        }
        return minDist
    }

    companion object {
        /**
         * [V63f] Безопасный радиус облёта звезды относительно её радиуса:
         * маршруты, заходящие ближе `starRadius * 1.8f`, плавно огибают солнце.
         */
        const val STAR_AVOIDANCE_RADIUS_MULTIPLIER = 1.8f

        /** Запас поверх порога (`+2%`), компенсирующий дискретизацию и округления float. */
        private const val CLEARANCE_MARGIN = 1.02f

        /** Нижний порог веса `2*t*(1-t)` для защиты от вылета `P1` при старте внутри зоны. */
        private const val MIN_DEFLECTION_WEIGHT = 0.18f

        private const val CLEARANCE_SAMPLES = 32
        private const val EPSILON = 1e-5f
        private val FALLBACK_FORWARD = CameraVec(1f, 0f, 0f)

        /** Минимальное расстояние от центра звезды `(0, 0)` до отрезка `AB` в плоскости XZ. */
        fun minSegmentDistanceToOriginXZ(start: CameraVec, end: CameraVec): Float {
            val dx = end.x - start.x
            val dz = end.z - start.z
            val lenSq = dx * dx + dz * dz
            if (lenSq <= EPSILON * EPSILON) {
                return sqrt(start.x * start.x + start.z * start.z)
            }
            val u = (-(start.x * dx + start.z * dz) / lenSq).coerceIn(0f, 1f)
            val cx = start.x + dx * u
            val cz = start.z + dz * u
            return sqrt(cx * cx + cz * cz)
        }

        /**
         * Строит детерминированную траекторию `A -> B`:
         * - если отрезок `AB` не заходит ближе `starRadius * clearanceMultiplier`
         *   к `(0, 0, 0)` в плоскости орбит XZ — возвращает прямой отрезок без изгиба;
         * - если заходит — выносит контрольную точку `P1` перпендикулярно `AB` в
         *   плоскости орбит так, чтобы вся дуга `B(t)` проходила снаружи безопасного
         *   радиуса, без NaN на вырожденных случаях (`A == B`, проход через `(0, 0, 0)`).
         *
         * Выбор стороны обхода симметричен для `A -> B` и `B -> A`, поэтому при
         * развороте в `RETURNING` дуга остаётся на той же стороне без скачка.
         */
        fun build(
            start: CameraVec,
            end: CameraVec,
            starRadius: Float,
            clearanceMultiplier: Float = STAR_AVOIDANCE_RADIUS_MULTIPLIER,
        ): FleetTrajectory {
            val mid = CameraVec(
                x = (start.x + end.x) * 0.5f,
                y = (start.y + end.y) * 0.5f,
                z = (start.z + end.z) * 0.5f,
            )
            val safeRadius = if (starRadius.isFinite() && clearanceMultiplier.isFinite()) {
                (starRadius * clearanceMultiplier).coerceAtLeast(0f)
            } else {
                0f
            }
            if (safeRadius <= EPSILON) {
                return FleetTrajectory(start = start, control = mid, end = end, curved = false)
            }

            val dx = end.x - start.x
            val dz = end.z - start.z
            val lenSq = dx * dx + dz * dz
            if (lenSq <= EPSILON * EPSILON) {
                return FleetTrajectory(start = start, control = mid, end = end, curved = false)
            }

            val u = (-(start.x * dx + start.z * dz) / lenSq).coerceIn(0f, 1f)
            val cx = start.x + dx * u
            val cz = start.z + dz * u
            val minDist = sqrt(cx * cx + cz * cz)
            if (minDist >= safeRadius) {
                return FleetTrajectory(start = start, control = mid, end = end, curved = false)
            }

            val len = sqrt(lenSq)
            val tx = dx / len
            val tz = dz / len
            // Единичная нормаль в плоскости орбит XZ, перпендикулярная отрезку AB.
            var nx = -tz
            var nz = tx
            val signedDist = cx * nx + cz * nz
            if (abs(signedDist) > 1e-4f) {
                if (signedDist < 0f) {
                    nx = -nx
                    nz = -nz
                }
            } else {
                // Вырожденный проход строго через (0, 0): детерминированная
                // полуплоскость, инвариантная к перестановке A <-> B.
                if (nz < -1e-6f || (abs(nz) <= 1e-6f && nx < 0f)) {
                    nx = -nx
                    nz = -nz
                }
            }

            // Поперечная координата прямой AB в направлении n (одинакова для A, B и M).
            val h0 = (start.x * nx + start.z * nz).coerceAtLeast(0f)
            val targetRadius = safeRadius * CLEARANCE_MARGIN
            val targetRadiusSq = targetRadius * targetRadius

            // Вершина дуги при t = 0.5 гарантированно проходит снаружи targetRadius:
            // B(0.5) = 0.25*A + 0.5*P1 + 0.25*B => смещение P1 минимум 2 * (targetRadius - h0).
            var deflection = ((targetRadius - h0).coerceAtLeast(0f)) * 2f

            // Для несимметричных маршрутов (когда ближайшая к звезде точка не на t = 0.5)
            // добираем вынос P1 так, чтобы вся кривая B(t) оставалась снаружи targetRadius.
            val sStart = start.x * tx + start.z * tz
            val sEnd = end.x * tx + end.z * tz
            for (k in 1 until CLEARANCE_SAMPLES) {
                val tk = k.toFloat() / CLEARANCE_SAMPLES.toFloat()
                val s = sStart + (sEnd - sStart) * tk
                val sSq = s * s
                if (sSq >= targetRadiusSq) continue
                val hNeeded = sqrt((targetRadiusSq - sSq).coerceAtLeast(0f))
                if (hNeeded > h0) {
                    val weight = (2f * tk * (1f - tk)).coerceAtLeast(MIN_DEFLECTION_WEIGHT)
                    val required = (hNeeded - h0) / weight
                    if (required > deflection) deflection = required
                }
            }

            val control = CameraVec(
                x = mid.x + nx * deflection,
                y = mid.y,
                z = mid.z + nz * deflection,
            )
            return FleetTrajectory(start = start, control = control, end = end, curved = true)
        }

        private fun length3(x: Float, y: Float, z: Float): Float =
            sqrt(x * x + y * y + z * z)
    }
}
