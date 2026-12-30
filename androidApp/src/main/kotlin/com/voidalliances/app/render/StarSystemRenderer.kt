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
import com.voidalliances.core.model.StarClass
import com.voidalliances.core.model.WarpJumpWindow
import com.voidalliances.core.render.CameraGoal
import com.voidalliances.core.render.CameraScene
import com.voidalliances.core.render.CameraVec
import com.voidalliances.core.render.FleetFocusPhase
import com.voidalliances.core.render.FleetTrajectory
import com.voidalliances.core.render.SystemCameraController
import com.voidalliances.core.render.SystemTapResolver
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
 * [V63g] Результат хит-теста тапа в 3D-сцене звёздной системы.
 */
sealed interface SystemTapTarget {
    data class PlanetTarget(val planet: Planet) : SystemTapTarget
    data class AnomalyTarget(val anomaly: SpaceAnomaly) : SystemTapTarget
}

/**
 * [V65b] Параметрический визуальный профиль центральной звезды (задел под V66):
 * цвета фотосферы, многослойной короны и ключевого света планет системы.
 */
data class StarVisualProfile(
    val coreColor: Rgba,
    val plasmaColor: Rgba,
    val innerCoronaColor: Rgba,
    val midCoronaColor: Rgba,
    val outerCoronaColor: Rgba,
    val keyLightColor: Rgba,
    val coronaScale: Float = 1.0f,
    /** [V66c] Спектральный класс звезды для 3D-геометрии и шейдера. */
    val starClass: StarClass = StarClass.G,
    /** [V66c] Множитель радиуса сферы звезды (M чуть меньше, PULSAR компактный). */
    val radiusScale: Float = 1.0f,
    /** [V66c] Контрастность грануляции/пятен (M > 1.0, F < 1.0). */
    val granulation: Float = 1.0f,
    /** [V66c] Скорость пульсации фотосферы/короны (PULSAR быстрее). */
    val pulseSpeed: Float = 1.7f,
) {
    companion object {
        /** Класс G (Sol): тёплый золотисто-белый диск и чистая янтарно-золотая корона. */
        val CLASS_G_SOL = StarVisualProfile(
            coreColor = Rgba(1.00f, 0.96f, 0.84f),
            plasmaColor = Rgba(1.00f, 0.58f, 0.16f),
            innerCoronaColor = Rgba(1.00f, 0.92f, 0.72f),
            midCoronaColor = Rgba(1.00f, 0.74f, 0.28f),
            outerCoronaColor = Rgba(1.00f, 0.64f, 0.22f),
            keyLightColor = Rgba(1.00f, 0.97f, 0.91f),
            coronaScale = 1.0f,
            starClass = StarClass.G,
            radiusScale = 1.0f,
            granulation = 1.0f,
            pulseSpeed = 1.7f,
        )

        /** Класс A/B/O (голубой гигант — VEGA DRIFT и др.). */
        val CLASS_A_BLUE = StarVisualProfile(
            coreColor = Rgba(0.92f, 0.97f, 1.00f),
            plasmaColor = Rgba(0.38f, 0.74f, 1.00f),
            innerCoronaColor = Rgba(0.78f, 0.93f, 1.00f),
            midCoronaColor = Rgba(0.34f, 0.74f, 1.00f),
            outerCoronaColor = Rgba(0.18f, 0.52f, 0.96f),
            keyLightColor = Rgba(0.86f, 0.94f, 1.00f),
            coronaScale = 1.06f,
            starClass = StarClass.A,
            radiusScale = 1.05f,
            granulation = 1.0f,
            pulseSpeed = 1.7f,
        )

        /** Класс F (жёлто-белая звезда): яркая бело-кремовая фотосфера с аккуратной короной. */
        val CLASS_F_WHITE = StarVisualProfile(
            coreColor = Rgba(1.00f, 0.99f, 0.95f),
            plasmaColor = Rgba(0.96f, 0.89f, 0.74f),
            innerCoronaColor = Rgba(1.00f, 0.97f, 0.88f),
            midCoronaColor = Rgba(0.94f, 0.88f, 0.74f),
            outerCoronaColor = Rgba(0.80f, 0.85f, 0.94f),
            keyLightColor = Rgba(0.99f, 0.98f, 0.94f),
            coronaScale = 1.00f,
            starClass = StarClass.F,
            radiusScale = 1.02f,
            granulation = 0.78f,
            pulseSpeed = 1.6f,
        )

        /** Класс K (оранжевый/янтарный карлик — KEPLER REACH, ORION SPUR). */
        val CLASS_K_ORANGE = StarVisualProfile(
            coreColor = Rgba(1.00f, 0.90f, 0.68f),
            plasmaColor = Rgba(0.96f, 0.42f, 0.12f),
            innerCoronaColor = Rgba(1.00f, 0.82f, 0.50f),
            midCoronaColor = Rgba(0.98f, 0.56f, 0.18f),
            outerCoronaColor = Rgba(0.92f, 0.42f, 0.14f),
            keyLightColor = Rgba(1.00f, 0.91f, 0.80f),
            coronaScale = 0.96f,
            starClass = StarClass.K,
            radiusScale = 0.96f,
            granulation = 1.0f,
            pulseSpeed = 1.7f,
        )

        /** Класс M (красный карлик): чуть меньше радиус, глубокий багрово-оранжевый градиент и пятна. */
        val CLASS_M_RED = StarVisualProfile(
            coreColor = Rgba(1.00f, 0.72f, 0.44f),
            plasmaColor = Rgba(0.84f, 0.18f, 0.08f),
            innerCoronaColor = Rgba(0.98f, 0.50f, 0.24f),
            midCoronaColor = Rgba(0.88f, 0.26f, 0.12f),
            outerCoronaColor = Rgba(0.70f, 0.15f, 0.09f),
            keyLightColor = Rgba(1.00f, 0.84f, 0.74f),
            coronaScale = 0.90f,
            starClass = StarClass.M,
            radiusScale = 0.84f,
            granulation = 1.55f,
            pulseSpeed = 1.5f,
        )

        /** Пульсар (нейтронная звезда): компактное сверхъяркое цианово-белое ядро + полярные джеты. */
        val CLASS_PULSAR = StarVisualProfile(
            coreColor = Rgba(0.95f, 1.00f, 1.00f),
            plasmaColor = Rgba(0.24f, 0.88f, 0.98f),
            innerCoronaColor = Rgba(0.76f, 0.98f, 1.00f),
            midCoronaColor = Rgba(0.18f, 0.84f, 0.96f),
            outerCoronaColor = Rgba(0.10f, 0.54f, 0.90f),
            keyLightColor = Rgba(0.84f, 0.97f, 1.00f),
            coronaScale = 0.96f,
            starClass = StarClass.PULSAR,
            radiusScale = 0.62f,
            granulation = 1.25f,
            pulseSpeed = 5.8f,
        )

        /** Двойная система: тёплый оранжево-жёлтый основной компонент + меньший бело-голубой компаньон. */
        val CLASS_BINARY = StarVisualProfile(
            coreColor = Rgba(1.00f, 0.92f, 0.72f),
            plasmaColor = Rgba(0.98f, 0.50f, 0.15f),
            innerCoronaColor = Rgba(1.00f, 0.84f, 0.54f),
            midCoronaColor = Rgba(0.96f, 0.60f, 0.22f),
            outerCoronaColor = Rgba(0.84f, 0.44f, 0.16f),
            keyLightColor = Rgba(0.97f, 0.95f, 0.92f),
            coronaScale = 0.82f,
            starClass = StarClass.BINARY,
            radiusScale = 0.66f,
            granulation = 1.05f,
            pulseSpeed = 1.7f,
        )

        /** Компаньон двойной системы: меньший яркий бело-голубой компонент. */
        val CLASS_BINARY_COMPANION = StarVisualProfile(
            coreColor = Rgba(0.94f, 0.98f, 1.00f),
            plasmaColor = Rgba(0.46f, 0.78f, 1.00f),
            innerCoronaColor = Rgba(0.84f, 0.95f, 1.00f),
            midCoronaColor = Rgba(0.40f, 0.76f, 1.00f),
            outerCoronaColor = Rgba(0.22f, 0.56f, 0.96f),
            keyLightColor = Rgba(0.88f, 0.95f, 1.00f),
            coronaScale = 0.86f,
            starClass = StarClass.A,
            radiusScale = 0.44f,
            granulation = 0.85f,
            pulseSpeed = 1.9f,
        )

        /** Чёрная дыра / индиго-аккреционный ореол (задел). */
        val CLASS_BLACK_HOLE = StarVisualProfile(
            coreColor = Rgba(0.68f, 0.74f, 1.00f),
            plasmaColor = Rgba(0.32f, 0.36f, 0.86f),
            innerCoronaColor = Rgba(0.62f, 0.68f, 1.00f),
            midCoronaColor = Rgba(0.42f, 0.46f, 0.94f),
            outerCoronaColor = Rgba(0.24f, 0.28f, 0.74f),
            keyLightColor = Rgba(0.84f, 0.88f, 1.00f),
            coronaScale = 1.02f,
            starClass = StarClass.PULSAR,
            radiusScale = 0.88f,
            granulation = 1.0f,
            pulseSpeed = 1.7f,
        )

        /** [V66c] Прямой маппинг спектрального класса [StarClass] в 3D-профиль звезды. */
        fun forStarClass(starClass: StarClass): StarVisualProfile = when (starClass) {
            StarClass.G -> CLASS_G_SOL
            StarClass.A -> CLASS_A_BLUE
            StarClass.F -> CLASS_F_WHITE
            StarClass.K -> CLASS_K_ORANGE
            StarClass.M -> CLASS_M_RED
            StarClass.PULSAR -> CLASS_PULSAR
            StarClass.BINARY -> CLASS_BINARY
        }

        /**
         * [V65f] Единый детерминированный маппинг цвета 3D-звезды, синхронизированный
         * с формулой `galaxyStarClass(system, worldSeed)` и `isHome` на карте Галактики:
         * - домашняя система (`SOL`) -> `CLASS_G_SOL` (тёплая жёлто-золотая);
         * - `VEGA DRIFT` (класс A) -> `CLASS_A_BLUE` (голубая + холодный ключевой свет);
         * - `KEPLER REACH` / `ORION SPUR` (класс K) -> `CLASS_K_ORANGE` (тёплый янтарь);
         * - все спектральные классы O/B/A/F/G/K/M/PULSAR/BINARY/BLACK_HOLE покрыты под V66.
         */
        fun forSystem(
            systemId: String?,
            worldSeed: Long,
            isHome: Boolean = false,
        ): StarVisualProfile {
            if (systemId.isNullOrEmpty() || isHome) return CLASS_G_SOL
            val mix = systemId.hashCode().toLong() * 6364136223846793005L +
                worldSeed * 1442695040888963407L
            val roll = (((mix ushr 19) and 0x3FFL).toInt()) % 100
            return when {
                roll < 2 -> CLASS_BLACK_HOLE
                roll < 5 -> CLASS_PULSAR
                roll < 9 -> CLASS_BINARY
                roll < 13 -> CLASS_A_BLUE
                roll < 22 -> CLASS_A_BLUE
                roll < 36 -> CLASS_A_BLUE
                roll < 48 -> CLASS_F_WHITE
                roll < 64 -> CLASS_G_SOL
                roll < 78 -> CLASS_K_ORANGE
                else -> CLASS_M_RED
            }
        }
    }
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
    /** [V65b] Визуальный профиль центральной звезды текущей системы (задел V66). */
    @Volatile var starVisualProfile: StarVisualProfile = StarVisualProfile.CLASS_G_SOL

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
        val clouds = GlProgram(Shaders.CLOUD_VERT, Shaders.CLOUD_FRAG)
        val atmosphere = GlProgram(Shaders.ATMOSPHERE_VERT, Shaders.ATMOSPHERE_FRAG)
        val ring = GlProgram(Shaders.RING_VERT, Shaders.RING_FRAG)
        val glow = GlProgram(Shaders.GLOW_VERT, Shaders.GLOW_FRAG)
        val beam = GlProgram(Shaders.BEAM_VERT, Shaders.BEAM_FRAG)
        val ship = GlProgram(Shaders.SHIP_VERT, Shaders.SHIP_FRAG)
        val warp = GlProgram(Shaders.WARP_VERT, Shaders.WARP_FRAG)
        val holo = GlProgram(Shaders.GLOW_VERT, Shaders.HOLO_FRAG)
        val pulsarJet = GlProgram(Shaders.WARP_VERT, Shaders.PULSAR_JET_FRAG)

        fun release() {
            spaceBg.delete()
            star.delete()
            planet.delete()
            clouds.delete()
            atmosphere.delete()
            ring.delete()
            glow.delete()
            beam.delete()
            ship.delete()
            warp.delete()
            holo.delete()
            pulsarJet.delete()
        }
    }

    private var programs: Programs? = null
    private var lastGlRecreateMs: Long = 0L

    // [V43] Камера живёт только в `SystemCameraController`: рендерер больше не
    // хранит дублирующих полей `yaw/pitch/distance/camTarget*`. Здесь остаются
    // только выбор объекта, период кадра и режим `БАЗЫ`.
    @Volatile var focusPlanetId: String? = null
    @Volatile private var cameraFocus: SystemCameraFocus? = null
    // [V63f] Отслеживание фазы фокусировки на миссии и ручного зума игрока.
    private var missionFocusManualZoom: Boolean = false
    private var lastFocusedMissionId: String? = null
    private var lastFocusedMissionPhase: FleetFocusPhase? = null
    private val missionFocusTargetBuf = FloatArray(3)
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
    // [V67a] QA-пауза орбитального вращения планет без скачка при возобновлении.
    private var orbitFrozenMs: Long? = null
    private var orbitPausedAccumMs: Long = 0L

    /** [V67a] Безопасный аналог coerceIn: никогда не бросает IllegalArgumentException при max < min или NaN. */
    private fun safeCoerceIn(value: Float, min: Float, max: Float): Float {
        if (!min.isFinite() || !max.isFinite()) return if (value.isFinite()) value else 0f
        if (!value.isFinite()) return if (max < min) (min + max) * 0.5f else min
        if (max < min) return (min + max) * 0.5f
        return value.coerceIn(min, max)
    }

    private fun effectiveOrbitNowMs(nowMs: Long): Long {
        if (PlanetLightSettings.pauseOrbits3D) {
            val frozen = orbitFrozenMs ?: (nowMs - orbitPausedAccumMs).also { orbitFrozenMs = it }
            return frozen
        }
        val frozen = orbitFrozenMs
        if (frozen != null) {
            orbitPausedAccumMs += (nowMs - orbitPausedAccumMs) - frozen
            orbitFrozenMs = null
        }
        return nowMs - orbitPausedAccumMs
    }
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
    // 2D-выноски сидят точно на поверхности сферы в одном кадре.
    private val focusedPlanetModel = FloatArray(16)

    // [V39-01] Точка старта обратного рейса фиксируется в мировых координатах
    // на момент смены фазы ARRIVED -> RETURNING. Раньше маршрут возврата
    // начинался от центра планеты, поэтому корабль телепортировался.
    private val returnStartByMission = HashMap<String, FloatArray>()
    private val lastPoseByMission = HashMap<String, FloatArray>()
    // [V70a-1] Снимки последних видимых флотов текущей системы и фиксированный пул
    // локального `warp-out` (~1.85 с, 0 аллокаций в кадре) при уходе в межзвёздный RETURNING.
    private val lastMissionSnapById = HashMap<String, MissionSnap>()
    private val warpOutSlots = Array(WARP_OUT_MAX_SLOTS) { WarpOutSlot() }
    private val warpOutPoseBuf = ShipPose(
        pos = FloatArray(3),
        fwd = FloatArray(3),
        color = Rgba(0.32f, 0.88f, 1.0f),
        combatant = CombatantType.FIGHTER,
        flying = true,
    )
    private val warpOutFocusTargetBuf = FloatArray(3)
    private val warpOutAliveIds = HashSet<String>(16)
    private val atmoColorBuf = FloatArray(3)
    private var missionFocusMissingSinceMs: Long = 0L

    /** [V70a-1] Колбэк автовыхода chase-камеры после warp-out или исчезновения цели. */
    @Volatile var onChaseReleased: (() -> Unit)? = null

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
     * [V44/V59b/V65b] Дистанция камеры `БАЗЫ` в радиусах планеты:
     * единая нормализованная дистанция от фактического `visualRadius` планеты.
     */
    private fun baseOrbitDistance(): Float =
        basePlanetVisualRadius() *
            tuner.baseCameraDistanceR.coerceIn(1.4f, 6f) *
            BASE_HUD_DISTANCE_MULTIPLIER

    /** [V65b] Нормализованный визуальный радиус планеты в режиме карточки/БАЗЫ. */
    private fun basePlanetVisualRadius(): Float =
        PLANET_RENDER_RADIUS * tuner.basePlanetScale.coerceIn(0.4f, 2.5f)

    /** [V65b] Текущий угол системного спина для бесшовного входа без рывка. */
    private fun currentSystemSpinDeg(nowMs: Long): Float {
        val spinSeconds = if (spinActive) simulationSeconds(nowMs) + spinPhaseOffsetSeconds else spinFreezeSeconds
        return (spinSeconds * 4.5 % 360.0).toFloat()
    }

    // [V63d] Синхронизация доступа к `cameraController` (UI-команды vs GL-шаг)
    // и мгновенная перепроекция пинов БАЗЫ на UI-потоке во время свайпа.
    private val cameraLock = Any()
    private val baseSyncLock = Any()
    private val syncVpMatrix = FloatArray(16)
    private val syncBaseCenter = FloatArray(3)
    private val syncEye = FloatArray(3)
    private var syncBaseRadius: Float = PLANET_RENDER_RADIUS
    private var syncWidth: Int = 1
    private var syncHeight: Int = 1
    private var syncBasePlanet: Planet? = null
    private var syncBaseReady: Boolean = false
    private val syncModelTmp = FloatArray(16)
    private val syncVecTmp = FloatArray(4)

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
                val planets = scene.planets
                val idx = planets.indexOfFirst { it.id == planetId }
                if (idx < 0) return CameraVec.ZERO
                // [V63d] Считаем мировую позицию детерминированно от актуального
                // `scene.planets` и `continuousNow()`: даже до первого кадра новой
                // системы камера летит/снапается ровно в планету, а не в `(0,0,0)`.
                val out = FloatArray(3)
                planetWorldPosInto(planets, planets[idx], idx, scene.continuousNow(), out)
                return CameraVec(out[0], out[1], out[2])
            }

            override fun planetRadius(planetId: String): Float = basePlanetVisualRadius()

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

    /** [V65b] Статичная планета на БАЗЕ/карточке без касаний и переходов: можно снизить idle FPS. */
    fun isIdlePlanetary(): Boolean =
        isPlanetaryMode() && !cameraController.isTransitioning && !touchActive && !isCameraActive()

    private var width: Int = 1
    private var height: Int = 1
    @Volatile var isReleased: Boolean = false
    @Volatile private var isAttached: Boolean = true
    @Volatile private var needsGlRecreate: Boolean = false
    @Volatile private var lastSkipReason: Int = SKIP_NONE

    /** [V69c] Привязывает жизненный цикл рендерера к живому окну `GLSurfaceView`. */
    fun attach() {
        val wasReleased = isReleased
        val wasDetached = !isAttached
        isAttached = true
        if (wasReleased) {
            isReleased = false
            needsGlRecreate = true
        }
        if (wasReleased || wasDetached) {
            DevLog.info(
                "StarSystemRenderer",
                "attach (wasReleased=$wasReleased, wasDetached=$wasDetached, hasPrograms=${programs != null})",
            )
        }
    }

    /** [V69c] Помечает отсоединение от окна (без уничтожения ресурсов до `release()`). */
    fun detach() {
        if (!isAttached) return
        isAttached = false
        DevLog.info("StarSystemRenderer", "detach (isReleased=$isReleased, hasPrograms=${programs != null})")
    }

    private fun logDrawSkipOnce(reason: Int, detail: String) {
        if (lastSkipReason == reason) return
        lastSkipReason = reason
        DevLog.warn("StarSystemRenderer", "onDrawFrame skipped: $detail")
    }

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
     * [V63g] Умный хит-тест тапа (px) среди планет и активных аномалий:
     * увеличенный комфортный радиус для аномалий и приоритетный бонус при
     * пересечении зон без поломки прямого тапа по центру планеты.
     */
    fun findTapTarget(
        x: Float,
        y: Float,
        planetComfortPx: Float,
        anomalyComfortPx: Float,
    ): SystemTapTarget? {
        val proj = projection ?: return null
        val snap = proj.snapshot()
        val planets = scene.planets
        val planetCandidates = ArrayList<SystemTapResolver.PlanetCandidate>(planets.size)
        planets.forEachIndexed { index, _ ->
            val base = index * 3
            if (base + 2 >= snap.size || snap[base + 2] <= 0.5f) return@forEachIndexed
            planetCandidates += SystemTapResolver.PlanetCandidate(
                index = index,
                x = snap[base],
                y = snap[base + 1],
                visualRadiusPx = proj.radiusPx(index),
            )
        }
        val anomalies = if (isPlanetaryMode()) emptyList() else scene.anomalies
        val anomalyCandidates = ArrayList<SystemTapResolver.AnomalyCandidate>(anomalies.size)
        anomalies.forEachIndexed { index, _ ->
            val projIdx = planets.size + index
            val base = projIdx * 3
            if (base + 2 >= snap.size || snap[base + 2] <= 0.5f) return@forEachIndexed
            anomalyCandidates += SystemTapResolver.AnomalyCandidate(
                index = index,
                x = snap[base],
                y = snap[base + 1],
            )
        }
        return when (
            val hit = SystemTapResolver.resolveSystemTap(
                tapX = x,
                tapY = y,
                planets = planetCandidates,
                anomalies = anomalyCandidates,
                planetComfortPx = planetComfortPx,
                anomalyComfortPx = anomalyComfortPx,
            )
        ) {
            is SystemTapResolver.Resolution.AnomalyHit ->
                anomalies.getOrNull(hit.index)?.let(SystemTapTarget::AnomalyTarget)
            is SystemTapResolver.Resolution.PlanetHit ->
                planets.getOrNull(hit.index)?.let(SystemTapTarget::PlanetTarget)
            SystemTapResolver.Resolution.None -> null
        }
    }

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

    /** [V65f] Идёт ли плавный обратный отлёт камеры с планеты в обзор СИСТЕМЫ. */
    fun isExitingBase(): Boolean =
        baseExiting || (basePlanetId != null && cameraController.goal is CameraGoal.Overview && cameraController.isTransitioning)

    fun applyDrag(dx: Float, dy: Float) {
        markActive()
        // [V55] Планетарный просмотр: вертикальный свайп (`dy`) полностью
        // игнорируется; горизонтальный свайп (`dx`) крутит ТОЛЬКО непрерывный
        // `basePlanetYawDeg` строго вокруг вертикальной оси Y `(0, 1, 0)`.
        if (isPlanetaryMode()) {
            basePlanetYawDeg += dx * BASE_PLANET_YAW_DEG_PER_PX
            // [V63d] Мгновенно перепроецируем 2D-пины под новый угол спина на
            // том же кадре, что и GL-запрос: убираем 1–2 кадра отставания пинов.
            reprojectBaseSlotsSync()
            return
        }
        // [V43-final] СИСТЕМА: свайп не двигает камеру вообще. Центр жёстко
        // на звезде, `yaw`/`pitch = 43°` заморожены, масштаб — только pinch.
    }

    /**
     * [V63d] Синхронная перепроекция слотов БАЗЫ по текущему `basePlanetYawDeg`
     * и последней зафиксированной камере кадра. Устраняет рассинхрон GL/Compose
     * при вращении сферы пальцем.
     */
    private fun reprojectBaseSlotsSync() {
        val slotsProjection = baseProjection ?: return
        if (!basePinsVisible) return
        val planet: Planet
        val cx: Float
        val cy: Float
        val cz: Float
        val radius: Float
        val ex: Float
        val ey: Float
        val ez: Float
        val w: Int
        val h: Int
        val vpCopy = FloatArray(16)
        synchronized(baseSyncLock) {
            if (!syncBaseReady) return
            planet = syncBasePlanet ?: return
            cx = syncBaseCenter[0]
            cy = syncBaseCenter[1]
            cz = syncBaseCenter[2]
            radius = syncBaseRadius
            ex = syncEye[0]
            ey = syncEye[1]
            ez = syncEye[2]
            w = syncWidth
            h = syncHeight
            System.arraycopy(syncVpMatrix, 0, vpCopy, 0, 16)
        }
        val model = syncModelTmp
        val v = syncVecTmp
        Matrix.setIdentityM(model, 0)
        Matrix.translateM(model, 0, cx, cy, cz)
        Matrix.rotateM(model, 0, basePlanetYawDeg, 0f, 1f, 0f)
        Matrix.scaleM(model, 0, radius, radius, radius)
        val slots = planet.slots
        val count = slots.size.coerceAtLeast(SceneLayout.slotFractions.size).coerceAtMost(slotsProjection.count)
        val coords = FloatArray(slotsProjection.count * 3)
        for (i in 0 until count) {
            val slot = slots.getOrNull(i)
            val dir = if (slot?.isOrbitalSlot == true) GEOSTATIONARY_LOCAL_DIR else SceneLayout.slotDirection(i)
            v[0] = dir[0]; v[1] = dir[1]; v[2] = dir[2]; v[3] = 1f
            Matrix.multiplyMV(v, 0, model, 0, v, 0)
            val wx = v[0]
            val wy = v[1]
            val wz = v[2]
            val nx = wx - cx
            val ny = wy - cy
            val nz = wz - cz
            val nLen = sqrt(nx * nx + ny * ny + nz * nz).coerceAtLeast(1e-4f)
            v[0] = wx; v[1] = wy; v[2] = wz; v[3] = 1f
            Matrix.multiplyMV(v, 0, vpCopy, 0, v, 0)
            val clipW = v[3]
            if (clipW <= 0f) continue
            val ndcX = v[0] / clipW
            val ndcY = v[1] / clipW
            val ndcZ = v[2] / clipW
            val viewX = ex - wx
            val viewY = ey - wy
            val viewZ = ez - wz
            val viewLen = sqrt(viewX * viewX + viewY * viewY + viewZ * viewZ).coerceAtLeast(1e-4f)
            val normalDotView = ((nx / nLen) * viewX + (ny / nLen) * viewY + (nz / nLen) * viewZ) / viewLen
            val visible = ndcZ in -1f..1f && ndcX in -1f..1f && ndcY in -1f..1f && normalDotView > SLOT_VISIBLE_DOT
            if (visible) {
                val base = i * 3
                coords[base] = (ndcX * 0.5f + 0.5f) * w
                coords[base + 1] = (1f - (ndcY * 0.5f + 0.5f)) * h
                coords[base + 2] = 1f
            }
        }
        slotsProjection.commitCoordsAtomic(coords)
    }

    fun fling(vx: Float, vy: Float) {
        // [V43] Инерции нет: после отпускания камера стоит там, где её оставили.
        markActive()
    }

    /** Гасит инерцию камеры, чтобы после pinch-жеста вид не уезжал. */
    fun stopMomentum() = Unit

    fun applyZoom(scaleFactor: Float) {
        markActive()
        synchronized(cameraLock) {
            val onBase = cameraController.pose.baseBlend > 0.001f || basePlanetId != null
            if (!onBase) {
                cameraController.forgetSavedZoom()
                if (cameraFocus is SystemCameraFocus.MissionFocus) {
                    missionFocusManualZoom = true
                }
            }
            // Масштаб меняет только желаемую дистанцию; фактическая дистанция
            // догоняет её плавно в кадре, поэтому камера не «откатывается».
            cameraController.onZoom(scaleFactor, onBase = onBase)
        }
    }

    /**
     * [V25-01] Вход на свою колонию: камера из системы плавно подлетает к той же
     * 3D-сфере планеты (450–550 мс, `cubicOut`). `null` — плавный возврат
     * в обзор системы (~320 мс).
     */
    fun setBasePlanet(planetId: String?) {
        markActive()
        synchronized(cameraLock) {
            if (planetId != null) {
                // [V65b] Не прерываем повторный вход, если планета в процессе выхода (`baseExiting`)
                // или цель контроллера уже Overview — иначе карточка (например SABLE 4) остаётся на
                // обзорной дистанции и рендерится в 2–3 раза мельче.
                val alreadyTargetingSameBase = planetId == basePlanetId && !baseExiting &&
                    cameraController.goal is CameraGoal.BasePlanet &&
                    (pendingBaseSnap || cameraController.pose.baseBlend >= 0.999f || cameraController.isTransitioning)
                if (alreadyTargetingSameBase) return
                if (cameraController.pose.baseBlend <= 0.001f) cameraController.saveZoom()
                // [A1/V48/V65b] Угол спина наследует живой угол вращения планеты при входе
                // из СИСТЕМЫ, чтобы континенты и свет не дёргались скачком в 1-й кадр.
                val previousBasePlanetId = basePlanetId
                val returningToSameExiting = previousBasePlanetId == planetId && baseExiting
                val switchingOnBase = previousBasePlanetId != null && previousBasePlanetId != planetId &&
                    cameraController.pose.baseBlend > 0.5f && !baseExiting
                val enteringBase = basePlanetId != planetId ||
                    cameraController.pose.baseBlend <= 0.001f || baseExiting
                if (switchingOnBase) baseSwitchFromYawDeg = basePlanetYawDeg
                basePlanetId = planetId
                baseExiting = false
                baseSwitchFromPlanetId = if (switchingOnBase) previousBasePlanetId else null
                if (enteringBase) {
                    if (!returningToSameExiting) {
                        basePlanetYawDeg = if (switchingOnBase) 0f else currentSystemSpinDeg(scene.continuousNow())
                    }
                    spinOwnerPlanetId = planetId
                    synchronized(baseSyncLock) {
                        syncBaseReady = false
                        syncBasePlanet = null
                    }
                    baseProjection?.let { it.begin(); it.commit() }
                }
                // [V43/V63i] Дистанцию и наклон в коридор ±22° плавно ведёт
                // сам переход `startBaseAnim -> setGoal(BasePlanet)` без 1-кадрового скачка.
                syncControllerBaseDistanceFactor()
                cameraController.zoomTo(baseOrbitDistance())
                val durationMs = if (switchingOnBase) BASE_SWITCH_MS else BASE_APPROACH_MS
                startBaseAnim(1f, durationMs)
            } else if (basePlanetId != null && !baseExiting) {
                baseExiting = true
                baseSwitchFromPlanetId = null
                cameraController.restoreSavedZoom(OVERVIEW_DISTANCE * tuner.systemCameraDistance)
                startBaseAnim(0f, BASE_EXIT_MS)
            }
        }
    }

    /**
     * [V27-01] Мгновенный вход на БАЗУ: камера сразу ставится в целевой кадр
     * колонии (дистанция, сдвиг под правую панель, наклон), без 500-мс подлёта.
     * Нужен при входе из ГАЛАКТИКИ/ИМПЕРИИ и межсистемном `< >` на БАЗЕ.
     */
    fun snapToBase(planetId: String?) {
        markActive()
        if (planetId == null) return
        synchronized(cameraLock) {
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
                synchronized(baseSyncLock) {
                    syncBaseReady = false
                    syncBasePlanet = null
                }
                baseProjection?.let { it.begin(); it.commit() }
            }
            // [V43] Мгновенная посадка тоже входит в коридор ±22°.
            syncControllerBaseDistanceFactor()
            cameraController.prepareBasePitch()
            cameraController.zoomTo(baseOrbitDistance())
            // [V38-03] Мгновенная посадка отменяет все прежние цели камеры:
            // старая цель фокуса или отлёт больше не тянут кадр в сторону.
            cameraFocus = null
            focusPlanetId = null
            pullBackPlanetId = null
            clearMissionFocusState()
        }
    }

    /**
     * [V63e] Атомарная смена системы в режиме БАЗЫ (стрелки `< >` между системами
     * или вход на колонию другой системы): синхронно обновляет `scene.planets`
     * ДО вычисления `planetCenter` и `snapTo(BasePlanet(target))`, сбрасывает
     * устаревшие переходы и пины, и оставляет `pendingBaseSnap = true`, чтобы
     * первый GL-кадр новой системы точно посадил камеру и перепроецировал 2D-пины.
     */
    fun switchSystemToBase(planetId: String, planetsSnapshot: List<Planet>? = null) {
        markActive()
        synchronized(cameraLock) {
            if (planetsSnapshot != null) {
                scene.planets = planetsSnapshot
            }
            cameraFocus = null
            focusPlanetId = null
            pullBackPlanetId = null
            clearMissionFocusState()
            clearWarpOutState()
            basePlanetId = planetId
            baseExiting = false
            baseSwitchFromPlanetId = null
            basePlanetYawDeg = 0f
            spinOwnerPlanetId = planetId
            pendingBaseSnap = true
            synchronized(baseSyncLock) {
                syncBaseReady = false
                syncBasePlanet = null
            }
            baseProjection?.let { it.begin(); it.commit() }
            syncControllerBaseDistanceFactor()
            cameraController.setFollowTarget(null)
            val panelFraction = (abs(baseShiftNdc()) / 0.9f).coerceIn(0.2f, 0.5f)
            if (scene.planets.any { it.id == planetId }) {
                cameraController.snapTo(CameraGoal.BasePlanet(planetId, panelFraction))
                cameraController.setShiftTarget(baseShiftNdc())
            }
        }
    }

    /** [V63d/V65b] Синхронизирует `baseDistanceFactor` контроллера без двойного `basePlanetScale`. */
    private fun syncControllerBaseDistanceFactor() {
        cameraController.baseDistanceFactor = tuner.baseCameraDistanceR.coerceIn(1.4f, 6f) *
            BASE_HUD_DISTANCE_MULTIPLIER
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
        synchronized(cameraLock) {
            cameraFocus = null
            focusPlanetId = null
            pullBackPlanetId = null
            clearMissionFocusState()
            clearWarpOutState()
            val keepSpin = pendingBasePlanetId != null &&
                pendingBasePlanetId == spinOwnerPlanetId &&
                cameraController.pose.baseBlend >= 0.5f
            basePlanetId = null
            baseExiting = false
            baseSwitchFromPlanetId = null
            pendingBaseSnap = false
            if (!keepSpin) {
                basePlanetYawDeg = 0f
                spinOwnerPlanetId = null
                synchronized(baseSyncLock) {
                    syncBaseReady = false
                    syncBasePlanet = null
                }
                baseProjection?.let { it.begin(); it.commit() }
            }
            // [V43] Новая система начинается с чистого обзора контроллера:
            // без остатков `yaw`, `pitch`, дистанции и точки взгляда.
            cameraController.resetOverview()
            // [V26-03] Вход на БАЗУ может прийти в одном кадре со сменой системы:
            // сброс обзора не должен «съесть» уже запрошенный зум к колонии.
            if (pendingBasePlanetId != null) {
                basePlanetId = pendingBasePlanetId
                spinOwnerPlanetId = pendingBasePlanetId
                syncControllerBaseDistanceFactor()
                cameraController.zoomTo(baseOrbitDistance())
                startBaseAnim(1f, BASE_APPROACH_MS)
            }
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
        synchronized(cameraLock) {
            cameraFocus = null
            focusPlanetId = null
            clearMissionFocusState()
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
    }

    private fun clearMissionFocusState() {
        missionFocusManualZoom = false
        lastFocusedMissionId = null
        lastFocusedMissionPhase = null
        missionFocusMissingSinceMs = 0L
    }

    /** [V63f] Считаем миссию в орбитальной фазе (`ARRIVED` или граница `arrivalTime` на аномалии). */
    private fun isMissionInOrbitPhase(
        mission: FleetMission,
        anomalies: List<SpaceAnomaly>,
        now: Long,
    ): Boolean {
        if (mission.status == MissionStatus.ARRIVED) return true
        if (mission.status == MissionStatus.IN_TRANSIT && now >= mission.arrivalTime) {
            val anomalyId = mission.targetAnomalyId ?: return false
            return anomalies.any { it.id == anomalyId }
        }
        return false
    }

    /** [V63f] Мировой центр цели миссии (аномалия или планета) для балансировки фокуса на орбите. */
    private fun missionObjectiveCenter(
        mission: FleetMission,
        planets: List<Planet>,
        planetPositions: List<FloatArray>,
        anomalies: List<SpaceAnomaly>,
    ): FloatArray? {
        val targetAnomalyId = mission.targetAnomalyId
        if (targetAnomalyId != null) {
            val aIdx = anomalies.indexOfFirst { it.id == targetAnomalyId }
            if (aIdx >= 0) return anomalyWorldPos(anomalies[aIdx], aIdx)
            val (cx, cy, cz) = OrbitalMotion.staticClearedAnomalyPosition(targetAnomalyId)
            return floatArrayOf(cx, cy, cz)
        }
        val targetPlanetId = mission.targetPlanetId ?: return null
        val pIdx = planets.indexOfFirst { it.id == targetPlanetId }
        return planetPositions.getOrNull(pIdx)
    }

    /** [V63f] Эффективный радиус центральной звезды для расчёта безопасной дуги облёта. */
    private fun effectiveStarAvoidanceRadius(): Float =
        maxOf(STAR_RENDER_RADIUS, STAR_RENDER_RADIUS * tuner.systemStarScale.coerceIn(0.4f, 2.5f))

    /** [V63f/V65b] Дистанция камеры для каждого вида фокуса и фазы миссии (ближе к 3D-кораблям). */
    private fun focusZoomDistance(
        focus: SystemCameraFocus,
        missionPhase: FleetFocusPhase = FleetFocusPhase.IN_FLIGHT,
    ): Float = when (focus) {
        is SystemCameraFocus.PlanetFocus -> {
            // [A4] Предел зума при клике на планету: Солнце не срезается верхним
            // баром, а соседние планеты не врезаются в нижний док.
            val floor = cameraController.overviewDistanceValue() * FOCUS_ZOOM_FLOOR_FACTOR
            maxOf(FOCUS_ZOOM_DISTANCE, floor)
        }
        is SystemCameraFocus.MissionFocus -> {
            val targetDist = if (missionPhase == FleetFocusPhase.ORBIT) {
                SHIP_ORBIT_ZOOM_DISTANCE
            } else {
                SHIP_IN_FLIGHT_ZOOM_DISTANCE
            }
            safeCoerceIn(targetDist, cameraController.minDistance, cameraController.maxDistance)
        }
        is SystemCameraFocus.StationedFleetFocus ->
            safeCoerceIn(STATIONED_FLEET_ZOOM_DISTANCE, cameraController.minDistance, cameraController.maxDistance)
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
        synchronized(cameraLock) {
            val previous = cameraFocus
            cameraFocus = focus
            focusPlanetId = (focus as? SystemCameraFocus.PlanetFocus)?.planetId
            if (previous != focus) {
                clearMissionFocusState()
            }
            // [V25-01] На БАЗЕ дистанцией управляет режим PLANET_BASE: смена
            // системного фокуса не должна откатывать камеру в обзор.
            // [V38-03] Та же защёлка работает для запрошенной мгновенной посадки:
            // снятие фокуса не возвращает обзорную дистанцию перед посадкой.
            if (cameraController.pose.baseBlend > 0.001f || basePlanetId != null || pendingBaseSnap) return
            if (focus != null) {
                if (previous == null) cameraController.saveZoom()
                val phase = if (focus is SystemCameraFocus.MissionFocus) {
                    val mission = scene.missions.firstOrNull { it.missionId == focus.missionId }
                    if (mission != null && isMissionInOrbitPhase(mission, scene.anomalies, scene.continuousNow())) {
                        FleetFocusPhase.ORBIT
                    } else {
                        FleetFocusPhase.IN_FLIGHT
                    }
                } else {
                    FleetFocusPhase.IN_FLIGHT
                }
                if (focus is SystemCameraFocus.MissionFocus) {
                    lastFocusedMissionId = focus.missionId
                    lastFocusedMissionPhase = phase
                }
                val desired = focusZoomDistance(focus, phase)
                cameraController.zoomTo(
                    if (previous == null) minOf(cameraController.desiredDistance, desired) else desired,
                )
                // [V43] Автодоворот камеры по `yaw` убран: в СИСТЕМЕ yaw заморожен.
            } else if (previous != null) {
                // [A4/V63i] Закрытие панели: плавный возврат цели в центр звезды `(0, 0, 0)`
                // и дефолтного зума вместо 1-мс скачка.
                cameraController.forgetSavedZoom()
                cameraController.setGoal(CameraGoal.Overview, BASE_EXIT_MS)
            }
        }
    }

    /**
     * [A4] Жёсткий возврат камеры `СИСТЕМЫ` в обзор: цель `(0, 0, 0)`,
     * дефолтный зум из `HudTunerConfig`, без фокуса и остатков БАЗЫ.
     */
    fun resetSystemView() {
        markActive()
        synchronized(cameraLock) {
            cameraFocus = null
            focusPlanetId = null
            pullBackPlanetId = null
            clearMissionFocusState()
            basePlanetId = null
            baseExiting = false
            baseSwitchFromPlanetId = null
            pendingBaseSnap = false
            cameraController.forgetSavedZoom()
            cameraController.resetOverview()
        }
    }

    override fun onSurfaceCreated(gl: javax.microedition.khronos.opengles.GL10?, config: javax.microedition.khronos.egl.EGLConfig?) {
        if (isReleased && !isAttached) {
            DevLog.warn("StarSystemRenderer", "onSurfaceCreated skipped: released and detached")
            return
        }
        val hadPrograms = programs != null
        isReleased = false
        GLES30.glClearColor(0.012f, 0.031f, 0.071f, 1f)
        GLES30.glEnable(GLES30.GL_DEPTH_TEST)
        GLES30.glDepthFunc(GLES30.GL_LEQUAL)
        GLES30.glEnable(GLES30.GL_BLEND)
        GLES30.glBlendFunc(GLES30.GL_SRC_ALPHA, GLES30.GL_ONE_MINUS_SRC_ALPHA)
        GLES30.glDisable(GLES30.GL_CULL_FACE)
        // [V68b-2/V69c] При preserveEGLContextOnPause=true и повторном onSurfaceCreated в живом
        // EGL-контексте освобождаем существующие программы/VBO/текстуры до пересоздания.
        programs?.release()
        programs = null
        meshCache.release()
        textureProvider.release()
        try {
            programs = Programs()
            needsGlRecreate = false
            DevLog.info(
                "StarSystemRenderer",
                "onSurfaceCreated ready (attached=$isAttached, hadPrograms=$hadPrograms)",
            )
        } catch (t: Throwable) {
            programs = null
            needsGlRecreate = true
            DevLog.error("StarSystemRenderer", "onSurfaceCreated failed: ${t.message}")
        }
    }

    override fun onSurfaceChanged(gl: javax.microedition.khronos.opengles.GL10?, w: Int, h: Int) {
        if (isReleased && !isAttached) return
        width = w
        height = h
        GLES30.glViewport(0, 0, w, h)
        // zNear 0.30 меньше FOCUS_ZOOM_DISTANCE - PLANET_RENDER_RADIUS, поэтому
        // сфера в фокусе не срезается ближней плоскостью.
        Matrix.perspectiveM(projMatrix, 0, 45f, w.toFloat() / h.toFloat(), 0.30f, 60f)
    }

    override fun onDrawFrame(gl: javax.microedition.khronos.opengles.GL10?) {
        // [V69c] Отсекаем запоздалый requestRender() только для реально отвязанного и освобождённого view.
        if (isReleased && !isAttached) {
            logDrawSkipOnce(SKIP_RELEASED, "released and detached")
            return
        }
        // Восстанавливаем GL-состояние при необходимости, но не каждый кадр.
        if (needsGlRecreate || programs == null) {
            val now = System.currentTimeMillis()
            if (now - lastGlRecreateMs > 500L) {
                lastGlRecreateMs = now
                try {
                    onSurfaceCreated(gl, null)
                } catch (t: Throwable) {
                    needsGlRecreate = true
                    DevLog.error("StarSystemRenderer", "GL recreate failed: ${t.message}")
                }
            }
            if (needsGlRecreate || programs == null) {
                if (lastSkipReason != SKIP_NO_PROGRAMS) {
                    logDrawSkipOnce(
                        SKIP_NO_PROGRAMS,
                        "programs=${programs != null}, needsGlRecreate=$needsGlRecreate",
                    )
                }
                return
            }
        }
        if (lastSkipReason != SKIP_NONE) {
            lastSkipReason = SKIP_NONE
            DevLog.info("StarSystemRenderer", "onDrawFrame resumed (${width}x${height})")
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
        val cloudProgram = progs.clouds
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
        val realtimeMs = frameNanos / 1_000_000L
        // [V44] Тюнер пишется в камеру каждый кадр: ползунок меняет наклон
        // обзора, дистанцию и масштаб орбит мгновенно.
        frameNowMs = now
        var planets = synchronized(cameraLock) { scene.planets }
        // [V24-15] Индексы проекции обязаны совпадать с индексами Compose-слоя:
        // список аномалий уже отфильтрован по активному времени в `StarSystem3DView`,
        // второй фильтр здесь сдвигал индексы и рассинхронивал 2D-метки с 3D.
        val anomalies = scene.anomalies
        val missions = scene.missions
        val stationedPlanets = scene.stationedFleetPlanets
        val currentAccent = accent

        val planetPositions = planetPositionsBuf
        fun rebuildPlanetPositions(list: List<Planet>) {
            planetPositions.clear()
            list.forEachIndexed { index, planet ->
                while (planetPositions.size <= index) planetPositions.add(FloatArray(3))
                planetWorldPosInto(list, planet, index, now, planetPositions[index])
            }
        }
        rebuildPlanetPositions(planets)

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
        // [V70a-1] Локальный `warp-out` при переходе видимого флота в межзвёздный RETURNING.
        val finishedWarpOutId = updateWarpOutEffects(realtimeMs, now, missions, missionPoses)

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

        val aspect = width.coerceAtLeast(1).toFloat() / height.coerceAtLeast(1).toFloat()
        var baseIdx: Int
        var camPose: com.voidalliances.core.render.CameraPose
        var camTransitioning: Boolean
        var camTransitionProgress: Float
        var activeSwitchFromId: String?
        var shouldReleaseChase = false
        synchronized(cameraLock) {
            if (scene.planets !== planets) {
                planets = scene.planets
                rebuildPlanetPositions(planets)
            }
            syncControllerBaseDistanceFactor()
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

            baseIdx = basePlanetId?.let { id -> planets.indexOfFirst { it.id == id } } ?: -1
            // [V26-03] Страховка перехода: цель БАЗЫ есть, но анимация не идёт.
            // Это бывает при входе из ГАЛАКТИКИ/ИМПЕРИИ, когда сброс обзора и
            // запрос зума приходят в одном кадре. Зум взводится заново.
            if (basePlanetId != null && baseIdx >= 0 && !cameraController.isTransitioning &&
                cameraController.pose.baseBlend < 0.999f && !baseExiting && !pendingBaseSnap
            ) {
                cameraController.zoomTo(baseOrbitDistance())
                startBaseAnim(1f, BASE_APPROACH_MS)
            }
            // [V27-01/V63e] Мгновенная посадка на колонию: снимаем pendingBaseSnap
            // ТОЛЬКО когда целевая планета уже присутствует в актуальном списке
            // `planets` этой системы, чтобы не снапнуться к чужой системе или (0,0,0).
            if (pendingBaseSnap) {
                if (baseIdx >= 0) {
                    pendingBaseSnap = false
                    baseSwitchFromPlanetId = null
                    val panelFraction = (abs(baseShiftNdc()) / 0.9f).coerceIn(0.2f, 0.5f)
                    cameraController.snapTo(
                        CameraGoal.BasePlanet(basePlanetId ?: "", panelFraction),
                    )
                    cameraController.setShiftTarget(baseShiftNdc())
                    cameraController.setFollowTarget(
                        CameraVec(
                            planetPositions[baseIdx][0],
                            planetPositions[baseIdx][1],
                            planetPositions[baseIdx][2],
                        ),
                        16f,
                        snap = true,
                    )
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
            val focusResolution = if (baseIdx >= 0 && !baseExiting) {
                // [V25-01/V63i] На БАЗЕ камера жёстко ведёт выбранную планету в её
                // актуальных мировых координатах; при выходе (`baseExiting`) слежение
                // отключено, чтобы не дёргать камеру обратно к планете (напр. UMBRA REACH).
                Triple(planetPositions[baseIdx], baseShiftNdc(), 16f)
            } else when (activeFocus) {
                is SystemCameraFocus.PlanetFocus -> {
                    val idx = planets.indexOfFirst { it.id == activeFocus.planetId }
                    if (idx >= 0) Triple(planetPositions[idx], FOCUS_SCREEN_SHIFT_NDC, 9f) else null
                }
                is SystemCameraFocus.MissionFocus -> {
                    val idx = missions.indexOfFirst { it.missionId == activeFocus.missionId }
                    val mission = missions.getOrNull(idx)
                    val pose = missionPoses.getOrNull(idx)
                    if (mission != null && pose != null) {
                        missionFocusMissingSinceMs = 0L
                        val phase = if (isMissionInOrbitPhase(mission, anomalies, now)) {
                            FleetFocusPhase.ORBIT
                        } else {
                            FleetFocusPhase.IN_FLIGHT
                        }
                        if (lastFocusedMissionId != mission.missionId || lastFocusedMissionPhase != phase) {
                            lastFocusedMissionId = mission.missionId
                            lastFocusedMissionPhase = phase
                            if (!missionFocusManualZoom) {
                                cameraController.zoomTo(focusZoomDistance(activeFocus, phase))
                            }
                        }
                        val objPos = if (phase == FleetFocusPhase.ORBIT) {
                            missionObjectiveCenter(mission, planets, planetPositions, anomalies)
                        } else {
                            null
                        }
                        val blended = SystemCameraController.fleetFocusTarget(
                            fleetPosition = CameraVec(pose.pos[0], pose.pos[1], pose.pos[2]),
                            phase = phase,
                            objectiveCenter = objPos?.let { CameraVec(it[0], it[1], it[2]) },
                        )
                        if (blended.x.isFinite() && blended.y.isFinite() && blended.z.isFinite()) {
                            missionFocusTargetBuf[0] = blended.x
                            missionFocusTargetBuf[1] = blended.y
                            missionFocusTargetBuf[2] = blended.z
                            val followRate = if (phase == FleetFocusPhase.ORBIT) 8.5f else 11f
                            Triple(missionFocusTargetBuf, SHIP_FOCUS_SCREEN_SHIFT_NDC, followRate)
                        } else {
                            null
                        }
                    } else if (activeWarpOutFocusTarget(activeFocus.missionId, realtimeMs, warpOutFocusTargetBuf)) {
                        missionFocusMissingSinceMs = 0L
                        Triple(warpOutFocusTargetBuf, SHIP_FOCUS_SCREEN_SHIFT_NDC, 8.5f)
                    } else {
                        val warpFinished = finishedWarpOutId == activeFocus.missionId
                        if (missionFocusMissingSinceMs == 0L) {
                            missionFocusMissingSinceMs = realtimeMs
                        }
                        if (warpFinished || (realtimeMs - missionFocusMissingSinceMs) >= CHASE_MISSING_RELEASE_MS) {
                            // [V70a-1] Автовыход chase-камеры в обзор системы: камера не зависает в пустом космосе.
                            cameraFocus = null
                            clearMissionFocusState()
                            cameraController.setFollowTarget(null)
                            cameraController.setShiftTarget(0f)
                            cameraController.forgetSavedZoom()
                            cameraController.setGoal(CameraGoal.Overview, BASE_EXIT_MS)
                            shouldReleaseChase = true
                            markActive()
                        }
                        null
                    }
                }
                is SystemCameraFocus.StationedFleetFocus -> {
                    val idx = stationedPlanets.indexOfFirst { it.id == activeFocus.planetId }
                    val pose = stationedPoses.getOrNull(idx)
                    if (pose != null && pose.pos[0].isFinite() && pose.pos[1].isFinite() && pose.pos[2].isFinite()) {
                        missionFocusMissingSinceMs = 0L
                        Triple(pose.pos, SHIP_FOCUS_SCREEN_SHIFT_NDC, 11f)
                    } else {
                        if (missionFocusMissingSinceMs == 0L) {
                            missionFocusMissingSinceMs = realtimeMs
                        }
                        if ((realtimeMs - missionFocusMissingSinceMs) >= CHASE_MISSING_RELEASE_MS) {
                            cameraFocus = null
                            clearMissionFocusState()
                            cameraController.setFollowTarget(null)
                            cameraController.setShiftTarget(0f)
                            cameraController.forgetSavedZoom()
                            cameraController.setGoal(CameraGoal.Overview, BASE_EXIT_MS)
                            shouldReleaseChase = true
                            markActive()
                        }
                        null
                    }
                }
                null -> null
            }
            val focusPos = focusResolution?.first ?: floatArrayOf(0f, 0f, 0f)
            val hasFocusTarget = focusResolution != null
            val targetShiftNdc = focusResolution?.second ?: FOCUS_SCREEN_SHIFT_NDC
            val targetRate = focusResolution?.third ?: 5f
            val hardPlanetFocus = hasFocusTarget && baseIdx < 0 &&
                activeFocus is SystemCameraFocus.PlanetFocus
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

            // [V43] Единственный шаг камеры: переход _или_ свободное движение.
            // Матрица `setLookAtM` строится строго из `cameraController.pose`.
            cameraController.setAspect(aspect)
            cameraController.step((dtSec * 1000f).toLong().coerceAtLeast(1L))
            if (cameraController.isSettling) markActive()
            camPose = cameraController.pose
            camTransitioning = cameraController.isTransitioning
            camTransitionProgress = cameraController.transitionProgress
            // [V63c] Перелёт `baseA -> baseB` завершён: старая сфера больше не нужна.
            if (baseSwitchFromPlanetId != null && !camTransitioning) {
                baseSwitchFromPlanetId = null
            }
            activeSwitchFromId = baseSwitchFromPlanetId
            // Конец выхода с `БАЗЫ` / фокуса чужой планеты: режим снимается, когда
            // переход к Overview завершён (`!camTransitioning && baseBlend <= 0.001f`)
            // или камера уже отлетела на обзорную дистанцию.
            if (baseIdx >= 0 && camPose.baseBlend <= 0.001f && basePlanetId != null &&
                ((baseExiting && !camTransitioning) || camPose.distance >= OVERVIEW_DISTANCE * BASE_EXIT_RELEASE_FACTOR)
            ) {
                val pendingFocus = cameraFocus
                if (pendingFocus != null) {
                    val pendingPhase = if (pendingFocus is SystemCameraFocus.MissionFocus) {
                        val m = missions.firstOrNull { it.missionId == pendingFocus.missionId }
                        if (m != null && isMissionInOrbitPhase(m, anomalies, now)) {
                            FleetFocusPhase.ORBIT
                        } else {
                            FleetFocusPhase.IN_FLIGHT
                        }
                    } else {
                        FleetFocusPhase.IN_FLIGHT
                    }
                    cameraController.zoomTo(
                        minOf(cameraController.desiredDistance, focusZoomDistance(pendingFocus, pendingPhase)),
                    )
                }
                cameraController.setFollowTarget(null)
                basePlanetId = null
                baseExiting = false
                baseIdx = -1
            }
        }
        if (shouldReleaseChase) {
            onChaseReleased?.invoke()
        }
        val baseBlend = camPose.baseBlend
        // [V40-01] Переход паузы автоповорота фиксирует фазу вращения: после
        // возобновления планеты продолжают вращение без рывка.
        // [V42] На `БАЗЕ` автоповорот полностью выключен: планета стоит смирно
        // и крутится только от пальца, маркеры слотов не уезжают за горизонт.
        val spinShouldRun = autoRotate && !touchActive && baseBlend < 0.5f
        if (spinShouldRun != spinActive) {
            val nowSec = simulationSeconds(now)
            if (spinShouldRun) {
                spinPhaseOffsetSeconds = spinFreezeSeconds - nowSec
            } else {
                spinFreezeSeconds = nowSec + spinPhaseOffsetSeconds
            }
            spinActive = spinShouldRun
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
        // [V63d] Плавный дуговой пролёт `baseA -> baseB` в одной системе:
        // на середине полёта камера мягко приподнимается/отходит назад, чтобы
        // старая и новая планеты + орбиты плавно скользили в кадре без пустого космоса.
        val baseSwitchArc = if (activeSwitchFromId != null && camTransitioning) {
            val s = sin(camTransitionProgress * Math.PI).toFloat().coerceIn(0f, 1f)
            s * s
        } else {
            0f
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
            val effectiveDistance = camPose.distance + baseSwitchArc * BASE_SWITCH_ARC_PULLBACK
            val lateral = camPose.shiftNdc * camPose.distance * TAN_HALF_FOV * aspect
            val baseTargetX = camPose.target.x - cos(rawYawRad).toFloat() * lateral
            val baseTargetY = camPose.target.y
            val baseTargetZ = camPose.target.z + sin(rawYawRad).toFloat() * lateral
            val effYawRad = Math.toRadians((camPose.yawDeg * (1f - level)).toDouble())
            val effPitchDeg = camPose.pitchDeg * (1f - level) + baseSwitchArc * BASE_SWITCH_ARC_PITCH_DEG
            val effPitchRad = Math.toRadians(effPitchDeg.toDouble())
            val sinY = sin(effYawRad).toFloat()
            val cosY = cos(effYawRad).toFloat()
            val cosP = cos(effPitchRad).toFloat()
            val sinP = sin(effPitchRad).toFloat()
            lookX = baseTargetX + cosY * lateral
            lookY = baseTargetY
            lookZ = baseTargetZ - sinY * lateral
            eyeX = lookX + sinY * cosP * effectiveDistance
            eyeY = lookY + sinP * effectiveDistance
            eyeZ = lookZ + cosY * cosP * effectiveDistance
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
        // [V50/V65b] Композиция СИСТЕМЫ поднята выше, чтобы нижняя орбита (включая BELLONA 5
        // в ORION SPUR) не заходила на док `ИМПЕРИЯ`. При фокусе на летящем/патрульном корабле
        // проверяем проекцию звезды: если её крупный диск попадает в нижний док, мягко
        // приподнимаем ракурс камеры, уводя звезду из-за нижнего дока.
        val isShipFocus = baseBlend < 0.01f &&
            (cameraFocus is SystemCameraFocus.MissionFocus || cameraFocus is SystemCameraFocus.StationedFleetFocus)
        var viewLiftNdc = SYSTEM_VIEW_LIFT_NDC * (1f - baseBlend)
        if (isShipFocus) {
            projMatrix[9] = -viewLiftNdc
            Matrix.multiplyMM(vpMatrix, 0, projMatrix, 0, viewMatrix, 0)
            tmp[0] = 0f; tmp[1] = 0f; tmp[2] = 0f; tmp[3] = 1f
            Matrix.multiplyMV(tmp, 0, vpMatrix, 0, tmp, 0)
            if (tmp[3] > 0.01f) {
                val starNdcX = tmp[0] / tmp[3]
                val starNdcY = tmp[1] / tmp[3]
                if (starNdcY < -0.35f && abs(starNdcX) < 0.72f) {
                    // Поднимаем взгляд так, чтобы солнце не торчало обрезанным куском снизу за доком.
                    val extraPitchLift = ((-0.35f - starNdcY) * 0.55f).coerceIn(0.04f, 0.36f)
                    eyeY += extraPitchLift * camPose.distance * 0.55f
                    Matrix.setLookAtM(viewMatrix, 0, eyeX, eyeY, eyeZ, lookX, lookY, lookZ, 0f, 1f, 0f)
                    viewLiftNdc = (viewLiftNdc - extraPitchLift * 0.35f).coerceAtLeast(0.06f)
                }
            }
        }
        projMatrix[9] = -viewLiftNdc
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
            val bgDetail = when {
                PlanetLightSettings.renderProfile == PlanetLightSettings.RENDER_PROFILE_ECONOMY ||
                    PlanetLightSettings.graphicsQuality <= 0 -> 0.0f
                PlanetLightSettings.graphicsQuality == 1 -> 0.5f
                else -> 1.0f
            }
            spaceBgProgram.use()
            spaceBgProgram.setVec2("uParallax", parX, parY)
            spaceBgProgram.setFloat("uAspect", aspect.coerceAtLeast(0.5f))
            spaceBgProgram.setFloat("uZoom", bgZoom)
            // [V65h-1] Ограничиваем uTime до 3600 с, чтобы sin() в шейдере не терял точность.
            spaceBgProgram.setFloat("uTime", ((now % 3_600_000L) / 1000.0).toFloat())
            spaceBgProgram.setFloat("uBgDetail", bgDetail)
            meshCache.get(MeshKeys.QUAD).draw()
            GLES30.glEnable(GLES30.GL_DEPTH_TEST)
            GLES30.glDepthMask(true)
            GLES30.glEnable(GLES30.GL_BLEND)
            GLES30.glBlendFunc(GLES30.GL_SRC_ALPHA, GLES30.GL_ONE_MINUS_SRC_ALPHA)
        }

        // [V63d/V65f] Плавное проявление звезды и соседних планет по smoothstep
        // на протяжении всего обратного отлёта (`baseExiting`) без резкого появления.
        val overviewReveal = if (basePlanetId != null && baseExiting) {
            smoothstep01(1f - baseBlend)
        } else {
            1f
        }

        // [V26-04/V65b/V65h-1] Сфера звезды и её параметрическая корона (`StarVisualProfile`).
        // Гасим звезду по плавному smoothstep в начале подлёта к БАЗЕ (и мгновенно при снапе),
        // чтобы на ближних орбитах (XYLAR 1) диск звезды не вспыхивал позади планеты.
        val starProfile = scene.starVisualProfile
        val baseStarVis = if (baseSnapRequested || pendingBaseSnap) {
            0f
        } else {
            smoothstep01(((BASE_STAR_FADE_END - baseBlend) / BASE_STAR_FADE_END).coerceIn(0f, 1f)) * overviewReveal
        }
        val starVisibility = maxOf(baseStarVis, baseSwitchArc * 0.45f)
        if (starVisibility > 0.01f) {
            val baseStarRadius = STAR_RENDER_RADIUS * tuner.systemStarScale.coerceIn(0.4f, 2.5f)
            val starTimeSec = ((now % 60_000L) / 1000.0).toFloat()
            val starCamDist = sqrt(eyeX * eyeX + eyeY * eyeY + eyeZ * eyeZ).coerceAtLeast(1.0f)
            val closeZoomFactor = smoothstep01((starCamDist - 2.2f) / 6.0f)
            val coronaZoomAtten = 0.32f + 0.68f * closeZoomFactor
            val maxAngularCoronaRadius = starCamDist * 0.32f
            val coronaOuterCap = minOf(STAR_CORONA_OUTER_MAX_RADIUS, maxAngularCoronaRadius)

            fun drawStarSphere(cx: Float, cy: Float, cz: Float, radius: Float, profile: StarVisualProfile) {
                Matrix.setIdentityM(modelMatrix, 0)
                Matrix.translateM(modelMatrix, 0, cx, cy, cz)
                Matrix.scaleM(modelMatrix, 0, radius, radius, radius)
                Matrix.multiplyMM(starMvp, 0, vpMatrix, 0, modelMatrix, 0)
                starProgram.use()
                starProgram.setMat4("uMvp", starMvp)
                starProgram.setMat4("uModel", modelMatrix)
                starProgram.setFloat("uTime", starTimeSec)
                starProgram.setVec3("uCameraPos", eyeX, eyeY, eyeZ)
                starProgram.setFloat("uAlpha", starVisibility)
                starProgram.setVec3("uCoreColor", profile.coreColor.r, profile.coreColor.g, profile.coreColor.b)
                starProgram.setVec3("uPlasmaColor", profile.plasmaColor.r, profile.plasmaColor.g, profile.plasmaColor.b)
                starProgram.setVec3("uCoronaColor", profile.midCoronaColor.r, profile.midCoronaColor.g, profile.midCoronaColor.b)
                starProgram.setFloat("uGranulation", profile.granulation)
                starProgram.setFloat("uPulseSpeed", profile.pulseSpeed)
                meshCache.get(MeshKeys.STAR).draw()
            }

            fun drawStarCorona(center: FloatArray, radius: Float, profile: StarVisualProfile, capScale: Float = 1.0f) {
                val pulseFreq = if (profile.starClass == StarClass.PULSAR) 5.8 else 1.1
                val pulseAmp = if (profile.starClass == StarClass.PULSAR) 0.08f else 0.04f
                val coronaPulse = (1f - pulseAmp) + pulseAmp * sin(starTimeSec * pulseFreq).toFloat()
                val cScale = profile.coronaScale.coerceIn(0.65f, 1.5f)
                val outerCap = coronaOuterCap * capScale
                // 1. Широкий мягкий внешний ореол (экспоненциально растворяется в космосе).
                drawGlowBillboard(
                    center = center,
                    size = (radius * 5.60f * cScale).coerceAtMost(outerCap),
                    color = profile.outerCoronaColor,
                    intensity = 0.24f * starVisibility * coronaPulse * coronaZoomAtten,
                    falloff = 0.36f,
                    viewProj = vpMatrix,
                    eyeX = eyeX, eyeY = eyeY, eyeZ = eyeZ,
                )
                // 2. Средняя спектральная корона.
                drawGlowBillboard(
                    center = center,
                    size = (radius * 3.70f * cScale).coerceAtMost(outerCap * 0.65f),
                    color = profile.midCoronaColor,
                    intensity = 0.44f * starVisibility * coronaPulse * coronaZoomAtten,
                    falloff = 0.72f,
                    viewProj = vpMatrix,
                    eyeX = eyeX, eyeY = eyeY, eyeZ = eyeZ,
                )
                // 3. Внутренний фотосферный блум.
                drawGlowBillboard(
                    center = center,
                    size = (radius * 2.25f * cScale).coerceAtMost(outerCap * 0.44f),
                    color = profile.innerCoronaColor,
                    intensity = 0.42f * starVisibility * coronaZoomAtten,
                    falloff = 1.15f,
                    viewProj = vpMatrix,
                    eyeX = eyeX, eyeY = eyeY, eyeZ = eyeZ,
                )
                // 4. Мягкое ядро-ореол у кромки диска (не выбеливает фактуру плазмы).
                drawGlowBillboard(
                    center = center,
                    size = (radius * 1.48f * cScale).coerceAtMost(outerCap * 0.30f),
                    color = profile.coreColor,
                    intensity = 0.26f * starVisibility * coronaZoomAtten,
                    falloff = 1.55f,
                    viewProj = vpMatrix,
                    eyeX = eyeX, eyeY = eyeY, eyeZ = eyeZ,
                )
            }

            if (starProfile.starClass == StarClass.BINARY) {
                // [V66c] Двойная звезда: пара контрастных компонентов вокруг общего барицентра (0, 0, 0),
                // строго внутри самой внутренней орбиты планеты (r = 1.4) с большим запасом.
                val companionProfile = StarVisualProfile.CLASS_BINARY_COMPANION
                val primaryR = baseStarRadius * starProfile.radiusScale
                val companionR = baseStarRadius * companionProfile.radiusScale
                val primaryDist = baseStarRadius * 0.48f
                val companionDist = baseStarRadius * 0.74f
                val binaryAngle = ((now % 48_000L) / 48_000.0 * Math.PI * 2.0).toFloat()
                val cosA = cos(binaryAngle)
                val sinA = sin(binaryAngle)
                val p1x = cosA * primaryDist
                val p1z = sinA * primaryDist
                val p2x = -cosA * companionDist
                val p2z = -sinA * companionDist

                drawStarSphere(p1x, 0f, p1z, primaryR, starProfile)
                drawStarSphere(p2x, 0f, p2z, companionR, companionProfile)

                GLES30.glEnable(GLES30.GL_BLEND)
                GLES30.glDisable(GLES30.GL_DEPTH_TEST)
                GLES30.glDepthMask(false)
                GLES30.glBlendFunc(GLES30.GL_SRC_ALPHA, GLES30.GL_ONE)
                drawStarCorona(floatArrayOf(p1x, 0f, p1z), primaryR, starProfile, capScale = 0.68f)
                drawStarCorona(floatArrayOf(p2x, 0f, p2z), companionR, companionProfile, capScale = 0.52f)
                GLES30.glEnable(GLES30.GL_DEPTH_TEST)
                GLES30.glDepthMask(true)
                GLES30.glBlendFunc(GLES30.GL_SRC_ALPHA, GLES30.GL_ONE_MINUS_SRC_ALPHA)
            } else {
                val starRadius = baseStarRadius * starProfile.radiusScale
                drawStarSphere(0f, 0f, 0f, starRadius, starProfile)

                // [V66c] Полярные джеты пульсара: два мягких конуса строго вдоль полярной оси
                // (перпендикулярно плоскости орбит, наклон 6° <= 8°), чтобы никогда не перекрывать
                // орбиты, 3D-корабли и 2D-пины.
                if (starProfile.starClass == StarClass.PULSAR) {
                    val tiltRad = 0.1047f // 6°
                    val precess = ((now % 90_000L) / 90_000.0 * Math.PI * 2.0).toFloat()
                    val sinT = sin(tiltRad)
                    val ax = sinT * cos(precess)
                    val ay = cos(tiltRad)
                    val az = sinT * sin(precess)
                    // Боковая ось перпендикулярна оси джета и вектору на камеру (осевой билборд).
                    var sx = ay * eyeZ - az * eyeY
                    var sy = az * eyeX - ax * eyeZ
                    var sz = ax * eyeY - ay * eyeX
                    val sLen = sqrt(sx * sx + sy * sy + sz * sz)
                    if (sLen > 1e-4f) {
                        sx /= sLen; sy /= sLen; sz /= sLen
                    } else {
                        sx = 1f; sy = 0f; sz = 0f
                    }
                    val jetHalfLen = (starRadius * 6.8f).coerceAtMost(2.75f)
                    val jetMaxHalfWidth = (starRadius * 1.15f).coerceAtMost(0.48f)
                    GLES30.glEnable(GLES30.GL_BLEND)
                    GLES30.glEnable(GLES30.GL_DEPTH_TEST)
                    GLES30.glDepthMask(false)
                    GLES30.glDisable(GLES30.GL_CULL_FACE)
                    GLES30.glBlendFunc(GLES30.GL_SRC_ALPHA, GLES30.GL_ONE)
                    progs.pulsarJet.use()
                    progs.pulsarJet.setMat4("uViewProj", vpMatrix)
                    progs.pulsarJet.setVec3("uCenter", 0f, 0f, 0f)
                    progs.pulsarJet.setVec3("uAxisX", sx, sy, sz)
                    progs.pulsarJet.setVec3("uAxisY", ax, ay, az)
                    progs.pulsarJet.setFloat("uSizeX", jetMaxHalfWidth)
                    progs.pulsarJet.setFloat("uSizeY", jetHalfLen)
                    progs.pulsarJet.setVec3("uCoreColor", starProfile.coreColor.r, starProfile.coreColor.g, starProfile.coreColor.b)
                    progs.pulsarJet.setVec3("uOuterColor", starProfile.midCoronaColor.r, starProfile.midCoronaColor.g, starProfile.midCoronaColor.b)
                    progs.pulsarJet.setFloat("uAlpha", 0.85f * starVisibility * (0.58f + 0.42f * closeZoomFactor))
                    progs.pulsarJet.setFloat("uTime", starTimeSec)
                    meshCache.get(MeshKeys.QUAD).draw()
                    GLES30.glEnable(GLES30.GL_CULL_FACE)
                }

                // [V65b/V65f/V65h-1] Параметрическая 4-слойная корона с адаптацией к дистанции камеры.
                GLES30.glEnable(GLES30.GL_BLEND)
                GLES30.glDisable(GLES30.GL_DEPTH_TEST)
                GLES30.glDepthMask(false)
                GLES30.glBlendFunc(GLES30.GL_SRC_ALPHA, GLES30.GL_ONE)
                drawStarCorona(floatArrayOf(0f, 0f, 0f), starRadius, starProfile)
                GLES30.glEnable(GLES30.GL_DEPTH_TEST)
                GLES30.glDepthMask(true)
                GLES30.glBlendFunc(GLES30.GL_SRC_ALPHA, GLES30.GL_ONE_MINUS_SRC_ALPHA)
            }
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
        var focusedPlanetRadius = PLANET_RENDER_RADIUS
        planets.forEachIndexed { index, planet ->
            // [V63d] При плавном пролёте `baseA -> baseB` в одной системе старая
            // сфера (и система на вершине дуги) остаются видимыми: пустого кадра нет.
            val switchingFrom = index != baseIdx && activeSwitchFromId != null &&
                activeSwitchFromId == planet.id && camTransitioning
            val showDuringSwitchArc = baseSwitchArc > 0.05f
            // [V25-01/V65h-1] При входе на БАЗУ/карточку планеты убираем соседние
            // планеты сразу после начала подлёта (`baseBlend > 0.25f` или снап), чтобы
            // чужие сферы (напр. UMBRA REACH) не пролетали через кадр при выравнивании камеры.
            if (baseIdx >= 0 && index != baseIdx && !switchingFrom && !showDuringSwitchArc &&
                (pendingBaseSnap || baseSnapRequested || (!baseExiting && baseBlend > 0.25f) || (baseExiting && overviewReveal < 0.45f))
            ) return@forEachIndexed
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
            val planetBaseBlend = if (baseStyled) baseBlend else 0f
            val baseMixSmooth = smoothstep01(planetBaseBlend)
            Matrix.setIdentityM(modelMatrix, 0)
            Matrix.translateM(modelMatrix, 0, px, py, pz)
            if (baseStyled) {
                // [V55/V65b] Плавное выравнивание оси (`tiltDeg -> 0f`) по `baseMixSmooth`
                // и непрерывный спин `baseYaw` вокруг Y — без 1-кадрового рывка при открытии.
                val baseYaw = if (index == baseIdx) basePlanetYawDeg else baseSwitchFromYawDeg
                val effTilt = tiltDeg * (1f - baseMixSmooth)
                if (effTilt > 0.05f) Matrix.rotateM(modelMatrix, 0, effTilt, 1f, 0f, 0f)
                Matrix.rotateM(modelMatrix, 0, baseYaw, 0f, 1f, 0f)
            } else {
                Matrix.rotateM(modelMatrix, 0, tiltDeg, 1f, 0f, 0f)
                Matrix.rotateM(modelMatrix, 0, spinDeg, 0f, 1f, 0f)
            }
            // [V44/V65b] Крупные планеты + увеличенный диаметр газовых гигантов (~1.42×)
            // в СИСТЕМЕ и нормализованный масштаб на БАЗЕ/карточке.
            val planetRadius = planetRenderRadius(renderPlanet, baseStyled, baseBlend)
            Matrix.scaleM(modelMatrix, 0, planetRadius, planetRadius, planetRadius)
            Matrix.multiplyMM(planetMvp, 0, vpMatrix, 0, modelMatrix, 0)
            planetProgram.use()
            planetProgram.setMat4("uMvp", planetMvp)
            planetProgram.setMat4("uModel", modelMatrix)
            planetProgram.setInt("uBiome", SceneLayout.biomeIndex(renderPlanet.biome))
            planetProgram.setFloat("uTime", (now % 100000) / 1000f)
            planetProgram.setFloat("uSeed", (renderPlanet.id.hashCode() and 0xffff).toFloat() / 65535f * 10f)
            // [V63-01] Свет звезды: L — единичный вектор ОТ планеты К звезде (в центр
            // системы) с лёгким вертикальным подъёмом в режиме `СИСТЕМА`, чтобы
            // `HELIOS PRIME` и `HORIZON GATE` не проваливались в глухую тень, сохраняя
            // выраженный терминатор.
            val ln = sqrt(px * px + py * py + pz * pz).coerceAtLeast(1e-3f)
            val elevBias = SYSTEM_SUN_ELEVATION_BIAS * (1f - baseMixSmooth)
            val rawSunX = -px / ln
            val rawSunY = (-py / ln) + elevBias
            val rawSunZ = -pz / ln
            val sunLen = sqrt(rawSunX * rawSunX + rawSunY * rawSunY + rawSunZ * rawSunZ).coerceAtLeast(1e-4f)
            planetProgram.setVec3("uLightDir", rawSunX / sunLen, rawSunY / sunLen, rawSunZ / sunLen)
            // [V43-final] На БАЗЕ свет плавно уходит в «геройский» по `baseBlend`.
            planetProgram.setVec3("uLightDirBase", heroLightDir[0], heroLightDir[1], heroLightDir[2])
            planetProgram.setFloat("uBaseBlend", planetBaseBlend)
            planetProgram.setVec3("uCameraPos", eyeX, eyeY, eyeZ)
            planetProgram.setVec3("uAtmosphere", currentAccent.r, currentAccent.g, currentAccent.b)
            planetProgram.setVec3("uKeyLightColor", starProfile.keyLightColor.r, starProfile.keyLightColor.g, starProfile.keyLightColor.b)
            val textures = texturesFor(renderPlanet)
            val dayMap = textureProvider.texture(textures.dayMap)
            val normalMap = textures.normalMap?.let(textureProvider::texture)
            val maskMap = textures.maskMap?.let(textureProvider::texture)
            planetProgram.setInt("uHasTexture", if (dayMap != null) 1 else 0)
            planetProgram.setInt("uHasNormal", if (normalMap != null) 1 else 0)
            planetProgram.setInt("uHasMask", if (maskMap != null) 1 else 0)
            planetProgram.setInt("uIsColonized", if (textures.isColonized) 1 else 0)
            planetProgram.setFloat("uNormalStrength", textures.normalStrength)
            planetProgram.setVec3(
                "uColonyLightColor",
                textures.colonyLightColor.first,
                textures.colonyLightColor.second,
                textures.colonyLightColor.third,
            )
            planetProgram.setVec3(
                "uNaturalGlowColor",
                textures.naturalGlowColor.first,
                textures.naturalGlowColor.second,
                textures.naturalGlowColor.third,
            )
            // [V25-01] На БАЗЕ уважаем ручной пресет свечения из настроек.
            val baseEmissive = if (baseStyled) PlanetLightSettings.emissive else 1f
            planetProgram.setFloat(
                "uEmissiveStrength",
                textures.emissiveStrength * baseEmissive * PLANET_EMISSIVE_BOOST,
            )
            // [V44/V63-01] Сглаженный ambient: ярче в обзоре `СИСТЕМЫ`, бережно
            // поднят на `БАЗЕ`, чтобы теневая сторона и огни колоний читались.
            val sysAmb = (tuner.baseAmbient + SYSTEM_AMBIENT_BOOST)
                .coerceIn(SYSTEM_AMBIENT_MIN, SYSTEM_AMBIENT_MAX)
            val baseAmb = (tuner.baseAmbient + BASE_AMBIENT_BOOST)
                .coerceIn(BASE_AMBIENT_MIN, 0.65f)
            val effectiveAmbient = sysAmb + (baseAmb - sysAmb) * baseMixSmooth
            planetProgram.setFloat("uAmbient", effectiveAmbient)
            if (dayMap != null) {
                planetProgram.setInt("uDayMap", 0)
                dayMap.bind(0)
            }
            if (normalMap != null) {
                planetProgram.setInt("uNormalMap", 1)
                normalMap.bind(1)
            }
            if (maskMap != null) {
                planetProgram.setInt("uMaskMap", 2)
                maskMap.bind(2)
            }
            meshCache.get(MeshKeys.PLANET).draw()

            // [V63d] Всегда сохраняем актуальную матрицу выбранной сферы для
            // точной проекции 2D-пинов на том же кадре. Голые процедурные 3D-кубы
            // построек (`drawFocusedPlanetSurface`) больше не рисуются: они давали
            // вспышку кубов при входе на БАЗУ, угловатый бело-голубой силуэт на 10 ч
            // и квадратную рамку-артефакт на 3 ч на лимбе планеты.
            if (index == baseIdx && basePlanet != null) {
                focusedPlanetRadius = planetRadius
                System.arraycopy(modelMatrix, 0, focusedPlanetModel, 0, 16)
            }
        }
        GLES30.glDisable(GLES30.GL_CULL_FACE)

        // --- Полупрозрачные слои после непрозрачных сфер ----------------------
        // Ось вращения и атмосфера читают глубину, но не пишут её: сфера планеты
        // честно перекрывает всё, что за ней.
        planets.forEachIndexed { index, planet ->
            val switchingFrom = index != baseIdx && activeSwitchFromId != null &&
                activeSwitchFromId == planet.id && camTransitioning
            val showDuringSwitchArc = baseSwitchArc > 0.05f
            if (baseIdx >= 0 && index != baseIdx && !switchingFrom && !showDuringSwitchArc &&
                (pendingBaseSnap || baseSnapRequested || (!baseExiting && baseBlend > 0.25f) || (baseExiting && overviewReveal < 0.45f))
            ) return@forEachIndexed
            val baseStyled = index == baseIdx || switchingFrom
            val renderPlanet = if (index == baseIdx && basePlanet != null) basePlanet else planet
            val pos = planetPositions[index]
            val px = pos[0]
            val py = pos[1]
            val pz = pos[2]
            val tiltDeg = 15f + ((renderPlanet.id.hashCode() and 0x7fffffff) % 9)
            val layerPlanetRadius = planetRenderRadius(renderPlanet, baseStyled, baseBlend)
            val spinSeconds = if (spinActive) simulationSeconds(now) + spinPhaseOffsetSeconds else spinFreezeSeconds
            val spinDeg = (spinSeconds * 4.5 % 360.0).toFloat()

            // Visible rotation axis (tilted 15-23 deg) so spin reads separately from orbit.
            // [V25-01/V65h-1] Ось рисуется ТОЛЬКО в чистом обзоре СИСТЕМЫ: на переходах
            // СИСТЕМА ↔ БАЗА тонкий луч строго по X=50% давал вертикальную пунктирную полосу.
            val axisBlend = if (hideSystemOverlays || baseIdx >= 0 || baseBlend > 0.02f) 0f else systemDetail
            if (axisBlend > 0.01f) {
                val tiltRad = Math.toRadians(tiltDeg.toDouble())
                val axisY = kotlin.math.cos(tiltRad).toFloat()
                val axisZ = kotlin.math.sin(tiltRad).toFloat()
                val pole = layerPlanetRadius * 1.45f
                val axisStart = floatArrayOf(px, py + axisY * pole, pz + axisZ * pole)
                val axisEnd = floatArrayOf(px, py - axisY * pole, pz - axisZ * pole)
                GLES30.glEnable(GLES30.GL_BLEND)
                GLES30.glBlendFunc(GLES30.GL_SRC_ALPHA, GLES30.GL_ONE)
                drawBeam(axisStart, axisEnd, 0.018f, currentAccent, 0.55f * axisBlend, vpMatrix)
                GLES30.glBlendFunc(GLES30.GL_SRC_ALPHA, GLES30.GL_ONE_MINUS_SRC_ALPHA)
            }

            // [V65b/V70a-1] Синхронизированный 3D-слой облаков: рисуется на MEDIUM и HIGH
            // (экономим GPU только на LOW), наследует вращение/наклон сферы + дрейф ветра.
            val renderAtmoAndClouds = PlanetLightSettings.graphicsQuality >= 1
            val cloudPath = if (renderAtmoAndClouds) {
                texturesFor(renderPlanet).cloudMap
                    ?: if (renderPlanet.biome == Biome.GAS_GIANT) GAS_GIANT_CLOUD_MAP else null
            } else {
                null
            }
            val cloudTex = cloudPath?.let(textureProvider::texture)
            if (cloudTex != null) {
                GLES30.glEnable(GLES30.GL_CULL_FACE)
                GLES30.glCullFace(GLES30.GL_BACK)
                GLES30.glDepthMask(false)
                GLES30.glEnable(GLES30.GL_BLEND)
                GLES30.glBlendFunc(GLES30.GL_SRC_ALPHA, GLES30.GL_ONE_MINUS_SRC_ALPHA)
                val cBlend = if (baseStyled) smoothstep01(baseBlend) else 0f
                val windDriftDeg = ((now % 420_000L) / 420_000f) * 360f + ((renderPlanet.id.hashCode() and 0xff) * 1.4f)
                Matrix.setIdentityM(planetModel, 0)
                Matrix.translateM(planetModel, 0, px, py, pz)
                if (baseStyled) {
                    val baseYaw = if (index == baseIdx) basePlanetYawDeg else baseSwitchFromYawDeg
                    val effTilt = tiltDeg * (1f - cBlend)
                    if (effTilt > 0.05f) Matrix.rotateM(planetModel, 0, effTilt, 1f, 0f, 0f)
                    Matrix.rotateM(planetModel, 0, baseYaw + windDriftDeg, 0f, 1f, 0f)
                } else {
                    Matrix.rotateM(planetModel, 0, tiltDeg, 1f, 0f, 0f)
                    Matrix.rotateM(planetModel, 0, spinDeg + windDriftDeg, 0f, 1f, 0f)
                }
                val cloudRadius = layerPlanetRadius * 1.018f
                Matrix.scaleM(planetModel, 0, cloudRadius, cloudRadius, cloudRadius)
                Matrix.multiplyMM(atmosphereMvp, 0, vpMatrix, 0, planetModel, 0)
                val cln = sqrt(px * px + py * py + pz * pz).coerceAtLeast(1e-3f)
                val cElevBias = SYSTEM_SUN_ELEVATION_BIAS * (1f - cBlend)
                val cBaseLx = -px / cln
                val cBaseLy = (-py / cln) + cElevBias
                val cBaseLz = -pz / cln
                val cBaseLen = sqrt(cBaseLx * cBaseLx + cBaseLy * cBaseLy + cBaseLz * cBaseLz).coerceAtLeast(1e-4f)
                val cSysLx = cBaseLx / cBaseLen
                val cSysLy = cBaseLy / cBaseLen
                val cSysLz = cBaseLz / cBaseLen
                val cLx = cSysLx + (heroLightDir[0] - cSysLx) * cBlend
                val cLy = cSysLy + (heroLightDir[1] - cSysLy) * cBlend
                val cLz = cSysLz + (heroLightDir[2] - cSysLz) * cBlend
                val cLen = sqrt(cLx * cLx + cLy * cLy + cLz * cLz).coerceAtLeast(1e-4f)
                val cloudOpacity = if (renderPlanet.biome == Biome.GAS_GIANT) {
                    0.30f + (0.38f - 0.30f) * cBlend
                } else {
                    0.68f + (0.82f - 0.68f) * cBlend
                }
                cloudProgram.use()
                cloudProgram.setMat4("uMvp", atmosphereMvp)
                cloudProgram.setMat4("uModel", planetModel)
                cloudProgram.setVec3("uLightDir", cLx / cLen, cLy / cLen, cLz / cLen)
                cloudProgram.setFloat("uOpacity", cloudOpacity)
                cloudProgram.setInt("uCloudMap", 0)
                cloudTex.bind(0)
                meshCache.get(MeshKeys.PLANET).draw()
                GLES30.glDepthMask(true)
                GLES30.glDisable(GLES30.GL_CULL_FACE)
            }

            // [V67a/V70a-1] Мягкий атмосферный Fresnel-ореол для атмосферных биомов и колоний
            // на MEDIUM и HIGH качестве. Явный GL_BLEND + GL_CULL_FACE исключает бирюзовый шар.
            val atmoIntensity = if (renderAtmoAndClouds) {
                atmosphereIntensityFor(renderPlanet.biome, planet.ownerId != null)
            } else {
                0f
            }
            if (atmoIntensity > 0.01f) {
                GLES30.glEnable(GLES30.GL_BLEND)
                GLES30.glEnable(GLES30.GL_CULL_FACE)
                GLES30.glCullFace(GLES30.GL_BACK)
                GLES30.glDepthMask(false)
                GLES30.glBlendFunc(GLES30.GL_SRC_ALPHA, GLES30.GL_ONE)
                Matrix.setIdentityM(planetModel, 0)
                Matrix.translateM(planetModel, 0, px, py, pz)
                val haloRadius = layerPlanetRadius
                Matrix.scaleM(planetModel, 0, haloRadius, haloRadius, haloRadius)
                System.arraycopy(planetModel, 0, atmosphereModel, 0, 16)
                Matrix.scaleM(atmosphereModel, 0, 1.075f, 1.075f, 1.075f)
                Matrix.multiplyMM(atmosphereMvp, 0, vpMatrix, 0, atmosphereModel, 0)
                val ln = sqrt(px * px + py * py + pz * pz).coerceAtLeast(1e-3f)
                val atmBlend = if (baseStyled) smoothstep01(baseBlend) else 0f
                val atmElevBias = SYSTEM_SUN_ELEVATION_BIAS * (1f - atmBlend)
                val atmBaseLx = -px / ln
                val atmBaseLy = (-py / ln) + atmElevBias
                val atmBaseLz = -pz / ln
                val atmBaseLen = sqrt(atmBaseLx * atmBaseLx + atmBaseLy * atmBaseLy + atmBaseLz * atmBaseLz).coerceAtLeast(1e-4f)
                val atmSysLx = atmBaseLx / atmBaseLen
                val atmSysLy = atmBaseLy / atmBaseLen
                val atmSysLz = atmBaseLz / atmBaseLen
                val atmLx = atmSysLx + (heroLightDir[0] - atmSysLx) * atmBlend
                val atmLy = atmSysLy + (heroLightDir[1] - atmSysLy) * atmBlend
                val atmLz = atmSysLz + (heroLightDir[2] - atmSysLz) * atmBlend
                val atmLen = sqrt(atmLx * atmLx + atmLy * atmLy + atmLz * atmLz).coerceAtLeast(1e-4f)
                writeAtmosphereColor(renderPlanet.biome, planet.ownerId != null, currentAccent, atmoColorBuf)
                atmosphereProgram.use()
                atmosphereProgram.setMat4("uMvp", atmosphereMvp)
                atmosphereProgram.setMat4("uModel", atmosphereModel)
                atmosphereProgram.setVec3("uColor", atmoColorBuf[0], atmoColorBuf[1], atmoColorBuf[2])
                atmosphereProgram.setVec3("uCameraPos", eyeX, eyeY, eyeZ)
                atmosphereProgram.setFloat("uIntensity", atmoIntensity)
                atmosphereProgram.setVec3("uLightDir", atmLx / atmLen, atmLy / atmLen, atmLz / atmLen)
                atmosphereProgram.setInt("uHasLightDir", 1)
                meshCache.get(MeshKeys.PLANET).draw()
                GLES30.glDisable(GLES30.GL_CULL_FACE)
                GLES30.glDepthMask(true)
                GLES30.glBlendFunc(GLES30.GL_SRC_ALPHA, GLES30.GL_ONE_MINUS_SRC_ALPHA)
            }
        }

        // --- Орбитальные линии: ПОСЛЕ непрозрачных сфер ----------------------
        // Depth-тест включён, а глубина не пишется: сфера планеты перекрывает
        // проходящие за ней и внутри неё участки орбиты.
        val orbitRingAlpha = 0.44f * maxOf(systemDetail, baseSwitchArc * 0.65f)
        if (orbitRingAlpha > 0.005f) {
            planets.forEach { planet ->
                drawOrbitRing(orbitRadiusFor(planet.orbit), alpha = orbitRingAlpha)
            }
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
            drawMissionRoutes(missions, missionPoses, systemDetail)
            missionPoses.forEach { pose ->
                if (pose != null) {
                    drawShipModel(shipProgram, pose, currentAccent, eyeX, eyeY, eyeZ, now)
                }
            }
            // [V70a-1] Короткий локальный `warp-out` уходящих из системы флотов (~1.85 с).
            drawWarpOutShips(shipProgram, currentAccent, eyeX, eyeY, eyeZ, realtimeMs, now)
            // [V63e] На охраняемых аномалиях в фазе стычки рисуем 3 контрастных
            // силуэта пиратских кораблей, кружащих вокруг центра аномалии.
            missions.forEachIndexed { mIdx, mission ->
                val inOrbitProcedure = mission.status == MissionStatus.ARRIVED ||
                    (mission.status == MissionStatus.IN_TRANSIT && now >= mission.arrivalTime)
                if (!inOrbitProcedure) return@forEachIndexed
                val anomalyId = mission.targetAnomalyId ?: return@forEachIndexed
                val anomalyIndex = anomalies.indexOfFirst { it.id == anomalyId }
                if (anomalyIndex < 0) return@forEachIndexed
                val anomaly = anomalies[anomalyIndex]
                if (anomaly.isPeaceful || !anomaly.isActiveAt(now)) return@forEachIndexed
                val target = anomalyWorldPos(anomaly, anomalyIndex)
                val pirates = computeAnomalyPiratePoses(mission.missionId, anomaly.id, target, now)
                pirates.forEach { piratePose ->
                    drawShipModel(
                        shipProgram = shipProgram,
                        pose = piratePose,
                        currentAccent = PROCEDURE_PIRATE_MARKER,
                        eyeX = eyeX, eyeY = eyeY, eyeZ = eyeZ,
                        nowMs = now,
                        scaleOverride = systemShipScale(CombatantType.FIGHTER) * 0.85f,
                    )
                }
            }
            stationedPlanets.forEachIndexed { sIdx, planet ->
                val pose = stationedPoses.getOrNull(sIdx) ?: return@forEachIndexed
                // [V63d] 3D-флагман рисуется строго при реальном `ShipClass.CARRIER`
                // в `stationedFleet` этой планеты (без опоры на устаревший кэш).
                if (!planet.hasStationedCarrier()) return@forEachIndexed
                drawShipModel(shipProgram, pose, currentAccent, eyeX, eyeY, eyeZ, now)
            }
        }

        // [V63c] Декоративные патрули и орбитальные дуги БАЗЫ убраны полностью:
        // они засоряли орбиту планеты. Остаются только реальные флоты в полёте
        // и флагманы на орбитах (выше), а также выноски слотов и сама сфера.
        if (systemDetail > 0.4f && !hideSystemOverlays) {
            drawAnomalyOrbitProcedureVfx(missions, missionPoses, anomalies, now, eyeX, eyeY, eyeZ, camPose.distance)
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

        // [V25-01/V63d] 2D-выноски слотов выбранной планеты на экране БАЗА:
        // публикуются уже на первом кадре БАЗЫ в едином атомарном снапшоте.
        val baseSlotsReady = baseIdx >= 0 && basePlanet != null && basePinsVisible &&
            baseBlend > 0.05f &&
            (activeSwitchFromId == null || !camTransitioning || camTransitionProgress > 0.92f)
        synchronized(baseSyncLock) {
            if (baseSlotsReady && baseBlend >= 0.99f && !camTransitioning) {
                val p = planetPositions[baseIdx]
                System.arraycopy(vpMatrix, 0, syncVpMatrix, 0, 16)
                syncBaseCenter[0] = p[0]; syncBaseCenter[1] = p[1]; syncBaseCenter[2] = p[2]
                syncBaseRadius = focusedPlanetRadius
                syncEye[0] = eyeX; syncEye[1] = eyeY; syncEye[2] = eyeZ
                syncWidth = width
                syncHeight = height
                syncBasePlanet = basePlanet
                syncBaseReady = true
            } else {
                syncBaseReady = false
                syncBasePlanet = null
            }
        }
        val slotsProjection = baseProjection
        if (slotsProjection != null) {
            slotsProjection.begin()
            if (baseSlotsReady) {
                publishFocusedPlanetSlots(basePlanet!!, focusedPlanetModel, eyeX, eyeY, eyeZ, slotsProjection)
            }
            slotsProjection.commit()
        }

        // Publish planet + anomaly + mission + stationed fleet screen positions for the Compose overlay.
        projection?.begin()
        planets.forEachIndexed { i, planet ->
            if (i in planetPositions.indices) {
                val p = planetPositions[i]
                // Реальный экранный радиус диска под текущий зум, `systemPlanetScale` и биом (гиганты):
                // Compose ставит маркеры флотов и подписи за пределами сферы.
                val camDx = p[0] - eyeX
                val camDy = p[1] - eyeY
                val camDz = p[2] - eyeZ
                val camD = sqrt(camDx * camDx + camDy * camDy + camDz * camDz).coerceAtLeast(0.05f)
                val radiusPx = planetRenderRadius(planet, isBase = false, baseBlend = 0f) *
                    projMatrix[5] * height * 0.5f / camD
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
        if (width <= 0 || height <= 0) {
            labelProj.commit()
            return
        }
        val density = safeCoerceIn(labelDensity, 0.5f, 4f)
        val camDx = eyeX
        val camDy = eyeY
        val camDz = eyeZ
        val camD = sqrt(camDx * camDx + camDy * camDy + camDz * camDz).coerceAtLeast(0.05f)
        val sunRadiusPx = STAR_RENDER_RADIUS * safeCoerceIn(tuner.systemStarScale, 0.4f, 2.5f) *
            projMatrix[5] * height * 0.5f / camD
        tmp[0] = 0f; tmp[1] = 0f; tmp[2] = 0f; tmp[3] = 1f
        Matrix.multiplyMV(tmp, 0, vpMatrix, 0, tmp, 0)
        val sunFront = tmp[3] > 0f
        val sunX = if (sunFront && tmp[3] != 0f) (tmp[0] / tmp[3] * 0.5f + 0.5f) * width else -1e6f
        val sunY = if (sunFront && tmp[3] != 0f) (1f - (tmp[1] / tmp[3] * 0.5f + 0.5f)) * height else -1e6f

        fun rectHitsSun(rl: Float, rt: Float, rr: Float, rb: Float): Boolean {
            if (!sunFront || !sunX.isFinite() || !sunY.isFinite()) return false
            val nx = safeCoerceIn(sunX, rl, rr)
            val ny = safeCoerceIn(sunY, rt, rb)
            val dx = sunX - nx
            val dy = sunY - ny
            val radius = sunRadiusPx + 4f * density
            return dx * dx + dy * dy < radius * radius
        }

        planets.forEachIndexed { i, planet ->
            val p = planetPositions.getOrNull(i) ?: return@forEachIndexed
            tmp[0] = p[0]; tmp[1] = p[1]; tmp[2] = p[2]; tmp[3] = 1f
            Matrix.multiplyMV(tmp, 0, vpMatrix, 0, tmp, 0)
            val clipW = tmp[3]
            val ndcX = if (clipW != 0f) tmp[0] / clipW else 0f
            val ndcY = if (clipW != 0f) tmp[1] / clipW else 0f
            val ndcZ = if (clipW != 0f) tmp[2] / clipW else 0f
            val sx = (ndcX * 0.5f + 0.5f) * width
            val sy = (1f - (ndcY * 0.5f + 0.5f)) * height
            val visible = clipW > 0f && ndcZ in -1f..1f && ndcX in -1.08f..1.08f && ndcY in -1.08f..1.08f
            val pdx = p[0] - eyeX
            val pdy = p[1] - eyeY
            val pdz = p[2] - eyeZ
            val pCamD = sqrt(pdx * pdx + pdy * pdy + pdz * pdz).coerceAtLeast(0.05f)
            val radiusPx = planetRenderRadius(planet, isBase = false, baseBlend = 0f) *
                projMatrix[5] * height * 0.5f / pCamD
            var lx = sx
            var ly = sy
            if (visible && sunFront) {
                val d = density
                val gap = 8f * d
                val labelW = 104f * d
                val labelH = 22f * d
                val rightStart = sx + radiusPx + gap
                val placeLeft = rightStart + labelW > width - 14f * d
                val rl = if (placeLeft) sx - radiusPx - gap - labelW else rightStart
                val rr = rl + labelW
                val rt = sy - 11f * d
                val rb = rt + labelH
                if (rectHitsSun(rl, rt, rr, rb)) {
                    // [V65b] Держим подпись и счётчик флота (включая HELIOS PRIME) близко
                    // к диску планеты, ограничивая вертикальный/горизонтальный отвод.
                    val safeGap = sunRadiusPx + 4f * d
                    val awayDx = if (sunX >= sx) (sunX - safeGap) - rr else (sunX + safeGap) - rl
                    val upDy = (sunY - safeGap) - rb
                    val downDy = (sunY + safeGap) - rt
                    val maxShiftX = radiusPx + 34f * d
                    val maxShiftY = radiusPx + 18f * d
                    // [V67a] При близком зуме (большой radiusPx) или у кромки экрана
                    // sx + maxShiftX мог быть меньше radiusPx + gap, давая пустой диапазон
                    // maxX < minX и краш GLThread IllegalArgumentException в coerceIn.
                    val rawMinX = (sx - maxShiftX).coerceAtLeast(radiusPx + gap)
                    val rawMaxX = (sx + maxShiftX).coerceAtMost(width - radiusPx - gap)
                    val minX = minOf(rawMinX, rawMaxX)
                    val maxX = maxOf(rawMinX, rawMaxX)
                    val rawMinY = (sy - maxShiftY).coerceAtLeast(66f * d)
                    val rawMaxY = (sy + maxShiftY).coerceAtMost(height - 96f * d)
                    val minY = minOf(rawMinY, rawMaxY)
                    val maxY = maxOf(rawMinY, rawMaxY)
                    var bestX = sx
                    var bestY = sy
                    var bestCost = Float.MAX_VALUE
                    val candidates = arrayOf(awayDx to 0f, 0f to upDy, 0f to downDy)
                    for (candidate in candidates) {
                        val nx = safeCoerceIn(sx + candidate.first, minX, maxX)
                        val ny = safeCoerceIn(sy + candidate.second, minY, maxY)
                        val shiftX = nx - sx
                        val shiftY = ny - sy
                        val cost = abs(shiftX) + abs(shiftY) * 1.15f
                        if (cost < bestCost && !rectHitsSun(rl + shiftX, rt + shiftY, rr + shiftX, rb + shiftY)) {
                            bestCost = cost
                            bestX = nx
                            bestY = ny
                        }
                    }
                    if (bestCost == Float.MAX_VALUE) {
                        // Не отрываем подпись высоко вверх: ставим чуть выше или ниже кромки диска.
                        bestX = sx
                        bestY = safeCoerceIn(
                            sy + if (sy <= sunY) -(radiusPx + 10f * d) else (radiusPx + 10f * d),
                            minY,
                            maxY,
                        )
                    }
                    lx = if (bestX.isFinite()) bestX else sx
                    ly = if (bestY.isFinite()) bestY else sy
                }
            }
            val safeVisible = visible && lx.isFinite() && ly.isFinite() && radiusPx.isFinite()
            labelProj.publish(i, if (safeVisible) lx else 0f, if (safeVisible) ly else 0f, safeVisible)
            labelProj.publishRadius(i, if (safeVisible) radiusPx else 0f)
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
                ndcX in -1f..1f && ndcY in -1f..1f && normalDotView > SLOT_VISIBLE_DOT
            slotsProjection.publish(i, sx, sy, visible)
        }
    }

    private data class ShipPose(
        val pos: FloatArray,
        val fwd: FloatArray,
        var color: Rgba,
        var combatant: CombatantType,
        /** Полёт (TRANSIT / RETURNING): яркий факел и шлейф; иначе тление дюз. */
        val flying: Boolean = false,
        /** [V63f] Единая кривая маршрута (квадратичная Безье с облётом звезды). */
        val trajectory: FleetTrajectory? = null,
        /** [V63f] Сглаженный прогресс вдоль [trajectory] для синхронного пунктира. */
        val progress: Float = 0f,
        /** [V63f] Цвет пунктирной дуги маршрута. */
        val routeColor: Rgba = color,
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
        // [V63d] На границе `arrivalTime` по аномалии сразу переходим в орбитальный
        // патруль, не залипая в конце траектории до следующего 500-мс тика сервера.
        val effectiveArrived = mission.status == MissionStatus.ARRIVED ||
            (mission.status == MissionStatus.IN_TRANSIT && now >= mission.arrivalTime && targetAnomaly != null)
        if (effectiveArrived && targetPos != null) {
            val patrolRadius = if (targetPlanet != null) arrivedPatrolRadius() else 0.44f
            val patrolCenterY = if (targetPlanet != null) targetPos[1] + PATROL_ALTITUDE_LIFT else targetPos[1]
            val patrol = OrbitalMotion.patrolPose(
                centerX = targetPos[0],
                centerY = patrolCenterY,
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
            startIsPlanet -> safeOrbitRadius()
            startIsAnomaly -> ANOMALY_ORBIT_CLEARANCE
            else -> 0f
        }
        val endOffset = when {
            endIsPlanet -> safeOrbitRadius()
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

        // [V63f] Единая детерминированная траектория с плавным облётом звезды по
        // квадратичной кривой Безье: позиция, касательная и 3D-пунктир синхронны.
        val trajectory = FleetTrajectory.build(
            start = CameraVec(routeStart[0], routeStart[1], routeStart[2]),
            end = CameraVec(routeEnd[0], routeEnd[1], routeEnd[2]),
            starRadius = effectiveStarAvoidanceRadius(),
        )
        // Плавный разгон и плавное торможение на подходе к безопасной орбите.
        val eased = localProgress * localProgress * (3f - 2f * localProgress)
        val shipPos = trajectory.position(eased)
        val shipFwd = trajectory.tangent(eased)
        val hostileMission = scene.hostileMissionIds.contains(mission.missionId)
        val routeColor = when {
            hostileMission -> Rgba(1f, 0.38f, 0.26f)
            isReturning -> Rgba(0.32f, 0.88f, 1.0f)
            targetAnomaly != null && !targetAnomaly.isPeaceful -> Rgba(1f, 0.68f, 0.26f)
            else -> Rgba(0.35f, 0.86f, 1.0f)
        }
        return ShipPose(
            pos = floatArrayOf(shipPos.x, shipPos.y, shipPos.z),
            fwd = floatArrayOf(shipFwd.x, shipFwd.y, shipFwd.z),
            color = arcColor,
            combatant = combatant,
            flying = true,
            trajectory = trajectory,
            progress = eased,
            routeColor = routeColor,
        )
    }

    /**
     * [V63f] Пунктирная дуга маршрута активных летящих флотов в 3D-сцене:
     * все сегменты вычисляются через тот же `FleetTrajectory`, что и позиция
     * корабля, поэтому флот движется строго по нарисованной дуге.
     */
    private fun drawMissionRoutes(
        missions: List<FleetMission>,
        missionPoses: List<ShipPose?>,
        systemDetail: Float,
    ) {
        val fade = ((systemDetail - 0.4f) / 0.6f).coerceIn(0f, 1f)
        if (fade <= 0.01f) return
        val focusedMissionId = (cameraFocus as? SystemCameraFocus.MissionFocus)?.missionId
        var stateReady = false
        missions.forEachIndexed { index, mission ->
            val pose = missionPoses.getOrNull(index) ?: return@forEachIndexed
            if (!pose.flying) return@forEachIndexed
            val trajectory = pose.trajectory ?: return@forEachIndexed
            val chord = trajectory.chordLength()
            if (chord <= 0.08f) return@forEachIndexed
            if (!stateReady) {
                stateReady = true
                GLES30.glEnable(GLES30.GL_DEPTH_TEST)
                GLES30.glDepthFunc(GLES30.GL_LEQUAL)
                GLES30.glDepthMask(false)
                GLES30.glEnable(GLES30.GL_BLEND)
                GLES30.glBlendFunc(GLES30.GL_SRC_ALPHA, GLES30.GL_ONE)
                GLES30.glDisable(GLES30.GL_CULL_FACE)
            }
            val selected = mission.missionId == focusedMissionId
            val dashCount = (chord / ROUTE_DASH_WORLD_STEP).toInt()
                .coerceIn(ROUTE_MIN_DASHES, ROUTE_MAX_DASHES)
            val aheadWidth = if (selected) 0.022f else 0.016f
            val behindWidth = if (selected) 0.015f else 0.011f
            val aheadIntensity = (if (selected) 0.62f else 0.42f) * fade
            val behindIntensity = (if (selected) 0.24f else 0.16f) * fade
            for (d in 0 until dashCount) {
                val t0 = (d + 0.10f) / dashCount.toFloat()
                val t1 = (d + 0.64f) / dashCount.toFloat()
                trajectory.positionInto(t0, beamStart)
                trajectory.positionInto(t1, beamEnd)
                val ahead = (t0 + t1) * 0.5f >= pose.progress
                drawBeam(
                    start = beamStart,
                    end = beamEnd,
                    width = if (ahead) aheadWidth else behindWidth,
                    color = pose.routeColor,
                    intensity = if (ahead) aheadIntensity else behindIntensity,
                    viewProj = vpMatrix,
                )
            }
        }
        if (stateReady) {
            GLES30.glBlendFunc(GLES30.GL_SRC_ALPHA, GLES30.GL_ONE_MINUS_SRC_ALPHA)
            GLES30.glDepthMask(true)
        }
    }

    private fun Planet.hasStationedCarrier(): Boolean =
        stationedFleet.any { (ship, count) -> count > 0 && ship.hull == ShipClass.CARRIER }

    private fun computeStationedPose(
        planet: Planet,
        planetPos: FloatArray,
        now: Long,
        currentAccent: Rgba,
    ): ShipPose? {
        val activeShips = planet.stationedFleet.filter { (ship, count) ->
            count > 0 && ship.hull != ShipClass.CARGO
        }
        if (activeShips.isEmpty()) return null
        // [V63d] Носитель рисуется строго при наличии реального `ShipClass.CARRIER`
        // в `stationedFleet` этой планеты (без фантомов из старого кэша).
        val flagshipCarrier = planet.hasStationedCarrier()
        val combatant = if (flagshipCarrier) CombatantType.CARRIER else stationedCombatantFor(activeShips)
        val patrol = OrbitalMotion.patrolPose(
            centerX = planetPos[0],
            centerY = planetPos[1] + PATROL_ALTITUDE_LIFT,
            centerZ = planetPos[2],
            entityId = "station_${planet.id}",
            nowMs = now,
            orbitRadius = stationedPatrolRadius(),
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
        /** [V70a-1] Продольное растяжение корпуса по курсу при уходе в варп. */
        lengthStretch: Float = 1f,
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
        val fwdScale = shipScale * lengthStretch
        sm[0] = fwd[0] * fwdScale; sm[1] = fwd[1] * fwdScale; sm[2] = fwd[2] * fwdScale; sm[3] = 0f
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

    /** Прогресс миссии [0..1] по её собственным времени отправки и прибытия. */
    private fun relativeProgress(mission: FleetMission, now: Long): Float =
        if (mission.arrivalTime > mission.departureTime) {
            ((now - mission.departureTime).toFloat() / (mission.arrivalTime - mission.departureTime).toFloat())
                .coerceIn(0f, 1f)
        } else {
            1f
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
     * [V70a-1] Интенсивность мягкого атмосферного Fresnel-ореола по биому.
     * Нейтральные атмосферные миры получают естественную атмосферу, безвоздушные
     * `BARREN` без владельца остаются без ореола.
     */
    private fun atmosphereIntensityFor(biome: Biome, owned: Boolean): Float = when (biome) {
        Biome.TERRAN -> 0.68f
        Biome.GAS_GIANT -> 0.64f
        Biome.ICE -> 0.58f
        Biome.TOXIC -> 0.56f
        Biome.DESERT -> 0.46f
        Biome.VOLCANIC -> 0.46f
        Biome.CRYSTAL -> if (owned) 0.42f else 0.24f
        Biome.BARREN -> if (owned) 0.38f else 0f
    }

    /** [V70a-1] Естественный оттенок атмосферы биома (0 аллокаций, запись в `out[0..2]`). */
    private fun writeAtmosphereColor(biome: Biome, owned: Boolean, accent: Rgba, out: FloatArray) {
        var r: Float
        var g: Float
        var b: Float
        when (biome) {
            Biome.TERRAN -> { r = 0.34f; g = 0.74f; b = 1.00f }
            Biome.GAS_GIANT -> { r = 0.44f; g = 0.76f; b = 0.98f }
            Biome.ICE -> { r = 0.54f; g = 0.88f; b = 1.00f }
            Biome.TOXIC -> { r = 0.48f; g = 0.92f; b = 0.38f }
            Biome.DESERT -> { r = 0.96f; g = 0.68f; b = 0.38f }
            Biome.VOLCANIC -> { r = 0.98f; g = 0.52f; b = 0.24f }
            Biome.CRYSTAL -> { r = 0.56f; g = 0.72f; b = 1.00f }
            Biome.BARREN -> { r = 0.58f; g = 0.74f; b = 0.92f }
        }
        if (owned) {
            // Лёгкая примесь цвета фракции без заливки чужих планет в бирюзовый шар.
            r = r * 0.70f + accent.r * 0.30f
            g = g * 0.70f + accent.g * 0.30f
            b = b * 0.70f + accent.b * 0.30f
        }
        out[0] = r
        out[1] = g
        out[2] = b
    }

    /** [V70a-1] Снимок последнего видимого кадра миссии в текущей системе (переиспользуется). */
    private class MissionSnap {
        val pos = FloatArray(3)
        val fwd = FloatArray(3)
        var combatant: CombatantType = CombatantType.FIGHTER
        var color: Rgba = Rgba(0.32f, 0.88f, 1.0f)
        var factionKind: Int = WARP_KIND_AEGIS
        var edgeAngleRad: Float = 0f
        var hasEdgeAngle: Boolean = false
        var wasReturning: Boolean = false
    }

    /** [V70a-1] Фиксированный слот короткого локального `warp-out` (~1.85 с, без аллокаций). */
    private class WarpOutSlot {
        var missionId: String? = null
        var startMs: Long = 0L
        var durationMs: Long = WARP_OUT_DURATION_MS
        val startPos = FloatArray(3)
        val startFwd = FloatArray(3)
        val dir = FloatArray(3)
        var combatant: CombatantType = CombatantType.FIGHTER
        var color: Rgba = Rgba(0.32f, 0.88f, 1.0f)
        var factionKind: Int = WARP_KIND_AEGIS
        var warpFlashTriggered: Boolean = false
    }

    private fun clearWarpOutState() {
        for (i in warpOutSlots.indices) {
            warpOutSlots[i].missionId = null
        }
        lastMissionSnapById.clear()
    }

    /**
     * [V70a-1] Отслеживает переход видимого в системе флота в межзвёздный `RETURNING`
     * (или исчезновение после боя на аномалии) и запускает локальный `warp-out` ~1.85 с.
     * Возвращает `missionId` слота, завершившего `warp-out` на этом кадре (или `null`).
     */
    private fun updateWarpOutEffects(
        realtimeMs: Long,
        simNowMs: Long,
        missions: List<FleetMission>,
        poses: List<ShipPose?>,
    ): String? {
        warpOutAliveIds.clear()
        for (i in missions.indices) {
            val mission = missions[i]
            val pose = poses.getOrNull(i)
            val leg = scene.crossSystemLegs[mission.missionId]
            if (pose != null) {
                warpOutAliveIds.add(mission.missionId)
                val snap = lastMissionSnapById.getOrPut(mission.missionId) { MissionSnap() }
                snap.pos[0] = pose.pos[0]
                snap.pos[1] = pose.pos[1]
                snap.pos[2] = pose.pos[2]
                snap.fwd[0] = pose.fwd[0]
                snap.fwd[1] = pose.fwd[1]
                snap.fwd[2] = pose.fwd[2]
                snap.combatant = pose.combatant
                snap.color = pose.color
                snap.factionKind = warpKindFor(mission)
                snap.hasEdgeAngle = leg != null
                if (leg != null) snap.edgeAngleRad = leg.edgeAngleRad
                snap.wasReturning = mission.status == MissionStatus.RETURNING
            } else if (mission.status == MissionStatus.RETURNING) {
                val snap = lastMissionSnapById.remove(mission.missionId)
                if (snap != null) {
                    spawnWarpOutSlot(mission.missionId, snap, leg?.edgeAngleRad, realtimeMs)
                }
            }
        }
        if (lastMissionSnapById.size > warpOutAliveIds.size) {
            val it = lastMissionSnapById.entries.iterator()
            while (it.hasNext()) {
                val entry = it.next()
                if (!warpOutAliveIds.contains(entry.key)) {
                    val snap = entry.value
                    if (snap.hasEdgeAngle || !snap.wasReturning) {
                        spawnWarpOutSlot(entry.key, snap, null, realtimeMs)
                    }
                    it.remove()
                }
            }
        }

        var finishedId: String? = null
        for (i in warpOutSlots.indices) {
            val slot = warpOutSlots[i]
            val mid = slot.missionId ?: continue
            val elapsed = realtimeMs - slot.startMs
            if (elapsed >= slot.durationMs) {
                slot.missionId = null
                if (finishedId == null) finishedId = mid
                continue
            }
            markActive()
            val t = (elapsed.toFloat() / slot.durationMs.coerceAtLeast(1L).toFloat()).coerceIn(0f, 1f)
            if (t >= 0.35f && !slot.warpFlashTriggered) {
                slot.warpFlashTriggered = true
                warpOutPoseBuf.pos[0] = slot.startPos[0] + slot.dir[0] * 0.45f
                warpOutPoseBuf.pos[1] = slot.startPos[1] + slot.dir[1] * 0.45f
                warpOutPoseBuf.pos[2] = slot.startPos[2] + slot.dir[2] * 0.45f
                warpOutPoseBuf.fwd[0] = slot.dir[0]
                warpOutPoseBuf.fwd[1] = slot.dir[1]
                warpOutPoseBuf.fwd[2] = slot.dir[2]
                spawnWarpEffect(mid, enter = true, pose = warpOutPoseBuf, nowMs = simNowMs, factionKind = slot.factionKind)
            }
        }
        return finishedId
    }

    private fun spawnWarpOutSlot(
        missionId: String,
        snap: MissionSnap,
        overrideEdgeAngleRad: Float?,
        realtimeMs: Long,
    ) {
        var free: WarpOutSlot? = null
        for (i in warpOutSlots.indices) {
            val slot = warpOutSlots[i]
            if (slot.missionId == missionId) return
            if (free == null && slot.missionId == null) free = slot
        }
        val slot = free ?: warpOutSlots[0]
        slot.missionId = missionId
        slot.startMs = realtimeMs
        slot.durationMs = WARP_OUT_DURATION_MS
        slot.startPos[0] = snap.pos[0]
        slot.startPos[1] = snap.pos[1]
        slot.startPos[2] = snap.pos[2]
        slot.startFwd[0] = snap.fwd[0]
        slot.startFwd[1] = snap.fwd[1]
        slot.startFwd[2] = snap.fwd[2]
        slot.combatant = snap.combatant
        slot.color = snap.color
        slot.factionKind = snap.factionKind
        slot.warpFlashTriggered = false

        // Направление ухода: к точке выхода на границе системы (от аномалии/объекта) с лёгким подъёмом.
        var dx: Float
        var dy: Float
        var dz: Float
        val angle = overrideEdgeAngleRad ?: if (snap.hasEdgeAngle) snap.edgeAngleRad else null
        if (angle != null) {
            val edgeX = cos(angle.toDouble()).toFloat() * SYSTEM_EDGE_RADIUS
            val edgeZ = sin(angle.toDouble()).toFloat() * SYSTEM_EDGE_RADIUS
            dx = edgeX - snap.pos[0]
            dy = 0.25f - snap.pos[1] * 0.15f
            dz = edgeZ - snap.pos[2]
        } else {
            dx = snap.pos[0]
            dy = 0.22f
            dz = snap.pos[2]
        }
        val len = sqrt(dx * dx + dy * dy + dz * dz)
        if (len > 1e-3f) {
            slot.dir[0] = dx / len
            slot.dir[1] = dy / len
            slot.dir[2] = dz / len
        } else {
            slot.dir[0] = snap.fwd[0]
            slot.dir[1] = snap.fwd[1]
            slot.dir[2] = snap.fwd[2]
        }
        markActive()
    }

    /** [V70a-1] Точка сопровождения chase-камеры на время локального `warp-out`. */
    private fun activeWarpOutFocusTarget(missionId: String, realtimeMs: Long, out: FloatArray): Boolean {
        for (i in warpOutSlots.indices) {
            val slot = warpOutSlots[i]
            if (slot.missionId != missionId) continue
            val elapsed = realtimeMs - slot.startMs
            if (elapsed >= slot.durationMs) return false
            val t = (elapsed.toFloat() / slot.durationMs.coerceAtLeast(1L).toFloat()).coerceIn(0f, 1f)
            val lead = if (t < 0.32f) {
                0.22f * (t / 0.32f)
            } else {
                val accel = ((t - 0.32f) / 0.68f).coerceIn(0f, 1f)
                (0.22f + 1.15f * accel).coerceAtMost(1.37f)
            }
            out[0] = slot.startPos[0] + slot.dir[0] * lead
            out[1] = slot.startPos[1] + slot.dir[1] * lead
            out[2] = slot.startPos[2] + slot.dir[2] * lead
            return out[0].isFinite() && out[1].isFinite() && out[2].isFinite()
        }
        return false
    }

    /** [V70a-1] Отрисовка уходящих в варп кораблей (разворот -> вспышка -> вытяжение-рывок, 0 аллокаций). */
    private fun drawWarpOutShips(
        shipProgram: GlProgram,
        currentAccent: Rgba,
        eyeX: Float,
        eyeY: Float,
        eyeZ: Float,
        realtimeMs: Long,
        simNowMs: Long,
    ) {
        for (i in warpOutSlots.indices) {
            val slot = warpOutSlots[i]
            if (slot.missionId == null) continue
            val elapsed = realtimeMs - slot.startMs
            if (elapsed < 0L || elapsed >= slot.durationMs) continue
            val t = (elapsed.toFloat() / slot.durationMs.coerceAtLeast(1L).toFloat()).coerceIn(0f, 1f)
            val turnT = smoothstep01((t / 0.34f).coerceIn(0f, 1f))
            var fx = slot.startFwd[0] + (slot.dir[0] - slot.startFwd[0]) * turnT
            var fy = slot.startFwd[1] + (slot.dir[1] - slot.startFwd[1]) * turnT
            var fz = slot.startFwd[2] + (slot.dir[2] - slot.startFwd[2]) * turnT
            val fLen = sqrt(fx * fx + fy * fy + fz * fz)
            if (fLen > 1e-4f) {
                fx /= fLen; fy /= fLen; fz /= fLen
            } else {
                fx = slot.dir[0]; fy = slot.dir[1]; fz = slot.dir[2]
            }
            val accelT = ((t - 0.32f) / 0.68f).coerceIn(0f, 1f)
            val travel = 0.22f * turnT + 9.0f * accelT * accelT * accelT
            val px = slot.startPos[0] + slot.dir[0] * travel
            val py = slot.startPos[1] + slot.dir[1] * travel
            val pz = slot.startPos[2] + slot.dir[2] * travel
            val stretch = 1f + 3.8f * accelT * accelT

            warpOutPoseBuf.pos[0] = px
            warpOutPoseBuf.pos[1] = py
            warpOutPoseBuf.pos[2] = pz
            warpOutPoseBuf.fwd[0] = fx
            warpOutPoseBuf.fwd[1] = fy
            warpOutPoseBuf.fwd[2] = fz
            warpOutPoseBuf.color = slot.color
            warpOutPoseBuf.combatant = slot.combatant
            drawShipModel(
                shipProgram = shipProgram,
                pose = warpOutPoseBuf,
                currentAccent = currentAccent,
                eyeX = eyeX, eyeY = eyeY, eyeZ = eyeZ,
                nowMs = simNowMs,
                lengthStretch = stretch,
            )

            // Яркая вспышка двигателей и продольный варп-след за кормой.
            val flareTint = when (slot.factionKind) {
                WARP_KIND_VESPERA -> WARP_VESPERA_CORE
                WARP_KIND_XYLAR -> WARP_XYLAR_CORE
                else -> WARP_AEGIS_CORE
            }
            val flareIntensity = (0.55f + 1.45f * sin((t * Math.PI).toFloat())).coerceIn(0f, 2.0f)
            val shipScale = systemShipScale(slot.combatant)
            glowCenter[0] = px - fx * (shipScale * 0.6f * stretch)
            glowCenter[1] = py - fy * (shipScale * 0.6f * stretch)
            glowCenter[2] = pz - fz * (shipScale * 0.6f * stretch)
            GLES30.glEnable(GLES30.GL_BLEND)
            GLES30.glDepthMask(false)
            GLES30.glBlendFunc(GLES30.GL_SRC_ALPHA, GLES30.GL_ONE)
            drawGlowBillboard(
                center = glowCenter,
                size = shipScale * (1.8f + 2.8f * accelT),
                color = flareTint,
                intensity = flareIntensity,
                falloff = 2.0f,
                viewProj = vpMatrix,
                eyeX = eyeX, eyeY = eyeY, eyeZ = eyeZ,
            )
            if (accelT > 0.05f) {
                val streakLen = shipScale * (3.5f + 14.0f * accelT)
                beamStart[0] = glowCenter[0]
                beamStart[1] = glowCenter[1]
                beamStart[2] = glowCenter[2]
                beamEnd[0] = glowCenter[0] - fx * streakLen
                beamEnd[1] = glowCenter[1] - fy * streakLen
                beamEnd[2] = glowCenter[2] - fz * streakLen
                drawBeam(beamStart, beamEnd, shipScale * (0.28f + 0.24f * accelT), flareTint, (1f - accelT * 0.65f) * 0.9f, vpMatrix)
            }
            GLES30.glDepthMask(true)
            GLES30.glBlendFunc(GLES30.GL_SRC_ALPHA, GLES30.GL_ONE_MINUS_SRC_ALPHA)
        }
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
                // [V65f] Мировой базис камеры в column-major `viewMatrix` — строки 0 и 1.
                warpAxisX[0] = viewMatrix[0]
                warpAxisX[1] = viewMatrix[4]
                warpAxisX[2] = viewMatrix[8]
                warpAxisY[0] = viewMatrix[1]
                warpAxisY[1] = viewMatrix[5]
                warpAxisY[2] = viewMatrix[9]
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
        // [V65f] В column-major OpenGL `Matrix.setLookAtM` мировой вектор `right`
        // камеры лежит в строке 0 (`[0, 4, 8]`), а `up` — в строке 1 (`[1, 5, 9]`).
        // Чтение столбцов давало обратный наклон на 2*pitch (~86°) и резало
        // билборд короны поперёк сферы звезды смещённым полукругом.
        val right = glowRight
        right[0] = viewMatrix[0]; right[1] = viewMatrix[4]; right[2] = viewMatrix[8]
        val up = glowUp
        up[0] = viewMatrix[1]; up[1] = viewMatrix[5]; up[2] = viewMatrix[9]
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
        if (isAttached) {
            DevLog.info("StarSystemRenderer", "release skipped: view is attached")
            return
        }
        if (isReleased) return
        val hadPrograms = programs != null
        isReleased = true
        needsGlRecreate = false
        meshCache.release()
        textureProvider.release()
        programs?.release()
        programs = null
        DevLog.info("StarSystemRenderer", "release complete (hadPrograms=$hadPrograms)")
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
     * [V57/V63c-02] Детерминированное разведение планет по разным секторам системы
     * через единый расчёт `OrbitalMotion.systemPlanetPhaseRad(...)` в `core/`.
     */
    private fun orbitAngle(planet: Planet, index: Int, nowMs: Long, planets: List<Planet> = scene.planets): Double {
        val phase = OrbitalMotion.systemPlanetPhaseRad(planet, planets)
        val speed = tuner.systemOrbitSpeedMultiplier
        if (speed <= 0.001f) return phase
        // [V63d/V67a] Единый плавный период вращения для всех орбит системы
        // с поддержкой QA-паузы орбит `PlanetLightSettings.pauseOrbits3D`.
        val effNow = effectiveOrbitNowMs(nowMs)
        return phase + OrbitalMotion.seconds(effNow) * (2.0 * Math.PI) * speed / ORBIT_SHARED_PERIOD_SEC
    }

    /** [V63-01] Масштабируемые радиусы и высота парковочной орбиты кораблей (с запасом под луны). */
    private fun stationedPatrolRadius(): Float =
        planetRenderRadius(isBase = false, baseBlend = 0f) * STATIONED_PATROL_RADIUS_FACTOR

    private fun arrivedPatrolRadius(): Float =
        planetRenderRadius(isBase = false, baseBlend = 0f) * ARRIVED_PATROL_RADIUS_FACTOR

    private fun safeOrbitRadius(): Float =
        planetRenderRadius(isBase = false, baseBlend = 0f) * SAFE_ORBIT_RADIUS_FACTOR

    /** [V65b] Визуальный множитель диаметра по биому в 3D-системе (газовые гиганты ~1.42×). */
    private fun planetBiomeSystemScale(biome: Biome): Float =
        if (biome == Biome.GAS_GIANT) GAS_GIANT_SYSTEM_SCALE else 1f

    /**
     * [V44/V65b] Визуальный радиус планеты: крупный в `СИСТЕМЕ` (с увеличением
     * газовых гигантов), нормализованный на `БАЗЕ`/карточке.
     */
    private fun planetRenderRadius(planet: Planet?, isBase: Boolean, baseBlend: Float): Float {
        val systemScale = tuner.systemPlanetScale.coerceIn(0.4f, 2.5f) *
            planetBiomeSystemScale(planet?.biome ?: Biome.TERRAN)
        return if (isBase) {
            val b = smoothstep01(baseBlend)
            val baseR = basePlanetVisualRadius()
            val sysR = PLANET_RENDER_RADIUS * systemScale
            sysR + (baseR - sysR) * b
        } else {
            PLANET_RENDER_RADIUS * systemScale
        }
    }

    private fun planetRenderRadius(isBase: Boolean, baseBlend: Float): Float =
        planetRenderRadius(planet = null, isBase = isBase, baseBlend = baseBlend)

    /**
     * [V44] Тактическая геометрия `СИСТЕМЫ` по GoF:A: сжатый нелинейный шаг
     * орбит. `systemOrbitStepCompression < 1` даёт широкий внутренний шаг и
     * плотный внешний, поэтому вся система вписывается в безопасный овал
     * между верхним баром и нижним доком.
     */
    private fun orbitRadiusFor(orbit: Int, planets: List<Planet> = scene.planets): Float {
        val orbits = planets.map { it.orbit }.distinct().sorted()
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
    private fun planetWorldPosInto(
        planets: List<Planet>,
        planet: Planet,
        index: Int,
        nowMs: Long,
        out: FloatArray,
    ) {
        val radius = orbitRadiusFor(planet.orbit, planets)
        val angle = orbitAngle(planet, index, nowMs, planets)
        out[0] = (cos(angle) * radius).toFloat()
        out[1] = (0.15 * sin(angle * 0.7 + index)).toFloat()
        out[2] = (sin(angle) * radius).toFloat()
    }

    private fun planetWorldPosInto(planet: Planet, index: Int, nowMs: Long, out: FloatArray) =
        planetWorldPosInto(scene.planets, planet, index, nowMs, out)

    /**
     * [V63e] Детерминированные 3 пиратских силуэта, кружащих вокруг центра
     * охраняемой аномалии во время орбитальной стычки.
     */
    private fun computeAnomalyPiratePoses(
        missionId: String,
        anomalyId: String,
        target: FloatArray,
        nowMs: Long,
    ): List<ShipPose> {
        val seed = (missionId.hashCode() xor (anomalyId.hashCode() * 31)) and 0x7fffffff
        val tSec = (nowMs % 3_600_000L) / 1000.0
        val radii = floatArrayOf(0.34f, 0.42f, 0.50f)
        val speeds = doubleArrayOf(1.55, -1.85, 1.30)
        val yAmps = floatArrayOf(0.055f, 0.045f, 0.050f)
        return List(3) { i ->
            val phase0 = ((seed + i * 137) % 628) / 100.0
            val angle = phase0 + tSec * speeds[i]
            val dir = if (speeds[i] >= 0.0) 1.0 else -1.0
            val r = radii[i]
            val px = target[0] + (cos(angle) * r).toFloat()
            val py = target[1] + (sin(angle * 1.7 + i * 2.1) * yAmps[i]).toFloat()
            val pz = target[2] + (sin(angle) * r).toFloat()
            val fx = (-sin(angle) * dir).toFloat()
            val fy = 0f
            val fz = (cos(angle) * dir).toFloat()
            ShipPose(
                pos = floatArrayOf(px, py, pz),
                fwd = floatArrayOf(fx, fy, fz),
                color = PROCEDURE_PIRATE_HULL,
                combatant = CombatantType.FIGHTER,
                flying = true,
            )
        }
    }

    /**
     * [V63e] Объёмная и читаемая 3D-индикация орбитальной процедуры на аномалии
     * в масштабе карты СИСТЕМЫ (используются `beam`/`glow`/`ring` без правки шейдеров):
     * - Мирные аномалии: полупрозрачный объёмный конус/луч сканирования от корабля
     *   к аномалии + 3 расходящихся наклонных 3D-кольца/волны (ледяной циан).
     * - Боевые аномалии: 3 кружащих пиратских маркера с янтарно-красными дюзами,
     *   быстрые короткие импульсные трассеры огня в обе стороны и крупные
     *   пульсирующие вспышки щитов (циан) и попаданий (оранжево-красный).
     */
    private fun drawAnomalyOrbitProcedureVfx(
        missions: List<FleetMission>,
        missionPoses: List<ShipPose?>,
        anomalies: List<SpaceAnomaly>,
        nowMs: Long,
        eyeX: Float,
        eyeY: Float,
        eyeZ: Float,
        camDistance: Float,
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
            val inOrbitProcedure = mission.status == MissionStatus.ARRIVED ||
                (mission.status == MissionStatus.IN_TRANSIT && nowMs >= mission.arrivalTime)
            if (!inOrbitProcedure) return@forEachIndexed
            val anomalyId = mission.targetAnomalyId ?: return@forEachIndexed
            val anomalyIndex = anomalies.indexOfFirst { it.id == anomalyId }
            if (anomalyIndex < 0) return@forEachIndexed
            val anomaly = anomalies[anomalyIndex]
            if (!anomaly.isActiveAt(nowMs)) return@forEachIndexed
            val pose = missionPoses.getOrNull(index) ?: return@forEachIndexed
            val target = anomalyWorldPos(anomaly, anomalyIndex)
            val sx = pose.pos[0]
            val sy = pose.pos[1]
            val sz = pose.pos[2]
            val tx = target[0]
            val ty = target[1]
            val tz = target[2]

            if (anomaly.isPeaceful) {
                beginDraw()
                val timeSec = (nowMs % 60_000L) / 1000f
                val pulse = 0.5f + 0.5f * sin(timeSec * 3.8f)
                val scanColor = PROCEDURE_SCAN_CYAN
                val scanCore = PROCEDURE_SCAN_CORE

                // 1) Объёмный конус сканирования от корабля к аномалии:
                // центральный плотный луч + мягкая внешняя оболочка + 6 вращающихся граней конуса.
                val dx = tx - sx
                val dy = ty - sy
                val dz = tz - sz
                val dist = sqrt(dx * dx + dy * dy + dz * dz).coerceAtLeast(1e-3f)
                val fx = dx / dist; val fy = dy / dist; val fz = dz / dist
                // Ортогональный базис (u, v) вокруг оси луча корабль -> аномалия.
                var ux = -fz; var uy = 0f; var uz = fx
                var uLen = sqrt(ux * ux + uz * uz)
                if (uLen < 1e-3f) { ux = 1f; uy = 0f; uz = 0f; uLen = 1f }
                ux /= uLen; uz /= uLen
                val vx = fy * uz - fz * uy
                val vy = fz * ux - fx * uz
                val vz = fx * uy - fy * ux

                beamStart[0] = sx; beamStart[1] = sy; beamStart[2] = sz
                beamEnd[0] = tx; beamEnd[1] = ty; beamEnd[2] = tz
                drawBeam(beamStart, beamEnd, 0.145f, scanColor, 0.24f + 0.10f * pulse, vpMatrix)
                drawBeam(beamStart, beamEnd, 0.044f, scanCore, 0.68f + 0.24f * pulse, vpMatrix)

                val coneRadius = 0.27f + 0.04f * pulse
                val coneSpin = timeSec * 1.35f
                val coneRays = 6
                for (rIdx in 0 until coneRays) {
                    val ang = coneSpin + rIdx * (TWO_PI / coneRays)
                    val ca = cos(ang) * coneRadius
                    val sa = sin(ang) * coneRadius
                    beamStart[0] = sx; beamStart[1] = sy; beamStart[2] = sz
                    beamEnd[0] = tx + ux * ca + vx * sa
                    beamEnd[1] = ty + uy * ca + vy * sa
                    beamEnd[2] = tz + uz * ca + vz * sa
                    drawBeam(beamStart, beamEnd, 0.024f, scanColor, 0.42f + 0.16f * pulse, vpMatrix)
                }

                // Эмиттер сканера на корабле и фокусное свечение на аномалии.
                glowCenter[0] = sx; glowCenter[1] = sy; glowCenter[2] = sz
                drawGlowBillboard(
                    center = glowCenter,
                    size = 0.26f + 0.06f * pulse,
                    color = scanCore,
                    intensity = 0.62f + 0.20f * pulse,
                    falloff = 2.1f,
                    viewProj = vpMatrix,
                    eyeX = eyeX, eyeY = eyeY, eyeZ = eyeZ,
                )
                glowCenter[0] = tx; glowCenter[1] = ty; glowCenter[2] = tz
                drawGlowBillboard(
                    center = glowCenter,
                    size = 0.64f + 0.18f * pulse,
                    color = scanColor,
                    intensity = 0.56f + 0.28f * pulse,
                    falloff = 2.2f,
                    viewProj = vpMatrix,
                    eyeX = eyeX, eyeY = eyeY, eyeZ = eyeZ,
                )

                // 2) Три расходящиеся 3D-волны/кольца сканирования с лёгким 3D-наклоном.
                val waveCount = 3
                val wavePeriodMs = 2100L
                for (wIdx in 0 until waveCount) {
                    val phase = (((nowMs + wIdx * (wavePeriodMs / waveCount)) % wavePeriodMs).toFloat() / wavePeriodMs.toFloat())
                    val fadeIn = (phase / 0.12f).coerceIn(0f, 1f)
                    val fadeOut = (1f - phase) * (1f - phase)
                    val waveAlpha = fadeIn * fadeOut * 0.72f
                    val waveRadius = 0.18f + 0.70f * phase
                    val tiltX = when (wIdx) {
                        0 -> 14f
                        1 -> -16f
                        else -> 8f
                    }
                    val tiltZ = when (wIdx) {
                        0 -> -10f
                        1 -> 12f
                        else -> -15f
                    }
                    drawAnomalyScanRing(target, waveRadius, scanColor, waveAlpha, tiltX, tiltZ)
                }
            } else {
                beginDraw()
                val seed = mission.missionId.hashCode() and 0x7fffffff
                val camScale = (camDistance / 5.5f).coerceIn(0.80f, 1.55f)
                val timeSec = (nowMs % 60_000L) / 1000f
                val pulse = 0.5f + 0.5f * sin(timeSec * 6.5f)
                val pirates = computeAnomalyPiratePoses(mission.missionId, anomaly.id, target, nowMs)

                // Тактическое кольцо зоны стычки вокруг центра аномалии — хорошо читается
                // даже на обзорном зуме СИСТЕМЫ.
                drawAnomalyScanRing(
                    center = target,
                    radius = (0.46f + 0.06f * pulse),
                    color = PROCEDURE_PIRATE_MARKER,
                    alpha = 0.36f + 0.14f * pulse,
                    tiltXDeg = 10f,
                    tiltZDeg = -6f,
                )

                // Янтарно-красные маркеры и короткие форсажные шлейфы 3 пиратских кораблей.
                pirates.forEach { pirate ->
                    glowCenter[0] = pirate.pos[0]
                    glowCenter[1] = pirate.pos[1]
                    glowCenter[2] = pirate.pos[2]
                    drawGlowBillboard(
                        center = glowCenter,
                        size = 0.24f * camScale,
                        color = PROCEDURE_PIRATE_MARKER,
                        intensity = 0.95f,
                        falloff = 1.9f,
                        viewProj = vpMatrix,
                        eyeX = eyeX, eyeY = eyeY, eyeZ = eyeZ,
                    )
                    beamStart[0] = pirate.pos[0] - pirate.fwd[0] * 0.22f
                    beamStart[1] = pirate.pos[1] - pirate.fwd[1] * 0.22f
                    beamStart[2] = pirate.pos[2] - pirate.fwd[2] * 0.22f
                    beamEnd[0] = pirate.pos[0]
                    beamEnd[1] = pirate.pos[1]
                    beamEnd[2] = pirate.pos[2]
                    drawBeam(beamStart, beamEnd, 0.045f * camScale, PROCEDURE_FIRE_WARM, 0.78f, vpMatrix)
                }

                // Быстрый боевой ритм: 6 коротких ярких импульсных трассеров
                // (3 от игрока к пиратам[0..2] + 3 ответных от пиратов[0..2] к игроку).
                val cycleMs = 620L
                val basePhase = (nowMs + seed) % cycleMs
                val boltOffsets = longArrayOf(0L, 190L, 380L, 100L, 290L, 480L)
                var shieldHeat = 0f
                var muzzleHeat = 0f
                var coreImpactHeat = 0f
                var hitPiratePos: FloatArray? = null
                var hitPirateHeat = 0f

                for (shot in 0 until 6) {
                    val isReturnFire = shot >= 3
                    val pirateIdx = shot % 3
                    val pirate = pirates[pirateIdx]
                    val boltDurationMs = if (isReturnFire) 230L else 210L
                    val localMs = (basePhase - boltOffsets[shot] + cycleMs) % cycleMs
                    if (localMs >= boltDurationMs) continue

                    val k = localMs / boltDurationMs.toFloat()
                    val aX = if (isReturnFire) pirate.pos[0] else sx
                    val aY = if (isReturnFire) pirate.pos[1] else sy
                    val aZ = if (isReturnFire) pirate.pos[2] else sz
                    val bX = if (isReturnFire) sx else pirate.pos[0]
                    val bY = if (isReturnFire) sy else pirate.pos[1]
                    val bZ = if (isReturnFire) sz else pirate.pos[2]

                    val outerColor = if (isReturnFire) PROCEDURE_FIRE_WARM else PROCEDURE_LASER_CYAN
                    val coreColor = if (isReturnFire) PROCEDURE_FIRE_CORE else PROCEDURE_SCAN_CORE

                    val head = (k * 1.12f).coerceIn(0.08f, 1f)
                    val tail = (head - 0.38f).coerceAtLeast(0f)
                    val env = if (k < 0.14f) k / 0.14f else (1f - (k - 0.14f) / 0.86f).coerceIn(0.28f, 1f)

                    beamStart[0] = aX + (bX - aX) * tail
                    beamStart[1] = aY + (bY - aY) * tail
                    beamStart[2] = aZ + (bZ - aZ) * tail
                    beamEnd[0] = aX + (bX - aX) * head
                    beamEnd[1] = aY + (bY - aY) * head
                    beamEnd[2] = aZ + (bZ - aZ) * head
                    drawBeam(beamStart, beamEnd, 0.092f * camScale, outerColor, 0.95f * env, vpMatrix)
                    drawBeam(beamStart, beamEnd, 0.040f * camScale, coreColor, 1.0f * env, vpMatrix)

                    if (!isReturnFire && k < 0.32f) {
                        muzzleHeat = maxOf(muzzleHeat, 1f - k / 0.32f)
                    }
                    if (head >= 0.66f) {
                        val hitK = ((head - 0.66f) / 0.34f).coerceIn(0f, 1f)
                        val hitFlash = sin(hitK * Math.PI).toFloat()
                        if (isReturnFire) {
                            shieldHeat = maxOf(shieldHeat, hitFlash)
                        } else {
                            coreImpactHeat = maxOf(coreImpactHeat, hitFlash * 0.72f)
                            if (hitFlash >= hitPirateHeat) {
                                hitPirateHeat = hitFlash
                                hitPiratePos = pirate.pos
                            }
                        }
                    }
                }

                // Вспышка выстрела у корабля игрока.
                if (muzzleHeat > 0.05f) {
                    glowCenter[0] = sx; glowCenter[1] = sy; glowCenter[2] = sz
                    drawGlowBillboard(
                        center = glowCenter,
                        size = (0.28f + 0.14f * muzzleHeat) * camScale,
                        color = PROCEDURE_SCAN_CORE,
                        intensity = 0.90f * muzzleHeat,
                        falloff = 1.9f,
                        viewProj = vpMatrix,
                        eyeX = eyeX, eyeY = eyeY, eyeZ = eyeZ,
                    )
                }

                // Крупная оранжево-красная вспышка попадания по пирату + расширяющееся кольцо.
                if (hitPirateHeat > 0.04f && hitPiratePos != null) {
                    glowCenter[0] = hitPiratePos[0]
                    glowCenter[1] = hitPiratePos[1]
                    glowCenter[2] = hitPiratePos[2]
                    drawGlowBillboard(
                        center = glowCenter,
                        size = (0.48f + 0.30f * hitPirateHeat) * camScale,
                        color = PROCEDURE_FIRE_WARM,
                        intensity = 1.0f * hitPirateHeat,
                        falloff = 1.8f,
                        viewProj = vpMatrix,
                        eyeX = eyeX, eyeY = eyeY, eyeZ = eyeZ,
                    )
                    drawGlowBillboard(
                        center = glowCenter,
                        size = (0.26f + 0.18f * hitPirateHeat) * camScale,
                        color = PROCEDURE_FIRE_CORE,
                        intensity = 1.0f * hitPirateHeat,
                        falloff = 2.0f,
                        viewProj = vpMatrix,
                        eyeX = eyeX, eyeY = eyeY, eyeZ = eyeZ,
                    )
                    drawAnomalyScanRing(
                        center = hitPiratePos,
                        radius = (0.24f + 0.36f * (1f - hitPirateHeat * 0.45f)) * camScale,
                        color = PROCEDURE_PIRATE_MARKER,
                        alpha = 0.85f * hitPirateHeat,
                        tiltXDeg = 22f,
                        tiltZDeg = -18f,
                    )
                }

                // Фоновая боевая вспышка в центре аномалии для читаемости на общем зуме.
                val centerHeat = maxOf(coreImpactHeat, 0.25f * pulse)
                glowCenter[0] = tx; glowCenter[1] = ty; glowCenter[2] = tz
                drawGlowBillboard(
                    center = glowCenter,
                    size = (0.44f + 0.26f * centerHeat) * camScale,
                    color = PROCEDURE_PIRATE_MARKER,
                    intensity = (0.45f + 0.50f * centerHeat),
                    falloff = 2.0f,
                    viewProj = vpMatrix,
                    eyeX = eyeX, eyeY = eyeY, eyeZ = eyeZ,
                )

                // Яркая циановая вспышка щита корабля игрока при ответном попадании.
                if (shieldHeat > 0.04f) {
                    glowCenter[0] = sx; glowCenter[1] = sy; glowCenter[2] = sz
                    drawGlowBillboard(
                        center = glowCenter,
                        size = (0.42f + 0.26f * shieldHeat) * camScale,
                        color = PROCEDURE_LASER_CYAN,
                        intensity = 0.95f * shieldHeat,
                        falloff = 1.9f,
                        viewProj = vpMatrix,
                        eyeX = eyeX, eyeY = eyeY, eyeZ = eyeZ,
                    )
                    drawAnomalyScanRing(
                        center = pose.pos,
                        radius = (0.22f + 0.24f * shieldHeat) * camScale,
                        color = PROCEDURE_LASER_CYAN,
                        alpha = 0.85f * shieldHeat,
                        tiltXDeg = -20f,
                        tiltZDeg = 16f,
                    )
                }
            }
        }
        if (stateReady) {
            GLES30.glBlendFunc(GLES30.GL_SRC_ALPHA, GLES30.GL_ONE_MINUS_SRC_ALPHA)
            GLES30.glDepthMask(true)
        }
    }

    /**
     * [V63d] Объёмное 3-слойное 3D-кольцо волны сканирования/щита:
     * толстая читаемая дуга с лёгким 3D-наклоном, заметная на рабочем зуме СИСТЕМЫ.
     */
    private fun drawAnomalyScanRing(
        center: FloatArray,
        radius: Float,
        color: Rgba,
        alpha: Float,
        tiltXDeg: Float = 0f,
        tiltZDeg: Float = 0f,
    ) {
        if (alpha <= 0.01f) return
        val ringProgram = programs?.ring ?: return
        ringProgram.use()
        ringProgram.setVec3("uColor", color.r, color.g, color.b)
        ringProgram.setFloat("uDash", 0f)
        val mesh = meshCache.get(MeshKeys.RING)
        // Три концентрических слоя делают 1-пиксельный RING отчётливой объёмной волной.
        for (layer in -1..1) {
            val layerScale = 1f + layer * 0.042f
            val layerAlpha = if (layer == 0) alpha else alpha * 0.55f
            val r = (radius * layerScale).coerceAtLeast(0.05f)
            val m = ringModel
            Matrix.setIdentityM(m, 0)
            Matrix.translateM(m, 0, center[0], center[1], center[2])
            if (tiltXDeg != 0f) Matrix.rotateM(m, 0, tiltXDeg, 1f, 0f, 0f)
            if (tiltZDeg != 0f) Matrix.rotateM(m, 0, tiltZDeg, 0f, 0f, 1f)
            Matrix.scaleM(m, 0, r, 1f, r)
            val mvp = ringMvp
            Matrix.multiplyMM(mvp, 0, vpMatrix, 0, m, 0)
            ringProgram.setMat4("uMvp", mvp)
            ringProgram.setMat4("uModel", m)
            ringProgram.setFloat("uAlpha", layerAlpha.coerceIn(0f, 1f))
            mesh.draw()
        }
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
            holoProgram.setVec3("uCameraRight", viewMatrix[0], viewMatrix[4], viewMatrix[8])
            holoProgram.setVec3("uCameraUp", viewMatrix[1], viewMatrix[5], viewMatrix[9])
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

    /**
     * Статичная 3D-позиция сигнала/аномалии (без орбитального движения).
     * [V65b] Детерминированный визуальный развод от ближайших дисков планет
     * (например, стартовой аномалии `SOL` от края `HELIOS PRIME`).
     */
    private fun anomalyWorldPos(anomaly: SpaceAnomaly, index: Int): FloatArray {
        val (ax0, _, az0) = OrbitalMotion.staticAnomalyPosition(index, anomaly)
        val r = sqrt(ax0 * ax0 + az0 * az0).coerceAtLeast(1.4f)
        var angle = atan2(az0.toDouble(), ax0.toDouble())
        val planets = scene.planets
        val positions = planetPositionsBuf
        if (planets.isNotEmpty() && positions.size >= planets.size) {
            repeat(3) {
                val cx = (cos(angle) * r).toFloat()
                val cz = (sin(angle) * r).toFloat()
                var collided = false
                for (pIdx in planets.indices) {
                    val p = positions[pIdx]
                    val dx = cx - p[0]
                    val dz = cz - p[2]
                    val minClear = planetRenderRadius(planets[pIdx], isBase = false, baseBlend = 0f) +
                        ANOMALY_PLANET_VISUAL_CLEARANCE
                    if (dx * dx + dz * dz < minClear * minClear) {
                        collided = true
                        break
                    }
                }
                if (collided) angle += ANOMALY_CLEARANCE_STEP_RAD
            }
        }
        return floatArrayOf((cos(angle) * r).toFloat(), 0f, (sin(angle) * r).toFloat())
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

    private fun drawOrbitRing(radius: Float, alpha: Float = 0.44f, dash: Float = 0f) {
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
        GLES30.glBlendFunc(GLES30.GL_SRC_ALPHA, GLES30.GL_ONE)
        ringProgram.use()
        ringProgram.setMat4("uMvp", mvp)
        ringProgram.setMat4("uModel", m)
        // [V65b] Деликатное голографическое циановое свечение эллипсов орбит в духе концепта.
        val cr = accent.r * 0.45f + ORBIT_HOLO_CYAN.r * 0.55f
        val cg = accent.g * 0.45f + ORBIT_HOLO_CYAN.g * 0.55f
        val cb = accent.b * 0.45f + ORBIT_HOLO_CYAN.b * 0.55f
        ringProgram.setVec3("uColor", cr, cg, cb)
        ringProgram.setFloat("uAlpha", alpha)
        ringProgram.setFloat("uDash", dash)
        meshCache.get(MeshKeys.RING).draw()
        GLES30.glBlendFunc(GLES30.GL_SRC_ALPHA, GLES30.GL_ONE_MINUS_SRC_ALPHA)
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

        /** [V57/V65b] Внешний радиус тактической карты `СИСТЕМЫ`: просторный шаг и чистый клиренс над доком. */
        const val ORBIT_OUTER_RADIUS = 3.48f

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

        /** [T1/V65b] Компактный хвост 60 FPS после окончания жеста/перехода камеры. */
        const val ACTIVE_TAIL_MS = 500L

        /** [V65b] Увеличенный визуальный диаметр газовых гигантов (`BELLONA 2` и аналоги) в 3D-системе. */
        const val GAS_GIANT_SYSTEM_SCALE = 1.42f

        /** [V65b] Ближний зум к 3D-кораблям в пути, на орбите цели и на патруле. */
        const val SHIP_IN_FLIGHT_ZOOM_DISTANCE = 1.95f
        const val SHIP_ORBIT_ZOOM_DISTANCE = 1.70f
        const val STATIONED_FLEET_ZOOM_DISTANCE = 2.05f

        /** [V65b] Минимальный визуальный зазор маркера аномалии от края диска планеты. */
        const val ANOMALY_PLANET_VISUAL_CLEARANCE = 0.72f
        const val ANOMALY_CLEARANCE_STEP_RAD = 0.46

        /** [V65b] Голографический циановый акцент орбит в духе Visor HUD Concept. */
        val ORBIT_HOLO_CYAN = Rgba(0.30f, 0.80f, 1.00f)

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

        /** [V55/V65b] Подъём центра проекции СИСТЕМЫ в NDC (~12% высоты экрана) для клиренса `BELLONA 5` над доком `ИМПЕРИЯ`. */
        const val SYSTEM_VIEW_LIFT_NDC = 0.24f

        /** Полный оборот для кратчайшего доворота по yaw. */
        const val TWO_PI = 6.2831855f

        /** [V40-01] Предел наклона камеры на БАЗЕ: ±22° от экватора. */
        const val BASE_PITCH_LIMIT = 0.3839724f

        /** [V40-01] Минимальная дистанция камеры до центра звезды (без пролёта сквозь солнце). */
        const val STAR_SAFE_CAMERA_RADIUS = STAR_RENDER_RADIUS * 2.6f

        /** [V63f] Шаг и пределы числа штрихов 3D-пунктира маршрута флота. */
        const val ROUTE_DASH_WORLD_STEP = 0.28f
        const val ROUTE_MIN_DASHES = 8
        const val ROUTE_MAX_DASHES = 24

        /** [V42] Предел панорамирования тактического обзора по плоскости орбит. */
        const val MAX_PAN_RADIUS = 6.0f

        /**
         * [V26-04/V65h-1] При `baseBlend >= 0.38` сфера звезды и её корона уже
         * полностью растворены, чтобы на ближних орбитах (XYLAR 1) не вспыхивал диск звезды.
         */
        const val BASE_STAR_FADE_END = 0.38f

        /** [V26-09] Количество декоративных кораблей гарнизона без флагмана. */
        const val ESCORT_DECOR_COUNT = 3

        /** [V42] Количество лёгких патрулей на орбите своей колонии (`БАЗА`). */
        const val PATROL_COUNT = ESCORT_DECOR_COUNT

        /** [A3] Корпус патруля БАЗЫ: тёмная сталь с холодным голубым оттенком. */
        val PATROL_HULL_COLOR = Rgba(0.34f, 0.42f, 0.52f)

        /** [V63d] Единый период орбитального дрейфа системы (25 мин), сохраняющий углы планет. */
        const val ORBIT_SHARED_PERIOD_SEC = 1500.0

        /** [V63d] Порог видимости лицевой стороны сферы для 2D-пинов построек БАЗЫ. */
        const val SLOT_VISIBLE_DOT = 0.28f

        /** [V63d] Длительность плавного пролёта камеры `baseA -> baseB` в одной системе. */
        const val BASE_SWITCH_MS = 480L

        /** [V63d] Плавный дуговой отлёт камеры на середине перелёта `baseA -> baseB`. */
        const val BASE_SWITCH_ARC_PULLBACK = 2.2f
        const val BASE_SWITCH_ARC_PITCH_DEG = 15f

        /** [V63e] Палитра объёмного VFX орбитальной процедуры на аномалиях. */
        private val PROCEDURE_SCAN_CYAN = Rgba(0.32f, 0.90f, 1.0f)
        private val PROCEDURE_SCAN_CORE = Rgba(0.84f, 0.98f, 1.0f)
        private val PROCEDURE_LASER_CYAN = Rgba(0.36f, 0.92f, 1.0f)
        private val PROCEDURE_FIRE_WARM = Rgba(1.0f, 0.42f, 0.12f)
        private val PROCEDURE_FIRE_CORE = Rgba(1.0f, 0.88f, 0.48f)
        private val PROCEDURE_PIRATE_HULL = Rgba(0.96f, 0.30f, 0.16f)
        private val PROCEDURE_PIRATE_MARKER = Rgba(1.0f, 0.36f, 0.14f)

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

        /** [V63-01/V65b] Параметры мягкого освещения планет (обзор СИСТЕМЫ и БАЗА). */
        const val SYSTEM_SUN_ELEVATION_BIAS = 0.26f
        const val SYSTEM_AMBIENT_BOOST = 0.16f
        const val SYSTEM_AMBIENT_MIN = 0.28f
        const val SYSTEM_AMBIENT_MAX = 0.46f
        const val BASE_AMBIENT_BOOST = 0.10f
        const val BASE_AMBIENT_MIN = 0.22f
        const val PLANET_EMISSIVE_BOOST = 1.12f

        /** [V65b] Внешний радиус широкой экспоненциальной короны звезды (затухает к краю в 0). */
        const val STAR_CORONA_OUTER_MAX_RADIUS = 2.25f

        /** [V63-01] Множители безопасной парковочной орбиты кораблей от реального радиуса планеты. */
        const val STATIONED_PATROL_RADIUS_FACTOR = 2.15f
        const val ARRIVED_PATROL_RADIUS_FACTOR = 2.25f
        const val SAFE_ORBIT_RADIUS_FACTOR = 2.10f
        const val PATROL_ALTITUDE_LIFT = 0.12f

        /** Радиус орбитального патруля стоящего флота/авианосца вокруг своей планеты. */
        const val STATIONED_PATROL_RADIUS = PLANET_RENDER_RADIUS * STATIONED_PATROL_RADIUS_FACTOR

        /** Радиус орбитального патруля прибывшего на орбиту цели флота. */
        const val ARRIVED_PATROL_RADIUS = PLANET_RENDER_RADIUS * ARRIVED_PATROL_RADIUS_FACTOR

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

        /** [V25-01/V65b] Длительность плавного подлёта СИСТЕМА -> БАЗА / карточка планеты (~420 мс). */
        const val BASE_APPROACH_MS = 420L

        /** [V25-01/V65f] Длительность плавного возврата БАЗА/карточка -> СИСТЕМА (~380 мс). */
        const val BASE_EXIT_MS = 380L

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

        /** [V70a-1] Пул локального `warp-out` уходящих флотов (~1.85 с). */
        const val WARP_OUT_MAX_SLOTS = 8
        const val WARP_OUT_DURATION_MS = 1_850L
        /** [V70a-1] Задержка автовыхода chase-камеры при исчезновении миссии без warp-out. */
        const val CHASE_MISSING_RELEASE_MS = 280L
        /** [V70a-1] Общая карта верхних облаков для газовых гигантов (лёгкий дрейф). */
        private const val GAS_GIANT_CLOUD_MAP = "textures/planets/clouds_earthlike.webp"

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

        /** [V69c] Коды причины пропуска `onDrawFrame` для разового логирования в `DevLog` (0 аллокаций в кадре). */
        private const val SKIP_NONE = 0
        private const val SKIP_RELEASED = 1
        private const val SKIP_NO_PROGRAMS = 2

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
