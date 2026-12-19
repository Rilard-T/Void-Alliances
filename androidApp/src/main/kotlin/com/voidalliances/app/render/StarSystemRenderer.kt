package com.voidalliances.app.render

import android.opengl.GLES30
import android.opengl.Matrix
import com.voidalliances.core.combat.CombatantType
import com.voidalliances.core.model.Biome
import com.voidalliances.core.model.BuildingSlot
import com.voidalliances.core.model.BuildingType
import com.voidalliances.core.model.Faction
import com.voidalliances.core.model.FleetMission
import com.voidalliances.core.model.MissionStatus
import com.voidalliances.core.model.OrbitalMotion
import com.voidalliances.core.model.MissionType
import com.voidalliances.core.model.Planet
import com.voidalliances.core.model.ShipClass
import com.voidalliances.core.model.ShipType
import com.voidalliances.core.model.SpaceAnomaly
import com.voidalliances.core.model.WarpJumpWindow
import com.voidalliances.core.render.CameraGoal
import com.voidalliances.core.render.CameraScene
import com.voidalliances.core.render.CameraVec
import com.voidalliances.core.render.SystemCameraController
import com.voidalliances.app.debug.DevLog
import com.voidalliances.app.ui.hud.HudTunerConfig
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.sin
import kotlin.math.sqrt

/**
 * Куда ведёт межсистемный флот в этой системе.
 *
 * @property leaving `true` — флот вылетает из этой системы (начальный отрезок
 *   пути к границе), `false` — входит в неё (от границы до цели).
 * @property edgeAngleRad направление на границу системы в плоскости орбит.
 */
data class CrossSystemLeg(
    val leaving: Boolean,
    val edgeAngleRad: Float,
)

/**
 * Фокус камеры в 3D-сцене звёздной системы.
 */
sealed class SystemCameraFocus {
    data class PlanetFocus(val planetId: String) : SystemCameraFocus()
    data class MissionFocus(val missionId: String) : SystemCameraFocus()
    data class StationedFleetFocus(val planetId: String) : SystemCameraFocus()
}

/**
 * Mutable snapshot of the system scene. Updated by Compose on every state tick;
 * the GL thread reads the volatile fields without locking.
 */
class StarSystemScene {
    @Volatile var planets: List<Planet> = emptyList()
    @Volatile var anomalies: List<SpaceAnomaly> = emptyList()
    @Volatile var missions: List<FleetMission> = emptyList()
    /** Свои планеты в системе с кораблями/авианосцем на орбитальном патруле. */
    @Volatile var stationedFleetPlanets: List<Planet> = emptyList()
    // Игровое время для движения флотов, аномалий и осевого вращения (мс).
    // Планеты на орбитах системы остаются на статичных углах.
    @Volatile var simTimeMs: Long = System.currentTimeMillis()
    /** Множитель игрового времени на момент [simTimeMs]. */
    @Volatile var timeScale: Double = 1.0
    /** Реальные часы (elapsedRealtime) в момент снимка [simTimeMs]. */
    @Volatile var snapshotRealtimeMs: Long = android.os.SystemClock.elapsedRealtime()
    /** Межсистемные флоты: missionId -> участок пути в этой системе. */
    @Volatile var crossSystemLegs: Map<String, CrossSystemLeg> = emptyMap()
    /** Враждебные/пиратские миссии: только им нужна тревожная варп-индикация. */
    @Volatile var hostileMissionIds: Set<String> = emptySet()
    /** [V24-16] Планеты, где на орбите стоит флагман-носитель (`ShipClass.CARRIER`). */
    @Volatile var flagshipPlanetIds: Set<String> = emptySet()
    /** [V25-01] DEV-косметика: подмена модели своей колонии на экране БАЗА. */
    @Volatile var basePlanetOverride: Planet? = null

    /**
     * Непрерывное игровое время для рендера.
     *
     * Флоты, аномалии и осевое вращение считаются каждый кадр от этого
     * значения, поэтому траектории не «замирают» между тиками сервера.
     */
    fun continuousNow(): Long {
        val elapsed = (android.os.SystemClock.elapsedRealtime() - snapshotRealtimeMs).coerceAtLeast(0L)
        return simTimeMs + (elapsed.toDouble() * timeScale.coerceAtLeast(0.0)).toLong()
    }
}

