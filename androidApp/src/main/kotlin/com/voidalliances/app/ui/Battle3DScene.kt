package com.voidalliances.app.ui

import com.voidalliances.app.render.AssetTextureProvider
import com.voidalliances.app.render.BattleRenderer
import com.voidalliances.app.render.BattleSceneState
import com.voidalliances.app.render.ObjAssetMeshProvider
import com.voidalliances.app.render.Rgba
import com.voidalliances.core.combat.BattleCameraMode
import com.voidalliances.core.combat.BattleReplay
import com.voidalliances.core.model.Biome
import com.voidalliances.core.model.Faction
import android.content.Context
import android.graphics.PixelFormat
import android.opengl.GLSurfaceView
import android.view.MotionEvent
import android.view.ScaleGestureDetector
import android.view.VelocityTracker
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.viewinterop.AndroidView

@Composable
fun Battle3DScene(
    replay: BattleReplay,
    speed: Int,
    cameraMode: BattleCameraMode,
    playbackMs: Long,
    biome: Biome,
    accent: Color,
    modifier: Modifier = Modifier,
    attackerFaction: Faction = Faction.AEGIS,
    defenderFaction: Faction = Faction.KRYOS,
    sceneState: BattleSceneState = remember(replay) { BattleSceneState() },
) {
    val context = LocalContext.current
    SideEffect {
        sceneState.speed = speed
        sceneState.cameraMode = cameraMode
    }

    val lifecycleOwner = LocalLifecycleOwner.current
    val renderer = remember(replay, biome, attackerFaction, defenderFaction) {
        BattleRenderer(
            replay = replay,
            biome = biome,
            accent = accent.toRgba(),
            sceneState = sceneState,
            // Real .obj hulls + baked diffuse/emissive maps from assets/models;
            // the providers fall back to procedural geometry per missing file.
            meshProvider = ObjAssetMeshProvider(context.assets),
            textureProvider = AssetTextureProvider(context.assets),
            attackerFaction = attackerFaction,
            defenderFaction = defenderFaction,
        )
    }
    var glView by remember { mutableStateOf<BattleGlSurfaceView?>(null) }
    DisposableEffect(renderer, glView) {
        val view = glView
        if (view == null) return@DisposableEffect onDispose { }
        val observer = LifecycleEventObserver { _, event ->
            when (event) {
                Lifecycle.Event.ON_PAUSE -> view.onPause()
                Lifecycle.Event.ON_RESUME -> view.onResume()
                else -> Unit
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose {
            view.queueEvent { renderer.release() }
            lifecycleOwner.lifecycle.removeObserver(observer)
        }
    }

    AndroidView(
        factory = { BattleGlSurfaceView(context, renderer).also { glView = it } },
        modifier = modifier,
    )
}

class BattleGlSurfaceView(context: Context, private val renderer: BattleRenderer) :
    GLSurfaceView(context) {

    private val scaleDetector = ScaleGestureDetector(context,
        object : ScaleGestureDetector.SimpleOnScaleGestureListener() {
            override fun onScale(detector: ScaleGestureDetector): Boolean {
                renderer.applyZoom(detector.scaleFactor)
                return true
            }
        })

    private var velocityTracker: VelocityTracker? = null
    private var lastX: Float = 0f
    private var lastY: Float = 0f

    init {
        setEGLContextClientVersion(3)
        preserveEGLContextOnPause = true
        setEGLConfigChooser(8, 8, 8, 8, 16, 0)
        holder.setFormat(PixelFormat.TRANSLUCENT)
        setZOrderOnTop(false)
        setRenderer(renderer)
        renderMode = RENDERMODE_CONTINUOUSLY
    }

    override fun onTouchEvent(event: MotionEvent): Boolean {
        scaleDetector.onTouchEvent(event)
        if (scaleDetector.isInProgress) return true
        when (event.actionMasked) {
            MotionEvent.ACTION_DOWN -> {
                lastX = event.x
                lastY = event.y
                velocityTracker = VelocityTracker.obtain()
                velocityTracker?.addMovement(event)
                return true
            }
            MotionEvent.ACTION_MOVE -> {
                val dx = event.x - lastX
                val dy = event.y - lastY
                renderer.applyDrag(dx, dy)
                lastX = event.x
                lastY = event.y
                velocityTracker?.addMovement(event)
                return true
            }
            MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                velocityTracker?.addMovement(event)
                velocityTracker?.computeCurrentVelocity(1000)
                val vx = velocityTracker?.xVelocity ?: 0f
                val vy = velocityTracker?.yVelocity ?: 0f
                renderer.fling(vx, vy)
                velocityTracker?.recycle()
                velocityTracker = null
                return true
            }
        }
        return super.onTouchEvent(event)
    }
}

private fun Color.toRgba(): Rgba = Rgba(red, green, blue, alpha)
