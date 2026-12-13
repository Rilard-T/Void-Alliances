package com.voidalliances.core.render

import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.sin

/**
 * [V42] Чистая математика камеры системы.
 *
 * В классе нет ни Android, ни GL: только позы, цели и время. Его можно
 * покрыть обычными unit-тестами `gradle test` и не бояться, что кадр
 * зависит от устройства.
 *
 * Камера всегда описывается одной [CameraPose]. При смене [CameraGoal]
 * контроллер замораживает текущую фактическую позу (`fromPose`) и плавно
 * интерполирует её в `toPose` по одному параметру `t = 0..1`. Первый кадр
 * перехода не может скакнуть: он начинается ровно с последней позы
 * предыдущего состояния.
 */

/** Точка в мировых координатах сцены системы. */
data class CameraVec(val x: Float, val y: Float, val z: Float) {
    operator fun plus(other: CameraVec) = CameraVec(x + other.x, y + other.y, z + other.z)

    operator fun minus(other: CameraVec) = CameraVec(x - other.x, y - other.y, z - other.z)

    operator fun times(scale: Float) = CameraVec(x * scale, y * scale, z * scale)

    companion object {
        val ZERO = CameraVec(0f, 0f, 0f)
    }
}

/**
 * Атомарный вход камеры. Ровно одна цель в любой момент времени:
 * никаких одновременных `snapToBase` + `clearFocus` + `panelShift`.
 */
sealed class CameraGoal {
    /** Тактический обзор системы (`СИСТЕМА`). */
    data object Overview : CameraGoal()

    /** Приближение к летящему флоту или патрульному флагману. */
    data class FocusFleet(val fleetId: String) : CameraGoal()

    /**
     * Планета игрока (`БАЗА`).
     *
     * @param panelFraction доля ширины экрана под правой панелью колонии.
     */
    data class BasePlanet(val planetId: String, val panelFraction: Float = 0.34f) : CameraGoal()
}

/** Полная поза камеры системы. `roll` всегда `0f`: горизонт не заваливается. */
data class CameraPose(
    val position: CameraVec,
    val target: CameraVec,
    val distance: Float,
    val yawDeg: Float,
    val pitchDeg: Float,
    val rollDeg: Float,
    val shiftNdc: Float,
    val baseBlend: Float,
)

/** Данные сцены, которые контроллеру нужны для целевой позы. */
interface CameraScene {
    fun planetCenter(planetId: String): CameraVec

    fun planetRadius(planetId: String): Float

    fun fleetPosition(fleetId: String): CameraVec?

    /** Обзорная дистанция камеры системы. */
    fun overviewDistance(): Float
}

