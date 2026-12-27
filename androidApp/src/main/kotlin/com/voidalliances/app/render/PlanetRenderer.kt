package com.voidalliances.app.render

import android.opengl.GLES30
import android.opengl.Matrix
import com.voidalliances.core.combat.CombatantType
import com.voidalliances.core.model.Biome
import com.voidalliances.core.model.BuildingSlot
import com.voidalliances.core.model.BuildingType
import com.voidalliances.core.model.Faction
import com.voidalliances.core.model.OrbitalDefenseNetwork
import com.voidalliances.app.debug.DevLog
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.sin
import kotlin.math.sqrt

/**
 * GLSurfaceView renderer for the planet base background.
 *
 * Owns all GL state, the camera, the slow idle rotation and the touch-driven
 * inertia. It also publishes the screen-space positions of every building slot
 * into [projection], so the Compose overlay (points, callout lines) can follow
 * the rotating sphere and hide slots on the far side.
 */
class PlanetRenderer(
    private val biome: Biome,
    @Volatile var accent: Rgba,
    private val projection: ScreenProjection?,
    meshProvider: MeshProvider = ProceduralMeshProvider(),
    private val textureProvider: TextureProvider = NoTextureProvider,
    private val faction: Faction = Faction.AEGIS,
    private val ownerId: String? = null,
    private val capitalFaction: Faction? = null,
    initialSlots: List<BuildingSlot> = emptyList(),
    // [V23-02] Длительность подлёта задаётся до первого кадра.
    approachDurationMs: Long = APPROACH_DURATION_MS,
    private val planetId: String = "",
) : android.opengl.GLSurfaceView.Renderer {

    private val meshCache = MeshCache(meshProvider)
    private val materialProvider = DefaultMaterialProvider()
    private val planetTextures = PlanetTextureCatalog.forPlanet(biome, ownerId, capitalFaction, planetId)

    private var planetProgram: GlProgram? = null
    private var cloudProgram: GlProgram? = null
    private var atmosphereProgram: GlProgram? = null
    private var starfieldProgram: GlProgram? = null
    private var shipProgram: GlProgram? = null
    private var lastGlRecreateMs: Long = 0L

    private val planetMaterial = materialProvider.planet(biome)

    // Touch-driven state. Written from the UI thread, read from the GL thread.
    @Volatile var yaw: Float = 0f
    // Фиксированная ось вращения планеты (≈20°): не меняется касанием/орбитой.
    @Volatile var pitch: Float = 0.35f
    @Volatile var yawVel: Float = 0f
    /** Дистанция камеры до планеты: zум меняет её, а не масштаб модели. */
    @Volatile var cameraDistance: Float = DEFAULT_CAMERA_DISTANCE
    @Volatile var slots: List<BuildingSlot> = initialSlots
    @Volatile var isReleased: Boolean = false

    /**
     * [V24-01] Обратный вызов первого реального кадра. `VoidAlliancesApp` держит
     * живую 3D-сцену системы под Split-экраном, пока планета не отрисовалась,
     * поэтому перехода СИСТЕМА ↔ БАЗА нет пустого кадра.
     */
    @Volatile var onFirstFrameRendered: (() -> Unit)? = null
    @Volatile var firstFrameRendered: Boolean = false
        private set

    // [V20-07] Окно подлёта камеры (мс, uptimeMillis). 0 = анимации нет.
    @Volatile private var approachStartMs: Long = 0L
    @Volatile private var approachEndMs: Long = 0L

    // [V23-02] Подлёт стартует сразу при создании рендерера: первый кадр
    // уже рисуется со стартовой дистанции, а не прыгает на 4.2.
    init {
        beginApproach(approachDurationMs)
    }

    private var width: Int = 1
    private var height: Int = 1

    private val viewMatrix = FloatArray(16)
    private val projMatrix = FloatArray(16)
    private val vpMatrix = FloatArray(16)
    private val modelMatrix = FloatArray(16)
    private val tmp = FloatArray(4)
    // [V24-02] Переиспользуемые матрицы: кадр базы не создаёт FloatArray на слот/атмосферу.
    private val atmosphereModel = FloatArray(16)
    private val atmosphereMvp = FloatArray(16)
    private val planetMvp = FloatArray(16)
    private val viewportBuf = IntArray(4)

    private var starfieldMesh: GpuMesh? = null

    /**
     * Ручное вращение сферы на экране `БАЗА`.
     *
     * [V27-08] Вращение строго вокруг оси вращения планеты: горизонтальный свайп
     * (`dx`) меняет только `yaw`. Вертикальное движение (`dy`) намеренно
     * игнорируется, а `pitch` зафиксирован на лёгком осевом наклоне `0.35f` и
     * переустанавливается каждый кадр, поэтому планету нельзя перевернуть вверх
     * ногами или закрутить хаотично. Автоматическое медленное вращение по оси
     * (`+0.0008f` за кадр) сохранено.
     */
    fun applyDrag(dx: Float, dy: Float) {
        val s = 0.0025f
        val next = yaw + dx * s
        yaw = if (next.isFinite()) next else yaw
        // Положение планеты — прямой результат пальца: после отпускания ничего
        // не «доигрывается» и не откатывается назад.
        yawVel = 0f
    }

    /** Без инерции: планета останавливается точно в оставленном положении. */
    fun fling(vx: Float, vy: Float) {
        yawVel = 0f
    }

    /** Мгновенно останавливает вращение (например, после pinch/зума или смены планеты). */
    fun stopMomentum() {
        yawVel = 0f
    }

    /** Зум базы: меняет только дистанцию камеры, поворот планеты не трогает. */
    fun applyZoom(scaleFactor: Float) {
        // [V20-07] Ручной зум прерывает подлёт: игрок всегда главнее анимации.
        approachStartMs = 0L
        approachEndMs = 0L
        cameraDistance = (cameraDistance / scaleFactor).coerceIn(2.8f, 7.0f)
    }

    /**
     * [V20-07] Плавный подлёт камеры к поверхности при входе на Split-экран
     * колонии: дистанция сокращается от [APPROACH_START_DISTANCE] до
     * [DEFAULT_CAMERA_DISTANCE] по кривой `cubicOut` за [durationMs].
     * Пока анимация идёт, [isAnimating] держит цикл отрисовки на 60 FPS.
     */
    fun beginApproach(durationMs: Long = APPROACH_DURATION_MS) {
        val startedAt = android.os.SystemClock.uptimeMillis()
        approachStartMs = startedAt
        approachEndMs = startedAt + durationMs.coerceAtLeast(1L)
        cameraDistance = APPROACH_START_DISTANCE
    }

    /** `true`, пока идёт подлёт камеры (переходный кадр требует 60 FPS). */
    fun isAnimating(nowMs: Long = android.os.SystemClock.uptimeMillis()): Boolean =
        approachEndMs > 0L && nowMs < approachEndMs

    override fun onSurfaceCreated(gl: javax.microedition.khronos.opengles.GL10?, config: javax.microedition.khronos.egl.EGLConfig?) {
        GLES30.glClearColor(0f, 0f, 0f, 0f)
        GLES30.glEnable(GLES30.GL_DEPTH_TEST)
        GLES30.glDepthFunc(GLES30.GL_LEQUAL)
        GLES30.glDisable(GLES30.GL_CULL_FACE)
        GLES30.glEnable(GLES30.GL_BLEND)
        GLES30.glBlendFunc(GLES30.GL_SRC_ALPHA, GLES30.GL_ONE_MINUS_SRC_ALPHA)

        isReleased = false
        meshCache.clear()
        textureProvider.clear()
        planetProgram = GlProgram(Shaders.PLANET_VERT, Shaders.PLANET_FRAG)
        cloudProgram = GlProgram(Shaders.CLOUD_VERT, Shaders.CLOUD_FRAG)
        atmosphereProgram = GlProgram(Shaders.ATMOSPHERE_VERT, Shaders.ATMOSPHERE_FRAG)
        starfieldProgram = GlProgram(Shaders.STARFIELD_VERT, Shaders.STARFIELD_FRAG)
        shipProgram = GlProgram(Shaders.SHIP_VERT, Shaders.SHIP_FRAG)

        // Preload planet/turret geometry from AssetDataCache (ПВО — планетарная постройка без орбитальной 3D-станции).
        meshCache.get(MeshKeys.PLANET)
        meshCache.get(MeshKeys.OCTAHEDRON)

        // Starfield point cloud.
        val rng = java.util.Random(42)
        val count = 220
        val positions = FloatArray(count * 3)
        val normals = FloatArray(count * 3)
        val uvs = FloatArray(count * 2)
        for (i in 0 until count) {
            positions[i * 3] = rng.nextFloat() * 2f - 1f
            positions[i * 3 + 1] = rng.nextFloat() * 2f - 1f
            positions[i * 3 + 2] = 0f
            val size = 1f + rng.nextFloat() * 3.2f
            normals[i * 3] = size
            normals[i * 3 + 1] = 0f
            normals[i * 3 + 2] = 0f
            uvs[i * 2] = rng.nextFloat()
            uvs[i * 2 + 1] = 0f
        }
        starfieldMesh = meshCache.put("starfield", MeshData(positions, normals, uvs, IntArray(0)))
    }

    override fun onSurfaceChanged(gl: javax.microedition.khronos.opengles.GL10?, w: Int, h: Int) {
        isReleased = false
        width = w
        height = h
        GLES30.glViewport(0, 0, w, h)
        Matrix.perspectiveM(projMatrix, 0, 45f, w.toFloat() / h.toFloat(), 0.1f, 100f)
        Matrix.setLookAtM(viewMatrix, 0, 0f, 0f, cameraDistance, 0f, -0.15f, 0f, 0f, 1f, 0f)
        Matrix.multiplyMM(vpMatrix, 0, projMatrix, 0, viewMatrix, 0)
    }

    override fun onDrawFrame(gl: javax.microedition.khronos.opengles.GL10?) {
        if (isReleased) {
            // A stale release flag must never permanently blank the surface.
            isReleased = false
        }
        // Восстанавливаем GL-состояние при необходимости, но не каждый кадр.
        if (planetProgram == null || atmosphereProgram == null || starfieldProgram == null || shipProgram == null) {
            val now = System.currentTimeMillis()
            if (now - lastGlRecreateMs > 500L) {
                lastGlRecreateMs = now
                try {
                    onSurfaceCreated(gl, null)
                } catch (t: Throwable) {
                    DevLog.error("PlanetRenderer", "GL recreate failed: ${t.message}")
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

        val planetProg = planetProgram ?: return
        val atmosphereProg = atmosphereProgram ?: return
        val starfieldProg = starfieldProgram ?: return

        GLES30.glClear(GLES30.GL_COLOR_BUFFER_BIT or GLES30.GL_DEPTH_BUFFER_BIT)

        // [V20-07] Подлёт камеры: дистанция идёт от обзора к поверхности
        // по `cubicOut`. Завершение фиксируется точно на базовой дистанции,
        // поэтому после анимации шар не «доигрывает» рывком.
        if (approachEndMs > 0L) {
            val nowUptime = android.os.SystemClock.uptimeMillis()
            if (nowUptime < approachEndMs) {
                val raw = ((nowUptime - approachStartMs).toFloat() /
                    (approachEndMs - approachStartMs).toFloat()).coerceIn(0f, 1f)
                val inv = 1f - raw
                val eased = 1f - inv * inv * inv
                cameraDistance = APPROACH_START_DISTANCE +
                    (DEFAULT_CAMERA_DISTANCE - APPROACH_START_DISTANCE) * eased
            } else {
                cameraDistance = DEFAULT_CAMERA_DISTANCE
                approachStartMs = 0L
                approachEndMs = 0L
            }
        }

        // Плавное медленное вращение планеты вокруг своей оси (BASE).
        // Ось наклона (`pitch`) фиксирована: вертикальный свайп её не меняет.
        val nextYaw = yaw + yawVel + 0.0008f
        yaw = if (nextYaw.isFinite()) nextYaw else 0f
        pitch = 0.35f
        yawVel = if (kotlin.math.abs(yawVel) < 1e-5f) 0f else yawVel * 0.90f

        // Зум меняет дистанцию, поэтому матрица вида пересчитывается каждый кадр:
        // слоты и оверлей остаются привязанными к шару.
        Matrix.setLookAtM(viewMatrix, 0, 0f, 0f, cameraDistance, 0f, -0.15f, 0f, 0f, 1f, 0f)
        Matrix.multiplyMM(vpMatrix, 0, projMatrix, 0, viewMatrix, 0)

        // Starfield (additive, behind everything).
        GLES30.glDisable(GLES30.GL_DEPTH_TEST)
        GLES30.glBlendFunc(GLES30.GL_SRC_ALPHA, GLES30.GL_ONE)
        starfieldProg.use()
        starfieldProg.setFloat("uTime", (System.currentTimeMillis() % 100000) / 1000f)
        starfieldProg.setFloat("uScale", height / 180f)
        starfieldMesh?.drawPoints()
        GLES30.glEnable(GLES30.GL_DEPTH_TEST)
        GLES30.glBlendFunc(GLES30.GL_SRC_ALPHA, GLES30.GL_ONE_MINUS_SRC_ALPHA)

        // Planet: T(0, -0.15, 0) * Ry(yaw) * Rx(pitch) * S(1.15) matches slot projection math.
        GLES30.glEnable(GLES30.GL_DEPTH_TEST)
        GLES30.glDepthFunc(GLES30.GL_LEQUAL)
        GLES30.glDepthMask(true)
        GLES30.glDisable(GLES30.GL_CULL_FACE)
        Matrix.setIdentityM(modelMatrix, 0)
        Matrix.translateM(modelMatrix, 0, 0f, -0.15f, 0f)
        Matrix.rotateM(modelMatrix, 0, Math.toDegrees(yaw.toDouble()).toFloat(), 0f, 1f, 0f)
        Matrix.rotateM(modelMatrix, 0, Math.toDegrees(pitch.toDouble()).toFloat(), 1f, 0f, 0f)
        Matrix.scaleM(modelMatrix, 0, 1.15f, 1.15f, 1.15f)

        Matrix.multiplyMM(planetMvp, 0, vpMatrix, 0, modelMatrix, 0)

        GLES30.glDisable(GLES30.GL_BLEND)
        planetProg.use()
        planetProg.setMat4("uMvp", planetMvp)
        planetProg.setMat4("uModel", modelMatrix)
        planetProg.setInt("uBiome", SceneLayout.biomeIndex(biome))
        planetProg.setFloat("uTime", (System.currentTimeMillis() % 100000) / 1000f)
        planetProg.setFloat("uSeed", planetMaterial.seed)
        // Live light direction from settings (preset).
        val ld = PlanetLightSettings.lightDir()
        planetProg.setVec3("uLightDir", ld[0], ld[1], ld[2])
        planetProg.setVec3("uCameraPos", 0f, 0f, cameraDistance)
        planetProg.setVec3("uAtmosphere", planetMaterial.atmosphere.r, planetMaterial.atmosphere.g, planetMaterial.atmosphere.b)
        bindPlanetTextures(planetProg)
        meshCache.get(MeshKeys.PLANET).draw()

        // Drifting 3D cloud shell over planet surface.
        val cloudTex = planetTextures.cloudMap?.let(textureProvider::texture)
        val cProg = cloudProgram
        if (cloudTex != null && cProg != null) {
            GLES30.glEnable(GLES30.GL_BLEND)
            GLES30.glEnable(GLES30.GL_CULL_FACE)
            GLES30.glCullFace(GLES30.GL_BACK)
            GLES30.glDepthMask(false)
            GLES30.glBlendFunc(GLES30.GL_SRC_ALPHA, GLES30.GL_ONE_MINUS_SRC_ALPHA)
            System.arraycopy(modelMatrix, 0, atmosphereModel, 0, 16)
            Matrix.scaleM(atmosphereModel, 0, 1.016f, 1.016f, 1.016f)
            val driftDeg = ((System.currentTimeMillis() % 240_000L) / 240_000f) * 360f
            Matrix.rotateM(atmosphereModel, 0, driftDeg, 0f, 1f, 0f)
            Matrix.multiplyMM(atmosphereMvp, 0, vpMatrix, 0, atmosphereModel, 0)
            cProg.use()
            cProg.setMat4("uMvp", atmosphereMvp)
            cProg.setMat4("uModel", atmosphereModel)
            cProg.setVec3("uLightDir", ld[0], ld[1], ld[2])
            cProg.setFloat("uOpacity", 0.78f)
            cProg.setInt("uCloudMap", 0)
            cloudTex.bind(0)
            meshCache.get(MeshKeys.PLANET).draw()
            GLES30.glDepthMask(true)
            GLES30.glDisable(GLES30.GL_CULL_FACE)
        }

        // Atmosphere halo: cull front faces so only the limb glows.
        GLES30.glEnable(GLES30.GL_BLEND)
        GLES30.glCullFace(GLES30.GL_FRONT)
        GLES30.glDepthMask(false)
        GLES30.glBlendFunc(GLES30.GL_SRC_ALPHA, GLES30.GL_ONE)
        System.arraycopy(modelMatrix, 0, atmosphereModel, 0, 16)
        Matrix.scaleM(atmosphereModel, 0, 1.06f, 1.06f, 1.06f)
        Matrix.multiplyMM(atmosphereMvp, 0, vpMatrix, 0, atmosphereModel, 0)
        atmosphereProg.use()
        atmosphereProg.setMat4("uMvp", atmosphereMvp)
        atmosphereProg.setMat4("uModel", atmosphereModel)
        atmosphereProg.setVec3("uColor", planetMaterial.atmosphere.r, planetMaterial.atmosphere.g, planetMaterial.atmosphere.b)
        atmosphereProg.setVec3("uCameraPos", 0f, 0f, cameraDistance)
        atmosphereProg.setFloat("uIntensity", 0.9f)
        meshCache.get(MeshKeys.PLANET).draw()
        GLES30.glDepthMask(true)
        GLES30.glBlendFunc(GLES30.GL_SRC_ALPHA, GLES30.GL_ONE_MINUS_SRC_ALPHA)
        GLES30.glDisable(GLES30.GL_CULL_FACE)

        shipProgram?.let { drawSurfaceBuildings(it, modelMatrix) }

        val currentSlots = slots
        val center = floatArrayOf(0f, -0.15f, 0f)

        // Орбитальная 3D-станция убрана: ПВО — планетарная постройка в слоте.
        // Якорь его выноски берётся на поверхности шара, как у остальных слотов,
        // а не в пустом космосе на геостационарной орбите.
        // Publish slot positions for the Compose overlay.
        projection?.begin()
        val slotLoopCount = currentSlots.size.coerceAtLeast(SceneLayout.slotFractions.size)
        for (i in 0 until slotLoopCount) {
            val slot = currentSlots.getOrNull(i)
            val dir = if (slot?.isOrbitalSlot == true) GEOSTATIONARY_LOCAL_DIR else SceneLayout.slotDirection(i)
            // Compute world surface point directly from modelMatrix so callouts match 3D buildings 1:1.
            tmp[0] = dir[0]; tmp[1] = dir[1]; tmp[2] = dir[2]; tmp[3] = 1f
            Matrix.multiplyMV(tmp, 0, modelMatrix, 0, tmp, 0)
            val wx = tmp[0]
            val wy = tmp[1]
            val wz = tmp[2]
            val nx = wx - center[0]
            val ny = wy - center[1]
            val nz = wz - center[2]
            val nLen = sqrt(nx * nx + ny * ny + nz * nz).coerceAtLeast(1e-4f)
            tmp[0] = wx; tmp[1] = wy; tmp[2] = wz; tmp[3] = 1f
            Matrix.multiplyMV(tmp, 0, vpMatrix, 0, tmp, 0)
            val wClip = tmp[3]
            val ndcX = if (wClip != 0f) tmp[0] / wClip else 0f
            val ndcY = if (wClip != 0f) tmp[1] / wClip else 0f
            val ndcZ = if (wClip != 0f) tmp[2] / wClip else 0f
            val sx = (ndcX * 0.5f + 0.5f) * width
            val sy = (1f - (ndcY * 0.5f + 0.5f)) * height
            val viewDirX = 0f - wx
            val viewDirY = 0f - wy
            val viewDirZ = cameraDistance - wz
            val viewLen = sqrt(viewDirX * viewDirX + viewDirY * viewDirY + viewDirZ * viewDirZ).coerceAtLeast(1e-4f)
            val normalDotView = ((nx / nLen) * viewDirX + (ny / nLen) * viewDirY + (nz / nLen) * viewDirZ) / viewLen
            val inBounds = sx in 12f..(width - 12f).coerceAtLeast(12f) && sy in 12f..(height - 12f).coerceAtLeast(12f)
            val visible = wClip > 0f && ndcZ in -1f..1f && inBounds && normalDotView > 0.28f
            projection?.publish(i, sx, sy, visible)
        }
        projection?.commit()
        if (!firstFrameRendered) {
            firstFrameRendered = true
            val callback = onFirstFrameRendered
            onFirstFrameRendered = null
            runCatching { callback?.invoke() }
        }
    }

    /** Binds the albedo/normal/mask maps for this planet and toggles the shader texture path. */
    private fun bindPlanetTextures(program: GlProgram) {
        val dayMap = textureProvider.texture(planetTextures.dayMap)
        val normalMap = planetTextures.normalMap?.let(textureProvider::texture)
        val maskMap = planetTextures.maskMap?.let(textureProvider::texture)
        program.setInt("uHasTexture", if (dayMap != null) 1 else 0)
        program.setInt("uHasNormal", if (normalMap != null) 1 else 0)
        program.setInt("uHasMask", if (maskMap != null) 1 else 0)
        program.setInt("uIsColonized", if (planetTextures.isColonized) 1 else 0)
        program.setFloat("uNormalStrength", planetTextures.normalStrength)
        program.setVec3(
            "uColonyLightColor",
            planetTextures.colonyLightColor.first,
            planetTextures.colonyLightColor.second,
            planetTextures.colonyLightColor.third,
        )
        program.setVec3(
            "uNaturalGlowColor",
            planetTextures.naturalGlowColor.first,
            planetTextures.naturalGlowColor.second,
            planetTextures.naturalGlowColor.third,
        )
        program.setFloat("uEmissiveStrength", planetTextures.emissiveStrength * PlanetLightSettings.emissive)
        if (dayMap != null) {
            program.setInt("uDayMap", 0)
            dayMap.bind(0)
        }
        if (normalMap != null) {
            program.setInt("uNormalMap", 1)
            normalMap.bind(1)
        }
        if (maskMap != null) {
            program.setInt("uMaskMap", 2)
            maskMap.bind(2)
        }
    }

    private fun drawGeostationaryDefense(
        orbitalRadius: Float,
        slot: BuildingSlot,
    ) {
        val rotPlanet = FloatArray(16)
        Matrix.setIdentityM(rotPlanet, 0)
        Matrix.translateM(rotPlanet, 0, 0f, -0.15f, 0f)
        Matrix.rotateM(rotPlanet, 0, Math.toDegrees(yaw.toDouble()).toFloat(), 0f, 1f, 0f)
        Matrix.rotateM(rotPlanet, 0, Math.toDegrees(pitch.toDouble()).toFloat(), 1f, 0f, 0f)

        // Кольцо вокруг планеты убрано: оно рисовалось в нижней половине экрана
        // и перехватывало касания по зданиям/функциям.
        val sp = shipProgram ?: return
        sp.use()
        sp.setVec3("uAccent", accent.r, accent.g, accent.b)
        sp.setVec3("uLightDir", 0.55f, 0.72f, 0.42f)
        sp.setVec3("uCameraPos", 0f, 0f, cameraDistance)

        if (slot.level < OrbitalDefenseNetwork.MIN_LEVEL && !slot.isUpgrading) {
            // Слот ещё не построен: маленький маркер на месте будущей сети.
            val oModel = rotPlanet.copyOf()
            val geoDir = GEOSTATIONARY_LOCAL_DIR
            Matrix.translateM(oModel, 0, geoDir[0] * orbitalRadius, geoDir[1] * orbitalRadius, geoDir[2] * orbitalRadius)
            Matrix.scaleM(oModel, 0, 0.09f, 0.09f, 0.09f)
            val oMvp = FloatArray(16)
            Matrix.multiplyMM(oMvp, 0, vpMatrix, 0, oModel, 0)
            sp.setMat4("uMvp", oMvp)
            sp.setMat4("uModel", oModel)
            sp.setInt("uHasTexture", 0)
            sp.setVec3("uColor", accent.r, accent.g, accent.b)
            sp.setFloat("uGlow", 0.4f)
            sp.setFloat("uEmissive", 0.35f)
            meshCache.get(MeshKeys.OCTAHEDRON).draw()
            return
        }

        // Сеть компактных платформ: уровень добавляет батареи по контуру,
        // а не раздувает одну модель. Размер платформы фиксирован.
        val level = slot.level.coerceAtLeast(OrbitalDefenseNetwork.MIN_LEVEL)
        val platforms = OrbitalDefenseNetwork.platforms(level, orbitalRadius)
        val asset = ShipAssetCatalog.forCombatant(faction, CombatantType.ORBITAL_DEFENSE)
        val meshKey = asset?.key ?: ShipAssetCatalog.proceduralKey(CombatantType.ORBITAL_DEFENSE)
        val diffuseMap = asset?.diffusePath?.let(textureProvider::texture)
        val emissiveMap = asset?.emissivePath?.let(textureProvider::texture)
        sp.setVec3("uColor", 0.55f, 0.70f, 0.85f)
        sp.setFloat("uGlow", if (slot.isUpgrading) 0.55f else 0.25f)
        sp.setFloat("uEmissive", if (slot.isUpgrading) 0.30f else 0.14f)
        sp.setInt("uHasTexture", if (diffuseMap != null) 1 else 0)
        if (diffuseMap != null) {
            sp.setInt("uDiffuse", 0)
            sp.setInt("uEmissiveMap", 1)
            sp.setFloat("uEmissiveBoost", 1.5f)
            diffuseMap.bind(0)
            (emissiveMap ?: GpuTexture.NONE).bind(1)
        }
        val platformScale = 0.17f
        platforms.forEach { platform ->
            val oModel = rotPlanet.copyOf()
            Matrix.translateM(oModel, 0, platform.x, platform.y, platform.z)
            // Батарея смотрит наружу от контура, а не в центр планеты.
            Matrix.rotateM(
                oModel,
                0,
                Math.toDegrees(atan2(-platform.z.toDouble(), platform.x.toDouble())).toFloat(),
                0f, 1f, 0f,
            )
            Matrix.scaleM(oModel, 0, platformScale, platformScale, platformScale)
            val oMvp = FloatArray(16)
            Matrix.multiplyMM(oMvp, 0, vpMatrix, 0, oModel, 0)
            sp.setMat4("uMvp", oMvp)
            sp.setMat4("uModel", oModel)
            meshCache.get(meshKey).draw()
        }
    }

    private fun drawSurfaceBuildings(shipProg: GlProgram, planetModel: FloatArray) {
        val currentSlots = slots
        if (currentSlots.isEmpty()) return
        val count = currentSlots.size
        shipProg.use()
        shipProg.setInt("uHasTexture", 0)
        shipProg.setVec3("uAccent", accent.r, accent.g, accent.b)
        shipProg.setVec3("uLightDir", 0.55f, 0.72f, 0.42f)
        shipProg.setVec3("uCameraPos", 0f, 0f, cameraDistance)

        val bModel = FloatArray(16)
        val bMvp = FloatArray(16)
        for (i in 0 until count) {
            val slot = currentSlots[i]
            val type = slot.type ?: continue
            if (slot.level <= 0 && !slot.isUpgrading) continue

            // [V11-11] ПВО стоит на поверхности: тот же якорь, что у его выноски
            // (GEOSTATIONARY_LOCAL_DIR), а не пустой космос на орбите.
            val dir = if (slot.isOrbitalSlot) GEOSTATIONARY_LOCAL_DIR else SceneLayout.slotDirection(i)
            System.arraycopy(planetModel, 0, bModel, 0, 16)
            // Embed base slightly (0.985) into the unit sphere so structures never hover.
            Matrix.translateM(bModel, 0, dir[0] * 0.985f, dir[1] * 0.985f, dir[2] * 0.985f)
            val dx = dir[0]
            val dy = dir[1]
            val dz = dir[2]
            val lenXz = sqrt(dx * dx + dz * dz)
            if (lenXz > 1e-4f) {
                val angleDeg = Math.toDegrees(atan2(lenXz.toDouble(), dy.toDouble())).toFloat()
                Matrix.rotateM(bModel, 0, angleDeg, dz, 0f, -dx)
            } else if (dy < 0f) {
                Matrix.rotateM(bModel, 0, 180f, 1f, 0f, 0f)
            }

            val levelScale = 0.08f + (slot.level.coerceIn(1, 10) - 1) * 0.005f
            Matrix.scaleM(bModel, 0, levelScale, levelScale, levelScale)
            Matrix.multiplyMM(bMvp, 0, vpMatrix, 0, bModel, 0)

            val meshKey = when {
                slot.isOrbitalSlot -> MeshKeys.TURRET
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
            val (cr, cg, cb) = when (meshKey) {
                MeshKeys.TURRET -> Triple(0.66f, 0.74f, 0.86f)
                MeshKeys.BUILDING_HQ -> Triple(0.62f, 0.72f, 0.85f)
                MeshKeys.BUILDING_MINE -> Triple(0.74f, 0.58f, 0.40f)
                MeshKeys.BUILDING_YARD -> Triple(0.56f, 0.66f, 0.76f)
                else -> Triple(0.46f, 0.70f, 0.84f)
            }
            shipProg.setMat4("uMvp", bMvp)
            shipProg.setMat4("uModel", bModel)
            shipProg.setVec3("uColor", cr, cg, cb)
            shipProg.setFloat("uGlow", if (slot.isUpgrading) 0.55f else 0.25f)
            shipProg.setFloat("uEmissive", if (slot.isUpgrading) 0.25f else 0.12f)
            meshCache.get(meshKey).draw()
        }
    }

    fun release() {
        if (isReleased) return
        isReleased = true
        firstFrameRendered = false
        onFirstFrameRendered = null
        meshCache.release()
        textureProvider.release()
        starfieldMesh = null
        planetProgram?.delete(); planetProgram = null
        cloudProgram?.delete(); cloudProgram = null
        atmosphereProgram?.delete(); atmosphereProgram = null
        starfieldProgram?.delete(); starfieldProgram = null
        shipProgram?.delete(); shipProgram = null
    }

    companion object {
        /** [V20-07] Спокойная дистанция камеры на Split-экране колонии. */
        private const val DEFAULT_CAMERA_DISTANCE = 4.2f

        /** [V20-07] Старт подлёта: планета мелкая, как в обзоре системы. */
        private const val APPROACH_START_DISTANCE = 6.8f

        /** [V20-07] Длительность подлёта, мс (в пределах 0.55–0.70 с). */
        private const val APPROACH_DURATION_MS = 620L

        private const val GEOSTATIONARY_ORBIT_RADIUS = 1.78f
        private val GEOSTATIONARY_LOCAL_DIR = run {
            val x = 0.84f; val y = 0.34f; val z = 0.42f
            val len = sqrt(x * x + y * y + z * z)
            floatArrayOf(x / len, y / len, z / len)
        }
    }
}
