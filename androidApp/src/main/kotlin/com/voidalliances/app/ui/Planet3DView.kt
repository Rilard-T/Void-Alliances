package com.voidalliances.app.ui

import com.voidalliances.app.render.AssetTextureProvider
import com.voidalliances.app.render.ObjAssetMeshProvider
import com.voidalliances.app.render.PlanetRenderer
import com.voidalliances.app.render.Rgba
import com.voidalliances.app.render.ScreenProjection
import com.voidalliances.core.model.Faction
import com.voidalliances.core.model.Planet
import android.content.Context
import android.graphics.PixelFormat
import android.opengl.GLSurfaceView
import android.os.SystemClock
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
import kotlin.math.abs

@Composable
fun Planet3DView(
    planet: Planet,
    accent: Color,
    projection: ScreenProjection?,
    modifier: Modifier = Modifier,
    faction: Faction = Faction.AEGIS,
    onBackgroundTap: () -> Unit = {},
    // [T1] Полная пауза отрисовки: открыта полноэкранная модалка поверх сцены.
    renderPaused: Boolean = false,
    // [V20-07] Ненулевое значение запускает плавный подлёт камеры к планете.
    approachToken: Int = 0,
    // [V23-01] Длительность финального подлёта на БАЗЕ (хвост подлёта в системе).
    approachDurationMs: Long = 620L,
    // [V24-01] Первый реальный кадр сферы отрисован: до этого момента живая
    // 3D-сцена системы остаётся под Split-экраном, поэтому пустого кадра нет.
    onFirstFrame: () -> Unit = {},
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val renderer = remember(planet.id, planet.biome, planet.ownerId, planet.capitalFaction, faction, projection, approachDurationMs) {
        projection?.reset()
        PlanetRenderer(
            biome = planet.biome,
            accent = accent.toRgba(),
            projection = projection,
            meshProvider = ObjAssetMeshProvider(context.assets),
            textureProvider = AssetTextureProvider(context.assets),
            faction = faction,
            ownerId = planet.ownerId,
            capitalFaction = planet.capitalFaction,
            initialSlots = planet.slots,
            approachDurationMs = approachDurationMs,
            planetId = planet.id,
        )
    }
    LaunchedEffect(planet.id, projection) {
        projection?.reset()
    }
    // [V20-07] Вход на Split-экран колонии: камера плавно подлетает к шару.
    LaunchedEffect(renderer, approachToken) {
        if (approachToken > 0) renderer.beginApproach(approachDurationMs)
    }
    var glView by remember { mutableStateOf<PlanetGlSurfaceView?>(null) }
    val currentOnBackgroundTap by rememberUpdatedState(onBackgroundTap)
    val currentOnFirstFrame by rememberUpdatedState(onFirstFrame)
    SideEffect {
        renderer.slots = planet.slots
        renderer.accent = accent.toRgba()
    }
    // [V24-01] Освобождаем ровно тот рендерер, который принадлежит этому view.
    DisposableEffect(glView) {
        val view = glView
        if (view == null) return@DisposableEffect onDispose { }
        val observer = LifecycleEventObserver { _, event ->
            when (event) {
                Lifecycle.Event.ON_PAUSE -> {
                    view.loop.stop()
                    view.onPause()
                }
                Lifecycle.Event.ON_RESUME -> {
                    view.onResume()
                    // [T1] Сразу перерисовываем сохранённый буфер, без чёрного кадра.
                    if (!view.renderPaused) view.loop.start()
                }
                else -> Unit
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose {
            view.queueEvent { view.rendererRef.release() }
            lifecycleOwner.lifecycle.removeObserver(observer)
        }
    }
    key(renderer) {
        AndroidView(
            factory = {
                PlanetGlSurfaceView(context, renderer).also {
                    glView = it
                    it.onBackgroundTap = { currentOnBackgroundTap() }
                    it.onFirstFrame = { currentOnFirstFrame() }
                    it.renderPaused = renderPaused
                }
            },
            update = {
                it.onBackgroundTap = { currentOnBackgroundTap() }
                it.onFirstFrame = { currentOnFirstFrame() }
                it.renderPaused = renderPaused
            },
            modifier = modifier,
        )
    }
}

class PlanetGlSurfaceView(context: Context, private val renderer: PlanetRenderer) :
    GLSurfaceView(context) {

    /** [V24-01] Рендерер, которым владеет именно этот view (для корректного release). */
    internal val rendererRef: PlanetRenderer get() = renderer

    var onBackgroundTap: () -> Unit = {}
    var onFirstFrame: () -> Unit = {}

    private var velocityTracker: VelocityTracker? = null
    private var lastX: Float = 0f
    private var lastY: Float = 0f
    private var downX: Float = 0f
    private var downY: Float = 0f
    private var moved: Boolean = false
    private var pinchGesture: Boolean = false
    private val touchSlop: Int = ViewConfiguration.get(context).scaledTouchSlop

    private val scaleDetector = ScaleGestureDetector(context,
        object : ScaleGestureDetector.SimpleOnScaleGestureListener() {
            override fun onScaleBegin(detector: ScaleGestureDetector): Boolean {
                pinchGesture = true
                renderer.stopMomentum()
                return true
            }

            override fun onScale(detector: ScaleGestureDetector): Boolean {
                renderer.applyZoom(detector.scaleFactor)
                return true
            }
        })

    init {
        setEGLContextClientVersion(3)
        preserveEGLContextOnPause = true
        setEGLConfigChooser(8, 8, 8, 8, 16, 0)
        holder.setFormat(PixelFormat.TRANSLUCENT)
        // [V24-01] Тот же z-order, что у сцены системы: сфера создаётся позже
        // и ложится поверх неё, а до первого кадра сферы видна сцена системы.
        setZOrderOnTop(false)
        setRenderer(renderer)
        // [T1] Кадры рисует только управляемый цикл (жест/переход/спокойный обзор).
        renderMode = RENDERMODE_WHEN_DIRTY
        renderer.onFirstFrameRendered = { post { onFirstFrame() } }
    }

    /** [T1] 0 FPS: тик останавливается, EGL-контекст и буфер кадра сохраняются. */
    var renderPaused: Boolean = false
        set(value) {
            if (field == value) return
            field = value
            if (value) {
                loop.stop()
            } else if (isAttachedToWindow) {
                // [V24-11] После закрытия модалки сфера сразу продолжает рисоваться.
                markActive()
                loop.start()
            }
        }

    @Volatile private var activeUntilMs = 0L

    // [V20-07] Подлёт камеры тоже держит 60 FPS, затем цикл спокойно
    // возвращается в штатный режим обзора (30 FPS).
    internal val loop = AdaptiveRenderLoop(
        this,
        isActive = { SystemClock.uptimeMillis() < activeUntilMs || renderer.isAnimating() },
    )

    private fun markActive() {
        activeUntilMs = SystemClock.uptimeMillis() + ACTIVE_TAIL_MS
    }

    override fun onAttachedToWindow() {
        super.onAttachedToWindow()
        if (!renderPaused) loop.start()
    }

    override fun onDetachedFromWindow() {
        loop.stop()
        super.onDetachedFromWindow()
    }

    override fun onTouchEvent(event: MotionEvent): Boolean {
        markActive()
        scaleDetector.onTouchEvent(event)
        if (scaleDetector.isInProgress) {
            moved = true
            return true
        }
        when (event.actionMasked) {
            MotionEvent.ACTION_DOWN -> {
                downX = event.x
                downY = event.y
                lastX = event.x
                lastY = event.y
                moved = false
                pinchGesture = false
                velocityTracker?.recycle()
                velocityTracker = VelocityTracker.obtain()
                velocityTracker?.addMovement(event)
                return true
            }
            MotionEvent.ACTION_POINTER_DOWN -> {
                // Второй палец — зум; камеру не вращаем, после жеста не «уезжаем».
                pinchGesture = true
                moved = true
                renderer.stopMomentum()
                lastX = event.x
                lastY = event.y
                velocityTracker?.recycle()
                velocityTracker = null
                return true
            }
            MotionEvent.ACTION_MOVE -> {
                if (abs(event.x - downX) > touchSlop || abs(event.y - downY) > touchSlop) {
                    moved = true
                }
                if (pinchGesture || event.pointerCount > 1) {
                    lastX = event.x
                    lastY = event.y
                    return true
                }
                val dx = event.x - lastX
                val dy = event.y - lastY
                renderer.applyDrag(dx, dy)
                lastX = event.x
                lastY = event.y
                velocityTracker?.addMovement(event)
                return true
            }
            MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                if (pinchGesture) {
                    // После зума планета остаётся точно в оставленном положении.
                    renderer.stopMomentum()
                } else {
                    velocityTracker?.addMovement(event)
                    velocityTracker?.computeCurrentVelocity(1000)
                    val vx = velocityTracker?.xVelocity ?: 0f
                    val vy = velocityTracker?.yVelocity ?: 0f
                    if (event.actionMasked == MotionEvent.ACTION_UP && !moved) {
                        onBackgroundTap()
                    } else {
                        renderer.fling(vx, vy)
                    }
                }
                pinchGesture = false
                velocityTracker?.recycle()
                velocityTracker = null
                return true
            }
        }
        return super.onTouchEvent(event)
    }
}

/** [T1] Хвост высокого FPS после окончания жеста (совпадает с картой системы). */
private const val ACTIVE_TAIL_MS = 1_200L

private fun Color.toRgba(): Rgba = Rgba(red, green, blue, alpha)
