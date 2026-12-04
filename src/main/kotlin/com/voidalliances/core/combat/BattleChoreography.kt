package com.voidalliances.core.combat

import com.voidalliances.core.model.ShipClass
import kotlin.math.PI
import kotlin.math.acos
import kotlin.math.max
import kotlin.math.sin
import kotlin.math.cos
import kotlin.math.sqrt

/**
 * Константы боевой сцены, общие для сервера, рендера и тестов.
 *
 * Единицы: серверные координаты манёвров (сотни) умножаются на [TRAJECTORY_SCALE]
 * и дают единицы сцены (десятки). Все значения Double: рендер сам приводит к Float.
 */
object BattleScene {
    /** Масштаб серверных координат манёвра в координаты боевой сцены. */
    const val TRAJECTORY_SCALE = 0.085

    /** Целевая дистанция тыла флагмана от центра боя (единицы сцены). */
    const val FLAGSHIP_REAR_X = 60.0

    /** Высота флагмана над плоскостью боя (единицы сцены). */
    const val FLAGSHIP_Y = 2.4

    /** Тот же тыл флагмана в серверных координатах (понадобится движку на шаге 4). */
    const val FLAGSHIP_ECHELON_X_SERVER = FLAGSHIP_REAR_X / TRAJECTORY_SCALE

    /** Минимальная дистанция между флагманами обеих сторон. */
    const val FLAGSHIP_MIN_SEPARATION = 60.0

    /** Минимальная дистанция от флагмана до ближайшего юнита противника. */
    const val FLAGSHIP_MIN_FRONT_GAP = 20.0

    /** Доля расстояния до центра, на которую корабли сдвигаются при наземном штурме. */
    const val GROUND_ADVANCE_FRACTION = 0.25

    /** За сколько мс сдвиг при штурме нарастает от 0 до максимума. */
    const val GROUND_ADVANCE_RAMP_MS = 1_800.0

    /** За сколько мс после прибытия включается дрейф и курс переходит с кривой на дрейф. */
    const val SETTLE_BLEND_MS = 600.0

    /** Максимальное отклонение курса от оси строя при обычном дрейфе (~35°). */
    const val MAX_HEADING_DEVIATION_RAD = 0.61

    /** Максимальное отклонение курса при доворачивании на цель во время залпа (~60°). */
    const val MAX_FIRE_DEVIATION_RAD = 1.05

    /** Окно доворота на цель после события WeaponFire (мс), как у вспышки в рендере. */
    const val FIRE_WINDOW_MS = 460.0

    /** Насколько сильно корабль доворачивает нос на цель в начале окна залпа (0..1). */
    const val FIRE_TURN_WEIGHT = 0.6

    /** Перевод скорости дрейфа (ед./с) в боковое смещение курса. */
    const val HEADING_DRIFT_GAIN = 0.18
}

/** Минимальный неизменяемый 3D-вектор. Без зависимостей от Android. */
data class Vec3(val x: Double, val y: Double, val z: Double) {
    operator fun plus(o: Vec3) = Vec3(x + o.x, y + o.y, z + o.z)
    operator fun minus(o: Vec3) = Vec3(x - o.x, y - o.y, z - o.z)
    operator fun times(k: Double) = Vec3(x * k, y * k, z * k)
    fun dot(o: Vec3): Double = x * o.x + y * o.y + z * o.z
    fun length(): Double = sqrt(dot(this))

    /** Единичный вектор; при нулевой длине возвращает [fallback]. */
    fun normalizedOr(fallback: Vec3): Vec3 {
        val len = length()
        return if (len > 1e-9) Vec3(x / len, y / len, z / len) else fallback
    }

    companion object {
        val ZERO = Vec3(0.0, 0.0, 0.0)
    }
}

/**
 * Трек одного отряда в единицах сцены. Всё, что нужно для расчёта положения и курса
 * как чистой функции времени.
 */
