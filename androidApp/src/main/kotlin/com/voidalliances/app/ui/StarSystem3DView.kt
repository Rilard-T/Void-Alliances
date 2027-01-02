package com.voidalliances.app.ui

import com.voidalliances.app.render.AssetTextureProvider
import com.voidalliances.app.render.ObjAssetMeshProvider
import com.voidalliances.app.render.PlanetLightSettings
import com.voidalliances.app.render.RenderTelemetry
import com.voidalliances.app.render.Rgba
import com.voidalliances.app.render.ScreenProjection
import com.voidalliances.app.render.CrossSystemLeg
import com.voidalliances.app.render.StarSystemRenderer
import com.voidalliances.app.render.StarSystemScene
import com.voidalliances.app.render.StarVisualProfile
import com.voidalliances.app.render.SystemCameraFocus
import com.voidalliances.app.render.SystemTapTarget
import com.voidalliances.app.ui.hud.HudTunerConfig
import com.voidalliances.core.model.GameState
import com.voidalliances.core.model.Planet
import com.voidalliances.core.model.ShipClass
import com.voidalliances.core.model.SpaceAnomaly
import com.voidalliances.core.render.SystemTapResolver
import android.content.Context
import android.graphics.PixelFormat
import android.opengl.GLSurfaceView
import android.view.Choreographer
import android.view.MotionEvent
import android.view.ScaleGestureDetector
import android.view.VelocityTracker
import android.view.ViewConfiguration
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.viewinterop.AndroidView
import java.util.concurrent.atomic.AtomicBoolean
import javax.microedition.khronos.egl.EGLConfig
import javax.microedition.khronos.opengles.GL10
import kotlin.math.abs

