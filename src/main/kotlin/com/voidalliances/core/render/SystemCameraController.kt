package com.voidalliances.core.render

import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.sin

/**
 * [V43] Единственный источник правды для камеры системы.
 *
 * В классе нет ни Android, ни GL: только позы, цели и время. Он держит
 * `yaw`, `pitch`, дистанцию, точку взгляда, `baseBlend` и сдвиг под панель.
 * Рендерер больше не хранит дублирующих полей камеры: он передаёт сырые
 * дельты жестов (`onPan`, `onZoom`, `onPlanetRotate`) и мировые координаты
 * объектов, а матрицу строит строго из [pose].
 *
 * При смене [CameraGoal] контроллер замораживает фактическую позу (`fromPose`)
 * и плавно интерполирует её в `toPose`. Первый кадр перехода начинается ровно
 * с последней позы предыдущего состояния, поэтому скачка и вспышки нет.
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

/** [V63f] Фаза фокусировки камеры на флоте/миссии. */
enum class FleetFocusPhase {
    /** Полёт к цели или возврат (`IN_TRANSIT` / `RETURNING`). */
    IN_FLIGHT,

    /** Орбитальная процедура / стычка у цели (`ARRIVED` / `ОРБ`). */
    ORBIT,
}

/**
 * Атомарный вход камеры. Ровно одна цель в любой момент времени:
 * никаких одновременных `snapToBase` + `clearFocus` + `panelShift`.
 */
sealed class CameraGoal {
    /** Тактический обзор системы (`СИСТЕМА`). */
    data object Overview : CameraGoal()