data class ChoreoTrack(
    val squadId: String,
    val side: BattleSide,
    val combatantType: CombatantType,
    /** Ровно 4 точки кубической кривой Безье в единицах сцены: старт, две контрольные, финиш. */
    val trajectory: List<Vec3>,
    val maneuverStartMs: Long,
    val maneuverDurationMs: Long,
    val isFlagship: Boolean,
    /** Детерминированная фаза 0..1 (из squadId) для дрейфа. */
    val phaseSeed: Double
) {
    init {
        require(trajectory.size == 4) { "Трек $squadId: нужно ровно 4 точки траектории" }
    }

    val anchor: Vec3 get() = trajectory[3]

    val arrivalMs: Double get() = (maneuverStartMs + maneuverDurationMs.coerceAtLeast(1L)).toDouble()

    /** Тяжёлые корпуса и турели не виражируют: нос всегда по оси строя. */
    val isHeavy: Boolean
        get() = combatantType == CombatantType.CARRIER ||
            combatantType == CombatantType.CARGO ||
            combatantType == CombatantType.ORBITAL_DEFENSE

    /** Корабль, который сдвигается вперёд при наземном штурме (не турель, не десант, не флагман). */
    val advancesInGroundAssault: Boolean
        get() = !isFlagship && when (combatantType) {
            CombatantType.INTERCEPTOR,
            CombatantType.FIGHTER,
            CombatantType.BOMBER,
            CombatantType.CARRIER,
            CombatantType.CARGO -> true
            CombatantType.ORBITAL_DEFENSE,
            CombatantType.INFANTRY,
            CombatantType.MECH,
            CombatantType.SIEGE_TANK -> false
        }
}

/**
 * Хореография боя: положение и курс отряда как чистые функции времени.
 *
 * Никакого состояния между вызовами и никакой привязки к кадрам: результат зависит
 * только от трека и времени, поэтому скорость 1x/2x/4x и переключение камеры
 * не могут повлиять на траектории, а всё покрывается JVM-тестами.
 */
object BattleChoreography {

    // ---------------------------------------------------------------------------------
    // Построение треков из реплея
    // ---------------------------------------------------------------------------------

    /** Момент первого перехода в наземную фазу или null, если штурма с земли нет. */
    fun groundStartMs(events: List<BattleVisualEvent>): Long? =
        events.filterIsInstance<PhaseTransition>()
            .filter { it.newPhase == BattlePhase.GROUND_ASSAULT }
            .minOfOrNull { it.timestampMs }

    /**
     * Один отряд = один трек (повторный манёвр того же squadId игнорируется).
     *
     * Флагман: явный флаг из события; если на стороне явного флагмана нет —
     * первый авианосец этой стороны (совместимость со старыми реплеями и песочницей).
     */
    fun buildTracks(events: List<BattleVisualEvent>): List<ChoreoTrack> {
        val maneuvers = events.filterIsInstance<SquadManeuver>()
            .sortedBy { it.timestampMs }
            .distinctBy { it.squadId }

        val sidesWithExplicitFlagship = maneuvers.filter { it.flagship }.map { it.side }.toSet()
        val fallbackFlagshipIds = mutableSetOf<String>()
        BattleSide.entries
            .filter { it !in sidesWithExplicitFlagship }
            .forEach { side ->
                maneuvers.firstOrNull { it.side == side && it.shipType?.hull == ShipClass.CARRIER }
                    ?.let { fallbackFlagshipIds += it.squadId }
            }

        return maneuvers.map { m ->
            ChoreoTrack(
                squadId = m.squadId,
                side = m.side,
                combatantType = combatantOf(m),
                trajectory = scaledTrajectory(m),
                maneuverStartMs = m.timestampMs,
                maneuverDurationMs = m.durationMs,
                isFlagship = m.flagship || m.squadId in fallbackFlagshipIds,
                phaseSeed = stableHash01(m.squadId)
            )
        }
    }

    private fun combatantOf(m: SquadManeuver): CombatantType =
        m.shipType?.let { CombatantType.of(it) }
            ?: m.troopType?.let { CombatantType.of(it) }
            ?: CombatantType.ORBITAL_DEFENSE

    private fun scaledTrajectory(m: SquadManeuver): List<Vec3> {
        val scaled = m.trajectoryControlPoints.take(4).map {
            Vec3(
                it.x * BattleScene.TRAJECTORY_SCALE,
                it.y * BattleScene.TRAJECTORY_SCALE,
                it.z * BattleScene.TRAJECTORY_SCALE
            )
        }
        // Меньше 4 точек: по контракту события клиент подставляет прямую линию.
        val first = scaled.firstOrNull() ?: Vec3.ZERO
        val last = scaled.lastOrNull() ?: Vec3.ZERO
        return when (scaled.size) {
            4 -> scaled
            0 -> List(4) { Vec3.ZERO }
            1 -> List(4) { first }
            else -> listOf(first, lerp(first, last, 1.0 / 3.0), lerp(first, last, 2.0 / 3.0), last)
        }
    }