class StarSystemRenderer(
    @Volatile var accent: Rgba,
    // [V24-01] Рендерер живёт дольше одного экрана: буфер проекции можно
    // заменить при смене системы без пересоздания GL-контекста.
    @Volatile var projection: ScreenProjection?,
    // [V25-01] Экранные проекции слотов выбранной планеты на экране БАЗА.
    @Volatile var baseProjection: ScreenProjection? = null,
    private val scene: StarSystemScene,
    meshProvider: MeshProvider = ProceduralMeshProvider(),
    private val textureProvider: TextureProvider = NoTextureProvider,
    @Volatile var playerFaction: Faction = Faction.AEGIS,
) : android.opengl.GLSurfaceView.Renderer {

    private val meshCache = MeshCache(meshProvider)
    private val materialProvider = DefaultMaterialProvider()

    private class Programs {
        val spaceBg = GlProgram(Shaders.SPACE_BG_VERT, Shaders.SPACE_BG_FRAG)
        val star = GlProgram(Shaders.STAR_VERT, Shaders.STAR_FRAG)
        val planet = GlProgram(Shaders.PLANET_VERT, Shaders.PLANET_FRAG)
        val atmosphere = GlProgram(Shaders.ATMOSPHERE_VERT, Shaders.ATMOSPHERE_FRAG)
        val ring = GlProgram(Shaders.RING_VERT, Shaders.RING_FRAG)
        val glow = GlProgram(Shaders.GLOW_VERT, Shaders.GLOW_FRAG)
        val beam = GlProgram(Shaders.BEAM_VERT, Shaders.BEAM_FRAG)
        val ship = GlProgram(Shaders.SHIP_VERT, Shaders.SHIP_FRAG)
        val warp = GlProgram(Shaders.WARP_VERT, Shaders.WARP_FRAG)
        val holo = GlProgram(Shaders.GLOW_VERT, Shaders.HOLO_FRAG)

        fun release() {
            spaceBg.delete()
            star.delete()
            planet.delete()
            atmosphere.delete()
            ring.delete()
            glow.delete()
            beam.delete()
            ship.delete()
            warp.delete()
            holo.delete()
        }
    }

    private var programs: Programs? = null
    private var lastGlRecreateMs: Long = 0L

    // [V43] Камера живёт только в `SystemCameraController`: рендерер больше не
    // хранит дублирующих полей `yaw/pitch/distance/camTarget*`. Здесь остаются
    // только выбор объекта, период кадра и режим `БАЗЫ`.
    @Volatile var focusPlanetId: String? = null
    @Volatile private var cameraFocus: SystemCameraFocus? = null
    /** [V23-01] Планета, у которой начинается отлёт в обзор системы (один кадр). */
    @Volatile private var pullBackPlanetId: String? = null
    private var lastFrameNanos: Long = 0L

    // [V25-01] Режим камеры PLANET_BASE: единый бесшовный зум к выбранной
    // планете внутри сцены системы (без второго GLSurfaceView).
    @Volatile private var basePlanetId: String? = null
    /** Планета, которой принадлежит непрерывный угол спина (не сбрасывается вкладками). */
    private var spinOwnerPlanetId: String? = null
    /** [V48] Экранные проекции подписей: планета, наезжающая на диск Солнца, отводится в сторону. */
    @Volatile var labelProjection: ScreenProjection? = null
    /** Плотность Compose для расчёта dp-габаритов подписи в пикселях. */
    @Volatile var labelDensity: Float = 2f
    /** [V48] 2D/3D-пины построек видны только у своей планеты на БАЗЕ. */
    @Volatile var basePinsVisible: Boolean = true
    /**
     * [V40-01] Автоповорот планет. `false` на БАЗЕ, пока выбран слот/здание
     * или палец касается сферы: пины построек остаются на видимой стороне и не
     * уезжают за горизонт. Фаза вращения замораживается без скачка.
     */
    @Volatile var autoRotate: Boolean = true
    /** [V40-01] Палец на сфере: та же пауза автоповорота, что и у выбора слота. */
    @Volatile private var touchActive: Boolean = false
    private var spinFreezeSeconds: Double = 0.0
    private var spinPhaseOffsetSeconds: Double = 0.0
    private var spinActive: Boolean = true
    // [V43] СИСТЕМА: yaw и pitch камеры заморожены. Свайп одним пальцем
    // панорамирует только цель камеры в плоскости Y = 0 (это делает контроллер).
    // [V55/V57] Планетарный режим (своя БАЗА и чужие/нейтральные планеты):
    // `axialTiltDeg = 0f`, `roll = 0f`, вертикальный свайп отключён.
    // `basePlanetYawDeg` — непрерывный (unwrapped) угол спина строго вокруг
    // вертикальной оси Y `(0, 1, 0)`, поэтому полюса всегда строго сверху/снизу.
    @Volatile private var basePlanetYawDeg: Float = 0f
    // [V57] Синхронный флаг входа в планетарный режим из Compose SideEffect:
    // мгновенно скрывает системные билборды/корабли в первый же кадр входа.
    @Volatile var planetaryRequested: Boolean = false
    @Volatile var baseSnapRequested: Boolean = false
    // [V55] Чистая матрица вертикального спина планеты (`axialTiltDeg = 0`, `roll = 0`).
    private val basePlanetRot = FloatArray(16)
    // [V63c] Планета, с которой идёт плавный перелёт `baseA -> baseB` в одной
    // системе: её сфера остаётся видимой до конца перехода, чтобы не было кадра
    // с пустым космосом.
    @Volatile private var baseSwitchFromPlanetId: String? = null
    private var baseSwitchFromYawDeg: Float = 0f
    // [V43] Идёт выход с БАЗЫ: страховка повторного подлёта не срабатывает.
    private var baseExiting: Boolean = false
    // [V27-01] Вход на БАЗУ без подлёта (из ГАЛАКТИКИ/ИМПЕРИИ): камера
    // встаёт в целевой кадр до первой отрисовки, без кадра с мелкой планетой.
    private var pendingBaseSnap: Boolean = false
    // Матрица сферы выбранной планеты: по ней же проецируются слоты, поэтому
    // 2D-выноски сидят точно на 3D-площадках в одном кадре.
    private val focusedPlanetModel = FloatArray(16)
    private val surfaceModel = FloatArray(16)
    private val surfaceMvp = FloatArray(16)

    // [V39-01] Точка старта обратного рейса фиксируется в мировых координатах
    // на момент смены фазы ARRIVED -> RETURNING. Раньше маршрут возврата
    // начинался от центра планеты, поэтому корабль телепортировался.
    private val returnStartByMission = HashMap<String, FloatArray>()
    private val lastPoseByMission = HashMap<String, FloatArray>()

    /**
     * [V39-04] Сдвиг центра проекции под Split-панель БАЗЫ.
     *
     * Зависит от ширины 3D-зоны (`BASE_SPLIT_3D_FRACTION`), поэтому задаётся
     * из UI, а не константой. Камера ведёт это значение плавно через
     * `currentShiftNdc`, без сброса при смене вкладок панели.
     */
    @Volatile var baseScreenShiftNdc: Float = BASE_SCREEN_SHIFT_NDC

    /**
     * [V44] Живые параметры `HUD & 3D TUNER`: камера, масштаб орбит, свет и
     * скорость движения планет. Рендерер не хранит копий — читает конфиг.
     */
    @Volatile var tuner: HudTunerConfig = HudTunerConfig()

    /** Игровое время текущего кадра для орбитального движения. */
    @Volatile private var frameNowMs: Long = 0L

    /** Последняя применённая обзорная дистанция тюнера. */
    private var lastOverviewDistance: Float = -1f

    /**
     * [V44/V59b] Смещение планеты `БАЗЫ` с учётом тюнера (положительное — влево).
     * Лёгкий добор `BASE_HUD_SHIFT_BIAS_NDC` центрирует сферу в левой свободной
     * зоне между левым световым баром и правой шторкой `HELIOS PRIME`.
     */
    private fun baseShiftNdc(): Float =
        (baseScreenShiftNdc + BASE_HUD_SHIFT_BIAS_NDC + tuner.basePlanetOffsetX * 0.5f)
            .coerceIn(-0.5f, 0.5f)

    /**
     * [V44/V59b] Дистанция камеры `БАЗЫ` в радиусах планеты.
     * Увеличена на ~17% (`BASE_HUD_DISTANCE_MULTIPLIER`) под крупный док и
     * трапецию V59a, чтобы сверху и снизу оставался чистый космос.
     */
    private fun baseOrbitDistance(): Float =
        PLANET_RENDER_RADIUS * tuner.baseCameraDistanceR.coerceIn(1.4f, 6f) *
            BASE_HUD_DISTANCE_MULTIPLIER *
            tuner.basePlanetScale.coerceIn(0.4f, 2.5f)

    /**
     * [V42] Единый контроллер камеры: цель (`CameraGoal`) и плавная поза.
     *
     * Рендерер больше не смешивает `snapToBase` + `clearFocus` + `panelShift`
     * вручную: переход `СИСТЕМА <-> БАЗА` ведёт один прогресс `baseBlend`, а
     * наклон на `БАЗЕ` берётся из того же контроллера.
     */
    private val cameraController = SystemCameraController(
        scene = object : CameraScene {
            override fun planetCenter(planetId: String): CameraVec {
                val idx = scene.planets.indexOfFirst { it.id == planetId }
                val pos = planetPositionsBuf.getOrNull(idx) ?: return CameraVec.ZERO
                return CameraVec(pos[0], pos[1], pos[2])
            }

            override fun planetRadius(planetId: String): Float = PLANET_RENDER_RADIUS

            /** Мировой центр флота: летящего по миссии или патрульного. */
            override fun fleetPosition(fleetId: String): CameraVec? {
                val missionIdx = scene.missions.indexOfFirst { it.missionId == fleetId }
                val missionPos = missionPosesBuf.getOrNull(missionIdx)
                if (missionIdx >= 0 && missionPos != null) {
                    return CameraVec(missionPos.pos[0], missionPos.pos[1], missionPos.pos[2])
                }
                val planetIdx = scene.stationedFleetPlanets.indexOfFirst { it.id == fleetId }
                val fleetPos = stationedPosesBuf.getOrNull(planetIdx)
                if (planetIdx >= 0 && fleetPos != null) {
                    return CameraVec(fleetPos.pos[0], fleetPos.pos[1], fleetPos.pos[2])
                }
                return null
            }

            override fun overviewDistance(): Float = OVERVIEW_DISTANCE * tuner.systemCameraDistance
        },
    )

    // [T1] Управляемый цикл отрисовки: пока камера движется (жест, фокус,
    // догон зума, инерция), GLSurfaceView держит высокий FPS, затем спокойный.
    @Volatile private var activeUntilMs: Long = 0L

    /** Продлевает окно активной отрисовки на [ACTIVE_TAIL_MS] после жеста или перехода. */
    fun markActive() {
        activeUntilMs = android.os.SystemClock.uptimeMillis() + ACTIVE_TAIL_MS
    }

    fun isCameraActive(nowMs: Long = android.os.SystemClock.uptimeMillis()): Boolean =
        nowMs < activeUntilMs

    private var width: Int = 1
    private var height: Int = 1
    @Volatile var isReleased: Boolean = false

    private val viewMatrix = FloatArray(16)

    /** [V43-final] «Геройский» свет БАЗЫ в мировых координатах (базис камеры). */
    private val heroLightDir = floatArrayOf(0f, 0.55f, 0.84f)
    private val projMatrix = FloatArray(16)
    private val vpMatrix = FloatArray(16)
    private val modelMatrix = FloatArray(16)
    private val tmp = FloatArray(4)

    // [V24-02] Горячий путь `onDrawFrame` не создаёт ни одного FloatArray на
    // кадр: матрицы, буферы и позы переиспользуются между кадрами. Кадровые
    // аллокации в десятки массивов на планете/корабле давали заметный разброс
    // FPS на карте системы.
    private val starMvp = FloatArray(16)
    private val planetMvp = FloatArray(16)
    private val planetModel = FloatArray(16)
    private val atmosphereModel = FloatArray(16)
    private val atmosphereMvp = FloatArray(16)
    private val anomalyMvp = FloatArray(16)
    private val shipModel = FloatArray(16)
    private val shipMvp = FloatArray(16)
    private val beamModel = FloatArray(16)
    private val beamMvp = FloatArray(16)
    private val ringModel = FloatArray(16)
    private val ringMvp = FloatArray(16)
    private val ringTmp = FloatArray(16)
    private val glowRight = FloatArray(3)
    private val glowUp = FloatArray(3)
    private val glowCenter = FloatArray(3)
    private val viewportBuf = IntArray(4)
    private val planetPositionsBuf = ArrayList<FloatArray>(8)
    private val missionPosesBuf = ArrayList<ShipPose?>(8)
    private val stationedPosesBuf = ArrayList<ShipPose?>(8)
    private val nozzleWorld = FloatArray(EngineGlowCatalog.MAX_NOZZLES * 3)
    private val beamStart = FloatArray(3)
    private val beamEnd = FloatArray(3)
    // [V26-01] Пул фракционных варп-эффектов: фиксированные слоты, без
    // аллокаций матриц/буферов внутри `onDrawFrame`.
    private val warpSlots = Array(WARP_MAX_EFFECTS) { WarpSlot() }
    private val warpAxisX = FloatArray(3)
    private val warpAxisY = FloatArray(3)
    private val planetTexturesById = HashMap<String, Pair<Long, PlanetTextures>>()
    @Volatile var renderedFrames: Long = 0L
        private set

    /**
     * [V24-07] Планета под точкой тапа (px) с комфортным запасом по экранному
     * радиусу диска. Читает только опубликованный кадр, поэтому попадание
     * совпадает с последним нарисованным кадром.
     */
    fun findPlanetAtTap(x: Float, y: Float, comfortPx: Float): Planet? {
        val proj = projection ?: return null
        val snap = proj.snapshot()
        val planets = scene.planets
        var best: Planet? = null
        var bestScore = Float.MAX_VALUE
        planets.forEachIndexed { index, planet ->
            val base = index * 3
            if (base + 2 >= snap.size || snap[base + 2] <= 0.5f) return@forEachIndexed
            val radius = maxOf(proj.radiusPx(index), comfortPx)
            val dx = x - snap[base]
            val dy = y - snap[base + 1]
            val dist = sqrt(dx * dx + dy * dy)
            if (dist <= radius) {
                val score = dist / radius
                if (score < bestScore) {
                    bestScore = score
                    best = planet
                }
            }
        }
        return best
    }

    /** [V24-02] Текстуры планеты кэшируются по id: каталог не строится каждый кадр. */
    private fun texturesFor(planet: Planet): PlanetTextures {
        val signature = (planet.biome.ordinal.toLong() shl 40) xor
            ((planet.capitalFaction?.ordinal ?: -1).toLong() shl 32) xor
            (if (planet.ownerId != null) 1L else 0L)
        val cached = planetTexturesById[planet.id]
        if (cached != null && cached.first == signature) return cached.second
        val fresh = PlanetTextureCatalog.forPlanet(planet)
        planetTexturesById[planet.id] = signature to fresh
        return fresh
    }

    /** [V40-01] Касание сферы ставит автоповорот на паузу до отпускания пальца. */
    fun setTouchActive(active: Boolean) {
        if (touchActive == active) return
        touchActive = active
        markActive()
    }

    /** [V55] Активен ли планетарный режим (своя БАЗА или чужая/нейтральная планета). */
    fun isPlanetaryMode(): Boolean =
        cameraController.pose.baseBlend > 0.001f || basePlanetId != null

    fun applyDrag(dx: Float, dy: Float) {
        markActive()
        // [V55] Планетарный просмотр: вертикальный свайп (`dy`) полностью
        // игнорируется; горизонтальный свайп (`dx`) крутит ТОЛЬКО непрерывный
        // `basePlanetYawDeg` строго вокруг вертикальной оси Y `(0, 1, 0)`.
        if (isPlanetaryMode()) {
            basePlanetYawDeg += dx * BASE_PLANET_YAW_DEG_PER_PX
            return
        }
        // [V43-final] СИСТЕМА: свайп не двигает камеру вообще. Центр жёстко
        // на звезде, `yaw`/`pitch = 43°` заморожены, масштаб — только pinch.
    }

    fun fling(vx: Float, vy: Float) {
        // [V43] Инерции нет: после отпускания камера стоит там, где её оставили.
        markActive()
    }

    /** Гасит инерцию камеры, чтобы после pinch-жеста вид не уезжал. */
    fun stopMomentum() = Unit

    fun applyZoom(scaleFactor: Float) {
        markActive()
        val onBase = cameraController.pose.baseBlend > 0.001f || basePlanetId != null
        if (!onBase) cameraController.forgetSavedZoom()
        // Масштаб меняет только желаемую дистанцию; фактическая дистанция
        // догоняет её плавно в кадре, поэтому камера не «откатывается».
        cameraController.onZoom(scaleFactor, onBase = onBase)
    }

    /**
     * [V25-01] Вход на свою колонию: камера из системы плавно подлетает к той же
     * 3D-сфере планеты (450–550 мс, `cubicOut`). `null` — плавный возврат
     * в обзор системы (~320 мс).
     */
    fun setBasePlanet(planetId: String?) {
        markActive()
        if (planetId != null) {
            if (planetId == basePlanetId &&
                (pendingBaseSnap || cameraController.pose.baseBlend >= 0.999f || cameraController.isTransitioning)
            ) return
            if (cameraController.pose.baseBlend <= 0.001f) cameraController.saveZoom()
            // [A1/V48] Угол спина сбрасывается только при реальном входе на
            // планету (другая планета или выход из СИСТЕМЫ). Повторный вызов с
            // той же планетой и рекомпозиции вкладок не откатывают поворот.
            val previousBasePlanetId = basePlanetId
            val switchingOnBase = previousBasePlanetId != null && previousBasePlanetId != planetId &&
                cameraController.pose.baseBlend > 0.5f && !baseExiting
            val enteringBase = basePlanetId != planetId ||
                cameraController.pose.baseBlend <= 0.001f || baseExiting
            if (switchingOnBase) baseSwitchFromYawDeg = basePlanetYawDeg
            basePlanetId = planetId
            baseExiting = false
            baseSwitchFromPlanetId = if (switchingOnBase) previousBasePlanetId else null
            if (enteringBase) {
                basePlanetYawDeg = 0f
                spinOwnerPlanetId = planetId
            }
            // [V43] Наклон сразу в коридор ±22°, дистанция — в кадр колонии.
            cameraController.prepareBasePitch()
            cameraController.zoomTo(baseOrbitDistance())
            startBaseAnim(1f, BASE_APPROACH_MS)
        } else if (basePlanetId != null && !baseExiting) {
            baseExiting = true
            cameraController.restoreSavedZoom(OVERVIEW_DISTANCE * tuner.systemCameraDistance)
            startBaseAnim(0f, BASE_EXIT_MS)
        }
    }

    /**
     * [V27-01] Мгновенный вход на БАЗУ: камера сразу ставится в целевой кадр
     * колонии (дистанция, сдвиг под правую панель, наклон), без 500-мс подлёта.
     * Нужен при входе из ГАЛАКТИКИ/ИМПЕРИИ, где сцена системы ещё не была
     * показана и первый кадр иначе давал мелкую смещённую планету.
     */
    fun snapToBase(planetId: String?) {
        markActive()
        if (planetId == null) return
        val enteringBase = basePlanetId != planetId ||
            cameraController.pose.baseBlend <= 0.001f || baseExiting
        basePlanetId = planetId
        pendingBaseSnap = true
        baseExiting = false
        baseSwitchFromPlanetId = null
        // [A1/V48] Спин начинается с нуля только при новом входе на планету;
        // повторная посадка на ту же открытую планету сохраняет угол.
        if (enteringBase) {
            basePlanetYawDeg = 0f
            spinOwnerPlanetId = planetId
        }
        // [V43] Мгновенная посадка тоже входит в коридор ±22°.
        cameraController.prepareBasePitch()
        cameraController.zoomTo(baseOrbitDistance())
        // [V38-03] Мгновенная посадка отменяет все прежние цели камеры:
        // старая цель фокуса или отлёт больше не тянут кадр в сторону.
        cameraFocus = null
        focusPlanetId = null
        pullBackPlanetId = null
    }

    /** [V43-final] Сглаженный `t` для смешивания света (`smoothstep(0,1,t)`). */
    private fun smoothstep01(t: Float): Float {
        val x = t.coerceIn(0f, 1f)
        return x * x * (3f - 2f * x)
    }

    private fun startBaseAnim(to: Float, durationMs: Long) {
        // [V43] Переход ведёт `SystemCameraController`: поза замораживается на
        // текущем кадре и плавно идёт к новой цели без промежуточных скачков.
        val panelFraction = (abs(baseShiftNdc()) / 0.9f).coerceIn(0.2f, 0.5f)
        if (to >= 0.5f && basePlanetId != null) {
            cameraController.setGoal(
                CameraGoal.BasePlanet(basePlanetId!!, panelFraction),
                durationMs,
            )
        } else {
            cameraController.setGoal(CameraGoal.Overview, durationMs)
        }
        markActive()
    }

    /**
     * [V24-01] Мгновенный сброс камеры в обзор системы при смене системы.
     * Рендерер и его GL-контекст при этом не пересоздаются.
     */
    fun resetToOverview(pendingBasePlanetId: String? = null) {
        markActive()
        cameraFocus = null
        focusPlanetId = null
        pullBackPlanetId = null
        val keepSpin = pendingBasePlanetId != null &&
            pendingBasePlanetId == spinOwnerPlanetId &&
            cameraController.pose.baseBlend >= 0.5f
        basePlanetId = null
        baseExiting = false
        baseSwitchFromPlanetId = null
        if (!keepSpin) {
            basePlanetYawDeg = 0f
            spinOwnerPlanetId = null
        }
        // [V43] Новая система начинается с чистого обзора контроллера:
        // без остатков `yaw`, `pitch`, дистанции и точки взгляда.
        cameraController.resetOverview()
        // [V26-03] Вход на БАЗУ может прийти в одном кадре со сменой системы:
        // сброс обзора не должен «съесть» уже запрошенный зум к колонии.
        if (pendingBasePlanetId != null) {
            basePlanetId = pendingBasePlanetId
            spinOwnerPlanetId = pendingBasePlanetId
            cameraController.zoomTo(baseOrbitDistance())
            startBaseAnim(1f, BASE_APPROACH_MS)
        }
    }

    /**
     * [V20-07] Возврат с планеты в обзор системы.
     *
     * Камера стартует у поверхности и плавно уходит на обзорную дистанцию —
     * обратная сторона подлёта к планете. Фокус снимается сразу, чтобы
     * `settling` держал высокий FPS до конца отлёта.
     */
    fun beginPullBack(planetId: String? = null) {
        markActive()
        cameraFocus = null
        focusPlanetId = null
        // [V25-01] Возврат с БАЗЫ уже начат режимом PLANET_BASE: не прыгаем
        // повторно к планете, а просто уходим в обзор системы.
        if (cameraController.pose.baseBlend > 0.001f || basePlanetId != null) {
            pullBackPlanetId = null
            baseSwitchFromPlanetId = null
            baseExiting = true
            // [V27-01] Выход с БАЗЫ идёт одним плавным кадром: базовая
            // примесь гасится, звезда проявляется, дистанция растёт до обзора.
            if (!cameraController.isTransitioning) {
                cameraController.restoreSavedZoom(OVERVIEW_DISTANCE * tuner.systemCameraDistance)
                startBaseAnim(0f, BASE_EXIT_MS)
            }
            return
        }
        // [V23-01] Отлёт начинается у самой планеты, а не у звезды: на первом
        // кадре камера наводится на неё, затем уезжает в обзор системы.
        pullBackPlanetId = planetId
        cameraController.zoomTo(FOCUS_ZOOM_DISTANCE * 1.1f)
        cameraController.setShiftTarget(FOCUS_SCREEN_SHIFT_NDC)
    }

    /** Дистанция камеры для каждого вида фокуса. */
    private fun focusZoomDistance(focus: SystemCameraFocus): Float {
        val base = when (focus) {
            is SystemCameraFocus.PlanetFocus -> FOCUS_ZOOM_DISTANCE
            is SystemCameraFocus.MissionFocus,
            is SystemCameraFocus.StationedFleetFocus -> SHIP_FOCUS_ZOOM_DISTANCE
        }
        // [A4] Предел зума при клике на объект: Солнце не срезается верхним
        // баром, а соседние планеты не врезаются в нижний док.
        val floor = cameraController.overviewDistanceValue() * FOCUS_ZOOM_FLOOR_FACTOR
        return maxOf(base, floor)
    }

    /**
     * Плавно фокусирует и приближает камеру к выбранной планете (аналогично
     * Galaxy on Fire: Alliances). При снятии фокуса камера плавно возвращает
     * исходную обзорную дистанцию, если пользователь не менял зум вручную.
     */
    fun setFocus(planetId: String?) {
        setCameraFocus(planetId?.let(SystemCameraFocus::PlanetFocus))
    }

    /**
     * Плавно фокусирует и приближает камеру к планете, летящему 3D-кораблю или
     * патрульному флоту у планеты с сохранением слежения и бокового сдвига под карточку.
     */
    fun setCameraFocus(focus: SystemCameraFocus?) {
        markActive()
        val previous = cameraFocus
        cameraFocus = focus
        focusPlanetId = (focus as? SystemCameraFocus.PlanetFocus)?.planetId
        // [V25-01] На БАЗЕ дистанцией управляет режим PLANET_BASE: смена
        // системного фокуса не должна откатывать камеру в обзор.
        // [V38-03] Та же защёлка работает для запрошенной мгновенной посадки:
        // снятие фокуса не возвращает обзорную дистанцию перед посадкой.
        if (cameraController.pose.baseBlend > 0.001f || basePlanetId != null || pendingBaseSnap) return
        if (focus != null) {
            if (previous == null) cameraController.saveZoom()
            cameraController.zoomTo(minOf(cameraController.desiredDistance, focusZoomDistance(focus)))
            // [V43] Автодоворот камеры по `yaw` убран: в СИСТЕМЕ yaw заморожен.
        } else if (previous != null) {
            // [A4] Закрытие панели: цель строго в центр звезды `(0, 0, 0)` и
            // зум к дефолту тюнера. Раньше цель оставалась на последней
            // планете, и Солнце уезжало вниз за док.
            cameraController.forgetSavedZoom()
            cameraController.setGoal(CameraGoal.Overview, 1L)
        }
    }

    /**
     * [A4] Жёсткий возврат камеры `СИСТЕМЫ` в обзор: цель `(0, 0, 0)`,
     * дефолтный зум из `HudTunerConfig`, без фокуса и остатков БАЗЫ.
     */
    fun resetSystemView() {
        markActive()
        cameraFocus = null
        focusPlanetId = null
        pullBackPlanetId = null
        basePlanetId = null
        baseExiting = false
        baseSwitchFromPlanetId = null
        cameraController.forgetSavedZoom()
        cameraController.resetOverview()
    }

    override fun onSurfaceCreated(gl: javax.microedition.khronos.opengles.GL10?, config: javax.microedition.khronos.egl.EGLConfig?) {
        GLES30.glClearColor(0.012f, 0.031f, 0.071f, 1f)
        GLES30.glEnable(GLES30.GL_DEPTH_TEST)
        GLES30.glDepthFunc(GLES30.GL_LEQUAL)
        GLES30.glEnable(GLES30.GL_BLEND)
        GLES30.glBlendFunc(GLES30.GL_SRC_ALPHA, GLES30.GL_ONE_MINUS_SRC_ALPHA)
        isReleased = false
        GLES30.glDisable(GLES30.GL_CULL_FACE)
        meshCache.clear()
        textureProvider.clear()
        programs = Programs()
    }

    override fun onSurfaceChanged(gl: javax.microedition.khronos.opengles.GL10?, w: Int, h: Int) {
        isReleased = false
        width = w
        height = h
        GLES30.glViewport(0, 0, w, h)
        // zNear 0.30 меньше FOCUS_ZOOM_DISTANCE - PLANET_RENDER_RADIUS, поэтому
        // сфера в фокусе не срезается ближней плоскостью.
        Matrix.perspectiveM(projMatrix, 0, 45f, w.toFloat() / h.toFloat(), 0.30f, 60f)
    }

    override fun onDrawFrame(gl: javax.microedition.khronos.opengles.GL10?) {
        if (isReleased) {
            isReleased = false
        }
        // Восстанавливаем GL-состояние при необходимости, но не каждый кадр.
        if (programs == null) {
            val now = System.currentTimeMillis()
            if (now - lastGlRecreateMs > 500L) {
                lastGlRecreateMs = now
                try {
                    onSurfaceCreated(gl, null)
                } catch (t: Throwable) {
                    DevLog.error("StarSystemRenderer", "GL recreate failed: ${t.message}")
                }
            }
            return
        }
        val viewport = viewportBuf
        GLES30.glGetIntegerv(GLES30.GL_VIEWPORT, viewport, 0)
        if (viewport[2] > 0 && viewport[3] > 0 && (viewport[2] != width || viewport[3] != height)) {
            onSurfaceChanged(gl, viewport[2], viewport[3])
        }
        GLES30.glViewport(0, 0, width.coerceAtLeast(1), height.coerceAtLeast(1))
        GLES30.glActiveTexture(GLES30.GL_TEXTURE0)
        GLES30.glEnable(GLES30.GL_DEPTH_TEST)
        GLES30.glDepthFunc(GLES30.GL_LEQUAL)
        GLES30.glDepthMask(true)
        GLES30.glDisable(GLES30.GL_CULL_FACE)
        GLES30.glEnable(GLES30.GL_BLEND)
        GLES30.glBlendFunc(GLES30.GL_SRC_ALPHA, GLES30.GL_ONE_MINUS_SRC_ALPHA)

        textureProvider.syncOtaGeneration()

        val progs = programs ?: return
        val spaceBgProgram = progs.spaceBg
        val starProgram = progs.star
        val planetProgram = progs.planet
        val atmosphereProgram = progs.atmosphere
        val ringProgram = progs.ring
        val shipProgram = progs.ship

        GLES30.glClear(GLES30.GL_COLOR_BUFFER_BIT or GLES30.GL_DEPTH_BUFFER_BIT)

        // Непрерывное игровое время для плавного движения флотов, аномалий и осевого вращения.
        val nowMs = scene.continuousNow()
        // Кадро-независимое сглаживание: одинаково плавно на 30/60/120 Гц.
        val frameNanos = System.nanoTime()
        val dtSec = if (lastFrameNanos == 0L) {
            0.016f
        } else {
            ((frameNanos - lastFrameNanos) / 1_000_000_000.0).toFloat().coerceIn(0.001f, 0.1f)
        }
        lastFrameNanos = frameNanos

        val now = nowMs
        // [V44] Тюнер пишется в камеру каждый кадр: ползунок меняет наклон
        // обзора, дистанцию и масштаб орбит мгновенно.
        frameNowMs = now
        cameraController.baseDistanceFactor = tuner.baseCameraDistanceR
        cameraController.overviewPitchDeg = tuner.systemCameraPitchDeg
        cameraController.overviewDistanceOverride =
            OVERVIEW_DISTANCE * tuner.systemCameraDistance
        // [V44d] Широкие пределы зума: ближний никогда не больше дальнего.
        val minZoom = tuner.systemCameraMinZoom.coerceIn(0.4f, 10f)
        cameraController.minDistance = minZoom
        cameraController.maxDistance =
            tuner.systemCameraMaxZoom.coerceIn(4f, 60f).coerceAtLeast(minZoom + 0.01f)
        // Живые изменения дистанции и наклона обзора без перезапуска экрана.
        val tunedOverviewDistance = OVERVIEW_DISTANCE * tuner.systemCameraDistance
        if (abs(lastOverviewDistance - tunedOverviewDistance) > 1e-4f) {
            lastOverviewDistance = tunedOverviewDistance
            if (basePlanetId == null) cameraController.zoomTo(tunedOverviewDistance)
        }
        cameraController.applyOverviewPitch()
        // [V40-01] Переход паузы автоповорота фиксирует фазу вращения: после
        // возобновления планеты продолжают вращение без рывка.
        // [V42] На `БАЗЕ` автоповорот полностью выключен: планета стоит смирно
        // и крутится только от пальца, маркеры слотов не уезжают за горизонт.
        val spinShouldRun = autoRotate && !touchActive && cameraController.pose.baseBlend < 0.5f
        if (spinShouldRun != spinActive) {
            val nowSec = simulationSeconds(now)
            if (spinShouldRun) {
                spinPhaseOffsetSeconds = spinFreezeSeconds - nowSec
            } else {
                spinFreezeSeconds = nowSec + spinPhaseOffsetSeconds
            }
            spinActive = spinShouldRun
        }
        val planets = scene.planets
        // [V24-15] Индексы проекции обязаны совпадать с индексами Compose-слоя:
        // список аномалий уже отфильтрован по активному времени в `StarSystem3DView`,
        // второй фильтр здесь сдвигал индексы и рассинхронивал 2D-метки с 3D.
        val anomalies = scene.anomalies
        val missions = scene.missions
        val stationedPlanets = scene.stationedFleetPlanets
        val currentAccent = accent

        val planetPositions = planetPositionsBuf
        planetPositions.clear()
        planets.forEachIndexed { index, planet ->
            while (planetPositions.size <= index) planetPositions.add(FloatArray(3))
            planetWorldPosInto(planet, index, now, planetPositions[index])
        }

        val baseIdx = basePlanetId?.let { id -> planets.indexOfFirst { it.id == id } } ?: -1
        // [V26-03] Страховка перехода: цель БАЗЫ есть, но анимация не идёт.
        // Это бывает при входе из ГАЛАКТИКИ/ИМПЕРИИ, когда сброс обзора и
        // запрос зума приходят в одном кадре. Зум взводится заново.
        if (basePlanetId != null && !cameraController.isTransitioning &&
            cameraController.pose.baseBlend < 0.999f && !baseExiting && !pendingBaseSnap
        ) {
            cameraController.zoomTo(baseOrbitDistance())
            startBaseAnim(1f, BASE_APPROACH_MS)
        }
        // [V27-01] Мгновенная посадка на колонию: все параметры кадра ставятся
        // до расчёта матриц, поэтому первый же нарисованный кадр совпадает с
        // целевым (нет мелкой/смещённой планеты и пустого кадра).
        if (pendingBaseSnap) {
            pendingBaseSnap = false
            if (baseIdx >= 0) {
                val panelFraction = (abs(baseShiftNdc()) / 0.9f).coerceIn(0.2f, 0.5f)
                cameraController.snapTo(
                    CameraGoal.BasePlanet(basePlanetId ?: "", panelFraction),
                )
                cameraController.setShiftTarget(baseShiftNdc())
            }
        }
        // [V25-01] DEV-косметика: на БАЗЕ разрешена подмена модели колонии.
        val basePlanet = if (baseIdx >= 0) {
            if (basePinsVisible) {
                scene.basePlanetOverride?.takeIf { it.id == planets[baseIdx].id } ?: planets[baseIdx]
            } else {
                planets[baseIdx]
            }
        } else {
            null
        }
        // [V55] Чистая вертикальная матрица планеты (`axialTiltDeg = 0f`, `roll = 0f`):
        // вращение строго вокруг вертикальной оси Y `(0, 1, 0)`.
        Matrix.setIdentityM(basePlanetRot, 0)
        if (baseIdx >= 0) {
            Matrix.rotateM(basePlanetRot, 0, basePlanetYawDeg, 0f, 1f, 0f)
        }

        // [V39-01] Точку старта возврата фиксируем ДО расчёта поз: иначе
        // первый кадр `RETURNING` считался от центра планеты, и флот прыгал.
        captureReturnStarts(missions)
        val missionPoses = missionPosesBuf
        missionPoses.clear()
        missions.forEach { mission ->
            missionPoses += computeMissionPose(mission, planets, planetPositions, anomalies, now)
        }
        rememberMissionPoses(missions, missionPoses)
        // [V26-01] Взвод варп-вспышек в реальных 3D-точках старта и прибытия.
        updateWarpEffects(now, missions, missionPoses)

        val stationedPoses = stationedPosesBuf
        stationedPoses.clear()
        stationedPlanets.forEach { planet ->
            val pIdx = planets.indexOfFirst { it.id == planet.id }
            val pPos = planetPositions.getOrNull(pIdx)
            stationedPoses += if (pPos != null) {
                computeStationedPose(planet, pPos, now, currentAccent)
            } else {
                null
            }
        }

        // [V43] Возврат с базы: первый кадр смотрит на планету, с которой
        // начался отлёт, чтобы не показать крупный план звезды. Точку взгляда
        // ставит контроллер, полей рендерера больше нет.
        pullBackPlanetId?.let { id ->
            val idx = planets.indexOfFirst { it.id == id }
            if (idx >= 0) {
                cameraController.snapTarget(
                    CameraVec(
                        planetPositions[idx][0],
                        planetPositions[idx][1],
                        planetPositions[idx][2],
                    ),
                )
            }
            pullBackPlanetId = null
        }

        val activeFocus = cameraFocus
        val focusResolution = if (baseIdx >= 0) {
            // [V25-01] На БАЗЕ камера жёстко ведёт выбранную планету в её
            // актуальных мировых координатах: сфера не уплывает из-под пальца.
            Triple(planetPositions[baseIdx], baseShiftNdc(), 16f)
        } else when (activeFocus) {
            is SystemCameraFocus.PlanetFocus -> {
                val idx = planets.indexOfFirst { it.id == activeFocus.planetId }
                if (idx >= 0) Triple(planetPositions[idx], FOCUS_SCREEN_SHIFT_NDC, 9f) else null
            }
            is SystemCameraFocus.MissionFocus -> {
                val idx = missions.indexOfFirst { it.missionId == activeFocus.missionId }
                val pose = missionPoses.getOrNull(idx)
                if (pose != null) Triple(pose.pos, SHIP_FOCUS_SCREEN_SHIFT_NDC, 11f) else null
            }
            is SystemCameraFocus.StationedFleetFocus -> {
                val idx = stationedPlanets.indexOfFirst { it.id == activeFocus.planetId }
                val pose = stationedPoses.getOrNull(idx)
                if (pose != null) Triple(pose.pos, SHIP_FOCUS_SCREEN_SHIFT_NDC, 11f) else null
            }
            null -> null
        }
        val focusPos = focusResolution?.first ?: floatArrayOf(0f, 0f, 0f)
        val hasFocusTarget = focusResolution != null
        val targetShiftNdc = focusResolution?.second ?: FOCUS_SCREEN_SHIFT_NDC
        // Фокус ведёт камеру за планетой или 3D-кораблём, свободный обзор
        // остаётся там, куда его поставил палец.
        val targetRate = focusResolution?.third ?: 5f
        // [V39-04] Фокус на планете: target берётся из позиции ЭТОГО кадра без
        // отстающего догоняния, поэтому сфера не дёргается.
        val hardPlanetFocus = hasFocusTarget && baseIdx < 0 &&
            activeFocus is SystemCameraFocus.PlanetFocus
        // [V43] Цель слежения и сдвиг отдаются контроллеру: он сам ведёт
        // догон, зум и точку взгляда. Панорама без цели не откатывается.
        if (hasFocusTarget) {
            cameraController.setFollowTarget(
                CameraVec(focusPos[0], focusPos[1], focusPos[2]),
                targetRate,
                hardPlanetFocus,
            )
        } else {
            cameraController.setFollowTarget(null)
        }
        cameraController.setShiftTarget(
            when {
                baseIdx >= 0 -> baseShiftNdc() * cameraController.pose.baseBlend
                hasFocusTarget -> targetShiftNdc
                else -> 0f
            },
        )

        // [V43] Автодоворот на флот убран: в СИСТЕМЕ yaw и pitch заморожены.

        val aspect = width.coerceAtLeast(1).toFloat() / height.coerceAtLeast(1).toFloat()
        // [V43] Единственный шаг камеры: переход _или_ свободное движение.
        // Матрица `setLookAtM` строится строго из `cameraController.pose`.
        cameraController.setAspect(aspect)
        cameraController.step((dtSec * 1000f).toLong().coerceAtLeast(1L))
        if (cameraController.isSettling) markActive()
        val camPose = cameraController.pose
        val baseBlend = camPose.baseBlend
        // [V63c] Перелёт `baseA -> baseB` завершён: старая сфера больше не нужна.
        if (baseSwitchFromPlanetId != null && !cameraController.isTransitioning) {
            baseSwitchFromPlanetId = null
        }
        // Конец выхода с `БАЗЫ`: режим снимается только когда камера уже
        // отлетела, иначе огромная планета вспыхивает по центру кадра.
        if (baseIdx >= 0 && baseBlend <= 0.001f && basePlanetId != null &&
            camPose.distance >= OVERVIEW_DISTANCE * BASE_EXIT_RELEASE_FACTOR
        ) {
            val pendingFocus = cameraFocus
            if (pendingFocus != null) {
                cameraController.zoomTo(
                    minOf(cameraController.desiredDistance, focusZoomDistance(pendingFocus)),
                )
            }
            basePlanetId = null
            baseExiting = false
        }
        // [V25-01] «Шум» системы плавно гаснет на ближнем зуме.
        val systemDetail = 1f - baseBlend
        // [V57] Мгновенное скрытие системных кораблей, варп-билбордов и аномалий
        // в первый же кадр входа на БАЗУ (исключает 1-кадровую вспышку светлых квадратов).
        val hideSystemOverlays = baseIdx >= 0 || pendingBaseSnap || planetaryRequested || baseBlend > 0.001f
        var lookX = camPose.target.x
        var lookY = camPose.target.y
        var lookZ = camPose.target.z
        var eyeX = camPose.position.x
        var eyeY = camPose.position.y
        var eyeZ = camPose.position.z
        // [V57] В планетарном просмотре (`baseBlend -> 1f`) камера плавно
        // выравнивается строго в экваториальной плоскости с нулевым наклоном
        // и нулевым азимутом (`yaw -> 0°`, `pitch -> 0°`, `roll = 0°`, `up = (0, 1, 0)`):
        // матрица вида имеет единичный поворот, ось планеты строго вертикальна
        // (северный полюс на 12 часах на всех 360°), а кольца `Rx(19°)` строго горизонтальны.
        if (baseBlend > 0.001f) {
            val level = smoothstep01(baseBlend)
            val rawYawRad = Math.toRadians(camPose.yawDeg.toDouble())
            val lateral = camPose.shiftNdc * camPose.distance * TAN_HALF_FOV * aspect
            val baseTargetX = camPose.target.x - cos(rawYawRad).toFloat() * lateral
            val baseTargetY = camPose.target.y
            val baseTargetZ = camPose.target.z + sin(rawYawRad).toFloat() * lateral
            val effYawRad = Math.toRadians((camPose.yawDeg * (1f - level)).toDouble())
            val effPitchRad = Math.toRadians((camPose.pitchDeg * (1f - level)).toDouble())
            val sinY = sin(effYawRad).toFloat()
            val cosY = cos(effYawRad).toFloat()
            val cosP = cos(effPitchRad).toFloat()
            val sinP = sin(effPitchRad).toFloat()
            lookX = baseTargetX + cosY * lateral
            lookY = baseTargetY
            lookZ = baseTargetZ - sinY * lateral
            eyeX = lookX + sinY * cosP * camPose.distance
            eyeY = lookY + sinP * camPose.distance
            eyeZ = lookZ + cosY * cosP * camPose.distance
        }
        // [V40-01] Безопасная дистанция до центральной звезды: при фокусе на
        // летящем флоте камера не пролетает сквозь солнце и его корону.
        if (baseBlend < BASE_STAR_FADE_END) {
            val eyeRadial = sqrt(eyeX * eyeX + eyeY * eyeY + eyeZ * eyeZ)
            if (eyeRadial in 1e-4f..STAR_SAFE_CAMERA_RADIUS) {
                val push = STAR_SAFE_CAMERA_RADIUS / eyeRadial
                eyeX *= push
                eyeY *= push
                eyeZ *= push
            }
        }
        Matrix.setLookAtM(viewMatrix, 0, eyeX, eyeY, eyeZ, lookX, lookY, lookZ, 0f, 1f, 0f)
        // [V50] Композиция СИСТЕМЫ поднята на ~3–4% вверх, чтобы нижняя планета
        // не заходила за левое крыло дока. На планетарном зуме сдвиг гаснет.
        projMatrix[9] = -SYSTEM_VIEW_LIFT_NDC * (1f - baseBlend)
        Matrix.multiplyMM(vpMatrix, 0, projMatrix, 0, viewMatrix, 0)
        projMatrix[9] = 0f

        // [V43-final] «Геройский» свет БАЗЫ в базисе камеры: спереди-сверху-слева
        // (`-0.60, 0.45, 0.65`). Переводим в мировые координаты через forward/
        // right/up камеры, поэтому ~68% диска всегда освещено, а тень читается.
        run {
            var fx = lookX - eyeX
            var fy = lookY - eyeY
            var fz = lookZ - eyeZ
            val fl = sqrt(fx * fx + fy * fy + fz * fz).coerceAtLeast(1e-4f)
            fx /= fl; fy /= fl; fz /= fl
            // right = normalize(cross(forward, worldUp)); worldUp = (0, 1, 0).
            var rx = -fz
            var ry = 0f
            var rz = fx
            val rl = sqrt(rx * rx + rz * rz).coerceAtLeast(1e-4f)
            rx /= rl; rz /= rl
            // up = cross(right, forward).
            val ux = ry * fz - rz * fy
            val uy = rz * fx - rx * fz
            val uz = rx * fy - ry * fx
            // [V46] Направление света БАЗЫ в базисе камеры (right, up, toCamera).
            // `forward = normalize(look - eye)` смотрит ОТ камеры к планете,
            // поэтому вектор К камере (`+Z_cam`) равен `-forward`.
            val (basisRight, basisUp, basisForward) = tuner.heroLightBasis()
            val hx = basisRight * rx + basisUp * ux - basisForward * fx
            val hy = basisRight * ry + basisUp * uy - basisForward * fy
            val hz = basisRight * rz + basisUp * uz - basisForward * fz
            val hl = sqrt(hx * hx + hy * hy + hz * hz).coerceAtLeast(1e-4f)
            heroLightDir[0] = hx / hl
            heroLightDir[1] = hy / hl
            heroLightDir[2] = hz / hl
        }

        // [V46] Космический фон со звёздами и мягкой диагональной туманностью:
        // рисуется полноэкранным пассом ДО звезды, орбит и планет без записи глубины.
        run {
            GLES30.glDisable(GLES30.GL_DEPTH_TEST)
            GLES30.glDepthMask(false)
            GLES30.glDisable(GLES30.GL_BLEND)
            GLES30.glDisable(GLES30.GL_CULL_FACE)
            // [A2] На БАЗЕ фон не следует за жестом: только медленный
            // непрерывный дрейф по времени. Свайп по планете больше не
            // дёргает звёзды, а `sin/cos` не дают wrap-скачка.
            val driftSec = now / 1000.0
            val basePx = (sin(driftSec * 0.012) * 0.05).toFloat()
            val basePy = (cos(driftSec * 0.009) * 0.03).toFloat()
            val sysPx = (lookX * 0.015f).coerceIn(-0.4f, 0.4f)
            val sysPy = (lookZ * 0.015f).coerceIn(-0.4f, 0.4f)
            val parX = sysPx * (1f - baseBlend) + basePx * baseBlend
            val parY = sysPy * (1f - baseBlend) + basePy * baseBlend
            val bgZoom = (1f + ((OVERVIEW_DISTANCE - camPose.distance) * 0.014f).coerceIn(-0.18f, 0.24f)) *
                (1f - baseBlend) + 1.08f * baseBlend
            spaceBgProgram.use()
            spaceBgProgram.setVec2("uParallax", parX, parY)
            spaceBgProgram.setFloat("uAspect", aspect.coerceAtLeast(0.5f))
            spaceBgProgram.setFloat("uZoom", bgZoom)
            // [A2] `uTime` без частой обрезки: мерцание звёзд не прыгает
            // каждые 100 секунд.
            spaceBgProgram.setFloat("uTime", (now / 1000.0 % 86_400.0).toFloat())
            meshCache.get(MeshKeys.QUAD).draw()
            GLES30.glEnable(GLES30.GL_DEPTH_TEST)
            GLES30.glDepthMask(true)
            GLES30.glEnable(GLES30.GL_BLEND)
            GLES30.glBlendFunc(GLES30.GL_SRC_ALPHA, GLES30.GL_ONE_MINUS_SRC_ALPHA)
        }

        // [V43-final] Чистый кадр выхода с БАЗЫ: звезда и остальные планеты
        // проявляются только когда камера уже отлетела на обзорную дистанцию.
        // Иначе на первом кадре мелькает огромная звезда/планета.
        val overviewReveal = if (basePlanetId != null) {
            ((camPose.distance - OVERVIEW_DISTANCE * 0.72f) /
                (OVERVIEW_DISTANCE * 0.28f)).coerceIn(0f, 1f)
        } else {
            1f
        }

        // [V26-04] Сфера звезды и её корона полностью скрываются на БАЗЕ:
        // при `baseBlend >= 0.85` альфа равна нулю. Терминатор день/ночь у
        // планеты остаётся живым — он считается от вектора на звезду
        // (`uLightDir = normalize(starPos - planetPos)`), а не от модели звезды.
        val starVisibility = if (baseSnapRequested) {
            0f
        } else {
            ((BASE_STAR_FADE_END - baseBlend) / BASE_STAR_FADE_END).coerceIn(0f, 1f) * overviewReveal
        }
        if (starVisibility > 0.01f) {
            // Star.
            Matrix.setIdentityM(modelMatrix, 0)
            val starRadius = STAR_RENDER_RADIUS * tuner.systemStarScale.coerceIn(0.4f, 2.5f)
            Matrix.scaleM(modelMatrix, 0, starRadius, starRadius, starRadius)
            Matrix.multiplyMM(starMvp, 0, vpMatrix, 0, modelMatrix, 0)
            starProgram.use()
            starProgram.setMat4("uMvp", starMvp)
            starProgram.setMat4("uModel", modelMatrix)
            starProgram.setFloat("uTime", (now % 100000) / 1000f)
            starProgram.setVec3("uCameraPos", eyeX, eyeY, eyeZ)
            starProgram.setFloat("uAlpha", starVisibility)
            meshCache.get(MeshKeys.STAR).draw()

            // Star glow billboard (уменьшенная корона, чтобы не засвечивать треть экрана).
            // GL_BLEND включается явно: иначе аддитивный билборд пишется сплошным
            // квадратом, если предыдущий слой его выключил.
            GLES30.glEnable(GLES30.GL_BLEND)
            GLES30.glDepthMask(false)
            GLES30.glBlendFunc(GLES30.GL_SRC_ALPHA, GLES30.GL_ONE)
            val starMat = materialProvider.star()
            drawGlowBillboard(
                center = floatArrayOf(0f, 0f, 0f),
                size = starMat.glowSize,
                color = starMat.corona,
                intensity = 0.65f * starVisibility,
                falloff = 2.7f,
                viewProj = vpMatrix,
                eyeX = eyeX, eyeY = eyeY, eyeZ = eyeZ,
            )
            GLES30.glDepthMask(true)
            GLES30.glBlendFunc(GLES30.GL_SRC_ALPHA, GLES30.GL_ONE_MINUS_SRC_ALPHA)
        }

        // --- Непрозрачные сферы планет ---------------------------------------
        // Жёсткий сброс GL-состояния: без него бленд предыдущих слоёв делал
        // сферы полупрозрачными, а глубина не отсекала линии орбит по диску.
        GLES30.glDisable(GLES30.GL_BLEND)
        GLES30.glEnable(GLES30.GL_DEPTH_TEST)
        GLES30.glDepthFunc(GLES30.GL_LEQUAL)
        GLES30.glDepthMask(true)
        GLES30.glEnable(GLES30.GL_CULL_FACE)
        GLES30.glCullFace(GLES30.GL_BACK)
        GLES30.glFrontFace(GLES30.GL_CCW)
        // Planets: static positions on orbit rings.
        planets.forEachIndexed { index, planet ->
            // [V63c] При плавном перелёте `baseA -> baseB` в одной системе
            // старая планета остаётся видимой до конца перехода: иначе первый
            // кадры показывали пустой космос, пока камера летит к новой колонии.
            val switchingFrom = index != baseIdx && baseSwitchFromPlanetId != null &&
                baseSwitchFromPlanetId == planet.id && cameraController.isTransitioning
            // [V25-01] На ближнем зуме остальные планеты уже вне кадра:
            // их не рисуем, чтобы оставить чистый космос.
            if (index != baseIdx && !switchingFrom && (baseBlend > 0.7f || overviewReveal < 0.5f)) return@forEachIndexed
            val baseStyled = index == baseIdx || switchingFrom
            // [V25-01] На БАЗЕ выбранная планета может идти с DEV-косметикой.
            val renderPlanet = if (index == baseIdx && basePlanet != null) basePlanet else planet
            val pos = planetPositions[index]
            val px = pos[0]
            val py = pos[1]
            val pz = pos[2]

            // Planet sphere.
            // Fixed axial tilt (15-23 deg) + own spin: orbital motion (px/py/pz
            // above) stays independent from the planet's rotation around its poles.
            // [V40-01] Пауза автоповорота: на БАЗЕ с выбранным слотом или под
            // пальцем сфера стоит, пины построек не уходят за горизонт.
            val spinSeconds = if (spinActive) simulationSeconds(now) + spinPhaseOffsetSeconds else spinFreezeSeconds
            val spinDeg = (spinSeconds * 4.5 % 360.0).toFloat()
            val tiltDeg = 15f + ((renderPlanet.id.hashCode() and 0x7fffffff) % 9)
            Matrix.setIdentityM(modelMatrix, 0)
            Matrix.translateM(modelMatrix, 0, px, py, pz)
            if (baseStyled) {
                // [V55] Планетарный просмотр (БАЗА и чужие/нейтральные планеты):
                // строго вертикальная ось (`axialTiltDeg = 0f`, `roll = 0f`),
                // вращение только вокруг вертикальной оси Y `(0, 1, 0)`.
                val baseYaw = if (index == baseIdx) basePlanetYawDeg else baseSwitchFromYawDeg
                Matrix.rotateM(modelMatrix, 0, baseYaw, 0f, 1f, 0f)
            } else {
                Matrix.rotateM(modelMatrix, 0, tiltDeg, 1f, 0f, 0f)
                Matrix.rotateM(modelMatrix, 0, spinDeg, 0f, 1f, 0f)
            }
            // [V44] Крупные планеты: радиус из тюнера. На `БАЗЕ` масштаб
            // плавно возвращается к `1`, пока камера летит к планете.
            val planetRadius = planetRenderRadius(baseStyled, baseBlend)
            Matrix.scaleM(modelMatrix, 0, planetRadius, planetRadius, planetRadius)
            Matrix.multiplyMM(planetMvp, 0, vpMatrix, 0, modelMatrix, 0)
            planetProgram.use()
            planetProgram.setMat4("uMvp", planetMvp)
            planetProgram.setMat4("uModel", modelMatrix)
            planetProgram.setInt("uBiome", SceneLayout.biomeIndex(renderPlanet.biome))
            planetProgram.setFloat("uTime", (now % 100000) / 1000f)
            planetProgram.setFloat("uSeed", (renderPlanet.id.hashCode() and 0xffff).toFloat() / 65535f * 10f)
            // Свет звезды: L — единичный вектор ОТ планеты К звезде (в центр
            // системы). Раньше здесь стоял фиксированный наклон, и дневная
            // сторона оказывалась отвёрнутой от звезды.
            val ln = sqrt(px * px + py * py + pz * pz).coerceAtLeast(1e-3f)
            planetProgram.setVec3("uLightDir", -px / ln, -py / ln, -pz / ln)
            // [V43-final] На БАЗЕ свет плавно уходит в «геройский» по `baseBlend`.
            val planetBaseBlend = if (baseStyled) baseBlend else 0f
            planetProgram.setVec3("uLightDirBase", heroLightDir[0], heroLightDir[1], heroLightDir[2])
            planetProgram.setFloat("uBaseBlend", planetBaseBlend)
            planetProgram.setVec3("uCameraPos", eyeX, eyeY, eyeZ)
            planetProgram.setVec3("uAtmosphere", currentAccent.r, currentAccent.g, currentAccent.b)
            val textures = texturesFor(renderPlanet)
            val dayMap = textureProvider.texture(textures.dayMap)
            val emissiveMap = textures.emissiveMap?.let(textureProvider::texture)
            val specularMap = textures.specularMap?.let(textureProvider::texture)
            planetProgram.setInt("uHasTexture", if (dayMap != null) 1 else 0)
            planetProgram.setInt("uHasEmissive", if (emissiveMap != null) 1 else 0)
            planetProgram.setInt("uHasSpecular", if (specularMap != null) 1 else 0)
            // [V25-01] На БАЗЕ уважаем ручной пресет свечения из настроек.
            val baseEmissive = if (baseStyled) PlanetLightSettings.emissive else 1f
            planetProgram.setFloat("uEmissiveStrength", textures.emissiveStrength * baseEmissive)
            // [V44] Ambient из тюнера: `0.14` по умолчанию, теневая треть читается.
            planetProgram.setFloat("uAmbient", tuner.baseAmbient)
            if (dayMap != null) {
                planetProgram.setInt("uDayMap", 0)
                dayMap.bind(0)
            }
            if (emissiveMap != null) {
                planetProgram.setInt("uEmissiveMap", 1)
                emissiveMap.bind(1)
            }
            if (specularMap != null) {
                planetProgram.setInt("uSpecularMap", 2)
                specularMap.bind(2)
            }
            meshCache.get(MeshKeys.PLANET).draw()

            // [V25-01] Поверхностные площадки и ПВО выбранной планеты —
            // той же моделью сферы, без отдельного GLSurfaceView.
            if (index == baseIdx && basePlanet != null && basePinsVisible && baseBlend > 0.1f) {
                System.arraycopy(modelMatrix, 0, focusedPlanetModel, 0, 16)
                // [V43-final] Постройки освещены тем же смешанным светом, что
                // и сфера: на БАЗЕ терминатор идёт одинаково по всей сцене.
                val heroMix = smoothstep01(baseBlend)
                val mixX = (-px / ln) + (heroLightDir[0] - (-px / ln)) * heroMix
                val mixY = (-py / ln) + (heroLightDir[1] - (-py / ln)) * heroMix
                val mixZ = (-pz / ln) + (heroLightDir[2] - (-pz / ln)) * heroMix
                val mixLen = sqrt(mixX * mixX + mixY * mixY + mixZ * mixZ).coerceAtLeast(1e-4f)
                drawFocusedPlanetSurface(
                    shipProgram = shipProgram,
                    planet = basePlanet,
                    planetModel = focusedPlanetModel,
                    lightX = mixX / mixLen,
                    lightY = mixY / mixLen,
                    lightZ = mixZ / mixLen,
                    eyeX = eyeX, eyeY = eyeY, eyeZ = eyeZ,
                    alpha = ((baseBlend - 0.1f) / 0.9f).coerceIn(0f, 1f),
                )
                GLES30.glDisable(GLES30.GL_BLEND)
            }
        }
        GLES30.glDisable(GLES30.GL_CULL_FACE)

        // --- Полупрозрачные слои после непрозрачных сфер ----------------------
        // Ось вращения и атмосфера читают глубину, но не пишут её: сфера планеты
        // честно перекрывает всё, что за ней.
        planets.forEachIndexed { index, planet ->
            val switchingFrom = index != baseIdx && baseSwitchFromPlanetId != null &&
                baseSwitchFromPlanetId == planet.id && cameraController.isTransitioning
            if (index != baseIdx && !switchingFrom && (baseBlend > 0.7f || overviewReveal < 0.5f)) return@forEachIndexed
            val baseStyled = index == baseIdx || switchingFrom
            val pos = planetPositions[index]
            val px = pos[0]
            val py = pos[1]
            val pz = pos[2]
            val tiltDeg = 15f + ((planet.id.hashCode() and 0x7fffffff) % 9)

            // Visible rotation axis (tilted 15-23 deg) so spin reads separately from orbit.
            // [V25-01] На ближнем зуме ось убирается: остаётся чистая сфера.
            val axisBlend = if (baseStyled) 1f - baseBlend else systemDetail
            val tiltRad = Math.toRadians(tiltDeg.toDouble())
            val axisY = kotlin.math.cos(tiltRad).toFloat()
            val axisZ = kotlin.math.sin(tiltRad).toFloat()
            val pole = planetRenderRadius(baseStyled, baseBlend) * 1.45f
            val axisStart = floatArrayOf(px, py + axisY * pole, pz + axisZ * pole)
            val axisEnd = floatArrayOf(px, py - axisY * pole, pz - axisZ * pole)
            GLES30.glEnable(GLES30.GL_BLEND)
            GLES30.glBlendFunc(GLES30.GL_SRC_ALPHA, GLES30.GL_ONE)
            if (axisBlend > 0.01f) {
                drawBeam(axisStart, axisEnd, 0.018f, currentAccent, 0.55f * axisBlend, vpMatrix)
            }
            GLES30.glBlendFunc(GLES30.GL_SRC_ALPHA, GLES30.GL_ONE_MINUS_SRC_ALPHA)

            // Atmosphere halo for owned planets.
            if (planet.ownerId != null) {
                GLES30.glDepthMask(false)
                GLES30.glBlendFunc(GLES30.GL_SRC_ALPHA, GLES30.GL_ONE)
                Matrix.setIdentityM(planetModel, 0)
                Matrix.translateM(planetModel, 0, px, py, pz)
                val haloRadius = planetRenderRadius(baseStyled, baseBlend)
                Matrix.scaleM(planetModel, 0, haloRadius, haloRadius, haloRadius)
                System.arraycopy(planetModel, 0, atmosphereModel, 0, 16)
                Matrix.scaleM(atmosphereModel, 0, 1.08f, 1.08f, 1.08f)
                Matrix.multiplyMM(atmosphereMvp, 0, vpMatrix, 0, atmosphereModel, 0)
                val ln = sqrt(px * px + py * py + pz * pz).coerceAtLeast(1e-3f)
                val atmBlend = if (baseStyled) smoothstep01(baseBlend) else 0f
                val atmLx = (-px / ln) + (heroLightDir[0] - (-px / ln)) * atmBlend
                val atmLy = (-py / ln) + (heroLightDir[1] - (-py / ln)) * atmBlend
                val atmLz = (-pz / ln) + (heroLightDir[2] - (-pz / ln)) * atmBlend
                val atmLen = sqrt(atmLx * atmLx + atmLy * atmLy + atmLz * atmLz).coerceAtLeast(1e-4f)
                atmosphereProgram.use()
                atmosphereProgram.setMat4("uMvp", atmosphereMvp)
                atmosphereProgram.setMat4("uModel", atmosphereModel)
                atmosphereProgram.setVec3("uColor", currentAccent.r, currentAccent.g, currentAccent.b)
                atmosphereProgram.setVec3("uCameraPos", eyeX, eyeY, eyeZ)
                atmosphereProgram.setFloat("uIntensity", 0.42f)
                atmosphereProgram.setVec3("uLightDir", atmLx / atmLen, atmLy / atmLen, atmLz / atmLen)
                atmosphereProgram.setInt("uHasLightDir", 1)
                meshCache.get(MeshKeys.PLANET).draw()
                GLES30.glDepthMask(true)
                GLES30.glBlendFunc(GLES30.GL_SRC_ALPHA, GLES30.GL_ONE_MINUS_SRC_ALPHA)
            }
        }

        // --- Орбитальные линии: ПОСЛЕ непрозрачных сфер ----------------------
        // Depth-тест включён, а глубина не пишется: сфера планеты перекрывает
        // проходящие за ней и внутри неё участки орбиты.
        planets.forEach { planet ->
            // [V25-01] Орбиты плавно гаснут по мере подлёта к колонии.
            drawOrbitRing(orbitRadiusFor(planet.orbit), alpha = 0.32f * systemDetail)
        }

        // [V39-02] Маркеры аномалий больше не рисуются в этом проходе: раньше
        // они лежали на эклиптике и проваливались под орбиты и планеты.
        // Теперь это финальный проход без теста глубины (см. ниже).

        // Moving 3D fleet ships (missions + stationed orbital patrol) + screen projection for labels.
        // [V43] СИСТЕМА: рисуются ВСЕ флоты в полёте (миссии, CARGO-транспорты,
        // разведка, ударные группы, эскорт, пираты) и флагманы на орбитах.
        // Стационарный гарнизонный патруль без флагмана скрыт: он виден только
        // на БАЗЕ (ниже), в мелком масштабе на наклонных орбитах.
        if (systemDetail > 0.4f && !hideSystemOverlays) {
            missionPoses.forEach { pose ->
                if (pose != null) {
                    drawShipModel(shipProgram, pose, currentAccent, eyeX, eyeY, eyeZ, now)
                }
            }
            stationedPlanets.forEachIndexed { sIdx, planet ->
                val pose = stationedPoses.getOrNull(sIdx) ?: return@forEachIndexed
                val isFlagship = pose.combatant == CombatantType.CARRIER ||
                    scene.flagshipPlanetIds.contains(planet.id)
                if (!isFlagship) return@forEachIndexed
                drawShipModel(shipProgram, pose, currentAccent, eyeX, eyeY, eyeZ, now)
            }
        }

        // [V63c] Декоративные патрули и орбитальные дуги БАЗЫ убраны полностью:
        // они засоряли орбиту планеты. Остаются только реальные флоты в полёте
        // и флагманы на орбитах (выше), а также выноски слотов и сама сфера.
        if (systemDetail > 0.4f && !hideSystemOverlays) {
            drawAnomalyOrbitProcedureVfx(missions, missionPoses, anomalies, now, eyeX, eyeY, eyeZ)
        }

        // Предпрыжковое окно 5–10 с: подсвечиваем точку выхода в варп на границе
        // и ведём к ней вектор от корабля, чтобы прыжок не выглядел уходом за экран.
        if (systemDetail > 0.4f && !hideSystemOverlays) missions.forEachIndexed { i, mission ->
            val leg = scene.crossSystemLegs[mission.missionId] ?: return@forEachIndexed
            val departing = WarpJumpWindow.departing(mission.status == MissionStatus.RETURNING, leg.leaving)
            val indication = WarpJumpWindow.indication(
                mission = mission,
                now = now,
                departing = departing,
                hostile = scene.hostileMissionIds.contains(mission.missionId),
            ) ?: return@forEachIndexed
            val remaining = indication.remainingMs
            val alarm = indication.tone == WarpJumpWindow.Tone.ALERT
            // Свой и союзный флот идут в штатной циановой палитре HUD,
            // тревожный тёплый цвет остаётся только враждебным/пиратским флотам.
            val warpTint = if (alarm) Rgba(1f, 0.42f, 0.34f) else Rgba(0.35f, 0.85f, 1f)
            val edge = edgePoint(leg.edgeAngleRad)
            val pulse = 0.55f + 0.45f * ((remaining % 1_000L) / 1_000f)
            GLES30.glEnable(GLES30.GL_BLEND)
            GLES30.glDepthMask(false)
            GLES30.glBlendFunc(GLES30.GL_SRC_ALPHA, GLES30.GL_ONE)
            drawGlowBillboard(
                center = edge,
                size = 0.6f,
                color = warpTint,
                intensity = (if (alarm) 1.0f else 0.6f) * pulse,
                falloff = 2.2f,
                viewProj = vpMatrix,
                eyeX = eyeX, eyeY = eyeY, eyeZ = eyeZ,
            )
            val pose = missionPoses.getOrNull(i)
            if (pose != null) {
                drawBeam(pose.pos, edge, 0.012f, warpTint, if (alarm) 0.7f else 0.45f, vpMatrix)
            }
            GLES30.glDepthMask(true)
            GLES30.glBlendFunc(GLES30.GL_SRC_ALPHA, GLES30.GL_ONE_MINUS_SRC_ALPHA)
        }

        // [V26-01] Фракционные варп-вспышки: аддитивные, без записи глубины.
        if (!hideSystemOverlays) drawWarpEffects(now, baseBlend, eyeX, eyeY, eyeZ)

        // [V39-02] Иконки событий/аномалий — последний проход поверх карты:
        // без теста глубины они не проваливаются под эклиптику, орбиты и
        // планеты. Проекция для Compose-слоя берётся из тех же координат и
        // той же матрицы, поэтому тап совпадает с иконкой 1-в-1.
        // [V44/V57] Маркеры аномалий не рисуются при входе/переходах `СИСТЕМА ↔ БАЗА`.
        if (systemDetail > 0.98f && overviewReveal > 0.99f && !hideSystemOverlays) {
            drawAnomalyMarkers(shipProgram, anomalies, now, eyeX, eyeY, eyeZ)
        }

        // [V25-01] 2D-выноски слотов выбранной планеты на экране БАЗА:
        // публикуются в том же кадре и теми же матрицами, что сфера.
        val slotsProjection = baseProjection
        if (slotsProjection != null) {
            slotsProjection.begin()
            if (baseIdx >= 0 && basePlanet != null && basePinsVisible && baseBlend > 0.35f) {
                publishFocusedPlanetSlots(basePlanet, focusedPlanetModel, eyeX, eyeY, eyeZ, slotsProjection)
            }
            slotsProjection.commit()
        }

        // Publish planet + anomaly + mission + stationed fleet screen positions for the Compose overlay.
        projection?.begin()
        planets.forEachIndexed { i, _ ->
            if (i in planetPositions.indices) {
                val p = planetPositions[i]
                // Реальный экранный радиус диска под текущий зум: Compose ставит
                // маркеры флотов и подписи за пределами сферы.
                val camDx = p[0] - eyeX
                val camDy = p[1] - eyeY
                val camDz = p[2] - eyeZ
                val camD = sqrt(camDx * camDx + camDy * camDy + camDz * camDz).coerceAtLeast(0.05f)
                val radiusPx = PLANET_RENDER_RADIUS * projMatrix[5] * height * 0.5f / camD
                projectPoint(p[0], p[1], p[2], vpMatrix, width, height, projection, i, radiusPx, true)
            }
        }
        anomalies.forEachIndexed { i, anomaly ->
            if (!anomaly.isActiveAt(now)) return@forEachIndexed
            val pos = anomalyWorldPos(anomaly, i)
            projectPoint(pos[0], pos[1], pos[2], vpMatrix, width, height, projection, planets.size + i)
        }
        missionPoses.forEachIndexed { i, pose ->
            if (pose != null) {
                projectPoint(pose.pos[0], pose.pos[1], pose.pos[2], vpMatrix, width, height, projection, planets.size + anomalies.size + i)
            }
        }
        stationedPoses.forEachIndexed { i, pose ->
            if (pose != null) {
                projectPoint(
                    pose.pos[0],
                    pose.pos[1],
                    pose.pos[2],
                    vpMatrix,
                    width,
                    height,
                    projection,
                    planets.size + anomalies.size + missionPoses.size + i,
                )
            }
        }
        projection?.commit()
        publishLabelProjection(planets, anomalies, missionPoses, stationedPoses, planetPositions, eyeX, eyeY, eyeZ)
        renderedFrames++
    }

    /**
     * [V48] Отдельный кадр проекции для подписей карты СИСТЕМЫ. Если 2D-прямоугольник
     * подписи планеты пересекает экранный диск Солнца, якорь подписи уводится в
     * противоположную от звезды сторону (влево/вверх/вниз) с минимальным сдвигом.
     */
    private fun publishLabelProjection(
        planets: List<Planet>,
        anomalies: List<SpaceAnomaly>,
        missionPoses: List<ShipPose?>,
        stationedPoses: List<ShipPose?>,
        planetPositions: List<FloatArray>,
        eyeX: Float,
        eyeY: Float,
        eyeZ: Float,
    ) {
        val labelProj = labelProjection ?: return
        labelProj.begin()
        val density = labelDensity.coerceIn(0.5f, 4f)
        val camDx = eyeX
        val camDy = eyeY
        val camDz = eyeZ
        val camD = sqrt(camDx * camDx + camDy * camDy + camDz * camDz).coerceAtLeast(0.05f)
        val sunRadiusPx = STAR_RENDER_RADIUS * tuner.systemStarScale.coerceIn(0.4f, 2.5f) *
            projMatrix[5] * height * 0.5f / camD
        tmp[0] = 0f; tmp[1] = 0f; tmp[2] = 0f; tmp[3] = 1f
        Matrix.multiplyMV(tmp, 0, vpMatrix, 0, tmp, 0)
        val sunFront = tmp[3] > 0f
        val sunX = if (sunFront && tmp[3] != 0f) (tmp[0] / tmp[3] * 0.5f + 0.5f) * width else -1e6f
        val sunY = if (sunFront && tmp[3] != 0f) (1f - (tmp[1] / tmp[3] * 0.5f + 0.5f)) * height else -1e6f

        fun rectHitsSun(rl: Float, rt: Float, rr: Float, rb: Float): Boolean {
            if (!sunFront) return false
            val nx = sunX.coerceIn(rl, rr)
            val ny = sunY.coerceIn(rt, rb)
            val dx = sunX - nx
            val dy = sunY - ny
            val radius = sunRadiusPx + 4f * density
            return dx * dx + dy * dy < radius * radius
        }

        planets.forEachIndexed { i, _ ->
            val p = planetPositions.getOrNull(i) ?: return@forEachIndexed
            tmp[0] = p[0]; tmp[1] = p[1]; tmp[2] = p[2]; tmp[3] = 1f
            Matrix.multiplyMV(tmp, 0, vpMatrix, 0, tmp, 0)
            val clipW = tmp[3]
            val ndcX = if (clipW != 0f) tmp[0] / clipW else 0f
            val ndcY = if (clipW != 0f) tmp[1] / clipW else 0f
            val ndcZ = if (clipW != 0f) tmp[2] / clipW else 0f
            val sx = (ndcX * 0.5f + 0.5f) * width
            val sy = (1f - (ndcY * 0.5f + 0.5f)) * height
            val visible = clipW > 0f && ndcZ in -1f..1f && ndcX in -1f..1f && ndcY in -1f..1f
            val pdx = p[0] - eyeX
            val pdy = p[1] - eyeY
            val pdz = p[2] - eyeZ
            val pCamD = sqrt(pdx * pdx + pdy * pdy + pdz * pdz).coerceAtLeast(0.05f)
            val radiusPx = PLANET_RENDER_RADIUS * projMatrix[5] * height * 0.5f / pCamD
            var lx = sx
            var ly = sy
            if (visible && sunFront) {
                val d = density
                val gap = 8f * d
                val labelW = 148f * d
                val labelH = 24f * d
                val rightStart = sx + radiusPx + gap
                val placeLeft = rightStart + 128f * d > width - 14f * d
                val rl = if (placeLeft) sx - radiusPx - gap - labelW else rightStart
                val rr = rl + labelW
                val rt = sy - 12f * d
                val rb = rt + labelH
                if (rectHitsSun(rl, rt, rr, rb)) {
                    val safeGap = sunRadiusPx + 6f * d
                    val awayDx = if (sunX >= sx) (sunX - safeGap) - rr else (sunX + safeGap) - rl
                    val upDy = (sunY - safeGap) - rb
                    val downDy = (sunY + safeGap) - rt
                    val minX = radiusPx + gap
                    val maxX = (width - radiusPx - gap).coerceAtLeast(minX)
                    val minY = 70f * d
                    val maxY = (height - 56f * d).coerceAtLeast(minY)
                    var bestX = sx
                    var bestY = sy
                    var bestCost = Float.MAX_VALUE
                    val candidates = arrayOf(awayDx to 0f, 0f to upDy, 0f to downDy)
                    for (candidate in candidates) {
                        val nx = (sx + candidate.first).coerceIn(minX, maxX)
                        val ny = (sy + candidate.second).coerceIn(minY, maxY)
                        val shiftX = nx - sx
                        val shiftY = ny - sy
                        val cost = abs(shiftX) + abs(shiftY)
                        if (cost < bestCost && !rectHitsSun(rl + shiftX, rt + shiftY, rr + shiftX, rb + shiftY)) {
                            bestCost = cost
                            bestX = nx
                            bestY = ny
                        }
                    }
                    if (bestCost == Float.MAX_VALUE) {
                        // Все три стороны перекрыты краем экрана: уводим влево.
                        bestX = (sx + awayDx).coerceIn(minX, maxX)
                        bestY = sy
                    }
                    lx = bestX
                    ly = bestY
                }
            }
            labelProj.publish(i, lx, ly, visible)
            labelProj.publishRadius(i, radiusPx)
        }
        anomalies.forEachIndexed { i, anomaly ->
            if (!anomaly.isActiveAt(frameNowMs)) return@forEachIndexed
            val pos = anomalyWorldPos(anomaly, i)
            projectPoint(pos[0], pos[1], pos[2], vpMatrix, width, height, labelProj, planets.size + i)
        }
        missionPoses.forEachIndexed { i, pose ->
            if (pose != null) {
                projectPoint(pose.pos[0], pose.pos[1], pose.pos[2], vpMatrix, width, height, labelProj, planets.size + anomalies.size + i)
            }
        }
        stationedPoses.forEachIndexed { i, pose ->
            if (pose != null) {
                projectPoint(
                    pose.pos[0], pose.pos[1], pose.pos[2], vpMatrix, width, height, labelProj,
                    planets.size + anomalies.size + missionPoses.size + i,
                )
            }
        }
        labelProj.commit()
    }

    /**
     * [V25-01] Поверхностные 3D-площадки и здания выбранной планеты.
     *
     * Строятся в локальных координатах той же сферы, что нарисована в сцене
     * системы, поэтому переход СИСТЕМА ↔ БАЗА не даёт второй планеты и скачка
     * масштаба. Свет — реальное направление на звезду системы.
     */
    private fun drawFocusedPlanetSurface(
        shipProgram: GlProgram,
        planet: Planet,
        planetModel: FloatArray,
        lightX: Float,
        lightY: Float,
        lightZ: Float,
        eyeX: Float,
        eyeY: Float,
        eyeZ: Float,
        alpha: Float,
    ) {
        if (alpha < 0.12f) return
        val slots = planet.slots
        if (slots.isEmpty()) return
        val sp = shipProgram
        sp.use()
        sp.setInt("uHasTexture", 0)
        sp.setVec3("uAccent", accent.r, accent.g, accent.b)
        sp.setVec3("uLightDir", lightX, lightY, lightZ)
        sp.setVec3("uCameraPos", eyeX, eyeY, eyeZ)
        GLES30.glEnable(GLES30.GL_DEPTH_TEST)
        GLES30.glDepthFunc(GLES30.GL_LEQUAL)
        GLES30.glDepthMask(true)
        GLES30.glDisable(GLES30.GL_CULL_FACE)
        GLES30.glDisable(GLES30.GL_BLEND)

        slots.forEachIndexed { i, slot ->
            val type = slot.type ?: return@forEachIndexed
            if (slot.level <= 0 && !slot.isUpgrading) return@forEachIndexed
            // [V63c] Орбитальный слот обороны больше не рисуется серым плоским
            // процедурным мешем `TURRET` на сфере (артефакт «прямоугольник»
            // рядом с пином `УР. N`). Слот остаётся только как 2D-выноска.
            if (slot.isOrbitalSlot) return@forEachIndexed

            // [V11-11] ПВО/здания стоят на поверхности: тот же якорь, что у выноски.
            val dir = SceneLayout.slotDirection(i)
            System.arraycopy(planetModel, 0, surfaceModel, 0, 16)
            // Втапливаем основание в единичную сферу, чтобы здания не висли.
            Matrix.translateM(surfaceModel, 0, dir[0] * 0.985f, dir[1] * 0.985f, dir[2] * 0.985f)
            val dx = dir[0]
            val dy = dir[1]
            val dz = dir[2]
            val lenXz = sqrt(dx * dx + dz * dz)
            if (lenXz > 1e-4f) {
                val angleDeg = Math.toDegrees(atan2(lenXz.toDouble(), dy.toDouble())).toFloat()
                Matrix.rotateM(surfaceModel, 0, angleDeg, dz, 0f, -dx)
            } else if (dy < 0f) {
                Matrix.rotateM(surfaceModel, 0, 180f, 1f, 0f, 0f)
            }

            // [V44] Размер пинов слотов на сфере — из `HUD & 3D TUNER`.
            val levelScale = (0.08f + (slot.level.coerceIn(1, 10) - 1) * 0.005f) *
                tuner.basePinScale.coerceIn(0.4f, 2.5f)
            Matrix.scaleM(surfaceModel, 0, levelScale, levelScale, levelScale)
            Matrix.multiplyMM(surfaceMvp, 0, vpMatrix, 0, surfaceModel, 0)

            val meshKey = when {
                type == BuildingType.HQ -> MeshKeys.BUILDING_HQ
                type == BuildingType.METAL_MINE ||
                    type == BuildingType.GAS_EXTRACTOR ||
                    type == BuildingType.CRYSTAL_SYNTHESIZER ||
                    type == BuildingType.STORAGE -> MeshKeys.BUILDING_MINE
                type == BuildingType.SHIPYARD ||
                    type == BuildingType.BARRACKS ||
                    type == BuildingType.ORBITAL_DEFENSE -> MeshKeys.BUILDING_YARD
                else -> MeshKeys.BUILDING_TECH
            }
            sp.setMat4("uMvp", surfaceMvp)
            sp.setMat4("uModel", surfaceModel)
            when (meshKey) {
                MeshKeys.BUILDING_HQ -> sp.setVec3("uColor", 0.62f, 0.72f, 0.85f)
                MeshKeys.BUILDING_MINE -> sp.setVec3("uColor", 0.74f, 0.58f, 0.40f)
                MeshKeys.BUILDING_YARD -> sp.setVec3("uColor", 0.56f, 0.66f, 0.76f)
                else -> sp.setVec3("uColor", 0.46f, 0.70f, 0.84f)
            }
            // [V25-01] Свечение построек мягко проявляется вместе с baseBlend.
            sp.setFloat("uGlow", if (slot.isUpgrading) 0.55f else 0.25f)
            sp.setFloat("uEmissive", (if (slot.isUpgrading) 0.25f else 0.12f) * alpha)
            meshCache.get(meshKey).draw()
        }
        GLES30.glDisable(GLES30.GL_BLEND)
    }

    /**
     * [V25-01] Публикует экранные позиции слотов выбранной планеты.
     * Мировые точки берутся из матрицы сферы кадра, поэтому 2D-маркеры
     * сидят ровно на 3D-площадках без дёрганий.
     */
    private fun publishFocusedPlanetSlots(
        planet: Planet,
        model: FloatArray,
        eyeX: Float,
        eyeY: Float,
        eyeZ: Float,
        slotsProjection: ScreenProjection,
    ) {
        val slots = planet.slots
        val count = slots.size.coerceAtLeast(SceneLayout.slotFractions.size).coerceAtMost(slotsProjection.count)
        val cx = model[12]
        val cy = model[13]
        val cz = model[14]
        for (i in 0 until count) {
            val slot = slots.getOrNull(i)
            val dir = if (slot?.isOrbitalSlot == true) GEOSTATIONARY_LOCAL_DIR else SceneLayout.slotDirection(i)
            tmp[0] = dir[0]; tmp[1] = dir[1]; tmp[2] = dir[2]; tmp[3] = 1f
            Matrix.multiplyMV(tmp, 0, model, 0, tmp, 0)
            val wx = tmp[0]
            val wy = tmp[1]
            val wz = tmp[2]
            val nx = wx - cx
            val ny = wy - cy
            val nz = wz - cz
            val nLen = sqrt(nx * nx + ny * ny + nz * nz).coerceAtLeast(1e-4f)
            tmp[0] = wx; tmp[1] = wy; tmp[2] = wz; tmp[3] = 1f
            Matrix.multiplyMV(tmp, 0, vpMatrix, 0, tmp, 0)
            val clipW = tmp[3]
            if (clipW == 0f) {
                slotsProjection.publish(i, 0f, 0f, false)
                continue
            }
            val ndcX = tmp[0] / clipW
            val ndcY = tmp[1] / clipW
            val ndcZ = tmp[2] / clipW
            val sx = (ndcX * 0.5f + 0.5f) * width
            val sy = (1f - (ndcY * 0.5f + 0.5f)) * height
            val viewX = eyeX - wx
            val viewY = eyeY - wy
            val viewZ = eyeZ - wz
            val viewLen = sqrt(viewX * viewX + viewY * viewY + viewZ * viewZ).coerceAtLeast(1e-4f)
            val normalDotView = ((nx / nLen) * viewX + (ny / nLen) * viewY + (nz / nLen) * viewZ) / viewLen
            val visible = clipW > 0f && ndcZ in -1f..1f &&
                ndcX in -1f..1f && ndcY in -1f..1f && normalDotView > 0.28f
            slotsProjection.publish(i, sx, sy, visible)
        }
    }

    private data class ShipPose(
        val pos: FloatArray,
        val fwd: FloatArray,
        var color: Rgba,
        val combatant: CombatantType,
        /** Полёт (TRANSIT / RETURNING): яркий факел и шлейф; иначе тление дюз. */
        val flying: Boolean = false,
    )

    private fun computeMissionPose(
        mission: FleetMission,
        planets: List<Planet>,
        planetPositions: List<FloatArray>,
        anomalies: List<SpaceAnomaly>,
        now: Long,
    ): ShipPose? {
        val isReturning = mission.status == MissionStatus.RETURNING
        // [V39-01] Замороженная точка старта обратного рейса (мировые координаты,
        // где флот фактически был в момент смены фазы).
        val frozenReturnStart = if (isReturning) returnStartByMission[mission.missionId] else null
        val origin = planets.firstOrNull { it.id == mission.originPlanetId }
        val targetPlanet = mission.targetPlanetId?.let { tid -> planets.firstOrNull { it.id == tid } }
        val targetAnomaly = mission.targetAnomalyId?.let { aid -> anomalies.firstOrNull { it.id == aid } }
        val leg = scene.crossSystemLegs[mission.missionId]
        val originPos = origin?.let { planetPositions.getOrNull(planets.indexOf(it)) }
        val targetPos: FloatArray? = when {
            targetPlanet != null -> planetPositions.getOrNull(planets.indexOf(targetPlanet))
            targetAnomaly != null -> {
                val ai = anomalies.indexOf(targetAnomaly)
                anomalyWorldPos(targetAnomaly, ai)
            }
            mission.targetAnomalyId != null && leg == null -> {
                // Зачищенная внутрисистемная аномалия: статичный сектор возврата.
                val (cx, cy, cz) = OrbitalMotion.staticClearedAnomalyPosition(mission.targetAnomalyId)
                floatArrayOf(cx, cy, cz)
            }
            else -> null
        }

        val p = relativeProgress(mission, now)
        val rawStart: FloatArray
        val rawEnd: FloatArray
        val startIsPlanet: Boolean
        val endIsPlanet: Boolean
        val startIsAnomaly: Boolean
        val endIsAnomaly: Boolean
        var localProgress = p
        val arcColor = when {
            isReturning -> Rgba(0.32f, 0.88f, 1.0f)
            mission.targetAnomalyId != null -> Rgba(1f, 0.65f, 0.22f)
            mission.missionType == MissionType.ATTACK -> Rgba(1f, 0.35f, 0.22f)
            else -> Rgba(0.35f, 0.85f, 1f)
        }
        if (leg != null && (originPos == null || targetPos == null)) {
            // Вход и выход из варпа — строго на границе системы (SYSTEM_EDGE_RADIUS).
            val planetSide = (if (leg.leaving) originPos else targetPos) ?: return null
            val edge = edgePoint(leg.edgeAngleRad)
            val goToEdge = WarpJumpWindow.departing(isReturning, leg.leaving)
            rawStart = if (goToEdge) planetSide else edge
            rawEnd = if (goToEdge) edge else planetSide
            startIsPlanet = goToEdge
            endIsPlanet = !goToEdge
            startIsAnomaly = false
            endIsAnomaly = false
            val rawLocal = if (goToEdge) {
                p / WarpJumpWindow.LEG_FRACTION
            } else {
                (p - (1f - WarpJumpWindow.LEG_FRACTION)) / WarpJumpWindow.LEG_FRACTION
            }
            if (rawLocal < 0f || rawLocal > 1f) {
                // Флот находится в межсистемном варпе за пределами карты текущей системы.
                return null
            }
            localProgress = rawLocal.coerceIn(0f, 1f)
        } else {
            val from = originPos ?: return null
            val to = targetPos ?: return null
            val targetIsPlanet = targetPlanet != null
            val targetIsAnomaly = targetPlanet == null && mission.targetAnomalyId != null
            // [V39-01] Возврат начинается строго с зафиксированной точки, а
            // летит к ЖИВОЙ позиции планеты текущего кадра.
            rawEnd = if (isReturning) from else to
            endIsPlanet = if (isReturning) true else targetIsPlanet
            endIsAnomaly = !isReturning && targetIsAnomaly
            if (frozenReturnStart != null) {
                rawStart = frozenReturnStart
                startIsPlanet = false
                startIsAnomaly = false
            } else {
                rawStart = if (isReturning) to else from
                startIsPlanet = if (isReturning) targetIsPlanet else true
                startIsAnomaly = isReturning && targetIsAnomaly
            }
        }

        val combatant = missionCombatantFor(mission)
        if (mission.status == MissionStatus.ARRIVED && targetPos != null) {
            val patrolRadius = if (targetPlanet != null) ARRIVED_PATROL_RADIUS else 0.32f
            val patrol = OrbitalMotion.patrolPose(
                centerX = targetPos[0],
                centerY = targetPos[1],
                centerZ = targetPos[2],
                entityId = "arrived_${mission.missionId}",
                nowMs = now,
                orbitRadius = patrolRadius,
            )
            return ShipPose(
                pos = floatArrayOf(patrol.x, patrol.y, patrol.z),
                fwd = floatArrayOf(patrol.forwardX, patrol.forwardY, patrol.forwardZ),
                color = arcColor,
                combatant = combatant,
                flying = false,
            )
        }

        // Останавливаем старт и финиш на безопасном орбитальном радиусе от центра
        // планеты/аномалии, чтобы корабли не влетали внутрь меша планеты.
        val routeDx = rawEnd[0] - rawStart[0]
        val routeDy = rawEnd[1] - rawStart[1]
        val routeDz = rawEnd[2] - rawStart[2]
        val routeDist = sqrt(routeDx * routeDx + routeDy * routeDy + routeDz * routeDz)
        val startOffset = when {
            startIsPlanet -> SAFE_ORBIT_RADIUS
            startIsAnomaly -> ANOMALY_ORBIT_CLEARANCE
            else -> 0f
        }
        val endOffset = when {
            endIsPlanet -> SAFE_ORBIT_RADIUS
            endIsAnomaly -> ANOMALY_ORBIT_CLEARANCE
            else -> 0f
        }
        val routeStart: FloatArray
        val routeEnd: FloatArray
        if (routeDist > (startOffset + endOffset + 0.08f)) {
            val ux = routeDx / routeDist
            val uy = routeDy / routeDist
            val uz = routeDz / routeDist
            routeStart = floatArrayOf(
                rawStart[0] + ux * startOffset,
                rawStart[1] + uy * startOffset,
                rawStart[2] + uz * startOffset,
            )
            routeEnd = floatArrayOf(
                rawEnd[0] - ux * endOffset,
                rawEnd[1] - uy * endOffset,
                rawEnd[2] - uz * endOffset,
            )
        } else {
            routeStart = rawStart
            routeEnd = rawEnd
        }

        val mid = floatArrayOf(
            (routeStart[0] + routeEnd[0]) * 0.5f,
            (routeStart[1] + routeEnd[1]) * 0.5f + 0.04f,
            (routeStart[2] + routeEnd[2]) * 0.5f,
        )
        // Плавный разгон и плавное торможение на подходе к безопасной орбите.
        val eased = localProgress * localProgress * (3f - 2f * localProgress)
        // Считаем касательную по сглаженной точке (или по конечной хорде на краях),
        // чтобы при RETURNING корабль гарантированно шёл носом строго по курсу вперёд.
        val tangent = bezierTangent(routeStart, mid, routeEnd, eased)
        val tanLen = sqrt(tangent[0] * tangent[0] + tangent[1] * tangent[1] + tangent[2] * tangent[2])
        val chordX = routeEnd[0] - routeStart[0]
        val chordY = routeEnd[1] - routeStart[1]
        val chordZ = routeEnd[2] - routeStart[2]
        val dir = if (tanLen > 1e-4f) {
            val dot = tangent[0] * chordX + tangent[1] * chordY + tangent[2] * chordZ
            if (dot >= 0f) tangent else floatArrayOf(-tangent[0], -tangent[1], -tangent[2])
        } else {
            floatArrayOf(chordX, chordY, chordZ)
        }
        val dirLen = sqrt(dir[0] * dir[0] + dir[1] * dir[1] + dir[2] * dir[2])
        val fwd = if (dirLen > 1e-4f) {
            floatArrayOf(dir[0] / dirLen, dir[1] / dirLen, dir[2] / dirLen)
        } else {
            floatArrayOf(1f, 0f, 0f)
        }
        return ShipPose(
            pos = bezier(routeStart, mid, routeEnd, eased),
            fwd = fwd,
            color = arcColor,
            combatant = combatant,
            flying = true,
        )
    }

    private fun computeStationedPose(
        planet: Planet,
        planetPos: FloatArray,
        now: Long,
        currentAccent: Rgba,
    ): ShipPose? {
        val activeShips = planet.stationedFleet.filter { (ship, count) ->
            count > 0 && ship.hull != ShipClass.CARGO
        }
        if (activeShips.isEmpty() && !scene.flagshipPlanetIds.contains(planet.id)) return null
        // [V24-16] Флагман-носитель в гарнизоне/ангаре планеты показывается
        // моделью Носителя, даже если на орбите стоят только истребители.
        val flagshipCarrier = scene.flagshipPlanetIds.contains(planet.id)
        val combatant = if (flagshipCarrier) CombatantType.CARRIER else stationedCombatantFor(activeShips)
        val patrol = OrbitalMotion.patrolPose(
            centerX = planetPos[0],
            centerY = planetPos[1],
            centerZ = planetPos[2],
            entityId = "station_${planet.id}",
            nowMs = now,
            orbitRadius = STATIONED_PATROL_RADIUS,
        )
        val shipColor = if (combatant == CombatantType.CARRIER) {
            Rgba(0.98f, 0.78f, 0.25f)
        } else {
            currentAccent
        }
        return ShipPose(
            pos = floatArrayOf(patrol.x, patrol.y, patrol.z),
            fwd = floatArrayOf(patrol.forwardX, patrol.forwardY, patrol.forwardZ),
            color = shipColor,
            combatant = combatant,
        )
    }

    private fun drawShipModel(
        shipProgram: GlProgram,
        pose: ShipPose,
        currentAccent: Rgba,
        eyeX: Float,
        eyeY: Float,
        eyeZ: Float,
        nowMs: Long,
        /** [V26-09] Явный масштаб для декоративных кораблей гарнизона. */
        scaleOverride: Float = 0f,
        /** [A3] Готовый свет сцены БАЗЫ (`heroLightDir`) вместо звезды. */
        lightOverride: FloatArray? = null,
        /** [A3] Патруль БАЗЫ: тёмно-стальной корпус и умеренное свечение. */
        basePatrol: Boolean = false,
        /** [V48] Без аддитивных квадов дюз (патруль на орбите планеты). */
        enginesEnabled: Boolean = true,
        /** [V50] Приглушённый матовый корпус без блика (патруль БАЗЫ). */
        matte: Boolean = false,
    ) {
        val fwd = pose.fwd
        val worldUp = if (kotlin.math.abs(fwd[1]) > 0.98f) {
            floatArrayOf(0f, 0f, 1f)
        } else {
            floatArrayOf(0f, 1f, 0f)
        }
        var rx = fwd[1] * worldUp[2] - fwd[2] * worldUp[1]
        var ry = fwd[2] * worldUp[0] - fwd[0] * worldUp[2]
        var rz = fwd[0] * worldUp[1] - fwd[1] * worldUp[0]
        val rLen = sqrt(rx * rx + ry * ry + rz * rz).coerceAtLeast(1e-4f)
        rx /= rLen; ry /= rLen; rz /= rLen
        var ux = ry * fwd[2] - rz * fwd[1]
        var uy = rz * fwd[0] - rx * fwd[2]
        var uz = rx * fwd[1] - ry * fwd[0]
        val uLen = sqrt(ux * ux + uy * uy + uz * uz).coerceAtLeast(1e-4f)
        ux /= uLen; uy /= uLen; uz /= uLen

        val shipAsset = ShipAssetCatalog.forCombatant(playerFaction, pose.combatant)
        val shipKey = shipAsset?.key ?: ShipAssetCatalog.proceduralKey(pose.combatant)
        val shipDiffuse = shipAsset?.diffusePath?.let(textureProvider::texture)
        val shipEmissive = shipAsset?.emissivePath?.let(textureProvider::texture)
        val shipScale = if (scaleOverride > 0f) scaleOverride else systemShipScale(pose.combatant)

        val sm = shipModel
        sm[0] = fwd[0] * shipScale; sm[1] = fwd[1] * shipScale; sm[2] = fwd[2] * shipScale; sm[3] = 0f
        sm[4] = ux * shipScale; sm[5] = uy * shipScale; sm[6] = uz * shipScale; sm[7] = 0f
        sm[8] = rx * shipScale; sm[9] = ry * shipScale; sm[10] = rz * shipScale; sm[11] = 0f
        sm[12] = pose.pos[0]; sm[13] = pose.pos[1]; sm[14] = pose.pos[2]; sm[15] = 1f

        Matrix.multiplyMM(shipMvp, 0, vpMatrix, 0, sm, 0)
        val mmvp = shipMvp
        GLES30.glEnable(GLES30.GL_DEPTH_TEST)
        GLES30.glDepthFunc(GLES30.GL_LEQUAL)
        GLES30.glDepthMask(true)
        // Двусторонний рендер: нормали в OBJ ненадёжны, а отсечение по ним
        // вырезало внешние бронеплиты Xylar (сквозь корпус была видна планета).
        // Зеркальную нормаль разворачивает SHIP_FRAG по gl_FrontFacing, а от
        // Z-fighting дубли панелей убраны на этапе ObjParser.
        GLES30.glDisable(GLES30.GL_CULL_FACE)
        GLES30.glEnable(GLES30.GL_POLYGON_OFFSET_FILL)
        GLES30.glPolygonOffset(1.0f, 1.0f)
        GLES30.glDisable(GLES30.GL_BLEND)
        // Ключевой свет — звезда в центре системы: раньше все корабли
        // освещались фиксированным направлением (0.5, 0.7, 0.4), поэтому
        // относительно звезды половина корпусов уходила в чёрный силуэт.
        val ldx = -pose.pos[0]
        val ldy = -pose.pos[1]
        val ldz = -pose.pos[2]
        val lightLen = sqrt(ldx * ldx + ldy * ldy + ldz * ldz)
        // [A3] На БАЗЕ свет тот же, что у сферы и построек (`heroLightDir`).
        val lx = lightOverride?.get(0) ?: if (lightLen > 1e-3f) ldx / lightLen else 0.5f
        val ly = lightOverride?.get(1) ?: if (lightLen > 1e-3f) ldy / lightLen else 0.7f
        val lz = lightOverride?.get(2) ?: if (lightLen > 1e-3f) ldz / lightLen else 0.4f
        // [A3] Патруль БАЗЫ — тёмная сталь с холодным оттенком, а не яркое пятно.
        val hull = if (basePatrol) PATROL_HULL_COLOR else pose.color
        shipProgram.use()
        shipProgram.setMat4("uMvp", mmvp)
        shipProgram.setMat4("uModel", sm)
        shipProgram.setVec3("uColor", hull.r, hull.g, hull.b)
        shipProgram.setVec3("uAccent", currentAccent.r, currentAccent.g, currentAccent.b)
        shipProgram.setVec3("uLightDir", lx, ly, lz)
        shipProgram.setVec3("uCameraPos", eyeX, eyeY, eyeZ)
        // [V20-09] Корабль в полёте должен читаться, а не уходить в тёмный
        // силуэт: немного сильнее собственное свечение корпуса.
        shipProgram.setFloat(
            "uGlow",
            if (basePatrol) 0.10f else if (pose.flying) 0.34f else 0.26f,
        )
        shipProgram.setFloat(
            "uEmissive",
            if (basePatrol) 0.06f else if (pose.flying) 0.28f else 0.20f,
        )
        shipProgram.setFloat("uMatte", if (matte) 1f else 0f)
        // [V48] Патруль БАЗЫ рисуется как тёмный затенённый маркер-корпус без
        // ярких текстурных карт: над тёмной сферой не мелькают светлые плиты.
        val useShipTexture = shipDiffuse != null && !basePatrol
        shipProgram.setInt("uHasTexture", if (useShipTexture) 1 else 0)
        if (useShipTexture) {
            shipProgram.setInt("uDiffuse", 0)
            shipProgram.setInt("uEmissiveMap", 1)
            // [V20-09] Ярче читаемые сопла и огни на карте системы.
            shipProgram.setFloat("uEmissiveBoost", 1.65f)
            shipDiffuse?.bind(0)
            (shipEmissive ?: GpuTexture.NONE).bind(1)
        } else {
            // Без карт корпус не должен унаследовать текстуру планеты с юнита 0.
            GpuTexture.NONE.bind(0)
            GpuTexture.NONE.bind(1)
        }
        meshCache.get(shipKey).draw()

        if (enginesEnabled) drawEngines(pose, sm, shipScale, nowMs, eyeX, eyeY, eyeZ)

        GLES30.glDisable(GLES30.GL_POLYGON_OFFSET_FILL)
        GLES30.glDisable(GLES30.GL_CULL_FACE)
        // Снимаем текстуры корабля с текстурных юнитов, чтобы следующая сцена
        // (планеты, орбиты, облака) не получила чужую карту.
        GpuTexture.NONE.bind(1)
        GLES30.glActiveTexture(GLES30.GL_TEXTURE0)
        GLES30.glDepthMask(true)
        GLES30.glEnable(GLES30.GL_BLEND)
        GLES30.glBlendFunc(GLES30.GL_SRC_ALPHA, GLES30.GL_ONE_MINUS_SRC_ALPHA)
    }

    /**
     * Двигатели корабля: тление дюз на орбите и факел со шлейфом в полёте.
     *
     * Положение дюз берётся из [EngineGlowCatalog] в локальных координатах
     * юнит-куба и переводится в мир той же матрицей [sm], что и корпус.
     */
    private fun drawEngines(
        pose: ShipPose,
        sm: FloatArray,
        shipScale: Float,
        nowMs: Long,
        eyeX: Float,
        eyeY: Float,
        eyeZ: Float,
    ) {
        val nozzles = EngineGlowCatalog.nozzlesOf(pose.combatant)
        if (nozzles.isEmpty()) return
        val plasma = EngineGlowCatalog.plasmaColor(playerFaction)
        // Детерминированная пульсация от игрового времени и позиции корабля.
        val phase = (nowMs % 2400L) / 2400f * 6.2831855f + pose.pos[0] * 3.1f + pose.pos[2] * 1.7f
        val pulse = 0.85f + 0.15f * sin(phase)
        val intensity = (if (pose.flying) 1.25f else 0.45f) * pulse
        val fwd = pose.fwd

        // Аддитивное свечение требует включённого GL_BLEND: drawShipModel
        // выключает его для непрозрачного корпуса, и без этого квадрат
        // билборда писался сплошным цветом с резкими краями.
        GLES30.glEnable(GLES30.GL_BLEND)
        GLES30.glDepthMask(false)
        GLES30.glBlendFunc(GLES30.GL_SRC_ALPHA, GLES30.GL_ONE)
        // Полигональный сдвиг включён для корпуса: на билбордах дюз он сдвигал
        // бы глубину и мог срезать свечение. На время дюз выключаем его.
        GLES30.glDisable(GLES30.GL_POLYGON_OFFSET_FILL)
        // Компактная дюза на орбите, чуть крупнее в полёте (факел тянет drawBeam).
        val glowScale = if (pose.flying) 1.45f else 0.7f
        // [V24-02] Дюзы группируются по шейдеру: сначала все билборды одного
        // корабля одним проходом GLOW, затем шлейфы BEAM. Раньше на каждое
        // сопло приходилось три переключения программы, а позиции дюз
        // собирались в свежие `floatArrayOf` каждый кадр.
        val nozzleCount = minOf(nozzles.size, EngineGlowCatalog.MAX_NOZZLES)
        for (i in 0 until nozzleCount) {
            val nozzle = nozzles[i]
            val base = i * 3
            nozzleWorld[base] = sm[0] * nozzle.x + sm[4] * nozzle.y + sm[8] * nozzle.z + sm[12]
            nozzleWorld[base + 1] = sm[1] * nozzle.x + sm[5] * nozzle.y + sm[9] * nozzle.z + sm[13]
            nozzleWorld[base + 2] = sm[2] * nozzle.x + sm[6] * nozzle.y + sm[10] * nozzle.z + sm[14]
        }
        for (i in 0 until nozzleCount) {
            val nozzle = nozzles[i]
            val base = i * 3
            glowCenter[0] = nozzleWorld[base]
            glowCenter[1] = nozzleWorld[base + 1]
            glowCenter[2] = nozzleWorld[base + 2]
            drawGlowBillboard(
                center = glowCenter,
                size = nozzle.radius * shipScale * glowScale,
                color = plasma,
                intensity = intensity,
                falloff = 2.2f,
                viewProj = vpMatrix,
                eyeX = eyeX, eyeY = eyeY, eyeZ = eyeZ,
            )
        }
        if (pose.flying) {
            val plume = shipScale * 2.1f
            val trail = shipScale * 3.2f
            for (i in 0 until nozzleCount) {
                val nozzle = nozzles[i]
                val base = i * 3
                val cx = nozzleWorld[base]
                val cy = nozzleWorld[base + 1]
                val cz = nozzleWorld[base + 2]
                // [V20-09] Двухслойный ионный шлейф: плотное ядро у сопла и
                // широкий мягкий хвост в цвете плазмы фракции. Затухание
                // радиальное (BEAM_FRAG) и продольное (`along`), поэтому
                // квадратных артефактов у кормы нет ни под каким углом.
                beamStart[0] = cx; beamStart[1] = cy; beamStart[2] = cz
                beamEnd[0] = cx - fwd[0] * plume
                beamEnd[1] = cy - fwd[1] * plume
                beamEnd[2] = cz - fwd[2] * plume
                drawBeam(
                    start = beamStart,
                    end = beamEnd,
                    width = nozzle.radius * shipScale * 1.05f,
                    color = plasma,
                    intensity = 0.30f * pulse,
                    viewProj = vpMatrix,
                )
                beamEnd[0] = cx - fwd[0] * trail
                beamEnd[1] = cy - fwd[1] * trail
                beamEnd[2] = cz - fwd[2] * trail
                drawBeam(
                    start = beamStart,
                    end = beamEnd,
                    width = nozzle.radius * shipScale * 2.3f,
                    color = plasma,
                    intensity = 0.12f * pulse,
                    viewProj = vpMatrix,
                )
            }
        }
        GLES30.glEnable(GLES30.GL_POLYGON_OFFSET_FILL)
        GLES30.glDepthMask(true)
        GLES30.glBlendFunc(GLES30.GL_SRC_ALPHA, GLES30.GL_ONE_MINUS_SRC_ALPHA)
        GLES30.glDisable(GLES30.GL_BLEND)
    }

    /** Точка на условной границе системы в направлении [angleRad]. */
    private fun edgePoint(angleRad: Float): FloatArray =
        floatArrayOf(cos(angleRad) * SYSTEM_EDGE_RADIUS, 0.0f, sin(angleRad) * SYSTEM_EDGE_RADIUS)

    private fun systemShipScale(type: CombatantType): Float = when (type) {
        CombatantType.INTERCEPTOR -> 0.13f
        CombatantType.FIGHTER -> 0.15f
        CombatantType.BOMBER -> 0.17f
        CombatantType.CARGO -> 0.19f
        CombatantType.CARRIER -> 0.23f
        CombatantType.ORBITAL_DEFENSE -> 0.16f
        CombatantType.INFANTRY, CombatantType.MECH, CombatantType.SIEGE_TANK -> 0.15f
    }

    private fun bezierTangent(a: FloatArray, b: FloatArray, c: FloatArray, t: Float): FloatArray {
        val s = 1f - t
        return floatArrayOf(
            2f * s * (b[0] - a[0]) + 2f * t * (c[0] - b[0]),
            2f * s * (b[1] - a[1]) + 2f * t * (c[1] - b[1]),
            2f * s * (b[2] - a[2]) + 2f * t * (c[2] - b[2]),
        )
    }

    /** Прогресс миссии [0..1] по её собственным времени отправки и прибытия. */
    private fun relativeProgress(mission: FleetMission, now: Long): Float =
        if (mission.arrivalTime > mission.departureTime) {
            ((now - mission.departureTime).toFloat() / (mission.arrivalTime - mission.departureTime).toFloat())
                .coerceIn(0f, 1f)
        } else {
            1f
        }

    private fun bezier(a: FloatArray, b: FloatArray, c: FloatArray, t: Float): FloatArray {
        val s = 1f - t
        return floatArrayOf(
            s * s * a[0] + 2 * s * t * b[0] + t * t * c[0],
            s * s * a[1] + 2 * s * t * b[1] + t * t * c[1],
            s * s * a[2] + 2 * s * t * b[2] + t * t * c[2],
        )
    }

    private fun projectPoint(
        x: Float,
        y: Float,
        z: Float,
        vp: FloatArray,
        w: Int,
        h: Int,
        projection: ScreenProjection?,
        index: Int,
        radiusPx: Float = 0f,
        onScreenOnly: Boolean = false,
    ) {
        if (projection == null) return
        if (index >= projection.count) return
        tmp[0] = x; tmp[1] = y; tmp[2] = z; tmp[3] = 1f
        Matrix.multiplyMV(tmp, 0, vp, 0, tmp, 0)
        val clipW = tmp[3]
        val ndcX = if (clipW != 0f) tmp[0] / clipW else 0f
        val ndcY = if (clipW != 0f) tmp[1] / clipW else 0f
        val ndcZ = if (clipW != 0f) tmp[2] / clipW else 0f
        val sx = (ndcX * 0.5f + 0.5f) * w
        val sy = (1f - (ndcY * 0.5f + 0.5f)) * h
        val inFront = clipW > 0f && ndcZ in -1f..1f
        // Планета-якорь за границей экрана не держит маркеры: их лучше скрыть,
        // чем прилипать к краю экрана.
        val visible = inFront && (!onScreenOnly || (ndcX in -1f..1f && ndcY in -1f..1f))
        projection.publish(index, sx, sy, visible)
        if (radiusPx > 0f) projection.publishRadius(index, radiusPx)
    }

    /**
     * [V26-01] Один слот фиксированного пула варп-эффектов.
     *
     * Поля переиспользуются между событиями, поэтому на кадр не создаётся ни
     * одного нового объекта или массива.
     */
    private class WarpSlot {
        var missionId: String? = null
        var enter: Boolean = true
        var startMs: Long = 0L
        var endMs: Long = 0L
        var factionKind: Int = WARP_KIND_AEGIS
        var sizeBase: Float = 0f
        val pos = FloatArray(3)
        val fwd = FloatArray(3)
    }

    /**
     * [V26-01] Взводит эффект входа (первые ~700 мс полёта) и выхода (вспышка
     * в точке прибытия ~690 мс) по реальным миссиям сцены.
     */
    private fun updateWarpEffects(nowMs: Long, missions: List<FleetMission>, poses: List<ShipPose?>) {
        for (i in missions.indices) {
            val mission = missions[i]
            val pose = poses.getOrNull(i) ?: continue
            // [V39-01] Внутрисистемный перелёт идёт субсветом: варп-разрыв,
            // вспышка входа/выхода и растяжение остаются только у
            // межсистемных прыжков (у них есть участок `crossSystemLegs`).
            if (!scene.crossSystemLegs.containsKey(mission.missionId)) continue
            val sinceDeparture = nowMs - mission.departureTime
            if (sinceDeparture >= 0L && sinceDeparture <= WARP_ENTER_MS) {
                spawnWarpEffect(mission.missionId, true, pose, nowMs, warpKindFor(mission))
            }
            val sinceArrival = nowMs - mission.arrivalTime
            if (sinceArrival >= 0L && sinceArrival <= WARP_EXIT_MS) {
                spawnWarpEffect(mission.missionId, false, pose, nowMs, warpKindFor(mission))
            }
        }
    }

    /** Фракционный вид эффекта: свой флот — палитра игрока, враг — `XYLAR`. */
    private fun warpKindFor(mission: FleetMission): Int = when {
        scene.hostileMissionIds.contains(mission.missionId) -> WARP_KIND_XYLAR
        playerFaction == Faction.VESPERA -> WARP_KIND_VESPERA
        playerFaction == Faction.XYLAR -> WARP_KIND_XYLAR
        else -> WARP_KIND_AEGIS
    }

    private fun spawnWarpEffect(
        missionId: String,
        enter: Boolean,
        pose: ShipPose,
        nowMs: Long,
        factionKind: Int,
    ) {
        var free: WarpSlot? = null
        for (i in warpSlots.indices) {
            val slot = warpSlots[i]
            if (slot.missionId == missionId && slot.enter == enter && nowMs < slot.endMs) return
            if (free == null && (slot.missionId == null || nowMs >= slot.endMs)) free = slot
            if (slot.missionId == missionId && slot.enter == enter) free = slot
        }
        val slot = free ?: return
        val duration = if (enter) WARP_ENTER_MS else WARP_EXIT_MS
        slot.missionId = missionId
        slot.enter = enter
        slot.startMs = nowMs
        slot.endMs = nowMs + duration
        slot.factionKind = factionKind
        slot.sizeBase = if (enter) WARP_ENTER_SIZE else WARP_EXIT_SIZE
        slot.pos[0] = pose.pos[0]
        slot.pos[1] = pose.pos[1]
        slot.pos[2] = pose.pos[2]
        slot.fwd[0] = pose.fwd[0]
        slot.fwd[1] = pose.fwd[1]
        slot.fwd[2] = pose.fwd[2]
        markActive()
    }

    /** Базис плоскости, перпендикулярной оси прыжка (кольца VESPERA). */
    private fun axisPlaneBasis(fx: Float, fy: Float, fz: Float, vx: Float, vy: Float, vz: Float) {
        var rx = fy * vz - fz * vy
        var ry = fz * vx - fx * vz
        var rz = fx * vy - fy * vx
        var len = sqrt(rx * rx + ry * ry + rz * rz)
        if (len < 1e-4f) {
            rx = 1f
            ry = 0f
            rz = 0f
            len = 1f
        }
        rx /= len
        ry /= len
        rz /= len
        warpAxisX[0] = rx
        warpAxisX[1] = ry
        warpAxisX[2] = rz
        val ux = fy * rz - fz * ry
        val uy = fz * rx - fx * rz
        val uz = fx * ry - fy * rx
        val uLen = sqrt(ux * ux + uy * uy + uz * uz).coerceAtLeast(1e-4f)
        warpAxisY[0] = ux / uLen
        warpAxisY[1] = uy / uLen
        warpAxisY[2] = uz / uLen
    }

    /**
     * [V26-01] Рисует живые варп-эффекты: аддитивный блендинг, `glDepthMask(false)`
     * с включённым `GL_DEPTH_TEST`, альфа уходит в ноль до края квада.
     */
    private fun drawWarpEffects(nowMs: Long, baseBlend: Float, eyeX: Float, eyeY: Float, eyeZ: Float) {
        val warpProgram = programs?.warp ?: return
        // На экране БАЗА варп-эффекты гаснут вместе с остальными объектами системы.
        val systemFade = (1f - baseBlend).coerceIn(0f, 1f)
        var stateSet = false
        for (i in warpSlots.indices) {
            val slot = warpSlots[i]
            if (slot.missionId == null) continue
            if (nowMs >= slot.endMs) {
                slot.missionId = null
                continue
            }
            val span = (slot.endMs - slot.startMs).coerceAtLeast(1L).toFloat()
            val phase = ((nowMs - slot.startMs).toFloat() / span).coerceIn(0f, 1f)
            val envelope = if (phase < 0.20f) phase / 0.20f else (1f - phase) / 0.80f
            val alpha = (envelope * envelope * 1.35f).coerceIn(0f, 1f) * systemFade
            if (alpha < 0.01f) continue
            if (!stateSet) {
                GLES30.glEnable(GLES30.GL_DEPTH_TEST)
                GLES30.glDepthFunc(GLES30.GL_LEQUAL)
                GLES30.glEnable(GLES30.GL_BLEND)
                GLES30.glBlendFunc(GLES30.GL_SRC_ALPHA, GLES30.GL_ONE)
                GLES30.glDepthMask(false)
                stateSet = true
            }
            val px = slot.pos[0]
            val py = slot.pos[1]
            val pz = slot.pos[2]
            val fx = slot.fwd[0]
            val fy = slot.fwd[1]
            val fz = slot.fwd[2]
            val size = slot.sizeBase * (0.55f + 0.45f * phase)
            val core = when (slot.factionKind) {
                WARP_KIND_VESPERA -> WARP_VESPERA_CORE
                WARP_KIND_XYLAR -> WARP_XYLAR_CORE
                else -> WARP_AEGIS_CORE
            }
            val tint = when (slot.factionKind) {
                WARP_KIND_VESPERA -> WARP_VESPERA_ACCENT
                WARP_KIND_XYLAR -> WARP_XYLAR_ACCENT
                else -> WARP_AEGIS_ACCENT
            }
            warpProgram.use()
            warpProgram.setMat4("uViewProj", vpMatrix)
            warpProgram.setVec3("uCenter", px, py, pz)
            warpProgram.setInt("uKind", slot.factionKind)
            warpProgram.setFloat("uPhase", phase)
            warpProgram.setFloat("uAlpha", alpha)
            warpProgram.setFloat("uTime", (nowMs % 100000L) / 1000f)
            warpProgram.setVec3("uColorA", core.r, core.g, core.b)
            warpProgram.setVec3("uColorB", tint.r, tint.g, tint.b)

            // Базовый проход: кольца VESPERA лежат в плоскости, перпендикулярной
            // оси прыжка; кольцо AEGIS и разлом XYLAR — билборд камеры.
            warpProgram.setInt("uMode", 0)
            if (slot.factionKind == WARP_KIND_VESPERA) {
                axisPlaneBasis(fx, fy, fz, eyeX - px, eyeY - py, eyeZ - pz)
            } else {
                warpAxisX[0] = viewMatrix[0]
                warpAxisX[1] = viewMatrix[1]
                warpAxisX[2] = viewMatrix[2]
                warpAxisY[0] = viewMatrix[4]
                warpAxisY[1] = viewMatrix[5]
                warpAxisY[2] = viewMatrix[6]
            }
            warpProgram.setVec3("uAxisX", warpAxisX[0], warpAxisX[1], warpAxisX[2])
            warpProgram.setVec3("uAxisY", warpAxisY[0], warpAxisY[1], warpAxisY[2])
            warpProgram.setFloat("uSizeX", size)
            warpProgram.setFloat("uSizeY", size)
            meshCache.get(MeshKeys.QUAD).draw()

            if (slot.factionKind == WARP_KIND_AEGIS) {
                // Второй проход: продольное растяжение строго по курсу корабля.
                val vx = eyeX - px
                val vy = eyeY - py
                val vz = eyeZ - pz
                var axx = fy * vz - fz * vy
                var axy = fz * vx - fx * vz
                var axz = fx * vy - fy * vx
                var axLen = sqrt(axx * axx + axy * axy + axz * axz)
                if (axLen < 1e-4f) {
                    axx = 1f
                    axy = 0f
                    axz = 0f
                    axLen = 1f
                }
                warpAxisX[0] = axx / axLen
                warpAxisX[1] = axy / axLen
                warpAxisX[2] = axz / axLen
                warpProgram.setInt("uMode", 1)
                warpProgram.setVec3("uAxisX", warpAxisX[0], warpAxisX[1], warpAxisX[2])
                warpProgram.setVec3("uAxisY", fx, fy, fz)
                warpProgram.setFloat("uSizeX", size * 0.42f)
                warpProgram.setFloat("uSizeY", size * 3.4f)
                meshCache.get(MeshKeys.QUAD).draw()
            }
        }
        if (stateSet) {
            GLES30.glDepthMask(true)
            GLES30.glBlendFunc(GLES30.GL_SRC_ALPHA, GLES30.GL_ONE_MINUS_SRC_ALPHA)
        }
    }

    private fun drawGlowBillboard(
        center: FloatArray,
        size: Float,
        color: Rgba,
        intensity: Float,
        falloff: Float,
        viewProj: FloatArray,
        eyeX: Float, eyeY: Float, eyeZ: Float,
    ) {
        val glowProgram = programs?.glow ?: return
        // [V48] Билборд сам включает аддитивный блендинг без записи глубины:
        // никакое предыдущее состояние слоя не может записать квад сплошным
        // светлым квадратом поверх планеты.
        GLES30.glEnable(GLES30.GL_BLEND)
        GLES30.glDepthMask(false)
        GLES30.glBlendFunc(GLES30.GL_SRC_ALPHA, GLES30.GL_ONE)
        // Камера в мировом пространстве — это СТОЛБЦЫ view-матрицы (Matrix
        // хранит их по 4 float). Раньше брались строки (то есть обратный
        // поворот), и квад разворачивался в глубь экрана: билборд выходил
        // сдвинутым и искажённым по перспективе вместо круга перед камерой.
        val right = glowRight
        right[0] = viewMatrix[0]; right[1] = viewMatrix[1]; right[2] = viewMatrix[2]
        val up = glowUp
        up[0] = viewMatrix[4]; up[1] = viewMatrix[5]; up[2] = viewMatrix[6]
        glowProgram.use()
        glowProgram.setMat4("uViewProj", viewProj)
        glowProgram.setVec3("uCenter", center[0], center[1], center[2])
        glowProgram.setVec3("uCameraRight", right[0], right[1], right[2])
        glowProgram.setVec3("uCameraUp", up[0], up[1], up[2])
        glowProgram.setFloat("uSize", size)
        glowProgram.setFloat("uStretch", 1f)
        glowProgram.setVec3("uColor", color.r, color.g, color.b)
        glowProgram.setFloat("uIntensity", intensity)
        glowProgram.setFloat("uFalloff", falloff)
        meshCache.get(MeshKeys.QUAD).draw()
        GLES30.glDepthMask(false)
    }

    private fun drawBeam(start: FloatArray, end: FloatArray, width: Float, color: Rgba, intensity: Float, viewProj: FloatArray) {
        val dx = end[0] - start[0]
        val dy = end[1] - start[1]
        val dz = end[2] - start[2]
        val length = sqrt(dx * dx + dy * dy + dz * dz).coerceAtLeast(1e-4f)
        val zx = dx / length
        val zy = dy / length
        val zz = dz / length
        var ux = 0f; var uy = 1f; var uz = 0f
        if (kotlin.math.abs(zy) > 0.99f) { ux = 1f; uy = 0f; uz = 0f }
        // xAxis = normalize(cross(up, z))
        val cx = uy * zz - uz * zy
        val cy = uz * zx - ux * zz
        val cz = ux * zy - uy * zx
        val clen = sqrt(cx * cx + cy * cy + cz * cz).coerceAtLeast(1e-4f)
        val xx = cx / clen
        val xy = cy / clen
        val xz = cz / clen
        // yAxis = cross(z, x)
        val yx = zy * xz - zz * xy
        val yy = zz * xx - zx * xz
        val yz = zx * xy - zy * xx

        val m = beamModel
        m[0] = xx * width; m[1] = xy * width; m[2] = xz * width; m[3] = 0f
        m[4] = yx * width; m[5] = yy * width; m[6] = yz * width; m[7] = 0f
        m[8] = zx * length; m[9] = zy * length; m[10] = zz * length; m[11] = 0f
        m[12] = start[0]; m[13] = start[1]; m[14] = start[2]; m[15] = 1f

        val beamProgram = programs?.beam ?: return
        Matrix.multiplyMM(beamMvp, 0, viewProj, 0, m, 0)
        beamProgram.use()
        beamProgram.setMat4("uMvp", beamMvp)
        beamProgram.setVec3("uColor", color.r, color.g, color.b)
        beamProgram.setFloat("uIntensity", intensity)
        beamProgram.setFloat("uTime", (System.currentTimeMillis() % 100000) / 1000f)
        meshCache.get(MeshKeys.BEAM).draw()
    }

    fun release() {
        if (isReleased) return
        isReleased = true
        meshCache.release()
        textureProvider.release()
        programs?.release()
        programs = null
    }

    /**
     * Игровое время в секундах, но без потери точности: берётся остаток от суток.
     * Float не может хранить epoch-мс, поэтому фазу считаем в Double.
     */
    private fun simulationSeconds(nowMs: Long): Double =
        (nowMs / 1000.0) % SIMULATION_WRAP_SECONDS

    /**
     * Угол планеты на орбите: неподвижный (та же формула, что в core),
     * поэтому в режиме системы планеты не смещаются во время просмотра.
     * Живое вращение оставлено флотам и аномалиям.
     */
    /**
     * [V44] Медленное орбитальное движение: плонный оборот `15–29 минут`
     * (период растёт с номером орбиты). Фаза детерминирована от `id` планеты,
     * поэтому два клиента видят одну картину. `systemOrbitSpeedMultiplier = 0`
     * останавливает планеты.
     */
    /**
     * [V57] Детерминированное разведение планет по разным квадрантам системы:
     * соседние орбиты гарантированно разнесены минимум на `75–90°`, поэтому
     * планеты никогда не слипаются вертикальной стопкой над Солнцем.
     */
    private fun orbitAngle(planet: Planet, index: Int, nowMs: Long): Double {
        val sorted = scene.planets.sortedWith(compareBy<Planet> { it.orbit }.thenBy { it.id })
        val count = sorted.size.coerceAtLeast(1)
        val rank = sorted.indexOfFirst { it.id == planet.id }.takeIf { it >= 0 } ?: index
        // Базовый сдвиг системы (0.32..0.72 рад), чтобы планеты не вставали строго на 12/6 часов.
        val sysHash = (planet.systemId.hashCode() and 0x7fffffff) % 100
        val baseOffset = 0.34 + (sysHash / 100.0) * 0.38
        // Разнос по квадрантам: для <=4 планет шаг >= 90°, для 5+ — 135°/золотой сдвиг
        // с гарантированным угловым разносом соседних орбит >= 75–90°.
        val quadrantStep = when {
            count <= 1 -> 0.0
            count == 2 -> Math.PI
            count == 3 -> 2.0 * Math.PI / 3.0
            count == 4 -> Math.PI * 0.5
            else -> 2.0 * Math.PI / count
        }
        // Перестановка для 5+ планет — биекция на 0 until count, разводящая соседние орбиты через сектор.
        val slot = if (count >= 5) {
            (rank / 2) + if (rank % 2 == 0) 0 else (count + 1) / 2
        } else {
            rank
        }
        // Микро-джиттер ±6° (0.10 рад) сохраняет живую асимметрию без риска слипания.
        val jitter = (((planet.id.hashCode() and 0x7fffffff) % 21) - 10) * 0.01
        val phase = baseOffset + slot * quadrantStep + jitter
        val speed = tuner.systemOrbitSpeedMultiplier
        if (speed <= 0.001f) return phase
        val orbitStep = (planet.orbit - 1).coerceAtLeast(0)
        val periodSec = ORBIT_PERIOD_BASE_SEC + ORBIT_PERIOD_STEP_SEC * orbitStep
        return phase + OrbitalMotion.seconds(nowMs) * (2.0 * Math.PI) * speed / periodSec
    }

    /**
     * [V44] Визуальный радиус планеты: крупный в `СИСТЕМЕ`, базовый на `БАЗЕ`.
     * На переходе в `БАЗУ` масштаб интерполируется по `baseBlend`, поэтому
     * огромная планета не вспыхивает одним кадром.
     */
    private fun planetRenderRadius(isBase: Boolean, baseBlend: Float): Float {
        val systemScale = tuner.systemPlanetScale.coerceIn(0.4f, 2.5f)
        return if (isBase) {
            PLANET_RENDER_RADIUS *
                (1f + (systemScale - 1f) * (1f - smoothstep01(baseBlend))) *
                tuner.basePlanetScale.coerceIn(0.4f, 2.5f)
        } else {
            PLANET_RENDER_RADIUS * systemScale
        }
    }

    /**
     * [V44] Тактическая геометрия `СИСТЕМЫ` по GoF:A: сжатый нелинейный шаг
     * орбит. `systemOrbitStepCompression < 1` даёт широкий внутренний шаг и
     * плотный внешний, поэтому вся система вписывается в безопасный овал
     * между верхним баром и нижним доком.
     */
    private fun orbitRadiusFor(orbit: Int): Float {
        val orbits = scene.planets.map { it.orbit }.distinct().sorted()
        val scale = tuner.systemOrbitScale.coerceIn(0.3f, 3f)
        if (orbits.size <= 1) return ORBIT_INNER_RADIUS * scale
        val idx = orbits.indexOf(orbit).coerceAtLeast(0).toFloat()
        val maxIdx = (orbits.size - 1).toFloat().coerceAtLeast(1f)
        val t = (idx / maxIdx).coerceIn(0f, 1f)
        val p = tuner.systemOrbitStepCompression.coerceIn(0.3f, 1.5f)
        val shaped = Math.pow(t.toDouble(), p.toDouble()).toFloat()
        return (ORBIT_INNER_RADIUS + (ORBIT_OUTER_RADIUS - ORBIT_INNER_RADIUS) * shaped) * scale
    }

    /** Позиция планеты в 3D-пространстве системы (живой орбитальный угол). */
    private fun planetWorldPosInto(planet: Planet, index: Int, nowMs: Long, out: FloatArray) {
        val radius = orbitRadiusFor(planet.orbit)
        val angle = orbitAngle(planet, index, nowMs)
        out[0] = (cos(angle) * radius).toFloat()
        out[1] = (0.15 * sin(angle * 0.7 + index)).toFloat()
        out[2] = (sin(angle) * radius).toFloat()
    }

    /**
     * [V63c] Сдержанная 3D-индикация орбитальной процедуры на аномалии.
     *
     * Мирная цель: пульсирующее циановое свечение, тонкий вертикальный луч и
     * расходящееся кольцо сканирования. Боевая цель: короткие периодические
     * трассеры от прибывшего флота к аномалии и вспышка в точке попадания.
     * Используются существующие `beam`/`glow`/`ring` без правки шейдеров.
     */
    private fun drawAnomalyOrbitProcedureVfx(
        missions: List<FleetMission>,
        missionPoses: List<ShipPose?>,
        anomalies: List<SpaceAnomaly>,
        nowMs: Long,
        eyeX: Float,
        eyeY: Float,
        eyeZ: Float,
    ) {
        var stateReady = false
        fun beginDraw() {
            if (stateReady) return
            stateReady = true
            GLES30.glEnable(GLES30.GL_DEPTH_TEST)
            GLES30.glDepthFunc(GLES30.GL_LEQUAL)
            GLES30.glDepthMask(false)
            GLES30.glEnable(GLES30.GL_BLEND)
            GLES30.glBlendFunc(GLES30.GL_SRC_ALPHA, GLES30.GL_ONE)
            GLES30.glDisable(GLES30.GL_CULL_FACE)
        }
        missions.forEachIndexed { index, mission ->
            if (mission.status != MissionStatus.ARRIVED) return@forEachIndexed
            val anomalyId = mission.targetAnomalyId ?: return@forEachIndexed
            val anomalyIndex = anomalies.indexOfFirst { it.id == anomalyId }
            if (anomalyIndex < 0) return@forEachIndexed
            val anomaly = anomalies[anomalyIndex]
            if (!anomaly.isActiveAt(nowMs)) return@forEachIndexed
            val pose = missionPoses.getOrNull(index) ?: return@forEachIndexed
            val target = anomalyWorldPos(anomaly, anomalyIndex)
            if (anomaly.isPeaceful) {
                beginDraw()
                val pulse = 0.5f + 0.5f * sin(((nowMs % 1600L) / 1600f) * TWO_PI)
                val scanColor = PROCEDURE_SCAN_CYAN
                glowCenter[0] = target[0]
                glowCenter[1] = target[1]
                glowCenter[2] = target[2]
                drawGlowBillboard(
                    center = glowCenter,
                    size = 0.46f + 0.14f * pulse,
                    color = scanColor,
                    intensity = 0.28f + 0.30f * pulse,
                    falloff = 2.6f,
                    viewProj = vpMatrix,
                    eyeX = eyeX, eyeY = eyeY, eyeZ = eyeZ,
                )
                beamStart[0] = target[0]
                beamStart[1] = target[1] - 0.48f
                beamStart[2] = target[2]
                beamEnd[0] = target[0]
                beamEnd[1] = target[1] + 0.64f
                beamEnd[2] = target[2]
                drawBeam(beamStart, beamEnd, 0.016f, scanColor, 0.28f + 0.34f * pulse, vpMatrix)
                val ringPhase = ((nowMs % 1900L) / 1900f)
                val ringRadius = 0.18f + 0.34f * ringPhase
                val ringAlpha = (1f - ringPhase) * (0.32f + 0.26f * pulse)
                drawAnomalyScanRing(target, ringRadius, scanColor, ringAlpha)
            } else {
                val seed = mission.missionId.hashCode() and 0x7fffffff
                val cycleMs = 1500L + (seed % 400).toLong()
                val burstMs = 240L
                val phaseMs = (nowMs + seed) % cycleMs
                if (phaseMs >= burstMs) return@forEachIndexed
                beginDraw()
                val k = phaseMs / burstMs.toFloat()
                val flash = (1f - k) * (1f - k)
                val fireColor = PROCEDURE_FIRE_WARM
                val startX = pose.pos[0]
                val startY = pose.pos[1]
                val startZ = pose.pos[2]
                val endX = target[0]
                val endY = target[1]
                val endZ = target[2]
                beamStart[0] = startX
                beamStart[1] = startY
                beamStart[2] = startZ
                beamEnd[0] = endX
                beamEnd[1] = endY
                beamEnd[2] = endZ
                drawBeam(beamStart, beamEnd, 0.012f, fireColor, 0.20f + 0.35f * flash, vpMatrix)
                val head = k.coerceIn(0.04f, 1f)
                val tail = (head - 0.16f).coerceAtLeast(0f)
                beamStart[0] = startX + (endX - startX) * tail
                beamStart[1] = startY + (endY - startY) * tail
                beamStart[2] = startZ + (endZ - startZ) * tail
                beamEnd[0] = startX + (endX - startX) * head
                beamEnd[1] = startY + (endY - startY) * head
                beamEnd[2] = startZ + (endZ - startZ) * head
                drawBeam(beamStart, beamEnd, 0.022f, fireColor, 0.85f * flash, vpMatrix)
                glowCenter[0] = endX
                glowCenter[1] = endY
                glowCenter[2] = endZ
                drawGlowBillboard(
                    center = glowCenter,
                    size = 0.18f + 0.16f * flash,
                    color = fireColor,
                    intensity = 0.65f * flash,
                    falloff = 2.4f,
                    viewProj = vpMatrix,
                    eyeX = eyeX, eyeY = eyeY, eyeZ = eyeZ,
                )
            }
        }
        if (stateReady) {
            GLES30.glBlendFunc(GLES30.GL_SRC_ALPHA, GLES30.GL_ONE_MINUS_SRC_ALPHA)
            GLES30.glDepthMask(true)
        }
    }

    /** [V63c] Кольцо сканирования аномалии в плоскости эклиптики. */
    private fun drawAnomalyScanRing(
        center: FloatArray,
        radius: Float,
        color: Rgba,
        alpha: Float,
    ) {
        if (alpha <= 0.01f) return
        val ringProgram = programs?.ring ?: return
        val m = ringModel
        Matrix.setIdentityM(m, 0)
        Matrix.translateM(m, 0, center[0], center[1], center[2])
        Matrix.scaleM(m, 0, radius, 1f, radius)
        val mvp = ringMvp
        Matrix.multiplyMM(mvp, 0, vpMatrix, 0, m, 0)
        ringProgram.use()
        ringProgram.setMat4("uMvp", mvp)
        ringProgram.setMat4("uModel", m)
        ringProgram.setVec3("uColor", color.r, color.g, color.b)
        ringProgram.setFloat("uAlpha", alpha)
        ringProgram.setFloat("uDash", 0f)
        meshCache.get(MeshKeys.RING).draw()
    }

    /**
     * [V39-02] Иконки событий/аномалий финальным проходом без теста глубины.
     *
     * Маркеры стоят на эклиптике и раньше проваливались под линии орбит и
     * диски планет. Глубина отключается только на этот проход и сразу
     * включается обратно, чтобы следующий кадр начинался с обычного состояния.
     */
    private fun drawAnomalyMarkers(
        shipProgram: GlProgram,
        anomalies: List<SpaceAnomaly>,
        now: Long,
        eyeX: Float,
        eyeY: Float,
        eyeZ: Float,
    ) {
        val holoProgram = programs?.holo ?: return
        GLES30.glDisable(GLES30.GL_DEPTH_TEST)
        GLES30.glDepthMask(false)
        GLES30.glEnable(GLES30.GL_BLEND)
        GLES30.glBlendFunc(GLES30.GL_SRC_ALPHA, GLES30.GL_ONE)
        anomalies.forEachIndexed { index, anomaly ->
            if (!anomaly.isActiveAt(now)) return@forEachIndexed
            val pos = anomalyWorldPos(anomaly, index)
            val ax = pos[0]
            val ay = pos[1]
            val az = pos[2]
            // Размер маркера привязан к дистанции камеры: при сильном
            // приближении он ужимается и не раздувается на четверть экрана.
            val camDx = ax - eyeX
            val camDy = ay - eyeY
            val camDz = az - eyeZ
            val camDistance = sqrt(camDx * camDx + camDy * camDy + camDz * camDz)
            val markerScale = (ANOMALY_MARKER_BASE_SCALE * (camDistance / ANOMALY_MARKER_REFERENCE_DISTANCE))
                .coerceIn(ANOMALY_MARKER_MIN_SCALE, ANOMALY_MARKER_MAX_SCALE)
            // [V48] Палитра Visor HUD v2.2: мирный сигнал — циан,
            // боевой контакт — янтарный/алый. Кислотно-жёлтый куб убран.
            val peaceful = anomaly.isPeaceful
            val core = if (peaceful) Rgba(0.42f, 0.88f, 1.0f) else Rgba(1.0f, 0.50f, 0.28f)
            val accentColor = if (peaceful) Rgba(0.28f, 0.72f, 1.0f) else Rgba(1.0f, 0.30f, 0.22f)
            glowCenter[0] = ax; glowCenter[1] = ay; glowCenter[2] = az
            holoProgram.use()
            holoProgram.setMat4("uViewProj", vpMatrix)
            holoProgram.setVec3("uCenter", ax, ay, az)
            holoProgram.setVec3("uCameraRight", viewMatrix[0], viewMatrix[1], viewMatrix[2])
            holoProgram.setVec3("uCameraUp", viewMatrix[4], viewMatrix[5], viewMatrix[6])
            holoProgram.setFloat("uSize", markerScale * ANOMALY_MARKER_GLOW_RATIO)
            holoProgram.setFloat("uStretch", 1f)
            holoProgram.setVec3("uColor", core.r, core.g, core.b)
            holoProgram.setVec3("uAccent", accentColor.r, accentColor.g, accentColor.b)
            holoProgram.setFloat("uIntensity", 1f)
            holoProgram.setFloat("uTime", (now % 100000L) / 1000f)
            holoProgram.setFloat("uHostile", if (peaceful) 0f else 1f)
            meshCache.get(MeshKeys.QUAD).draw()
        }
        GLES30.glBlendFunc(GLES30.GL_SRC_ALPHA, GLES30.GL_ONE_MINUS_SRC_ALPHA)
        GLES30.glDepthMask(true)
        GLES30.glEnable(GLES30.GL_DEPTH_TEST)
    }

    /**
     * [V39-01] Запоминает точку старта обратного рейса по прошлому кадру.
     *
     * Вызывается ДО расчёта поз текущего кадра: в кадре смены фазы берётся
     * позиция флотов из предыдущего кадра, то есть ровно то место, где корабль
     * был на орбите. Пары живут, пока живёт миссия.
     */
    private fun captureReturnStarts(missions: List<FleetMission>) {
        for (mission in missions) {
            if (mission.status != MissionStatus.RETURNING) continue
            if (returnStartByMission.containsKey(mission.missionId)) continue
            val previous = lastPoseByMission[mission.missionId] ?: continue
            returnStartByMission[mission.missionId] = floatArrayOf(previous[0], previous[1], previous[2])
        }
        if (returnStartByMission.size > missions.size || lastPoseByMission.size > missions.size) {
            val alive = missions.mapTo(HashSet(missions.size)) { it.missionId }
            returnStartByMission.keys.retainAll(alive)
            lastPoseByMission.keys.retainAll(alive)
        }
    }

    /** [V39-01] Кэш позиций флотов прошлого кадра (без аллокаций на кадр). */
    private fun rememberMissionPoses(missions: List<FleetMission>, poses: List<ShipPose?>) {
        for (i in missions.indices) {
            val pose = poses.getOrNull(i) ?: continue
            val buf = lastPoseByMission.getOrPut(missions[i].missionId) { FloatArray(3) }
            buf[0] = pose.pos[0]
            buf[1] = pose.pos[1]
            buf[2] = pose.pos[2]
        }
    }

    /** Статичная 3D-позиция сигнала/аномалии (без орбитального движения). */
    private fun anomalyWorldPos(anomaly: SpaceAnomaly, index: Int): FloatArray {
        val (ax, _, az) = OrbitalMotion.staticAnomalyPosition(index, anomaly)
        // [V40-02] Одна точка привязки для 3D-маркера, 2D-рамки и тапа:
        // маркер события стоит строго на эклиптике (`Y = 0`).
        return floatArrayOf(ax, 0f, az)
    }

    /**
     * Тонкая орбитальная линия ровно по центру планеты.
     * Depth-тест включён (диск планеты перекрывает дальнюю часть кольца),
     * глубина не пишется, чтобы линии не спорили друг с другом.
     */
    /**
     * [A3] Кольцо в локальной плоскости планеты: центр + матрица поворота
     * планеты (`наклон + спин`). Корабли патруля считаются той же матрицей.
     */
    private fun drawLocalOrbitRing(
        center: FloatArray,
        rotation: FloatArray,
        radius: Float,
        alpha: Float,
        dash: Float = 0f,
    ) {
        if (alpha <= 0.01f) return
        val ringProgram = programs?.ring ?: return
        val m = ringModel
        Matrix.setIdentityM(m, 0)
        Matrix.translateM(m, 0, center[0], center[1], center[2])
        // `multiplyMM` не принимает результат, совпадающий с аргументами.
        Matrix.multiplyMM(ringTmp, 0, m, 0, rotation, 0)
        System.arraycopy(ringTmp, 0, m, 0, 16)
        Matrix.scaleM(m, 0, radius, 1f, radius)
        val mvp = ringMvp
        Matrix.multiplyMM(mvp, 0, vpMatrix, 0, m, 0)
        GLES30.glEnable(GLES30.GL_DEPTH_TEST)
        GLES30.glDepthMask(false)
        GLES30.glEnable(GLES30.GL_BLEND)
        // [V50] Сплошные локальные дуги светятся аддитивно; пунктир остаётся обычным.
        if (dash <= 0.5f) {
            GLES30.glBlendFunc(GLES30.GL_SRC_ALPHA, GLES30.GL_ONE)
        } else {
            GLES30.glBlendFunc(GLES30.GL_SRC_ALPHA, GLES30.GL_ONE_MINUS_SRC_ALPHA)
        }
        ringProgram.use()
        ringProgram.setMat4("uMvp", mvp)
        ringProgram.setMat4("uModel", m)
        ringProgram.setVec3("uColor", accent.r, accent.g, accent.b)
        ringProgram.setFloat("uAlpha", alpha)
        ringProgram.setFloat("uDash", dash)
        meshCache.get(MeshKeys.RING).draw()
        if (dash <= 0.5f) {
            GLES30.glBlendFunc(GLES30.GL_SRC_ALPHA, GLES30.GL_ONE_MINUS_SRC_ALPHA)
        }
        GLES30.glDepthMask(true)
    }

    private fun drawOrbitRing(radius: Float, alpha: Float = 0.32f, dash: Float = 0f) {
        val ringProgram = programs?.ring ?: return
        val m = ringModel
        Matrix.setIdentityM(m, 0)
        // Кольцо лежит в плоскости орбит (y = 0) и совпадает с центром планеты.
        Matrix.scaleM(m, 0, radius, 1f, radius)
        val mvp = ringMvp
        Matrix.multiplyMM(mvp, 0, vpMatrix, 0, m, 0)
        GLES30.glEnable(GLES30.GL_DEPTH_TEST)
        GLES30.glDepthMask(false)
        GLES30.glEnable(GLES30.GL_BLEND)
        GLES30.glBlendFunc(GLES30.GL_SRC_ALPHA, GLES30.GL_ONE_MINUS_SRC_ALPHA)
        ringProgram.use()
        ringProgram.setMat4("uMvp", mvp)
        ringProgram.setMat4("uModel", m)
        ringProgram.setVec3("uColor", accent.r, accent.g, accent.b)
        ringProgram.setFloat("uAlpha", alpha)
        ringProgram.setFloat("uDash", dash)
        meshCache.get(MeshKeys.RING).draw()
        GLES30.glDepthMask(true)
    }

    private companion object {
        /** Визуальный радиус 3D-планет в системе (~1.55× от прежних 0.22f). */
        const val PLANET_RENDER_RADIUS = 0.34f

        /** Минимальная дистанция ручного зума (включая фокус на планете/корабле). */
        const val MIN_ZOOM_DISTANCE = PLANET_RENDER_RADIUS * 4f

        /** Максимальная дистанция обзорного зума. */
        const val MAX_ZOOM_DISTANCE = 18.0f

        /**
         * Визуальный радиус 3D-звезды в центре системы (+31% к 0.42f):
         * заметно крупнее планет (0.34f), но зазор до первой орбиты (1.4f)
         * остаётся ~0.5f на поверхности планеты.
         */
        const val STAR_RENDER_RADIUS = 0.55f

        /** [V57] Внутренний радиус тактической карты `СИСТЕМЫ` (единицы сцены). */
        const val ORBIT_INNER_RADIUS = 1.95f

        /** [V57] Внешний радиус тактической карты `СИСТЕМЫ`: просторный шаг орбит и безопасный зазор над доком. */
        const val ORBIT_OUTER_RADIUS = 3.65f

        /** [V44] Период полного оборота внутренней орбиты, секунды (`15 минут`). */
        const val ORBIT_PERIOD_BASE_SEC = 900.0

        /** [V44] Шаг периода на орбиту: внешние планеты оборачиваются медленнее. */
        const val ORBIT_PERIOD_STEP_SEC = 150.0

        /** Безопасный орбитальный радиус выхода/подлёта кораблей (`planetRadius * 1.85f`). */
        const val SAFE_ORBIT_RADIUS = PLANET_RENDER_RADIUS * 1.85f

        /** Отступ остановки при подлёте к аномалии. */
        const val ANOMALY_ORBIT_CLEARANCE = 0.26f

        /**
         * Дистанция плавного зума при фокусировке камеры на выбранной планете.
         * Не меньше `zNear (0.30) + PLANET_RENDER_RADIUS`: иначе ближняя
         * плоскость срезает край сферы.
         */
        const val FOCUS_ZOOM_DISTANCE = PLANET_RENDER_RADIUS * 6f

        /** [T1] Хвост высокого FPS после окончания жеста/перехода камеры. */
        const val ACTIVE_TAIL_MS = 1_200L

        /**
         * [V26-06] Дистанция плавного зума при фокусировке камеры на 3D-корабле
         * или патрульном флоте: корабль читается, а звезда остаётся за спиной.
         */
        const val SHIP_FOCUS_ZOOM_DISTANCE = PLANET_RENDER_RADIUS * 6.5f

        /** [V26-06] Окно доворота камеры на выбранный флот (мс). */
        const val FOCUS_ALIGN_MS = 900L

        /** [A4] Нижний предел зума фокуса: не ближе `45%` обзорной дистанции. */
        const val FOCUS_ZOOM_FLOOR_FACTOR = 0.45f

        /** [V43] БАЗА: свободный поворот планеты по `yaw`, градус на пиксель. */
        const val BASE_PLANET_YAW_DEG_PER_PX = 0.32f

        /** [V55] БАЗА и планетарный просмотр: строго вертикальная ось (`0°` наклона, `roll = 0`). */
        const val BASE_AXIAL_TILT_DEG = 0f

        /** [V55] БАЗА: ровно 2 тонкие сплошные орбитальные дуги. */
        const val BASE_ORBIT_ARC_COUNT = 2

        /** [V55] БАЗА: наклон орбитальных дуг только по X (`19°`), `0°` по Z. */
        const val BASE_ORBIT_ARC_TILT_X_DEG = 19f

        /** [V43] Фокус на колонии отпускается, когда камера отлетела на 60% обзора. */
        const val BASE_EXIT_RELEASE_FACTOR = 0.60f

        /** [V55] Подъём центра проекции СИСТЕМЫ в NDC (~10% высоты экрана), чтобы внешняя орбита не заходила за док. */
        const val SYSTEM_VIEW_LIFT_NDC = 0.20f

        /** Полный оборот для кратчайшего доворота по yaw. */
        const val TWO_PI = 6.2831855f

        /** [V40-01] Предел наклона камеры на БАЗЕ: ±22° от экватора. */
        const val BASE_PITCH_LIMIT = 0.3839724f

        /** [V40-01] Минимальная дистанция камеры до центра звезды (без пролёта сквозь солнце). */
        const val STAR_SAFE_CAMERA_RADIUS = STAR_RENDER_RADIUS * 2.6f

        /** [V42] Предел панорамирования тактического обзора по плоскости орбит. */
        const val MAX_PAN_RADIUS = 6.0f

        /**
         * [V26-04] При `baseBlend >= 0.85` сфера звезды и её корона имеют
         * альфу 0: на БАЗЕ остаётся только вектор солнечного света планеты.
         */
        const val BASE_STAR_FADE_END = 0.85f

        /** [V26-09] Количество декоративных кораблей гарнизона без флагмана. */
        const val ESCORT_DECOR_COUNT = 3

        /** [V42] Количество лёгких патрулей на орбите своей колонии (`БАЗА`). */
        const val PATROL_COUNT = ESCORT_DECOR_COUNT

        /** [A3] Корпус патруля БАЗЫ: тёмная сталь с холодным голубым оттенком. */
        val PATROL_HULL_COLOR = Rgba(0.34f, 0.42f, 0.52f)

        /** [V63c] Цвета индикации орбитальной процедуры на аномалиях. */
        private val PROCEDURE_SCAN_CYAN = Rgba(0.36f, 0.88f, 1f)
        private val PROCEDURE_FIRE_WARM = Rgba(1f, 0.46f, 0.24f)

        /** [V26-09] Масштаб декоративного корабля от масштаба носителя (~0.48×). */
        const val ESCORT_SCALE_FACTOR = 0.48f

        /** [V26-09] Орбита декоративных кораблей (без пересечения сферы). */
        const val ESCORT_ORBIT_FACTOR = 1.12f

        /**
         * Обзорная дистанция камеры системы: штатные 12.0f с учётом того же
         * приближения `× 1.28`, с которым обзор читается на `800×360`.
         * [V38-03] Это единственное место с приближением: старого
         * `applyZoom(1.28)` в `StarSystem3DView` больше нет, иначе возврат с
         * `БАЗЫ` давал другой масштаб системы.
         */
        const val OVERVIEW_DISTANCE = 12.0f / 1.28f

        /**
         * Смещение камеры вправо (в NDC), чтобы планета читалась крупно в левой
         * части экрана рядом со шторкой.
         * [V20-11] Сдвиг уменьшен с 0.40: при фокусе на чужой планете звезда
         * уходила в верхний левый угол под чипы `ОБЗОР СИСТЕМЫ / ПРОЛОГ`.
         */
        const val FOCUS_SCREEN_SHIFT_NDC = 0.34f

        /** Боковой сдвиг камеры (в NDC) при фокусе на корабле под карточку информации справа. */
        const val SHIP_FOCUS_SCREEN_SHIFT_NDC = 0.32f

        /** Радиус орбитального патруля стоящего флота/авианосца вокруг своей планеты. */
        const val STATIONED_PATROL_RADIUS = PLANET_RENDER_RADIUS * 1.75f

        /** Радиус орбитального патруля прибывшего на орбиту цели флота. */
        const val ARRIVED_PATROL_RADIUS = PLANET_RENDER_RADIUS * 1.90f

        /** tan(22.5°) для перспективной камеры с FOV = 45°. */
        const val TAN_HALF_FOV = 0.41421356f

        /** Радиус условной границы системы для маркеров межсистемных флотов. */
        const val SYSTEM_EDGE_RADIUS = 7.5f

        /** Радиус маркера аномалии на опорной дистанции камеры. */
        const val ANOMALY_MARKER_BASE_SCALE = 0.108f

        /** Дистанция камеры, на которой маркер имеет базовый радиус. */
        const val ANOMALY_MARKER_REFERENCE_DISTANCE = 7.0f

        /** Нижний предел размера маркера (сильный зум на корабле). */
        const val ANOMALY_MARKER_MIN_SCALE = 0.030f

        /** Верхний предел размера маркера (широкий обзор системы). */
        const val ANOMALY_MARKER_MAX_SCALE = 0.148f

        /** Ореол маркера аномалии относительно его радиуса. */
        const val ANOMALY_MARKER_GLOW_RATIO = 3.4f

        /** Период, после которого фаза заворачивается (сутки в секундах). */
        const val SIMULATION_WRAP_SECONDS = 86_400.0

        /** [V25-01] Длительность подлёта СИСТЕМА -> БАЗА (cubicOut). */
        const val BASE_APPROACH_MS = 500L

        /** [V25-01] Длительность возврата БАЗА -> СИСТЕМА. */
        const val BASE_EXIT_MS = 420L

        /**
         * [V26-04] Орбитальная дистанция экрана БАЗА: 3.3 × радиуса сферы.
         * Сфера занимает ~0.72 высоты кадра, поэтому левый, верхний и нижний
         * края не обрезаются и не залезают под HUD.
         */
        /** [V59b] +17% к дистанции камеры БАЗЫ под крупный HUD из V59a. */
        const val BASE_HUD_DISTANCE_MULTIPLIER = 1.17f

        /** [V59b] Лёгкий сдвиг влево в центр свободной зоны между левым баром и шторкой. */
        const val BASE_HUD_SHIFT_BIAS_NDC = 0.06f

        const val BASE_ORBIT_DISTANCE = PLANET_RENDER_RADIUS * 3.3f * BASE_HUD_DISTANCE_MULTIPLIER

        /** [V26-04/V59b] Безопасные пределы ручного зума на БАЗЕ. */
        const val BASE_ZOOM_MIN_DISTANCE = PLANET_RENDER_RADIUS * 3.2f
        const val BASE_ZOOM_MAX_DISTANCE = PLANET_RENDER_RADIUS * 5.0f

        /** [V25-01] Сдвиг планеты в левую половину экрана под Split-панель. */
        const val BASE_SCREEN_SHIFT_NDC = 0.36f

        // --- [V26-01] Фракционные варп-эффекты -----------------------------
        /** Максимум одновременных варп-вспышек (фиксированный пул, без аллокаций). */
        const val WARP_MAX_EFFECTS = 16

        /** Длительность эффекта входа в варп (мс). */
        const val WARP_ENTER_MS = 700L

        /** Длительность затухающей вспышки выхода из варпа (мс). */
        const val WARP_EXIT_MS = 690L

        /** Базовый радиус вспышки старта в мировых единицах сцены системы. */
        const val WARP_ENTER_SIZE = 0.85f

        /** Базовый радиус вспышки прибытия (крупнее — читается на зум-ауте). */
        const val WARP_EXIT_SIZE = 1.05f

        /** Идентификаторы вида эффекта в шейдере `WARP_FRAG`. */
        const val WARP_KIND_AEGIS = 0
        const val WARP_KIND_VESPERA = 1
        const val WARP_KIND_XYLAR = 2

        private val WARP_AEGIS_CORE = Rgba(0.80f, 0.97f, 1f)
        private val WARP_AEGIS_ACCENT = Rgba(0.22f, 0.72f, 1f)
        private val WARP_VESPERA_CORE = Rgba(1f, 0.90f, 0.55f)
        private val WARP_VESPERA_ACCENT = Rgba(1f, 0.62f, 0.16f)
        private val WARP_XYLAR_CORE = Rgba(0.55f, 1f, 0.78f)
        private val WARP_XYLAR_ACCENT = Rgba(0.12f, 0.95f, 0.72f)

        /** [V11-11] Якорь ПВО на поверхности сферы (тот же, что у 2D-выноски). */
        private val GEOSTATIONARY_LOCAL_DIR = run {
            val x = 0.84f; val y = 0.34f; val z = 0.42f
            val len = sqrt(x * x + y * y + z * z)
            floatArrayOf(x / len, y / len, z / len)
        }
    }

    private fun stationedCombatantFor(stationedFleet: Map<ShipType, Int>): CombatantType {
        val hulls = stationedFleet.filterValues { it > 0 }.keys.map { it.hull }.toSet()
        return when {
            ShipClass.CARRIER in hulls -> CombatantType.CARRIER
            ShipClass.BOMBER in hulls -> CombatantType.BOMBER
            ShipClass.FIGHTER in hulls -> CombatantType.FIGHTER
            ShipClass.INTERCEPTOR in hulls -> CombatantType.INTERCEPTOR
            ShipClass.CARGO in hulls -> CombatantType.CARGO
            else -> CombatantType.FIGHTER
        }
    }

    private fun missionCombatantFor(mission: FleetMission): CombatantType {
        if (mission.missionType == MissionType.TRANSPORT) return CombatantType.CARGO
        val hulls = mission.ships.keys.map { it.hull }.toSet()
        return when {
            ShipClass.CARRIER in hulls -> CombatantType.CARRIER
            ShipClass.BOMBER in hulls -> CombatantType.BOMBER
            ShipClass.FIGHTER in hulls -> CombatantType.FIGHTER
            ShipClass.INTERCEPTOR in hulls -> CombatantType.INTERCEPTOR
            ShipClass.CARGO in hulls -> CombatantType.CARGO
            mission.missionType == MissionType.SPY -> CombatantType.INTERCEPTOR
            else -> CombatantType.FIGHTER
        }
    }
}