    /**
     * Приближение к летящему флоту или патрульному флагману.
     *
     * @param phase фаза миссии: полёт (`IN_FLIGHT`) или орбитальная работа/бой (`ORBIT`).
     * @param targetCenter мировой центр аномалии/цели для сбалансированного кадрирования на орбите.
     */
    data class FocusFleet(
        val fleetId: String,
        val phase: FleetFocusPhase = FleetFocusPhase.IN_FLIGHT,
        val targetCenter: CameraVec? = null,
    ) : CameraGoal()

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
    /** Пределы ручного зума в системе. */
    var minDistance: Float = MIN_ZOOM_DISTANCE,
    var maxDistance: Float = MAX_ZOOM_DISTANCE,
) {
    /**
     * [V44] Живые 3D-метрики из `HUD & 3D TUNER`. Рендерер пишет их каждый
     * кадр, поэтому ползунок меняет камеру мгновенно.
     */
    var baseDistanceFactor: Float = BASE_DISTANCE_FACTOR

    /** Наклон тактического обзора `СИСТЕМЫ`, градусы. */
    var overviewPitchDeg: Float = OVERVIEW_PITCH_DEG

    /** Переопределение обзорной дистанции; `null` — значение сцены. */
    var overviewDistanceOverride: Float? = null

    /** Текущая обзорная дистанция с учётом тюнера. */
    fun overviewDistanceValue(): Float = overviewDistanceOverride ?: scene.overviewDistance()

    /**
     * [V63f] Целевая дистанция камеры при фокусе на флоте с учётом фазы миссии:
     * - `IN_FLIGHT` / `RETURNING`: на 25% ближе прежнего `0.45×` обзора (`0.3375×`);
     * - `ORBIT` (`ARRIVED` / `ОРБ`): на 40% ближе прежнего (`0.27×`), чтобы 3D-VFX
     *   стычки и сканера читались крупно на экране телефона.
     */
    fun fleetFocusDistance(phase: FleetFocusPhase = FleetFocusPhase.IN_FLIGHT): Float {
        val factor = when (phase) {
            FleetFocusPhase.IN_FLIGHT -> FLEET_IN_FLIGHT_ZOOM_FACTOR
            FleetFocusPhase.ORBIT -> FLEET_ORBIT_ZOOM_FACTOR
        }
        return (overviewDistanceValue() * factor).coerceIn(minDistance, maxDistance)
    }

    var goal: CameraGoal = CameraGoal.Overview
        private set

    /**
     * Текущая фактическая поза: её и читает рендерер каждый кадр.
     * Её пишет только контроллер, поэтому `@Volatile` для GL-потока.
     */
    @Volatile
    var pose: CameraPose = PLACEHOLDER_POSE
        private set

    /** [V43] Камера ещё движется: рендерер держит высокий FPS. */
    @Volatile
    var isSettling: Boolean = false
        private set

    /** Соотношение сторон кадра: через него считается боковой сдвиг под панель. */
    private var aspect: Float = DEFAULT_ASPECT

    // --- Единственное хранилище состояния камеры ---
    private var yawDeg: Float = OVERVIEW_YAW_DEG
    private var pitchDeg: Float = OVERVIEW_PITCH_DEG
    private var target: CameraVec = CameraVec.ZERO
    private var distanceNow: Float = 1f
    private var distanceTarget: Float = 1f
    private var savedDistance: Float? = null
    private var shiftNow: Float = 0f
    private var shiftTarget: Float = 0f
    private var blendNow: Float = 0f

    // Внешняя цель слежения (планета, флот) и её скорость догоняния.
    private var followTarget: CameraVec? = null
    private var followRate: Float = 5f
    private var followSnap: Boolean = false
    private var followDelta: Float = 0f

    // Переход: единственный прогресс `t = 0..1`.
    private var fromPose: CameraPose = PLACEHOLDER_POSE
    private var toPose: CameraPose = PLACEHOLDER_POSE
    private var elapsedMs: Long = 0L
    private var durationMs: Long = 0L

    init {
        distanceNow = overviewDistanceValue().coerceIn(minDistance, maxDistance)
        distanceTarget = distanceNow
        pose = orbitPose(target, yawDeg, pitchDeg, distanceNow, shiftNow, blendNow)
        fromPose = pose
        toPose = pose
    }

    /** Тест и UI: переход ещё идёт. */
    val isTransitioning: Boolean
        get() = durationMs > 0L && elapsedMs < durationMs

    /** [V63d] Прогресс текущего перехода `0f..1f` (`1f`, когда перехода нет). */
    val transitionProgress: Float
        get() = if (durationMs > 0L) (elapsedMs.toFloat() / durationMs.toFloat()).coerceIn(0f, 1f) else 1f

    /** Текущая дистанция: нужна UI и тестам. */
    val currentDistance: Float
        get() = pose.distance

    /** Желаемая дистанция: ручной зум и фокус пишут сюда. */
    val desiredDistance: Float
        get() = distanceTarget

    /**
     * Сменить цель камеры.
     *
     * Текущая поза замораживается в `fromPose` до расчёта новой цели, поэтому
     * ни один промежуточный кадр не может «прыгнуть» к чужой точке.
     */
    fun setGoal(next: CameraGoal, transitionMs: Long = 0L) {
        val frozen = pose
        followTarget = null
        followDelta = 0f
        fromPose = frozen
        toPose = goalPose(next, frozen)
        elapsedMs = 0L
        durationMs = (if (transitionMs > 0L) transitionMs else defaultDuration(next))
            .coerceAtLeast(1L)
        goal = next
        isSettling = true
    }

    /** Синхронизация готового прогресса при смене режима. */
    fun syncBaseBlend(value: Float) {
        val safe = value.coerceIn(0f, 1f)
        blendNow = safe
        pose = pose.copy(baseBlend = safe)
        fromPose = fromPose.copy(baseBlend = safe)
        toPose = toPose.copy(baseBlend = safe)
    }

    /** Кадр рендерера: `aspect` нужен для бокового сдвига под панель. */
    fun setAspect(value: Float) {
        aspect = value.coerceIn(0.5f, 3.5f)
        if (!isTransitioning) {
            pose = orbitPose(target, yawDeg, pitchDeg, distanceNow, shiftNow, blendNow)
        }
    }

    /**
     * Готовая поза кадра из готовых параметров. Нужна тестам и редким
     * внешним постановкам; в кадре её заменяют жесты и [step].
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
        this.yawDeg = normalizeDeg(yawDeg)
        this.pitchDeg = pitchDeg
        distanceNow = distance.coerceAtLeast(MIN_DISTANCE)
        distanceTarget = distanceNow
        shiftNow = shiftNdc.coerceIn(-MAX_SHIFT_NDC, MAX_SHIFT_NDC)
        shiftTarget = shiftNow
        blendNow = baseBlend.coerceIn(0f, 1f)
        followTarget = null
        followDelta = 0f
        // `target` здесь — цель орбиты без бокового сдвига: сдвиг добавляет
        // сама поза.
        this.target = target
        pose = orbitPose(this.target, this.yawDeg, this.pitchDeg, distanceNow, shiftNow, blendNow)
        fromPose = pose
        toPose = pose
        durationMs = 0L
        elapsedMs = 0L
        isSettling = false
    }

    /** Мгновенная постановка цели: вход на `БАЗУ` из другого режима без подлёта. */
    fun snapTo(next: CameraGoal) {
        goal = next
        followTarget = null
        followDelta = 0f
        val nextPose = goalPose(next, pose)
        pose = nextPose
        adopt(nextPose)
        fromPose = nextPose
        toPose = nextPose
        elapsedMs = 0L
        durationMs = 0L
        isSettling = false
    }

    /** Новая система или смена карты: чистый обзор без остатков прошлой позы. */
    fun resetOverview() {
        goal = CameraGoal.Overview
        yawDeg = OVERVIEW_YAW_DEG
        pitchDeg = overviewPitchDeg
        target = CameraVec.ZERO
        distanceNow = overviewDistanceValue().coerceIn(minDistance, maxDistance)
        distanceTarget = distanceNow
        savedDistance = null
        shiftNow = 0f
        shiftTarget = 0f
        blendNow = 0f
        followTarget = null
        followDelta = 0f
        pose = orbitPose(target, yawDeg, pitchDeg, distanceNow, shiftNow, blendNow)
        fromPose = pose
        toPose = pose
        elapsedMs = 0L
        durationMs = 0L
        isSettling = false
    }

    /**
     * [V44] Живой наклон обзора из тюнера: применяется сразу, без перехода.
     * На `БАЗЕ` (`baseBlend > 0`) наклон не трогается.
     */
    fun applyOverviewPitch() {
        if (isTransitioning || blendNow > 0.001f) return
        val safe = overviewPitchDeg.coerceIn(15f, 85f)
        if (abs(safe - pitchDeg) < 0.01f) return
        pitchDeg = safe
        pose = orbitPose(target, yawDeg, pitchDeg, distanceNow, shiftNow, blendNow)
    }

    /** Шаг времени: 16 мс в тестах, `dt` кадра в рендерере. */
    fun step(dtMs: Long) {
        if (dtMs <= 0L) return
        if (isTransitioning) {
            elapsedMs = (elapsedMs + dtMs).coerceAtMost(durationMs)
            val t = (elapsedMs.toFloat() / durationMs.toFloat()).coerceIn(0f, 1f)
            val eased = easeInOutCubic(t)
            // [V63i] Для орбитальных планет (например, UMBRA REACH на внешней орбите)
            // держим целевую точку актуальной на всём протяжении подлёта, чтобы не было
            // рывка догона после завершения перехода.
            val activeGoal = goal
            if (activeGoal is CameraGoal.BasePlanet) {
                toPose = goalPose(activeGoal, fromPose)
            }
            pose = lerpPose(fromPose, toPose, eased)
            if (elapsedMs >= durationMs) {
                adopt(pose)
                toPose = pose
                fromPose = pose
                durationMs = 0L
                elapsedMs = 0L
            }
            isSettling = true
            return
        }
        val dtSec = dtMs / 1000f
        // Панорамирование в обзоре не откатывается: без цели слежения
        // точка взгляда остаётся там, куда её поставил палец.
        followTarget?.let { external ->
            val k = if (followSnap) 1f else 1f - exp(-followRate * dtSec)
            target = target + (external - target) * k
            val dx = external.x - target.x
            val dz = external.z - target.z
            followDelta = kotlin.math.sqrt(dx * dx + dz * dz)
        } ?: run { followDelta = 0f }
        val kZoom = 1f - exp(-8f * dtSec)
        distanceNow += (distanceTarget - distanceNow) * kZoom
        val kShift = 1f - exp(-5f * dtSec)
        shiftNow += (shiftTarget - shiftNow) * kShift
        val next = orbitPose(target, yawDeg, pitchDeg, distanceNow, shiftNow, blendNow)
        isSettling = abs(next.distance - pose.distance) > 1e-4f ||
            abs(next.shiftNdc - pose.shiftNdc) > 1e-4f ||
            (target - pose.target).let { d ->
                kotlin.math.sqrt(d.x * d.x + d.y * d.y + d.z * d.z)
            } > 1e-4f ||
            followDelta > 1e-3f
        pose = next
    }

    // ---------- Жесты и внешние команды ----------

    /**
     * [V43-final] Свайп в `СИСТЕМЕ` ничего не двигает: центр камеры жёстко
     * закреплён на звезде, `yaw` и `pitch = 43°` заморожены. На `БАЗЕ` жест
     * вращает только сферу планеты (это делает рендерер).
     */
    fun onPan(dx: Float, dy: Float) {
        if (blendNow > 0.001f) {
            onPlanetRotate(dx, dy)
        }
    }

    /** Pinch: меняется только желаемая дистанция, кадр догоняет плавно. */
    fun onZoom(factor: Float, onBase: Boolean = false) {
        if (factor <= 0f || factor.isNaN()) return
        val range = zoomRange(onBase)
        distanceTarget = (distanceTarget / factor).coerceIn(range.first, range.second)
    }

    /** Свайп на `БАЗЕ`: планета крутится, `pitch` в коридоре `±22°`. */
    fun onPlanetRotate(dx: Float, dy: Float) {
        yawDeg = normalizeDeg(yawDeg - dx * ROTATE_DEG_PER_PX)
        pitchDeg = clampPitchDeg(pitchDeg + dy * ROTATE_DEG_PER_PX)
        followTarget = null
        pose = orbitPose(target, yawDeg, pitchDeg, distanceNow, shiftNow, blendNow)
    }

    /** Постепенное доведение `yaw` до нужного азимута (доворот на флот). */
    fun approachYaw(targetYawDeg: Float, factor: Float) {
        var delta = (targetYawDeg - yawDeg) % 360f
        if (delta > 180f) delta -= 360f
        if (delta < -180f) delta += 360f
        yawDeg = normalizeDeg(yawDeg + delta * factor.coerceIn(0f, 1f))
        pose = orbitPose(target, yawDeg, pitchDeg, distanceNow, shiftNow, blendNow)
    }

    /** Цель слежения за объектом; `null` — панорамирование остаётся как есть. */
    fun setFollowTarget(vec: CameraVec?, rate: Float = 5f, snap: Boolean = false) {
        if (vec == null) {
            followTarget = null
            followDelta = 0f
            return
        }
        followTarget = vec
        followRate = rate.coerceAtLeast(0.1f)
        followSnap = snap
    }

    /** Жёсткая постановка точки взгляда (первый кадр отлёта с колонии). */
    fun snapTarget(vec: CameraVec) {
        target = vec
        followTarget = null
        followDelta = 0f
        pose = orbitPose(target, yawDeg, pitchDeg, distanceNow, shiftNow, blendNow)
    }

    /** Сдвиг точки взгляда под правую панель/карточку. */
    fun setShiftTarget(ndc: Float) {
        // [V44e] Сдвиг подписан: тюнер уводит планету `БАЗЫ` в обе стороны.
        shiftTarget = ndc.coerceIn(-MAX_SHIFT_NDC, MAX_SHIFT_NDC)
    }

    /** Запомнить дистанцию обзора перед входом на `БАЗУ`. */
    fun saveZoom() {
        if (savedDistance == null) savedDistance = distanceTarget
    }

    /** Вернуть дистанцию обзора после выхода с `БАЗЫ`. */
    fun restoreSavedZoom(fallback: Float) {
        val restored = (savedDistance ?: fallback).coerceIn(minDistance, maxDistance)
        savedDistance = null
        distanceTarget = restored
    }

    /** Ручной зум отменяет авто-возврат дистанции после фокуса. */
    fun forgetSavedZoom() {
        savedDistance = null
    }

    /** Задать желаемую дистанцию (вход/выход с `БАЗЫ`). */
    fun zoomTo(distance: Float) {
        distanceTarget = distance.coerceIn(minDistance, maxDistance)
    }

    /** Вход на `БАЗУ`: наклон сразу в коридоре `±22°`. */
    fun prepareBasePitch() {
        pitchDeg = pitchDeg.coerceIn(-BASE_PITCH_LIMIT_DEG, BASE_PITCH_LIMIT_DEG)
        pose = orbitPose(target, yawDeg, pitchDeg, distanceNow, shiftNow, blendNow)
    }

    /**
     * Жёсткий предел наклона: на `БАЗЕ` — `[-22°, +22°]`, в системе — коридор
     * тактического обзора `40°–46°`. `roll` в любом случае остаётся нулём.
     */
    fun clampPitchDeg(value: Float): Float = if (blendNow > 0.5f) {
        value.coerceIn(-BASE_PITCH_LIMIT_DEG, BASE_PITCH_LIMIT_DEG)
    } else {
        value.coerceIn(OVERVIEW_PITCH_MIN_DEG, OVERVIEW_PITCH_MAX_DEG)
    }

    /** Свободный горизонтальный свайп: `yaw` без ограничений (360°). */
    fun dragYaw(deltaDeg: Float) {
        yawDeg = normalizeDeg(yawDeg + deltaDeg)
        pose = orbitPose(target, yawDeg, pitchDeg, distanceNow, shiftNow, blendNow)
    }

    /** Вертикальный свайп: на `БАЗЕ` зажат коридором `±22°`. */
    fun dragPitch(deltaDeg: Float) {
        pitchDeg = clampPitchDeg(pitchDeg + deltaDeg)
        pose = orbitPose(target, yawDeg, pitchDeg, distanceNow, shiftNow, blendNow)
    }

    // ---------- Внутреннее ----------

    private fun zoomRange(onBase: Boolean): Pair<Float, Float> {
        if (!onBase) return minDistance to maxDistance
        val radius = (goal as? CameraGoal.BasePlanet)
            ?.let { scene.planetRadius(it.planetId) }
            ?: DEFAULT_PLANET_RADIUS
        val base = radius * baseDistanceFactor
        return (base * 0.90f) to (base * 1.34f)
    }

    private fun defaultDuration(next: CameraGoal): Long = when (next) {
        is CameraGoal.BasePlanet -> if (pose.baseBlend > 0.5f) TRANSITION_MS else BASE_ENTER_MS
        CameraGoal.Overview -> BASE_EXIT_MS
        is CameraGoal.FocusFleet -> TRANSITION_MS
    }

    private fun goalPose(next: CameraGoal, current: CameraPose): CameraPose = when (next) {
        CameraGoal.Overview -> orbitPose(
            // [V43-final] Обзор строго по центру звезды: `yaw = 20°`,
            // `pitch = 43°`, без остатков ручных жестов.
            target = CameraVec.ZERO,
            yawDeg = OVERVIEW_YAW_DEG,
            pitchDeg = overviewPitchDeg,
            distance = (savedDistance ?: overviewDistanceValue()).coerceIn(minDistance, maxDistance),
            shiftNdc = 0f,
            baseBlend = 0f,
        )
        is CameraGoal.FocusFleet -> orbitPose(
            target = fleetFocusTarget(
                fleetPosition = scene.fleetPosition(next.fleetId) ?: CameraVec.ZERO,
                phase = next.phase,
                objectiveCenter = next.targetCenter,
            ),
            yawDeg = current.yawDeg,
            pitchDeg = clampOverviewPitch(current.pitchDeg),
            distance = fleetFocusDistance(next.phase),
            shiftNdc = FOCUS_SHIFT_NDC,
            baseBlend = 0f,
        )
        is CameraGoal.BasePlanet -> orbitPose(
            target = scene.planetCenter(next.planetId),
            yawDeg = current.yawDeg,
            pitchDeg = current.pitchDeg.coerceIn(-BASE_PITCH_LIMIT_DEG, BASE_PITCH_LIMIT_DEG),
            distance = scene.planetRadius(next.planetId).coerceAtLeast(0.05f) * baseDistanceFactor,
            shiftNdc = panelShift(next.panelFraction),
            baseBlend = 1f,
        )
    }

    /** Переносит готовую позу в единственное хранилище состояния. */
    private fun adopt(p: CameraPose) {
        yawDeg = normalizeDeg(p.yawDeg)
        pitchDeg = p.pitchDeg
        distanceNow = p.distance
        distanceTarget = p.distance
        shiftNow = p.shiftNdc
        shiftTarget = p.shiftNdc
        blendNow = p.baseBlend
        target = unshift(p.target, yawDeg, p.distance, p.shiftNdc)
        followTarget = null
        followDelta = 0f
        durationMs = 0L
        elapsedMs = 0L
    }

    /** Обратный сдвиг: из точки взгляда в чистую цель орбиты. */
    private fun unshift(look: CameraVec, yaw: Float, distance: Float, shiftNdc: Float): CameraVec {
        if (shiftNdc == 0f || distance <= 0f) return look
        val lateral = shiftNdc.coerceIn(-MAX_SHIFT_NDC, MAX_SHIFT_NDC) * distance * TAN_HALF_FOV * aspect
        val yawRad = Math.toRadians(yaw.toDouble())
        return CameraVec(
            look.x - cos(yawRad).toFloat() * lateral,
            look.y,
            look.z + sin(yawRad).toFloat() * lateral,
        )
    }

    /**
     * Единственное место, где строится поза: `look` — точка взгляда со
     * сдвигом под правую панель, `position` — точка глаза над ней.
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
        val lateral = shiftNdc.coerceIn(-MAX_SHIFT_NDC, MAX_SHIFT_NDC) * distance * TAN_HALF_FOV * aspect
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
            shiftNdc = shiftNdc.coerceIn(-MAX_SHIFT_NDC, MAX_SHIFT_NDC),
            baseBlend = baseBlend.coerceIn(0f, 1f),
        )
    }

    companion object {
        const val TRANSITION_MS = 420L
        const val BASE_ENTER_MS = 500L
        const val BASE_EXIT_MS = 420L

        /** [V43] Жёсткий коридор наклона на `БАЗЕ`: `±22°`. */
        const val BASE_PITCH_LIMIT_DEG = 22f

        /** Дистанция камеры на `БАЗЕ`: `3.3 × R` — сфера ~70% высоты HUD. */
        const val BASE_DISTANCE_FACTOR = 3.3f

        /** Соотношение сторон кадра по умолчанию (ландшафт 16:9). */
        const val DEFAULT_ASPECT = 16f / 9f

        /** Пределы ручного зума в системе. */
        const val MIN_ZOOM_DISTANCE = 1.36f
        const val MAX_ZOOM_DISTANCE = 18f

        /** Минимальная дистанция камеры до точки взгляда. */
        private const val MIN_DISTANCE = 0.05f

        /** [V44e] Предел бокового сдвига в NDC: тюнер двигает планету в обе стороны. */
        private const val MAX_SHIFT_NDC = 0.5f

        /** tan(22.5°) для перспективной камеры с FOV = 45°. */
        const val TAN_HALF_FOV = 0.41421356f

        /** [V43] Тактический наклон обзора системы: `40°–46°`, ровно `roll = 0`. */
        const val OVERVIEW_PITCH_MIN_DEG = 40f
        const val OVERVIEW_PITCH_MAX_DEG = 46f
        const val OVERVIEW_PITCH_DEG = 43f
        const val OVERVIEW_YAW_DEG = 20f

        /** Скорость панорамирования и поворота жестом. */
        private const val PAN_SCALE = 0.0016f
        private const val ROTATE_DEG_PER_PX = 0.12605f

        /** Панорамирование не уходит дальше этого радиуса от звезды. */
        const val PAN_MAX_RADIUS = 6f

        private const val FOCUS_SHIFT_NDC = 0.34f
        private const val PANEL_SHIFT_BASE = 0.36f
        private const val PANEL_SHIFT_DIVISOR = 0.40f
        private const val DEFAULT_PLANET_RADIUS = 0.34f

        /** [V63f] Базовый коэффициент фокуса на флоте до приближения (`45%` обзора). */
        const val FLEET_FOCUS_BASE_FACTOR = 0.45f

        /** [V63f] Приближение камеры к флоту в полёте (`IN_FLIGHT` / `RETURNING`): `0.75×` от прежней дистанции (+25% ближе). */
        const val FLEET_IN_FLIGHT_DISTANCE_SCALE = 0.75f

        /** [V63f] Приближение камеры к флоту на орбите цели (`ARRIVED` / `ОРБ`): `0.60×` от прежней дистанции (+40% ближе). */
        const val FLEET_ORBIT_DISTANCE_SCALE = 0.60f

        /** [V63f] Итоговые доли обзорной дистанции для фокуса на флоте. */
        const val FLEET_IN_FLIGHT_ZOOM_FACTOR = FLEET_FOCUS_BASE_FACTOR * FLEET_IN_FLIGHT_DISTANCE_SCALE
        const val FLEET_ORBIT_ZOOM_FACTOR = FLEET_FOCUS_BASE_FACTOR * FLEET_ORBIT_DISTANCE_SCALE

        /** [V63f] Вес смещения точки фокуса к центру аномалии/цели в фазе `ARRIVED` (середина между флагманом и целью). */
        const val FLEET_ORBIT_TARGET_BLEND = 0.50f

        /**
         * [V63f] Точка прицеливания камеры при фокусе на флоте:
         * в полёте следит за флагманом, на орбите цели (`ORBIT`) смещается в
         * взвешенную точку между флагманом и центром аномалии/цели (`0.50`), чтобы
         * оба объекта и зона стычки гармонично попадали в центр кадра.
         */
        fun fleetFocusTarget(
            fleetPosition: CameraVec,
            phase: FleetFocusPhase,
            objectiveCenter: CameraVec?,
        ): CameraVec {
            if (phase != FleetFocusPhase.ORBIT || objectiveCenter == null) return fleetPosition
            return fleetPosition + (objectiveCenter - fleetPosition) * FLEET_ORBIT_TARGET_BLEND
        }

        private val PLACEHOLDER_POSE = CameraPose(
            position = CameraVec(0f, 5f, 10f),
            target = CameraVec.ZERO,
            distance = 10f,
            yawDeg = 0f,
            pitchDeg = 0f,
            rollDeg = 0f,
            shiftNdc = 0f,
            baseBlend = 0f,
        )

        /** Сдвиг планеты в свободную левую зону под правую панель. */
        fun panelShift(panelFraction: Float): Float =
            (PANEL_SHIFT_BASE * panelFraction.coerceIn(0f, 0.5f) / PANEL_SHIFT_DIVISOR)
                .coerceIn(0f, 0.5f)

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