    /** Стабильный хэш строки в 0..1 (String.hashCode детерминирован на JVM). */
    fun stableHash01(id: String): Double =
        (id.hashCode().toLong() and 0x7fffffffL).toDouble() / 0x7fffffffL.toDouble()

    // ---------------------------------------------------------------------------------
    // Положение
    // ---------------------------------------------------------------------------------

    /**
     * Положение отряда в момент [tMs] (мс от начала боя, Double: рендер ведёт время без округления).
     *
     * 1. Подлёт по серверной кривой Безье со сглаженным стартом.
     * 2. После прибытия — малый детерминированный дрейф, плавно включающийся за
     *    [BattleScene.SETTLE_BLEND_MS] (нет скачка позиции и скорости).
     * 3. При наземном штурме — плавный сдвиг к центру, нарастающий за
     *    [BattleScene.GROUND_ADVANCE_RAMP_MS] (никаких мгновенных шагов).
     */
    fun positionAt(track: ChoreoTrack, tMs: Double, groundStartMs: Long? = null): Vec3 {
        var pos = bezier(track.trajectory, flightParam(track, tMs))
        pos += driftAt(track, tMs).offset
        if (groundStartMs != null && track.advancesInGroundAssault) {
            val ramp = smoothstep((tMs - groundStartMs) / BattleScene.GROUND_ADVANCE_RAMP_MS)
            if (ramp > 0.0) {
                // К центру боя: у атакующих x < 0 (сдвиг вправо), у защитников x > 0 (влево).
                pos = Vec3(pos.x - track.anchor.x * BattleScene.GROUND_ADVANCE_FRACTION * ramp, pos.y, pos.z)
            }
        }
        return pos
    }

    /** Параметр Безье после сглаживания: 0 до старта манёвра, 1 после прибытия. */
    private fun flightParam(track: ChoreoTrack, tMs: Double): Double {
        val start = track.maneuverStartMs.toDouble()
        val duration = track.maneuverDurationMs.coerceAtLeast(1L).toDouble()
        val u = if (tMs <= start) 0.0 else ((tMs - start) / duration).coerceIn(0.0, 1.0)
        return smoothstep(u)
    }

    // ---------------------------------------------------------------------------------
    // Курс
    // ---------------------------------------------------------------------------------

    /** Ось строя: атакующие смотрят в +x, защитники в -x. */
    fun baseForward(side: BattleSide): Vec3 =
        if (side == BattleSide.ATTACKER) Vec3(1.0, 0.0, 0.0) else Vec3(-1.0, 0.0, 0.0)

    /**
     * Единичный курс (направление носа) отряда в момент [tMs].
     *
     * Без состояния: направление берётся из аналитической производной кривой и дрейфа,
     * поэтому не дрожит и не зависит от числа вызовов за кадр.
     *
     * @param fireTarget положение цели, если отряд сейчас стреляет (иначе null).
     * @param fireAgeMs возраст события WeaponFire; доворот работает в окне [BattleScene.FIRE_WINDOW_MS].
     */
    fun headingAt(
        track: ChoreoTrack,
        tMs: Double,
        groundStartMs: Long? = null,
        fireTarget: Vec3? = null,
        fireAgeMs: Double? = null
    ): Vec3 {
        val base = baseForward(track.side)
        if (track.isHeavy) return base

        val p = track.trajectory
        val travel = (p[3] - p[0]).normalizedOr(base)
        val eased = flightParam(track, tMs)

        // Курс на кривой; обратного хода (против общего направления на точку) не бывает.
        var flight = bezierDerivative(p, eased).normalizedOr(travel)
        if (flight.dot(travel) < 0.0) flight = travel

        // После прибытия курс плавно переходит на дрейфовый.
        val s = tMs - track.arrivalMs
        var dir = flight
        if (s > 0.0) {
            val drift = driftAt(track, tMs)
            val sideways = drift.velocityPerMs * (1000.0 * BattleScene.HEADING_DRIFT_GAIN)
            val driftDir = clampDeviation(
                (base + sideways).normalizedOr(base),
                base,
                BattleScene.MAX_HEADING_DEVIATION_RAD
            )
            val env = smoothstep(s / BattleScene.SETTLE_BLEND_MS)
            dir = lerp(flight, driftDir, env).normalizedOr(driftDir)
        }

        // Мягкий доворот на цель в окне залпа: выстрелы не отбрасываются по углу.
        if (fireTarget != null && fireAgeMs != null && fireAgeMs in 0.0..BattleScene.FIRE_WINDOW_MS) {
            val toTarget = (fireTarget - positionAt(track, tMs, groundStartMs)).normalizedOr(dir)
            val weight = BattleScene.FIRE_TURN_WEIGHT * smoothstep(1.0 - fireAgeMs / BattleScene.FIRE_WINDOW_MS)
            dir = clampDeviation(
                lerp(dir, toTarget, weight).normalizedOr(dir),
                base,
                BattleScene.MAX_FIRE_DEVIATION_RAD
            )
        }
        return dir
    }