class SystemCameraController(
    private val scene: CameraScene,
    private val defaultTransitionMs: Long = TRANSITION_MS,
) {
    var goal: CameraGoal = CameraGoal.Overview
        private set

    /**
     * Текущая фактическая поза: её и читает рендерер каждый кадр.
     * [V42] Её пишет только контроллер, поэтому `@Volatile` для GL-потока.
     */
    @Volatile
    var pose: CameraPose = overviewPose(scene)
        private set

    /** Соотношение сторон кадра: через него считается боковой сдвиг под панель. */
    private var aspect: Float = DEFAULT_ASPECT

    private var fromPose: CameraPose = pose
    private var toPose: CameraPose = pose
    private var elapsedMs: Long = 0L
    private var durationMs: Long = 0L

    /** Тест и UI: переход ещё идёт. */
    val isTransitioning: Boolean
        get() = elapsedMs < durationMs

    /**
     * Сменить цель камеры.
     *
     * Текущая поза замораживается в `fromPose` до расчёта новой цели, поэтому
     * ни один промежуточный кадр не может «прыгнуть» к чужой точке.
     */
    fun setGoal(next: CameraGoal, transitionMs: Long = 0L) {
        val frozen = pose
        fromPose = frozen
        toPose = goalPose(next, frozen)
        elapsedMs = 0L
        durationMs = (if (transitionMs > 0L) transitionMs else defaultDuration(next))
            .coerceAtLeast(1L)
        goal = next
    }

    /**
     * [V42] Синхронизация готового прогресса: рендерер и контроллер ведут
     * один и тот же `baseBlend`, поэтому новая цель стартует ровно с того
     * кадра, который сейчас на экране.
     */
    fun syncBaseBlend(value: Float) {
        val safe = value.coerceIn(0f, 1f)
        pose = pose.copy(baseBlend = safe)
        fromPose = fromPose.copy(baseBlend = safe)
        toPose = toPose.copy(baseBlend = safe)
    }

    /**
     * [V42] Кадр рендерера: `aspect` нужен для бокового сдвига под панель.
     */
    fun setAspect(value: Float) {
        aspect = value.coerceIn(0.5f, 3.5f)
    }

    /**
     * [V42] Готовая поза кадра из команд рендерера.
     *
     * Рендерер передаёт точку взгляда, `yaw`/`pitch`, дистанцию и сдвиг, а
     * позу (позицию глаза, точку взгляда, сдвиг, `baseBlend`) строит и хранит
     * контроллер. Пока идёт переход, команды игнорируются: поза полностью
     * принадлежит переходу.
     */
    fun follow(
        target: CameraVec,
        yawDeg: Float,
        pitchDeg: Float,
        distance: Float,
        shiftNdc: Float,
        baseBlend: Float,
    ) {
        if (isTransitioning) return
        pose = orbitPose(
            target = target,
            yawDeg = yawDeg,
            pitchDeg = pitchDeg,
            distance = distance.coerceAtLeast(MIN_DISTANCE),
            shiftNdc = shiftNdc,
            baseBlend = baseBlend,
        )
        fromPose = pose
        toPose = pose
    }

    /** Мгновенная постановка цели: вход на `БАЗУ` из другого режима без подлёта. */
    fun snapTo(next: CameraGoal) {
        goal = next
        pose = goalPose(next, pose)
        fromPose = pose
        toPose = pose
        elapsedMs = 0L
        durationMs = 0L
    }

    /** Шаг времени: 16 мс в тестах, `dt` кадра в рендерере. */
    fun step(dtMs: Long) {
        if (dtMs <= 0L || durationMs <= 0L) return
        elapsedMs = (elapsedMs + dtMs).coerceAtMost(durationMs)
        val t = (elapsedMs.toFloat() / durationMs.toFloat()).coerceIn(0f, 1f)
        val eased = easeInOutCubic(t)
        pose = lerpPose(fromPose, toPose, eased)
    }

    /**
     * Жёсткий предел наклона: на `БАЗЕ` — `[-22°, +22°]`, в системе — коридор
     * тактического обзора. `roll` в любом случае остаётся нулём.
     */
    fun clampPitchDeg(value: Float): Float = if (pose.baseBlend > 0.5f) {
        value.coerceIn(-BASE_PITCH_LIMIT_DEG, BASE_PITCH_LIMIT_DEG)
    } else {
        value.coerceIn(OVERVIEW_PITCH_MIN_DEG, OVERVIEW_PITCH_MAX_DEG)
    }

    /** Свободный горизонтальный свайп: `yaw` без ограничений (360°). */
    fun dragYaw(deltaDeg: Float) {
        pose = pose.copy(yawDeg = normalizeDeg(pose.yawDeg + deltaDeg), rollDeg = 0f)
        toPose = toPose.copy(yawDeg = pose.yawDeg)
        fromPose = fromPose.copy(yawDeg = pose.yawDeg)
    }

    /** Вертикальный свайп: на `БАЗЕ` зажат коридором `±22°`. */
    fun dragPitch(deltaDeg: Float) {
        val next = clampPitchDeg(pose.pitchDeg + deltaDeg)
        pose = pose.copy(pitchDeg = next, rollDeg = 0f)
        toPose = toPose.copy(pitchDeg = next)
        fromPose = fromPose.copy(pitchDeg = next)
    }

    private fun defaultDuration(next: CameraGoal): Long = when (next) {
        is CameraGoal.BasePlanet -> if (pose.baseBlend > 0.5f) TRANSITION_MS else BASE_ENTER_MS
        CameraGoal.Overview -> BASE_EXIT_MS
        is CameraGoal.FocusFleet -> TRANSITION_MS
    }

    private fun goalPose(next: CameraGoal, current: CameraPose): CameraPose = when (next) {
        CameraGoal.Overview -> orbitPose(
            target = CameraVec.ZERO,
            yawDeg = current.yawDeg,
            pitchDeg = clampOverviewPitch(current.pitchDeg),
            distance = scene.overviewDistance(),
            shiftNdc = 0f,
            baseBlend = 0f,
        )
        is CameraGoal.FocusFleet -> orbitPose(
            target = scene.fleetPosition(next.fleetId) ?: CameraVec.ZERO,
            yawDeg = current.yawDeg,
            pitchDeg = clampOverviewPitch(current.pitchDeg),
            distance = scene.overviewDistance() * 0.45f,
            shiftNdc = FOCUS_SHIFT_NDC,
            baseBlend = 0f,
        )
        is CameraGoal.BasePlanet -> orbitPose(
            target = scene.planetCenter(next.planetId),
            yawDeg = current.yawDeg,
            pitchDeg = current.pitchDeg.coerceIn(-BASE_PITCH_LIMIT_DEG, BASE_PITCH_LIMIT_DEG),
            distance = scene.planetRadius(next.planetId).coerceAtLeast(0.05f) * BASE_DISTANCE_FACTOR,
            shiftNdc = panelShift(next.panelFraction),
            baseBlend = 1f,
        )
    }

    /**
     * [V42] Единственное место, где строится поза: `target` уже с боковым
     * сдвигом под правую панель, `position` — точка глаза над ним.
     */
    private fun orbitPose(
        target: CameraVec,
        yawDeg: Float,
        pitchDeg: Float,
        distance: Float,
        shiftNdc: Float,
        baseBlend: Float,
    ): CameraPose {
        val yawRad = Math.toRadians(yawDeg.toDouble())
        val pitchRad = Math.toRadians(pitchDeg.toDouble())
        val sinY = sin(yawRad).toFloat()
        val cosY = cos(yawRad).toFloat()
        val cosP = cos(pitchRad).toFloat()
        val sinP = sin(pitchRad).toFloat()
        val lateral = shiftNdc.coerceIn(0f, 0.5f) * distance * TAN_HALF_FOV * aspect
        val look = CameraVec(
            target.x + cosY * lateral,
            target.y,
            target.z - sinY * lateral,
        )
        return CameraPose(
            position = CameraVec(
                look.x + sinY * cosP * distance,
                look.y + sinP * distance,
                look.z + cosY * cosP * distance,
            ),
            target = look,
            distance = distance,
            yawDeg = normalizeDeg(yawDeg),
            pitchDeg = pitchDeg,
            rollDeg = 0f,
            shiftNdc = shiftNdc.coerceIn(0f, 0.5f),
            baseBlend = baseBlend.coerceIn(0f, 1f),
        )
    }

    companion object {
        const val TRANSITION_MS = 420L
        const val BASE_ENTER_MS = 500L
        const val BASE_EXIT_MS = 420L

        /** [V42] Жёсткий коридор наклона на `БАЗЕ`: `±22°`. */
        const val BASE_PITCH_LIMIT_DEG = 22f

        /** Дистанция камеры на `БАЗЕ`: `3.3 × R` — сфера ~70% высоты HUD. */
        const val BASE_DISTANCE_FACTOR = 3.3f

        /** Соотношение сторон кадра по умолчанию (ландшафт 16:9). */
        const val DEFAULT_ASPECT = 16f / 9f

        /** Минимальная дистанция камеры до точки взгляда. */
        private const val MIN_DISTANCE = 0.05f

        /** tan(22.5°) для перспективной камеры с FOV = 45°. */
        const val TAN_HALF_FOV = 0.41421356f

        const val OVERVIEW_PITCH_MIN_DEG = 8f
        const val OVERVIEW_PITCH_MAX_DEG = 42f
        private const val OVERVIEW_PITCH_DEG = 31.5f
        private const val FOCUS_SHIFT_NDC = 0.34f
        private const val PANEL_SHIFT_BASE = 0.36f
        private const val PANEL_SHIFT_DIVISOR = 0.40f
        private const val TWO_PI = 6.2831855f

        /** Сдвиг планеты в свободную левую зону под правую панель. */
        fun panelShift(panelFraction: Float): Float =
            (PANEL_SHIFT_BASE * panelFraction.coerceIn(0f, 0.5f) / PANEL_SHIFT_DIVISOR)
                .coerceIn(0f, 0.5f)

        private fun overviewPose(scene: CameraScene): CameraPose {
            val distance = scene.overviewDistance()
            val yawRad = Math.toRadians(20.0)
            val pitchRad = Math.toRadians(OVERVIEW_PITCH_DEG.toDouble())
            val cp = cos(pitchRad).toFloat()
            return CameraPose(
                position = CameraVec(
                    sin(yawRad).toFloat() * cp * distance,
                    sin(pitchRad).toFloat() * distance,
                    cos(yawRad).toFloat() * cp * distance,
                ),
                target = CameraVec.ZERO,
                distance = distance,
                yawDeg = 20f,
                pitchDeg = OVERVIEW_PITCH_DEG,
                rollDeg = 0f,
                shiftNdc = 0f,
                baseBlend = 0f,
            )
        }

        private fun clampOverviewPitch(value: Float): Float =
            value.coerceIn(OVERVIEW_PITCH_MIN_DEG, OVERVIEW_PITCH_MAX_DEG)

        private fun normalizeDeg(value: Float): Float {
            var v = value % 360f
            if (v < 0f) v += 360f
            return v
        }

        /** Сглаженный вход/выход с пиковой скоростью 1.5: кадры почти равномерны. */
        private fun easeInOutCubic(t: Float): Float = t * t * (3f - 2f * t)

        private fun lerpAngleDeg(from: Float, to: Float, t: Float): Float {
            var delta = (to - from) % 360f
            if (delta > 180f) delta -= 360f
            if (delta < -180f) delta += 360f
            return normalizeDeg(from + delta * t)
        }

        private fun lerpPose(from: CameraPose, to: CameraPose, t: Float): CameraPose = CameraPose(
            position = from.position + (to.position - from.position) * t,
            target = from.target + (to.target - from.target) * t,
            distance = from.distance + (to.distance - from.distance) * t,
            yawDeg = lerpAngleDeg(from.yawDeg, to.yawDeg, t),
            pitchDeg = from.pitchDeg + (to.pitchDeg - from.pitchDeg) * t,
            rollDeg = 0f,
            shiftNdc = from.shiftNdc + (to.shiftNdc - from.shiftNdc) * t,
            baseBlend = from.baseBlend + (to.baseBlend - from.baseBlend) * t,
        )

        /** `true`, если какая-то поза вышла за коридор: тест и рендерер зовут это. */
        fun pitchInsideBaseCorridor(pose: CameraPose): Boolean =
            abs(pose.pitchDeg) <= BASE_PITCH_LIMIT_DEG + 0.0001f
    }
}