@Composable
fun StarSystem3DView(
    state: GameState,
    accent: Color,
    projection: ScreenProjection?,
    modifier: Modifier = Modifier,
    systemId: String? = null,
    focusPlanetId: String? = null,
    cameraFocus: SystemCameraFocus? = focusPlanetId?.let(SystemCameraFocus::PlanetFocus),
    now: Long = state.serverTimestamp,
    onBackgroundTap: () -> Unit = {},
    // [V50] Планетарный зум: тап по космосу не закрывает шторку и не сбрасывает фокус.
    suppressBackgroundTap: Boolean = false,
    // [V24-07] Тап по диску планеты (с запасом по экранному радиусу) выбирает её.
    onPlanetTap: (Planet) -> Unit = {},
    // [V63g] Тап по маркеру/ромбу аномалии (с увеличенным комфортным хитбоксом и приоритетом).
    onAnomalyTap: (SpaceAnomaly) -> Unit = {},
    // [V70a-1] Автовыход chase-камеры в обзор системы после warp-out или исчезновения флота.
    onReleaseChase: (() -> Unit)? = null,
    // [T1] Полная пауза отрисовки: открыта полноэкранная модалка поверх сцены.
    renderPaused: Boolean = false,
    // [V65h-1] Скрытие аппаратного слоя SurfaceView на ГАЛАКТИКЕ (View.INVISIBLE):
    // полностью исключает однокадровый пробой 3D-сцены сквозь 2D-карту Галактики.
    surfaceHidden: Boolean = false,
    // [V70b] Сигнал первого фактически отрисованного GL-кадра после выхода из паузы/скрытия.
    onFirstFrameRendered: (() -> Unit)? = null,
    // [V20-07] Ненулевое значение запускает плавный отлёт камеры в обзор
    // системы (возврат с планеты / Split-экрана колонии).
    pullBackToken: Int = 0,
    // [A4] Жёсткий сброс камеры `СИСТЕМЫ`: цель `(0, 0, 0)` и дефолтный зум
    // из `HudTunerConfig`. Растёт при входе в `СИСТЕМУ` и закрытии панелей.
    systemResetToken: Int = 0,
    // [V23-01] Планета, у которой начинается отлёт: камера не показывает
    // крупный план звезды перед уходом в обзор.
    pullBackPlanetId: String? = null,
    // [V25-01] Экран БАЗА: та же сцена системы плавно летит к выбранной
    // колонии. `null` — обзор системы (СИСТЕМА).
    basePlanetId: String? = null,
    // [V25-01] DEV-косметика: подмена биома/владельца своей колонии на БАЗЕ.
    basePlanetOverride: Planet? = null,
    // [V25-01] Буфер проекций слотов выбранной планеты для 2D-выносок.
    baseProjection: ScreenProjection? = null,
    // [V26-03] Ненулевое значение подтверждает новый вход на БАЗУ.
    baseApproachToken: Int = 0,
    // [V27-01] Вход из ГАЛАКТИКИ/ИМПЕРИИ: камера сразу в целевом кадре базы.
    baseSnap: Boolean = false,
    // [V39-04] Сдвиг центра проекции под Split-панель БАЗЫ: считается из её
    // ширины, поэтому смена ширины не даёт скачка кадра. `null` — значение
    // рендерера по умолчанию (`BASE_SCREEN_SHIFT_NDC`).
    baseScreenShiftNdc: Float? = null,
    // [V40-01] Автоповорот планет: `false`, пока на БАЗЕ выбран слот/здание
    // (касание сферы ставит ту же паузу внутри `applyDrag`/touch).
    // [V41a] Экран БАЗА выключает автоповорот сразу при открытии.
    autoRotate: Boolean = true,
    // [V44] Живой конфиг `HUD & 3D TUNER`: камера, орбиты, планеты и свет.
    tuner: HudTunerConfig = HudTunerConfig(),
    // [V48] Кадр проекции для подписей: планета, наезжающая на диск Солнца,
    // отводится в сторону без сдвига самой 3D-сферы и её маркеров.
    labelProjection: ScreenProjection? = null,
    labelDensity: Float = 2f,
    // [V48] 2D/3D-пины построек: только своя планета на БАЗЕ и без ухода в СИСТЕМУ.
    basePinsVisible: Boolean = true,
) {
    val ownPlanet = remember(state.planets, state.player.id) {
        state.planets.firstOrNull { it.ownerId == state.player.id }
    }
    val activeSystemId = systemId ?: ownPlanet?.systemId

    // [V24-01] Сцена и рендерер живут всё время работы экрана: смена системы
    // больше не уничтожает GL-контекст, поэтому 3D-сцена не пропадает и не
    // пересоздаёт текстуры при переключении звёздных систем.
    val scene = remember { StarSystemScene() }
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val renderer = remember {
        StarSystemRenderer(
            accent = accent.toRgba(),
            projection = projection,
            scene = scene,
            meshProvider = ObjAssetMeshProvider(context.assets),
            textureProvider = AssetTextureProvider(context.assets),
            playerFaction = state.player.faction,
        )
    }
    // [V67d] Стабилизируем выборки сцены по точным ключам состояния, чтобы
    // `SideEffect` не прогонял 7+ filter/map/toSet на каждом тике/рекомпозиции.
    val sysPlanets = remember(state.planets, activeSystemId) {
        state.planets.filter { it.systemId == activeSystemId }
    }
    val anomalyActivityKey = run {
        var acc = 17
        for (i in state.anomalies.indices) {
            val a = state.anomalies[i]
            if (a.systemId == activeSystemId && a.isActiveAt(now)) {
                acc = acc * 31 + a.id.hashCode()
            }
        }
        acc
    }
    val sysAnomalies = remember(state.anomalies, activeSystemId, anomalyActivityKey) {
        if (state.anomalies.isEmpty()) emptyList()
        else state.anomalies.filter { it.systemId == activeSystemId && it.isActiveAt(now) }
    }
    val sysMissions = remember(state.fleets, state.planets, activeSystemId) {
        if (state.fleets.isEmpty()) emptyList() else state.missionsInSystem(activeSystemId)
    }
    val sysStationedFleetPlanets = remember(state.planets, activeSystemId) {
        state.stationedFleetPlanetsInSystem(activeSystemId)
    }
    val sysCrossSystemLegs = remember(state.fleets, state.planets, state.systems, activeSystemId) {
        if (state.fleets.isEmpty()) emptyMap() else state.crossSystemLegs(activeSystemId)
    }
    val hostileMissionIds = remember(state.fleets, state.player.id, state.alliances, state.otherPlayers) {
        if (state.fleets.isEmpty()) emptySet()
        else state.fleets.filter { state.isHostileOwner(it.ownerId) }.map { it.missionId }.toSet()
    }
    val flagshipPlanetIds = remember(sysPlanets) {
        sysPlanets
            .filter { planet ->
                planet.stationedFleet.any { (ship, count) -> count > 0 && ship.hull == ShipClass.CARRIER }
            }
            .map { it.id }
            .toSet()
    }
    val starVisualProfile = remember(state.systems, activeSystemId, ownPlanet?.systemId, state.worldSeed) {
        val activeSystem = activeSystemId?.let { state.system(it) }
        val isHomeSystem = activeSystemId != null &&
            (activeSystemId == ownPlanet?.systemId || activeSystemId == "system_sol")
        if (activeSystem != null) {
            StarVisualProfile.forStarClass(activeSystem.starClass)
        } else {
            StarVisualProfile.forSystem(
                systemId = activeSystemId,
                worldSeed = state.worldSeed,
                isHome = isHomeSystem,
            )
        }
    }
    val accentRgba = remember(accent) { accent.toRgba() }
    // [V70d] Спокойный режим 3D-БАЗЫ: без касаний и переходов камеры цикл снижается до ~30 FPS.
    val staticBaseMode = basePlanetId != null && !autoRotate

    // [V63e] Единый SideEffect: список планет новой системы и switchSystemToBase
    // обновляются атомарно до первого GL-кадра, без подмены планеты и сжатых пинов.
    val lastSyncedSystemId = remember { arrayOf<String?>(null) }
    var glView by remember { mutableStateOf<StarSystemGlSurfaceView?>(null) }
    SideEffect {
        val previousSystemId = lastSyncedSystemId[0]
        val systemChanged = previousSystemId != activeSystemId
        scene.planets = sysPlanets
        scene.anomalies = sysAnomalies
        scene.missions = sysMissions
        scene.stationedFleetPlanets = sysStationedFleetPlanets
        scene.crossSystemLegs = sysCrossSystemLegs
        scene.hostileMissionIds = hostileMissionIds
        scene.flagshipPlanetIds = flagshipPlanetIds
        scene.simTimeMs = state.serverTimestamp
        scene.timeScale = state.timeScale
        scene.snapshotRealtimeMs = android.os.SystemClock.elapsedRealtime()
        scene.starVisualProfile = starVisualProfile
        renderer.accent = accentRgba
        renderer.playerFaction = state.player.faction
        // [V24-01] Смена системы создаёт новый буфер проекции: рендерер
        // переключается на него без пересоздания GL-контекста.
        renderer.projection = projection
        // [V25-01] Экран БАЗА ведёт тот же рендерер: буфер слотов и
        // DEV-косметика выбранной колонии.
        renderer.baseProjection = baseProjection
        renderer.autoRotate = autoRotate
        // [V44] Ползунки тюнера применяются сразу: рендерер читает конфиг.
        renderer.tuner = tuner
        renderer.labelProjection = labelProjection
        renderer.labelDensity = labelDensity
        renderer.basePinsVisible = basePinsVisible
        // [V57] Синхронно уведомляем рендерер до LaunchedEffect, чтобы системные
        // билборды/корабли не вспыхивали светлыми квадратами на 1 кадр при входе на БАЗУ.
        renderer.planetaryRequested = basePlanetId != null
        renderer.baseSnapRequested = baseSnap && basePlanetId != null
        glView?.setStaticBaseMode(staticBaseMode)
        if (baseScreenShiftNdc != null) renderer.baseScreenShiftNdc = baseScreenShiftNdc
        scene.basePlanetOverride = basePlanetOverride
        if (systemChanged) {
            lastSyncedSystemId[0] = activeSystemId
            val switchingColonySystem = basePlanetId != null &&
                previousSystemId != null && previousSystemId != activeSystemId
            if (switchingColonySystem || (baseSnap && basePlanetId != null)) {
                renderer.switchSystemToBase(basePlanetId!!, sysPlanets)
            } else {
                renderer.resetToOverview(basePlanetId)
            }
            glView?.wakeRender(BASE_TRANSITION_TAIL_MS)
        }
    }
    // [V25-01] Единый бесшовный зум к своей колонии и плавный возврат.
    // [V26-03] Токен подлёта повторяет запрос даже для той же колонии.
    // [V38-03] Запрос БАЗЫ идёт ДО фокуса камеры: снимок кадра ставит режим
    // колонии раньше, чем снятие фокуса вернёт обзорную дистанцию, поэтому
    // при подходе к планете нет рывка «ближе-дальше-ближе».
    LaunchedEffect(basePlanetId, baseApproachToken, baseSnap) {
        if (baseSnap && basePlanetId != null) {
            renderer.snapToBase(basePlanetId)
            glView?.wakeRender(BASE_TOUCH_TAIL_MS)
        } else {
            renderer.setBasePlanet(basePlanetId)
            glView?.wakeRender(BASE_TRANSITION_TAIL_MS)
        }
    }
    // [V70d/V71a] Смена слота/шторки/сдвига/биома на БАЗЕ мгновенно возвращает 60 FPS на время реакции,
    // но 1-секундный тик ресурсов `Planet.resources` НЕ сбрасывает `isStaticBaseIdle()` — в покое честные 30 FPS.
    val baseVisualInit = remember { booleanArrayOf(false) }
    val basePlanetVisualKey = basePlanetOverride?.let { p ->
        Triple(
            p.id,
            p.biome,
            p.slots.map { s -> Triple(s.slotId, s.type, s.level) },
        )
    }
    LaunchedEffect(basePinsVisible, baseScreenShiftNdc, basePlanetVisualKey) {
        if (!baseVisualInit[0]) {
            baseVisualInit[0] = true
            return@LaunchedEffect
        }
        if (staticBaseMode) {
            glView?.markBaseInteraction(BASE_TOUCH_TAIL_MS)
        }
    }
    LaunchedEffect(cameraFocus) {
        renderer.setCameraFocus(cameraFocus)
        glView?.wakeRender(BASE_TRANSITION_TAIL_MS)
    }
    LaunchedEffect(renderer, pullBackToken) {
        if (pullBackToken > 0) {
            renderer.beginPullBack(pullBackPlanetId)
            glView?.wakeRender(BASE_TRANSITION_TAIL_MS)
        }
    }
    // [A4/V65f] Вход в `СИСТЕМУ` и закрытие панелей: жёсткий сброс камеры
    // срабатывает ТОЛЬКО на реально новый `systemResetToken` (не на повторное
    // раскрытие прежнего токена `0 -> N` при закрытии карточки планеты по `[X]`,
    // которое раньше перебивало плавный отлёт `setBasePlanet(null)` / `beginPullBack`).
    var lastHandledResetToken by remember(renderer) { mutableIntStateOf(0) }
    LaunchedEffect(renderer, systemResetToken) {
        if (systemResetToken == 0) {
            if (basePlanetId == null && !renderer.isExitingBase()) {
                lastHandledResetToken = 0
            }
            return@LaunchedEffect
        }
        if (systemResetToken > lastHandledResetToken) {
            lastHandledResetToken = systemResetToken
            if (basePlanetId == null && !renderer.isExitingBase()) {
                renderer.resetSystemView()
                glView?.wakeRender(BASE_TRANSITION_TAIL_MS)
            }
        }
    }
    // [V44b] Ползунки тюнера применяются на GL-потоке и сразу просят кадр:
    // без этого изменения 3D ждали ближайшего жеста или перехода камеры.
    LaunchedEffect(tuner, glView) { glView?.applyTuner(tuner) }
    val currentOnBackgroundTap by rememberUpdatedState(onBackgroundTap)
    val currentOnPlanetTap by rememberUpdatedState(onPlanetTap)
    val currentOnAnomalyTap by rememberUpdatedState(onAnomalyTap)
    val currentSuppressBackgroundTap by rememberUpdatedState(suppressBackgroundTap)
    val currentOnReleaseChase by rememberUpdatedState(onReleaseChase)
    val currentOnFirstFrameRendered by rememberUpdatedState(onFirstFrameRendered)
    SideEffect {
        renderer.onChaseReleased = {
            glView?.post {
                val release = currentOnReleaseChase
                if (release != null) {
                    release()
                } else if (!currentSuppressBackgroundTap) {
                    currentOnBackgroundTap()
                }
            }
        }
    }
    // [V24-01] Освобождаем ровно тот рендерер, который принадлежит этому view.
    // Раньше эффект перезапускался на смене `glView` и мог освободить уже новый
    // рендерер через старый view — GL-программы удалялись, и сцена пропадала.
    DisposableEffect(glView) {
        val view = glView
        if (view == null) return@DisposableEffect onDispose { }
        val observer = LifecycleEventObserver { _, event ->
            when (event) {
                Lifecycle.Event.ON_PAUSE -> view.setHostResumed(false)
                Lifecycle.Event.ON_RESUME -> view.setHostResumed(true)
                else -> Unit
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose {
            view.rendererRef.detach()
            view.queueEvent { view.rendererRef.release() }
            lifecycleOwner.lifecycle.removeObserver(observer)
        }
    }

    key(renderer) {
        AndroidView(
            factory = {
                StarSystemGlSurfaceView(context, renderer).also {
                    glView = it
                    it.onBackgroundTap = { if (!currentSuppressBackgroundTap) currentOnBackgroundTap() }
                    it.onPlanetTap = { planet -> currentOnPlanetTap(planet) }
                    it.onAnomalyTap = { anomaly -> currentOnAnomalyTap(anomaly) }
                    it.onFirstFrameRendered = { currentOnFirstFrameRendered?.invoke() }
                    it.visibility = if (surfaceHidden) android.view.View.INVISIBLE else android.view.View.VISIBLE
                    it.setStaticBaseMode(staticBaseMode)
                    if (!surfaceHidden && !renderPaused) {
                        it.armFirstFrameCallback()
                    }
                    it.renderPaused = renderPaused || surfaceHidden
                }
            },
            update = {
                it.setStaticBaseMode(staticBaseMode)
                val targetVisibility = if (surfaceHidden) android.view.View.INVISIBLE else android.view.View.VISIBLE
                val wasHidden = it.visibility != android.view.View.VISIBLE
                val targetPaused = renderPaused || surfaceHidden
                val wasPaused = it.renderPaused
                val resumingLive = (wasHidden || wasPaused) && !surfaceHidden && !renderPaused
                if (resumingLive) {
                    it.armFirstFrameCallback()
                }
                if (it.visibility != targetVisibility) {
                    it.visibility = targetVisibility
                }
                it.renderPaused = targetPaused
                if (resumingLive) {
                    it.wakeRender()
                }
            },
            modifier = modifier,
        )
    }
}

class StarSystemGlSurfaceView(context: Context, private val renderer: StarSystemRenderer) :
    GLSurfaceView(context) {

    /** [V24-01] Рендерер, которым владеет именно этот view (для корректного release). */
    internal val rendererRef: StarSystemRenderer get() = renderer

    var onBackgroundTap: () -> Unit = {}
    var onPlanetTap: (Planet) -> Unit = {}
    var onAnomalyTap: (SpaceAnomaly) -> Unit = {}
    var onFirstFrameRendered: () -> Unit = {}

    private val awaitingFirstFrame = AtomicBoolean(false)

    /** [V70b] Запрашивает одноразовый колбэк после ближайшего живого `onDrawFrame` без правок `StarSystemRenderer`. */
    fun armFirstFrameCallback() {
        awaitingFirstFrame.set(true)
    }

    private val frameTrackingRenderer = object : Renderer {
        override fun onSurfaceCreated(gl: GL10?, config: EGLConfig?) {
            renderer.onSurfaceCreated(gl, config)
        }

        override fun onSurfaceChanged(gl: GL10?, width: Int, height: Int) {
            renderer.onSurfaceChanged(gl, width, height)
        }

        override fun onDrawFrame(gl: GL10?) {
            renderer.onDrawFrame(gl)
            if (awaitingFirstFrame.compareAndSet(true, false)) {
                postOnAnimation { onFirstFrameRendered() }
            }
        }
    }

    /** [V24-07] Комфортный запас тапа вокруг диска планеты, px. */
    private val comfortTapPx = 14f * resources.displayMetrics.density

    /** [V63g] Комфортный радиус тапа по компактной аномалии под палец, px. */
    private val anomalyComfortTapPx = SystemTapResolver.ANOMALY_TAP_COMFORT_DP * resources.displayMetrics.density

    // Пиковый жест (pinch) не должен превращаться во флинг камеры: иначе после
    // отпускания пальцев система «прокручивается» и планеты уезжают с экрана.
    private var pinchGesture = false

    private val scaleDetector = ScaleGestureDetector(context,
        object : ScaleGestureDetector.SimpleOnScaleGestureListener() {
            override fun onScaleBegin(detector: ScaleGestureDetector): Boolean {
                pinchGesture = true
                markBaseInteraction(BASE_TOUCH_TAIL_MS)
                renderer.stopMomentum()
                return true
            }

            override fun onScale(detector: ScaleGestureDetector): Boolean {
                markBaseInteraction(BASE_TOUCH_TAIL_MS)
                renderer.applyZoom(detector.scaleFactor)
                if (!renderPaused && !glPaused) loop.requestDragRender()
                return true
            }
        })

    private var velocityTracker: VelocityTracker? = null
    private var activePointerId: Int = MotionEvent.INVALID_POINTER_ID
    private var lastX: Float = 0f
    private var lastY: Float = 0f
    private var downX: Float = 0f
    private var downY: Float = 0f
    private var moved: Boolean = false
    private val touchSlop: Int = ViewConfiguration.get(context).scaledTouchSlop

    init {
        setEGLContextClientVersion(3)
        preserveEGLContextOnPause = true
        setEGLConfigChooser(8, 8, 8, 8, 16, 0)
        holder.setFormat(PixelFormat.TRANSLUCENT)
        setZOrderOnTop(false)
        setRenderer(frameTrackingRenderer)
        // [T1] Кадры рисует только управляемый цикл (жест/переход/спокойный обзор).
        renderMode = RENDERMODE_WHEN_DIRTY
    }

    private var hostResumed: Boolean = true
    private var glPaused: Boolean = false
    @Volatile private var staticBaseMode: Boolean = false
    @Volatile private var baseTouchActive: Boolean = false
    @Volatile private var baseInteractionUntilMs: Long = 0L

    /** [V70d] Режим статичной 3D-БАЗЫ: без касаний и переходов цикл держит ~30 FPS. */
    fun setStaticBaseMode(enabled: Boolean) {
        if (staticBaseMode == enabled) return
        staticBaseMode = enabled
        markBaseInteraction(BASE_TRANSITION_TAIL_MS)
    }

    /** [V70d] Мгновенно возвращает полные 60 FPS на время жеста/инерции/перехода. */
    fun markBaseInteraction(tailMs: Long = BASE_TOUCH_TAIL_MS) {
        val until = android.os.SystemClock.uptimeMillis() + tailMs
        if (until > baseInteractionUntilMs) {
            baseInteractionUntilMs = until
        }
        renderer.markActive()
    }

    private fun isStaticBaseIdle(): Boolean {
        if (!staticBaseMode || baseTouchActive || renderer.isExitingBase()) return false
        return android.os.SystemClock.uptimeMillis() >= baseInteractionUntilMs
    }

    /** [V67a] Синхронизирует реальную паузу `GLThread` (`onPause`/`onResume`) с жизненным циклом и `renderPaused`. */
    internal fun setHostResumed(resumed: Boolean) {
        if (hostResumed == resumed) return
        hostResumed = resumed
        syncGlPauseState()
    }

    private fun syncGlPauseState() {
        val shouldPause = !hostResumed || renderPaused
        if (shouldPause) {
            loop.stop()
            if (!glPaused) {
                glPaused = true
                onPause()
            }
        } else {
            if (glPaused) {
                glPaused = false
                onResume()
            }
            if (isAttachedToWindow) {
                renderer.attach()
                markBaseInteraction(BASE_TOUCH_TAIL_MS)
                loop.start()
            }
        }
    }

    /** [T1/V67a] 0 FPS: тик и `GLThread` останавливаются, EGL-контекст и буфер кадра сохраняются. */
    var renderPaused: Boolean = false
        set(value) {
            if (field == value) return
            field = value
            syncGlPauseState()
        }

    internal val loop = AdaptiveRenderLoop(
        view = this,
        isActive = { renderer.isCameraActive() },
        isIdlePlanetary = { renderer.isIdlePlanetary() },
        isStaticBaseIdle = { isStaticBaseIdle() },
    )

    /** [V55/V70d] Немедленно разбудить GL-цикл и запросить следующий кадр (без задержки отлёта). */
    fun wakeRender(boostMs: Long = BASE_TOUCH_TAIL_MS) {
        markBaseInteraction(boostMs)
        if (!renderPaused && !glPaused && isAttachedToWindow) {
            loop.start()
            requestRender()
        }
    }

    /** [V44b] Новый конфиг `HUD & 3D TUNER`: GL-поток + мгновенный кадр. */
    fun applyTuner(config: HudTunerConfig) {
        markBaseInteraction(BASE_TOUCH_TAIL_MS)
        queueEvent {
            renderer.tuner = config
            renderer.markActive()
        }
        if (!renderPaused && !glPaused) {
            loop.start()
            requestRender()
        }
    }

    override fun onAttachedToWindow() {
        super.onAttachedToWindow()
        // [V69c] Живое приаттаченное окно гарантированно активирует рендерер.
        renderer.attach()
        // Первый кадр сразу: возврат из ГАЛАКТИКИ/паузы не мигает чёрным.
        syncGlPauseState()
    }

    override fun onDetachedFromWindow() {
        loop.stop()
        renderer.detach()
        super.onDetachedFromWindow()
    }

    override fun onTouchEvent(event: MotionEvent): Boolean {
        if (renderPaused) return false
        markBaseInteraction(BASE_TOUCH_TAIL_MS)
        // [V40-01] Палец на сфере останавливает автоповорот планет, чтобы пины
        // построек не уезжали за горизонт во время жеста.
        when (event.actionMasked) {
            MotionEvent.ACTION_DOWN, MotionEvent.ACTION_POINTER_DOWN -> {
                baseTouchActive = true
                renderer.setTouchActive(true)
            }
            MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                baseTouchActive = false
                renderer.setTouchActive(false)
            }
        }
        scaleDetector.onTouchEvent(event)
        if (scaleDetector.isInProgress) {
            moved = true
            activePointerId = MotionEvent.INVALID_POINTER_ID
            return true
        }
        when (event.actionMasked) {
            MotionEvent.ACTION_DOWN -> {
                activePointerId = event.getPointerId(0)
                val x0 = event.getX(0)
                val y0 = event.getY(0)
                downX = x0
                downY = y0
                lastX = x0
                lastY = y0
                moved = false
                pinchGesture = false
                velocityTracker?.recycle()
                velocityTracker = VelocityTracker.obtain()
                velocityTracker?.addMovement(event)
                return true
            }
            MotionEvent.ACTION_POINTER_DOWN -> {
                // Второй палец: это масштабирование, а не перетаскивание камеры.
                pinchGesture = true
                moved = true
                activePointerId = MotionEvent.INVALID_POINTER_ID
                velocityTracker?.recycle()
                velocityTracker = VelocityTracker.obtain()
                velocityTracker?.addMovement(event)
                return true
            }
            MotionEvent.ACTION_POINTER_UP -> {
                val upIndex = event.actionIndex
                val upId = event.getPointerId(upIndex)
                if (upId == activePointerId) {
                    val newIndex = if (upIndex == 0) 1 else 0
                    if (newIndex < event.pointerCount) {
                        activePointerId = event.getPointerId(newIndex)
                        lastX = event.getX(newIndex)
                        lastY = event.getY(newIndex)
                    } else {
                        activePointerId = MotionEvent.INVALID_POINTER_ID
                    }
                }
                return true
            }
            MotionEvent.ACTION_MOVE -> {
                // Во время pinch-жеста камеру не вращаем: два пальца управляют зумом.
                if (pinchGesture || event.pointerCount > 1) {
                    activePointerId = MotionEvent.INVALID_POINTER_ID
                    return true
                }
                // [V57] Строго инкрементальное вращение: если ACTION_DOWN был
                // перехвачен или палец переякорился, первый кадр лишь фиксирует
                // якорь (delta = 0°), исключая скачок планеты на ~150°.
                if (activePointerId == MotionEvent.INVALID_POINTER_ID) {
                    activePointerId = event.getPointerId(0)
                    val x0 = event.getX(0)
                    val y0 = event.getY(0)
                    downX = x0
                    downY = y0
                    lastX = x0
                    lastY = y0
                    return true
                }
                val pointerIndex = event.findPointerIndex(activePointerId)
                if (pointerIndex < 0) {
                    activePointerId = event.getPointerId(0)
                    val x0 = event.getX(0)
                    val y0 = event.getY(0)
                    lastX = x0
                    lastY = y0
                    return true
                }
                val curX = event.getX(pointerIndex)
                val curY = event.getY(pointerIndex)
                if (abs(curX - downX) > touchSlop || abs(curY - downY) > touchSlop) {
                    moved = true
                }
                val dx = curX - lastX
                // [V55] В планетарном режиме вертикальный свайп полностью отключён (`dy = 0f`).
                val dy = if (renderer.isPlanetaryMode()) 0f else curY - lastY
                if (dx != 0f || dy != 0f) {
                    renderer.applyDrag(dx, dy)
                    // [V63d/V67a] Пропускаем drag-кадры через потолок FPS (60/30),
                    // чтобы 120 Гц touch-события на Galaxy S23 не разгоняли GPU до 120 FPS.
                    if (!renderPaused && !glPaused) loop.requestDragRender()
                }
                lastX = curX
                lastY = curY
                velocityTracker?.addMovement(event)
                return true
            }
            MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                renderer.setTouchActive(false)
                val upIndex = event.findPointerIndex(activePointerId).takeIf { it >= 0 } ?: 0
                val tapX = event.getX(upIndex)
                val tapY = event.getY(upIndex)
                if (pinchGesture) {
                    // После зума камера должна остановиться там, где её оставили.
                    renderer.stopMomentum()
                } else {
                    velocityTracker?.addMovement(event)
                    velocityTracker?.computeCurrentVelocity(1000)
                    val vx = velocityTracker?.xVelocity ?: 0f
                    val vy = velocityTracker?.yVelocity ?: 0f
                    if (event.actionMasked == MotionEvent.ACTION_UP && !moved) {
                        // [V63g] Единый умный хит-тест: аномалия (с увеличенным радиусом и
                        // приоритетом в пересечении) vs планета, затем фон космоса.
                        // [V50] В планетарном зуме тап по космосу игнорируется:
                        // функцию отлёта выполняет только HUD-кнопка/Back/док.
                        when (val target = renderer.findTapTarget(tapX, tapY, comfortTapPx, anomalyComfortTapPx)) {
                            is SystemTapTarget.AnomalyTarget -> onAnomalyTap(target.anomaly)
                            is SystemTapTarget.PlanetTarget -> onPlanetTap(target.planet)
                            null -> onBackgroundTap()
                        }
                    } else {
                        renderer.fling(vx, vy)
                    }
                }
                activePointerId = MotionEvent.INVALID_POINTER_ID
                pinchGesture = false
                velocityTracker?.recycle()
                velocityTracker = null
                return true
            }
        }
        return super.onTouchEvent(event)
    }
}