    // ---------------------------------------------------------------------------------
    // Дрейф после прибытия
    // ---------------------------------------------------------------------------------

    private class Drift(val offset: Vec3, val velocityPerMs: Vec3)

    private class DriftProfile(val amplitude: Double, val periodMs: Double)

    private fun profileFor(track: ChoreoTrack): DriftProfile = when {
        track.isFlagship -> DriftProfile(0.20, 13_000.0)
        else -> when (track.combatantType) {
            CombatantType.INTERCEPTOR -> DriftProfile(1.60, 3_800.0)
            CombatantType.FIGHTER -> DriftProfile(1.10, 4_800.0)
            CombatantType.BOMBER -> DriftProfile(0.60, 7_000.0)
            CombatantType.CARRIER, CombatantType.CARGO -> DriftProfile(0.15, 12_000.0)
            // Планетарная оборона не двигается.
            CombatantType.ORBITAL_DEFENSE -> DriftProfile(0.0, 12_000.0)
            CombatantType.INFANTRY -> DriftProfile(0.25, 6_000.0)
            CombatantType.MECH -> DriftProfile(0.15, 8_000.0)
            CombatantType.SIEGE_TANK -> DriftProfile(0.10, 9_000.0)
        }
    }

    /**
     * Дрейф o(s) = env(s) · A · sin(w·s + φ), s = t − прибытие.
     * env — smoothstep от 0 до 1 за [BattleScene.SETTLE_BLEND_MS], поэтому o(0)=0 и o'(0)=0:
     * на стыке с кривой Безье нет скачка ни позиции, ни скорости.
     */
    private fun driftAt(track: ChoreoTrack, tMs: Double): Drift {
        val s = tMs - track.arrivalMs
        if (s <= 0.0) return Drift(Vec3.ZERO, Vec3.ZERO)
        val profile = profileFor(track)
        if (profile.amplitude == 0.0) return Drift(Vec3.ZERO, Vec3.ZERO)

        val x = (s / BattleScene.SETTLE_BLEND_MS).coerceIn(0.0, 1.0)
        val env = smoothstep(x)
        val envRate = if (s < BattleScene.SETTLE_BLEND_MS) 6.0 * x * (1.0 - x) / BattleScene.SETTLE_BLEND_MS else 0.0

        fun axis(amplitude: Double, periodMs: Double, phase01: Double): Pair<Double, Double> {
            val w = 2.0 * PI / periodMs
            val arg = w * s + 2.0 * PI * phase01
            val value = amplitude * sin(arg)
            val rate = amplitude * w * cos(arg)
            return Pair(env * value, envRate * value + env * rate)
        }

        val seed = track.phaseSeed
        val (ox, vx) = axis(profile.amplitude * 0.60, profile.periodMs, frac(seed))
        val (oy, vy) = axis(profile.amplitude * 0.35, profile.periodMs * 1.31, frac(seed * 3.7 + 0.13))
        val (oz, vz) = axis(profile.amplitude * 1.00, profile.periodMs * 0.83, frac(seed * 7.3 + 0.29))
        return Drift(Vec3(ox, oy, oz), Vec3(vx, vy, vz))
    }

    // ---------------------------------------------------------------------------------
    // Математика
    // ---------------------------------------------------------------------------------

    /** Сглаженный переход 0..1 (за пределами [0,1] зажимается). */
    fun smoothstep(x: Double): Double {
        val t = x.coerceIn(0.0, 1.0)
        return t * t * (3.0 - 2.0 * t)
    }

    fun lerp(a: Vec3, b: Vec3, t: Double): Vec3 = a + (b - a) * t

    fun bezier(p: List<Vec3>, t: Double): Vec3 {
        val mt = 1.0 - t
        val a = mt * mt * mt
        val b = 3.0 * mt * mt * t
        val c = 3.0 * mt * t * t
        val d = t * t * t
        return p[0] * a + p[1] * b + p[2] * c + p[3] * d
    }

    /** Производная кубической Безье по параметру (направление касательной). */
    fun bezierDerivative(p: List<Vec3>, t: Double): Vec3 {
        val mt = 1.0 - t
        val a = 3.0 * mt * mt
        val b = 6.0 * mt * t
        val c = 3.0 * t * t
        return (p[1] - p[0]) * a + (p[2] - p[1]) * b + (p[3] - p[2]) * c
    }

    /** Разность углов [to] − [from] в диапазоне (−π, π]: короткий путь через границу ±π. */
    fun shortestAngleDelta(from: Double, to: Double): Double {
        var d = (to - from) % (2.0 * PI)
        if (d > PI) d -= 2.0 * PI
        if (d <= -PI) d += 2.0 * PI
        return d
    }

    /** Угол между двумя единичными векторами, 0..π. */
    fun angleBetween(a: Vec3, b: Vec3): Double = acos(a.dot(b).coerceIn(-1.0, 1.0))

    /**
     * Ограничивает угол [dir] относительно [base] значением [maxRad], сохраняя плоскость поворота.
     * Оба вектора должны быть единичными.
     */
    fun clampDeviation(dir: Vec3, base: Vec3, maxRad: Double): Vec3 {
        val angle = angleBetween(base, dir)
        if (angle <= maxRad) return dir
        // Единичный вектор, перпендикулярный base, в сторону dir.
        val perp = (dir - base * base.dot(dir)).normalizedOr(Vec3(0.0, 0.0, 1.0))
        return (base * cos(maxRad) + perp * sin(maxRad)).normalizedOr(base)
    }

    private fun frac(x: Double): Double = x - kotlin.math.floor(x)

    /** Дистанция между двумя точками; выделено для тестов инвариантов флагманов. */
    fun distance(a: Vec3, b: Vec3): Double = max(0.0, (a - b).length())

    /**
     * Проверка разнесения флагманов: они должны быть по разные стороны центра боя,
     * дистанция между ними не меньше [BattleScene.FLAGSHIP_MIN_SEPARATION], а каждый
     * флагман — не ближе [BattleScene.FLAGSHIP_MIN_FRONT_GAP] к ближайшему фронту
     * противника. Чистая функция, без состояния и rng.
     */
    fun flagshipSeparationOk(attackerFlagship: Vec3, defenderFlagship: Vec3): Boolean {
        if (attackerFlagship.x * defenderFlagship.x >= 0.0) return false
        val between = distance(attackerFlagship, defenderFlagship)
        return between >= BattleScene.FLAGSHIP_MIN_SEPARATION
    }

    /** Перегрузка с учётом ближайших фронтов противника (по X). */
    fun flagshipSeparationOk(
        attackerFlagship: Vec3,
        defenderFlagship: Vec3,
        attackerFrontX: Double,
        defenderFrontX: Double
    ): Boolean {
        if (!flagshipSeparationOk(attackerFlagship, defenderFlagship)) return false
        if (kotlin.math.abs(attackerFlagship.x - defenderFrontX) < BattleScene.FLAGSHIP_MIN_FRONT_GAP) return false
        if (kotlin.math.abs(defenderFlagship.x - attackerFrontX) < BattleScene.FLAGSHIP_MIN_FRONT_GAP) return false
        return true
    }

    /** Перегрузка с фронтами как точками. */
    fun flagshipSeparationOk(
        attackerFlagship: Vec3,
        defenderFlagship: Vec3,
        attackerFront: Vec3,
        defenderFront: Vec3
    ): Boolean = flagshipSeparationOk(
        attackerFlagship, defenderFlagship, attackerFront.x, defenderFront.x
    )
}