/**
 * [T1] Управляемый цикл отрисовки для `RENDERMODE_WHEN_DIRTY`:
 * высокий FPS на жестах/переходах, спокойный FPS в обзоре и полная
 * остановка тика при паузе (буфер кадра и EGL-контекст не сбрасываются).
 */
internal class AdaptiveRenderLoop(
    private val view: GLSurfaceView,
    private val isActive: () -> Boolean,
    private val isIdlePlanetary: () -> Boolean = { false },
    private val isStaticBaseIdle: () -> Boolean = { false },
) {
    private val choreographer = Choreographer.getInstance()
    private var scheduled = false
    private var lastRenderNanos = 0L

    private val callback = Choreographer.FrameCallback { frameTimeNanos -> tick(frameTimeNanos) }

    fun start() {
        if (scheduled) return
        scheduled = true
        lastRenderNanos = 0L
        RenderTelemetry.onLoopStateChanged(true)
        // Первый кадр — синхронно, чтобы не показывать пустую поверхность.
        view.requestRender()
        if (PlanetLightSettings.showThermalMonitor) {
            RenderTelemetry.recordGlFrame(System.nanoTime())
        }
        choreographer.postFrameCallback(callback)
    }

    fun stop() {
        scheduled = false
        RenderTelemetry.onLoopStateChanged(false)
        choreographer.removeFrameCallback(callback)
    }

    /** [V67a] Немедленный кадр на свайпе с соблюдением честного потолка FPS (60 Плавный / 30 Эконом). */
    fun requestDragRender() {
        val nowNanos = System.nanoTime()
        val maxFps = if (PlanetLightSettings.renderProfile == PlanetLightSettings.RENDER_PROFILE_ECONOMY) 30 else 60
        val minIntervalNs = (1_000_000_000L / maxFps) - 1_500_000L
        if (lastRenderNanos == 0L || (nowNanos - lastRenderNanos) >= minIntervalNs) {
            lastRenderNanos = nowNanos
            view.requestRender()
            if (PlanetLightSettings.showThermalMonitor) {
                RenderTelemetry.recordGlFrame(nowNanos)
            }
        }
    }

    private fun tick(frameTimeNanos: Long) {
        if (!scheduled) return
        val staticBaseIdle = isStaticBaseIdle()
        val active = !staticBaseIdle && isActive()
        val economy = PlanetLightSettings.renderProfile == PlanetLightSettings.RENDER_PROFILE_ECONOMY
        // [V65b/V67a/V70d] Честный frame pacing для 120 Гц экранов (Galaxy S23):
        // - статичная БАЗА без касания и перехода камеры: ~30 FPS Плавный / 15 FPS Эконом;
        // - «ПЛАВНЫЙ»: потолок строго 60 FPS на жестах, 30 FPS в обзоре, 15 FPS в покое;
        // - «ЭКОНОМ»: потолок строго 30 FPS на жестах, 20 FPS в обзоре, 12 FPS в покое.
        val targetFps = when {
            staticBaseIdle -> if (economy) 15 else 30
            economy -> when {
                active -> 30
                isIdlePlanetary() -> 12
                else -> 20
            }
            active -> 60
            isIdlePlanetary() -> 15
            else -> 30
        }
        val minIntervalNs = (1_000_000_000L / targetFps) - 1_500_000L
        val shouldRender = lastRenderNanos == 0L || (frameTimeNanos - lastRenderNanos) >= minIntervalNs
        if (shouldRender) {
            lastRenderNanos = frameTimeNanos
            view.requestRender()
            if (PlanetLightSettings.showThermalMonitor) {
                RenderTelemetry.recordGlFrame(frameTimeNanos)
            }
        }
        choreographer.postFrameCallback(callback)
    }
}

/** [V70d] Хвост 60 FPS после отпускания пальца на статичной БАЗЕ (инерция вращения/зума). */
private const val BASE_TOUCH_TAIL_MS = 750L

/** [V70d] Хвост 60 FPS на перелёты и переходы камеры БАЗЫ. */
private const val BASE_TRANSITION_TAIL_MS = 1_100L

private fun Color.toRgba(): Rgba = Rgba(red, green, blue, alpha)
