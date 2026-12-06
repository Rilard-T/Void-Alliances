package com.voidalliances.app.render

import android.opengl.GLES30
import android.opengl.Matrix
import com.voidalliances.core.combat.CombatantType
import com.voidalliances.core.model.Biome
import com.voidalliances.core.model.Faction
import com.voidalliances.core.model.FleetMission
import com.voidalliances.core.model.MissionStatus
import com.voidalliances.core.model.OrbitalMotion
import com.voidalliances.core.model.MissionType
import com.voidalliances.core.model.Planet
import com.voidalliances.core.model.ShipClass
import com.voidalliances.core.model.SpaceAnomaly
import com.voidalliances.app.debug.DevLog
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
 * Mutable snapshot of the system scene. Updated by Compose on every state tick;
 * the GL thread reads the volatile fields without locking.
 */
class StarSystemScene {
    @Volatile var planets: List<Planet> = emptyList()
    @Volatile var anomalies: List<SpaceAnomaly> = emptyList()
    @Volatile var missions: List<FleetMission> = emptyList()
    // Игровое время для движения флотов, аномалий и осевого вращения (мс).
    // Планеты на орбитах системы остаются на статичных углах.
    @Volatile var simTimeMs: Long = System.currentTimeMillis()
    /** Множитель игрового времени на момент [simTimeMs]. */
    @Volatile var timeScale: Double = 1.0
    /** Реальные часы (elapsedRealtime) в момент снимка [simTimeMs]. */
    @Volatile var snapshotRealtimeMs: Long = android.os.SystemClock.elapsedRealtime()
    /** Межсистемные флоты: missionId -> участок пути в этой системе. */
    @Volatile var crossSystemLegs: Map<String, CrossSystemLeg> = emptyMap()
    /** Угол основного маяка варп-выхода на границе системы (к ближайшей системе). */
    @Volatile var primaryWarpExitAngleRad: Float? = null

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
    private val accent: Rgba,
    private val projection: ScreenProjection?,
    private val scene: StarSystemScene,
    meshProvider: MeshProvider = ProceduralMeshProvider(),
    private val textureProvider: TextureProvider = NoTextureProvider,
    private val playerFaction: Faction = Faction.AEGIS,
) : android.opengl.GLSurfaceView.Renderer {

    private val meshCache = MeshCache(meshProvider)
    private val materialProvider = DefaultMaterialProvider()

    private class Programs {
        val star = GlProgram(Shaders.STAR_VERT, Shaders.STAR_FRAG)
        val planet = GlProgram(Shaders.PLANET_VERT, Shaders.PLANET_FRAG)
        val atmosphere = GlProgram(Shaders.ATMOSPHERE_VERT, Shaders.ATMOSPHERE_FRAG)
        val ring = GlProgram(Shaders.RING_VERT, Shaders.RING_FRAG)
        val glow = GlProgram(Shaders.GLOW_VERT, Shaders.GLOW_FRAG)
        val beam = GlProgram(Shaders.BEAM_VERT, Shaders.BEAM_FRAG)
        val ship = GlProgram(Shaders.SHIP_VERT, Shaders.SHIP_FRAG)

        fun release() {
            star.delete()
            planet.delete()
            atmosphere.delete()
            ring.delete()
            glow.delete()
            beam.delete()
            ship.delete()
        }
    }

    private var programs: Programs? = null
    private var lastGlRecreateMs: Long = 0L

    // Camera (spherical orbit around the star).
    @Volatile var yaw: Float = 0.35f
    @Volatile var pitch: Float = 0.55f
    @Volatile var distance: Float = 12.0f
    @Volatile var desiredDistance: Float = 12.0f
    @Volatile private var preFocusDistance: Float? = null
    @Volatile var yawVel: Float = 0f
    @Volatile var pitchVel: Float = 0f
    @Volatile var focusPlanetId: String? = null
    private var camTargetX: Float = 0f
    private var camTargetY: Float = 0f
    private var camTargetZ: Float = 0f
    private var focusBlend: Float = 0f
    private var lastFrameNanos: Long = 0L

    private var width: Int = 1
    private var height: Int = 1
    @Volatile var isReleased: Boolean = false

    private val viewMatrix = FloatArray(16)
    private val projMatrix = FloatArray(16)
    private val vpMatrix = FloatArray(16)
    private val modelMatrix = FloatArray(16)
    private val tmp = FloatArray(4)

    fun applyDrag(dx: Float, dy: Float) {
        val s = 0.0022f
        yaw -= dx * s
        pitch = (pitch + dy * s).coerceIn(0.15f, 1.2f)
        // Камера следует за пальцем напрямую: после отпускания она остаётся
        // ровно там, где её оставили, а не продолжает «прокручиваться».
        yawVel = 0f
        pitchVel = 0f
    }

    fun fling(vx: Float, vy: Float) {
        yawVel = 0f
        pitchVel = 0f
    }

    /** Гасит инерцию камеры, чтобы после pinch-жеста вид не уезжал. */
    fun stopMomentum() {
        yawVel = 0f
        pitchVel = 0f
    }

    fun applyZoom(scaleFactor: Float) {
        // Масштаб меняет только желаемую дистанцию; фактическая дистанция
        // догоняет её плавно в onDrawFrame, поэтому после отпускания жеста
        // камера не «откатывается» и не прыгает. Ручной pinch отменяет автооткат.
        preFocusDistance = null
        desiredDistance = (desiredDistance / scaleFactor).coerceIn(MIN_ZOOM_DISTANCE, MAX_ZOOM_DISTANCE)
    }

    /**
     * Плавно фокусирует и приближает камеру к выбранной планете (аналогично
     * Galaxy on Fire: Alliances). При снятии фокуса камера плавно возвращает
     * исходную обзорную дистанцию, если пользователь не менял зум вручную.
     */
    fun setFocus(planetId: String?) {
        val previous = focusPlanetId
        focusPlanetId = planetId
        if (planetId != null) {
            if (previous == null) {
                preFocusDistance = desiredDistance
            }
            desiredDistance = minOf(desiredDistance, FOCUS_ZOOM_DISTANCE)
        } else if (previous != null) {
            preFocusDistance?.let { saved ->
                desiredDistance = saved.coerceIn(MIN_ZOOM_DISTANCE, MAX_ZOOM_DISTANCE)
            }
            preFocusDistance = null
        }
    }

    override fun onSurfaceCreated(gl: javax.microedition.khronos.opengles.GL10?, config: javax.microedition.khronos.egl.EGLConfig?) {
        GLES30.glClearColor(0f, 0f, 0f, 0f)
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
        Matrix.perspectiveM(projMatrix, 0, 45f, w.toFloat() / h.toFloat(), 0.1f, 100f)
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
        val viewport = IntArray(4)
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

        val focusPlanet = focusPlanetId?.let { fid -> scene.planets.firstOrNull { it.id == fid } }
        val focusPos = if (focusPlanet != null) {
            val idx = scene.planets.indexOf(focusPlanet).coerceAtLeast(0)
            planetWorldPos(focusPlanet, idx)
        } else {
            floatArrayOf(0f, 0f, 0f)
        }
        // Фокус ведёт камеру за планетой, свободный обзор остаётся в центре
        // системы. Сглаживание экспоненциальное, поэтому нет «рывков» от кадра к кадру.
        val targetRate = if (focusPlanet != null) 9f else 5f
        val targetK = 1f - kotlin.math.exp(-targetRate * dtSec)
        camTargetX += (focusPos[0] - camTargetX) * targetK
        camTargetY += (focusPos[1] - camTargetY) * targetK
        camTargetZ += (focusPos[2] - camTargetZ) * targetK
        val focusTarget = if (focusPlanet != null) 1f else 0f
        focusBlend += (focusTarget - focusBlend) * targetK
        val zoomK = 1f - kotlin.math.exp(-8f * dtSec)
        distance += (desiredDistance - distance) * zoomK

        yaw += yawVel
        pitch = (pitch + pitchVel).coerceIn(0.15f, 1.2f)
        val yawDamp = kotlin.math.exp(-7f * dtSec)
        val pitchDamp = kotlin.math.exp(-8f * dtSec)
        yawVel = if (kotlin.math.abs(yawVel) < 1e-5f) 0f else yawVel * yawDamp
        pitchVel = if (kotlin.math.abs(pitchVel) < 1e-5f) 0f else pitchVel * pitchDamp

        val cosP = cos(pitch)
        val sinP = sin(pitch)
        val cosY = cos(yaw)
        val sinY = sin(yaw)
        val aspect = width.coerceAtLeast(1).toFloat() / height.coerceAtLeast(1).toFloat()
        val lateralOffset = FOCUS_SCREEN_SHIFT_NDC * distance * TAN_HALF_FOV * aspect * focusBlend
        val lookX = camTargetX + cosY * lateralOffset
        val lookY = camTargetY
        val lookZ = camTargetZ - sinY * lateralOffset
        val eyeX = lookX + sinY * cosP * distance
        val eyeY = lookY + sinP * distance
        val eyeZ = lookZ + cosY * cosP * distance
        Matrix.setLookAtM(viewMatrix, 0, eyeX, eyeY, eyeZ, lookX, lookY, lookZ, 0f, 1f, 0f)
        Matrix.multiplyMM(vpMatrix, 0, projMatrix, 0, viewMatrix, 0)

        val now = nowMs

        // Star.
        Matrix.setIdentityM(modelMatrix, 0)
        Matrix.scaleM(modelMatrix, 0, 0.55f, 0.55f, 0.55f)
        val starMvp = FloatArray(16)
        Matrix.multiplyMM(starMvp, 0, vpMatrix, 0, modelMatrix, 0)
        starProgram.use()
        starProgram.setMat4("uMvp", starMvp)
        starProgram.setMat4("uModel", modelMatrix)
        starProgram.setFloat("uTime", (now % 100000) / 1000f)
        starProgram.setVec3("uCameraPos", eyeX, eyeY, eyeZ)
        meshCache.get(MeshKeys.STAR).draw()

        // Star glow billboard.
        GLES30.glDepthMask(false)
        GLES30.glBlendFunc(GLES30.GL_SRC_ALPHA, GLES30.GL_ONE)
        val starMat = materialProvider.star()
        drawGlowBillboard(
            center = floatArrayOf(0f, 0f, 0f),
            size = starMat.glowSize,
            color = starMat.corona,
            intensity = 1.2f,
            falloff = 2.0f,
            viewProj = vpMatrix,
            eyeX = eyeX, eyeY = eyeY, eyeZ = eyeZ,
        )
        GLES30.glDepthMask(true)
        GLES30.glBlendFunc(GLES30.GL_SRC_ALPHA, GLES30.GL_ONE_MINUS_SRC_ALPHA)

        // Orbit rings + planets.
        val planets = scene.planets
        val anomalies = scene.anomalies.filter { it.isActiveAt(now) }
        val missions = scene.missions

        // Орбитальные линии рисуются ПОСЛЕ планет тонким кольцом без depth-теста:
        // линия проходит ровно через центр планеты и не перекрывается текстурой.
        // Planets: static positions on orbit rings.
        val planetPositions = ArrayList<FloatArray>()
        planets.forEachIndexed { index, planet ->
            val pos = planetWorldPos(planet, index)
            val px = pos[0]
            val py = pos[1]
            val pz = pos[2]
            planetPositions += pos

            // Planet sphere.
            // Fixed axial tilt (15-23 deg) + own spin: orbital motion (px/py/pz
            // above) stays independent from the planet's rotation around its poles.
            val tiltDeg = 15f + ((planet.id.hashCode() and 0x7fffffff) % 9)
            val spinDeg = (simulationSeconds(now) * 4.5 % 360.0).toFloat()
            GLES30.glEnable(GLES30.GL_DEPTH_TEST)
            GLES30.glDepthFunc(GLES30.GL_LEQUAL)
            GLES30.glDepthMask(true)
            GLES30.glDisable(GLES30.GL_BLEND)
            Matrix.setIdentityM(modelMatrix, 0)
            Matrix.translateM(modelMatrix, 0, px, py, pz)
            Matrix.rotateM(modelMatrix, 0, tiltDeg, 1f, 0f, 0f)
            Matrix.rotateM(modelMatrix, 0, spinDeg, 0f, 1f, 0f)
            Matrix.scaleM(modelMatrix, 0, 0.22f, 0.22f, 0.22f)
            val planetMvp = FloatArray(16)
            Matrix.multiplyMM(planetMvp, 0, vpMatrix, 0, modelMatrix, 0)
            planetProgram.use()
            planetProgram.setMat4("uMvp", planetMvp)
            planetProgram.setMat4("uModel", modelMatrix)
            planetProgram.setInt("uBiome", SceneLayout.biomeIndex(planet.biome))
            planetProgram.setFloat("uTime", (now % 100000) / 1000f)
            planetProgram.setFloat("uSeed", (planet.id.hashCode() and 0xffff).toFloat() / 65535f * 10f)
            // Same oblique sun as every other planet sphere.
            planetProgram.setVec3("uLightDir", PlanetLighting.X, PlanetLighting.Y, PlanetLighting.Z)
            planetProgram.setVec3("uCameraPos", eyeX, eyeY, eyeZ)
            planetProgram.setVec3("uAtmosphere", accent.r, accent.g, accent.b)
            val textures = PlanetTextureCatalog.forPlanet(planet)
            val dayMap = textureProvider.texture(textures.dayMap)
            val emissiveMap = textures.emissiveMap?.let(textureProvider::texture)
            planetProgram.setInt("uHasTexture", if (dayMap != null) 1 else 0)
            planetProgram.setInt("uHasEmissive", if (emissiveMap != null) 1 else 0)
            planetProgram.setFloat("uEmissiveStrength", textures.emissiveStrength)
            if (dayMap != null) {
                planetProgram.setInt("uDayMap", 0)
                dayMap.bind(0)
            }
            if (emissiveMap != null) {
                planetProgram.setInt("uEmissiveMap", 1)
                emissiveMap.bind(1)
            }
            meshCache.get(MeshKeys.PLANET).draw()

            // Visible rotation axis (tilted 15-23 deg) so spin reads separately from orbit.
            val tiltRad = Math.toRadians(tiltDeg.toDouble())
            val axisY = kotlin.math.cos(tiltRad).toFloat()
            val axisZ = kotlin.math.sin(tiltRad).toFloat()
            val pole = 0.34f
            val axisStart = floatArrayOf(px, py + axisY * pole, pz + axisZ * pole)
            val axisEnd = floatArrayOf(px, py - axisY * pole, pz - axisZ * pole)
            GLES30.glEnable(GLES30.GL_BLEND)
            GLES30.glBlendFunc(GLES30.GL_SRC_ALPHA, GLES30.GL_ONE)
            drawBeam(axisStart, axisEnd, 0.018f, accent, 0.55f, vpMatrix)
            GLES30.glBlendFunc(GLES30.GL_SRC_ALPHA, GLES30.GL_ONE_MINUS_SRC_ALPHA)

            // Atmosphere halo for owned planets.
            if (planet.ownerId != null) {
                GLES30.glDepthMask(false)
                GLES30.glBlendFunc(GLES30.GL_SRC_ALPHA, GLES30.GL_ONE)
                val atmModel = modelMatrix.copyOf()
                Matrix.scaleM(atmModel, 0, 1.08f, 1.08f, 1.08f)
                val atmMvp = FloatArray(16)
                Matrix.multiplyMM(atmMvp, 0, vpMatrix, 0, atmModel, 0)
                atmosphereProgram.use()
                atmosphereProgram.setMat4("uMvp", atmMvp)
                atmosphereProgram.setMat4("uModel", atmModel)
                atmosphereProgram.setVec3("uColor", accent.r, accent.g, accent.b)
                atmosphereProgram.setVec3("uCameraPos", eyeX, eyeY, eyeZ)
                atmosphereProgram.setFloat("uIntensity", 0.5f)
                meshCache.get(MeshKeys.PLANET).draw()
                GLES30.glDepthMask(true)
                GLES30.glBlendFunc(GLES30.GL_SRC_ALPHA, GLES30.GL_ONE_MINUS_SRC_ALPHA)
            }
        }

        // --- Орбитальные линии: тонкие, ровно по центру планеты -------------
        // Толстый тор (0.72..1.0 радиуса) накрывал диск планеты. Теперь это
        // узкое кольцо, которое рисуется поверх сцены и проходит через центр.
        planets.forEach { planet ->
            drawOrbitRing(OrbitalMotion.radius(planet.orbit))
        }
        // Тонкий пунктирный периметр границы системы для варп-переходов.
        drawOrbitRing(SYSTEM_EDGE_RADIUS, alpha = 0.16f, dash = 36f)

        // Anomalies: static octahedron markers with glow (no orbital rotation).
        anomalies.forEachIndexed { index, anomaly ->
            if (!anomaly.isActiveAt(now)) return@forEachIndexed
            val pos = anomalyWorldPos(anomaly, index)
            val ax = pos[0]
            val ay = pos[1]
            val az = pos[2]
            Matrix.setIdentityM(modelMatrix, 0)
            Matrix.translateM(modelMatrix, 0, ax, ay, az)
            Matrix.scaleM(modelMatrix, 0, 0.16f, 0.16f, 0.16f)
            val amvp = FloatArray(16)
            Matrix.multiplyMM(amvp, 0, vpMatrix, 0, modelMatrix, 0)
            shipProgram.use()
            shipProgram.setMat4("uMvp", amvp)
            shipProgram.setMat4("uModel", modelMatrix)
            shipProgram.setInt("uHasTexture", 0)
            shipProgram.setVec3("uColor", 1f, 0.78f, 0.28f)
            shipProgram.setVec3("uAccent", 1f, 0.55f, 0.12f)
            shipProgram.setVec3("uLightDir", 0.5f, 0.7f, 0.4f)
            shipProgram.setVec3("uCameraPos", eyeX, eyeY, eyeZ)
            shipProgram.setFloat("uGlow", 0.35f)
            shipProgram.setFloat("uEmissive", 0.4f)
            meshCache.get(MeshKeys.OCTAHEDRON).draw()

            GLES30.glDepthMask(false)
            GLES30.glBlendFunc(GLES30.GL_SRC_ALPHA, GLES30.GL_ONE)
            drawGlowBillboard(
                center = floatArrayOf(ax, ay, az),
                size = 0.55f,
                color = Rgba(1f, 0.72f, 0.22f),
                intensity = 0.9f,
                falloff = 2.6f,
                viewProj = vpMatrix,
                eyeX = eyeX, eyeY = eyeY, eyeZ = eyeZ,
            )
            GLES30.glDepthMask(true)
            GLES30.glBlendFunc(GLES30.GL_SRC_ALPHA, GLES30.GL_ONE_MINUS_SRC_ALPHA)
        }

        // Fleet arcs (dashed trajectory + moving fleet marker + screen projection for timer badge).
        val missionMarkers = arrayOfNulls<FloatArray>(missions.size)
        val drawnBeaconAngles = ArrayList<Float>()
        GLES30.glDisable(GLES30.GL_DEPTH_TEST)
        missions.forEachIndexed { missionIdx, mission ->
            val isReturning = mission.status.name == "RETURNING"
            val origin = planets.firstOrNull { it.id == mission.originPlanetId }
            val targetPlanet = mission.targetPlanetId?.let { tid -> planets.firstOrNull { it.id == tid } }
            val targetAnomaly = mission.targetAnomalyId?.let { aid -> anomalies.firstOrNull { it.id == aid } }
            val originPos = origin?.let { planetPositions.getOrNull(planets.indexOf(it)) }
            val targetPos: FloatArray? = when {
                targetPlanet != null -> planetPositions.getOrNull(planets.indexOf(targetPlanet))
                targetAnomaly != null -> {
                    val ai = anomalies.indexOf(targetAnomaly)
                    anomalyWorldPos(targetAnomaly, ai)
                }
                mission.targetAnomalyId != null -> {
                    // Зачищенная аномалия: статичный сектор возврата без привязки ко времени.
                    val (cx, cy, cz) = OrbitalMotion.staticClearedAnomalyPosition(mission.targetAnomalyId)
                    floatArrayOf(cx, cy, cz)
                }
                else -> null
            }

            val p = relativeProgress(mission, now)
            var routeStart: FloatArray
            var routeEnd: FloatArray
            var localProgress = p
            var inWarpTransit = false
            val leg = scene.crossSystemLegs[mission.missionId]
            val arcColor = when {
                isReturning -> Rgba(0.32f, 0.88f, 1.0f)
                mission.targetAnomalyId != null -> Rgba(1f, 0.65f, 0.22f)
                mission.missionType == MissionType.ATTACK -> Rgba(1f, 0.35f, 0.22f)
                else -> Rgba(0.35f, 0.85f, 1f)
            }
            if (leg != null && (originPos == null || targetPos == null)) {
                // Вход и выход из варпа — строго на границе системы (SYSTEM_EDGE_RADIUS).
                val planetSide = (if (leg.leaving) originPos else targetPos)
                    ?: return@forEachIndexed
                val edge = edgePoint(leg.edgeAngleRad)
                drawWarpBeacon(edge, arcColor, eyeX, eyeY, eyeZ, now)
                drawnBeaconAngles += leg.edgeAngleRad
                val goToEdge = if (isReturning) !leg.leaving else leg.leaving
                routeStart = if (goToEdge) planetSide else edge
                routeEnd = if (goToEdge) edge else planetSide
                val rawLocal = if (goToEdge) {
                    p / CROSS_SYSTEM_LEG_FRACTION
                } else {
                    (p - (1f - CROSS_SYSTEM_LEG_FRACTION)) / CROSS_SYSTEM_LEG_FRACTION
                }
                if (rawLocal < 0f || rawLocal > 1f) {
                    // Флот в межсистемном варпе: оставляем маяк и маркер на границе,
                    // чтобы игрок видел его маршрут и таймер выхода на границе системы.
                    inWarpTransit = true
                    missionMarkers[missionIdx] = edge
                    return@forEachIndexed
                }
                localProgress = rawLocal.coerceIn(0f, 1f)
            } else {
                val from = originPos ?: return@forEachIndexed
                val to = targetPos ?: return@forEachIndexed
                routeStart = if (isReturning) to else from
                routeEnd = if (isReturning) from else to
            }

            // Чистая траектория в плоскости орбит (без пунктира).
            val mid = floatArrayOf(
                (routeStart[0] + routeEnd[0]) * 0.5f,
                (routeStart[1] + routeEnd[1]) * 0.5f + 0.04f,
                (routeStart[2] + routeEnd[2]) * 0.5f,
            )
            val segments = 16
            for (i in 0 until segments) {
                val t0 = i.toFloat() / segments
                val t1 = (i + 1).toFloat() / segments
                val p0 = bezier(routeStart, mid, routeEnd, t0)
                val p1 = bezier(routeStart, mid, routeEnd, t1)
                drawBeam(p0, p1, 0.024f, arcColor, 0.55f, vpMatrix)
            }

            // Scaled 3D player ship model moving along the dashed route, nose oriented toward destination.
            val progress = localProgress
            // Флот на процедуре не «схлопывается» в точку: он кружит по орбите
            // вокруг цели, пока идёт таймер, и только потом уходит домой.
            // При ARRIVED флот припаркован на орбите цели: кружной маркер убран,
            // чтобы не было визуального «вращения» вокруг планеты.
            val marker = if (mission.status == MissionStatus.ARRIVED) {
                targetPos ?: bezier(routeStart, mid, routeEnd, progress)
            } else {
                bezier(routeStart, mid, routeEnd, progress)
            }
            missionMarkers[missionIdx] = marker
            val dir = floatArrayOf(
                routeEnd[0] - routeStart[0],
                routeEnd[1] - routeStart[1],
                routeEnd[2] - routeStart[2],
            )
            val dirLen = sqrt(dir[0] * dir[0] + dir[1] * dir[1] + dir[2] * dir[2]).coerceAtLeast(1e-4f)
            val fwd = floatArrayOf(dir[0] / dirLen, dir[1] / dirLen, dir[2] / dirLen)
            val worldUp = floatArrayOf(0f, 1f, 0f)
            var rx = fwd[1] * worldUp[2] - fwd[2] * worldUp[1]
            var ry = fwd[2] * worldUp[0] - fwd[0] * worldUp[2]
            var rz = fwd[0] * worldUp[1] - fwd[1] * worldUp[0]
            val rLen = sqrt(rx * rx + ry * ry + rz * rz).coerceAtLeast(1e-4f)
            rx /= rLen; ry /= rLen; rz /= rLen
            val ux = ry * fwd[2] - rz * fwd[1]
            val uy = rz * fwd[0] - rx * fwd[2]
            val uz = rx * fwd[1] - ry * fwd[0]

            val missionCombatant = missionCombatantFor(mission)
            val shipAsset = ShipAssetCatalog.forCombatant(playerFaction, missionCombatant)
            val shipKey = shipAsset?.key ?: ShipAssetCatalog.proceduralKey(missionCombatant)
            val shipDiffuse = shipAsset?.diffusePath?.let(textureProvider::texture)
            val shipEmissive = shipAsset?.emissivePath?.let(textureProvider::texture)
            val shipScale = (shipAsset?.classScale ?: 1.1f) * 0.34f

            val sm = FloatArray(16)
            sm[0] = fwd[0] * shipScale; sm[1] = fwd[1] * shipScale; sm[2] = fwd[2] * shipScale; sm[3] = 0f
            sm[4] = ux * shipScale; sm[5] = uy * shipScale; sm[6] = uz * shipScale; sm[7] = 0f
            sm[8] = rx * shipScale; sm[9] = ry * shipScale; sm[10] = rz * shipScale; sm[11] = 0f
            sm[12] = marker[0]; sm[13] = marker[1]; sm[14] = marker[2]; sm[15] = 1f

            val mmvp = FloatArray(16)
            Matrix.multiplyMM(mmvp, 0, vpMatrix, 0, sm, 0)
            shipProgram.use()
            shipProgram.setMat4("uMvp", mmvp)
            shipProgram.setMat4("uModel", sm)
            shipProgram.setVec3("uColor", arcColor.r, arcColor.g, arcColor.b)
            shipProgram.setVec3("uAccent", accent.r, accent.g, accent.b)
            shipProgram.setVec3("uLightDir", 0.5f, 0.7f, 0.4f)
            shipProgram.setVec3("uCameraPos", eyeX, eyeY, eyeZ)
            shipProgram.setFloat("uGlow", 0.25f)
            shipProgram.setFloat("uEmissive", 0.20f)
            shipProgram.setInt("uHasTexture", if (shipDiffuse != null) 1 else 0)
            if (shipDiffuse != null) {
                shipProgram.setInt("uDiffuse", 0)
                shipProgram.setInt("uEmissiveMap", 1)
                shipProgram.setFloat("uEmissiveBoost", 1.5f)
                shipDiffuse.bind(0)
                (shipEmissive ?: GpuTexture.NONE).bind(1)
            }
            meshCache.get(shipKey).draw()

            // Glow billboard over the moving fleet marker removed to avoid the bright
            // white additive spot above the 3D ship model on the system map.
            GLES30.glDepthMask(true)
            GLES30.glBlendFunc(GLES30.GL_SRC_ALPHA, GLES30.GL_ONE_MINUS_SRC_ALPHA)
        }
        val primaryWarpEdge = scene.primaryWarpExitAngleRad?.let { primaryAngle ->
            val edge = edgePoint(primaryAngle)
            val alreadyDrawn = drawnBeaconAngles.any { a ->
                val d = kotlin.math.abs(a - primaryAngle) % (2f * kotlin.math.PI.toFloat())
                minOf(d, 2f * kotlin.math.PI.toFloat() - d) < 0.15f
            }
            if (!alreadyDrawn) {
                drawWarpBeacon(edge, accent, eyeX, eyeY, eyeZ, now)
            }
            edge
        }
        GLES30.glEnable(GLES30.GL_DEPTH_TEST)

        // Publish planet + anomaly + mission + warp-exit screen positions for the Compose overlay.
        projection?.begin()
        planets.forEachIndexed { i, _ ->
            if (i in planetPositions.indices) {
                val p = planetPositions[i]
                projectPoint(p[0], p[1], p[2], vpMatrix, width, height, projection, i)
            }
        }
        anomalies.forEachIndexed { i, anomaly ->
            if (!anomaly.isActiveAt(now)) return@forEachIndexed
            val pos = anomalyWorldPos(anomaly, i)
            projectPoint(pos[0], pos[1], pos[2], vpMatrix, width, height, projection, planets.size + i)
        }
        missionMarkers.forEachIndexed { i, mPos ->
            if (mPos != null) {
                projectPoint(mPos[0], mPos[1], mPos[2], vpMatrix, width, height, projection, planets.size + anomalies.size + i)
            }
        }
        if (primaryWarpEdge != null) {
            projectPoint(
                primaryWarpEdge[0],
                primaryWarpEdge[1],
                primaryWarpEdge[2],
                vpMatrix,
                width,
                height,
                projection,
                planets.size + anomalies.size + missions.size,
            )
        }
        projection?.commit()
    }

    /** Доля пути флота, которую занимает участок внутри одной системы. */
    private val CROSS_SYSTEM_LEG_FRACTION = 0.25f

    /** Точка на условной границе системы в направлении [angleRad]. */
    private fun edgePoint(angleRad: Float): FloatArray =
        floatArrayOf(cos(angleRad) * SYSTEM_EDGE_RADIUS, 0.0f, sin(angleRad) * SYSTEM_EDGE_RADIUS)

    /** Заметная 3D-метка / маяк варп-выхода и входа строго на границе системы. */
    private fun drawWarpBeacon(
        edge: FloatArray,
        color: Rgba,
        eyeX: Float,
        eyeY: Float,
        eyeZ: Float,
        nowMs: Long,
    ) {
        val shipProgram = programs?.ship ?: return
        val spin = ((nowMs % 6000L) / 6000f) * 360f
        Matrix.setIdentityM(modelMatrix, 0)
        Matrix.translateM(modelMatrix, 0, edge[0], edge[1] + 0.05f, edge[2])
        Matrix.rotateM(modelMatrix, 0, spin, 0f, 1f, 0f)
        Matrix.scaleM(modelMatrix, 0, 0.20f, 0.20f, 0.20f)
        val mvp = FloatArray(16)
        Matrix.multiplyMM(mvp, 0, vpMatrix, 0, modelMatrix, 0)
        shipProgram.use()
        shipProgram.setMat4("uMvp", mvp)
        shipProgram.setMat4("uModel", modelMatrix)
        shipProgram.setInt("uHasTexture", 0)
        shipProgram.setVec3("uColor", color.r, color.g, color.b)
        shipProgram.setVec3("uAccent", 0.9f, 0.96f, 1f)
        shipProgram.setVec3("uLightDir", 0.5f, 0.7f, 0.4f)
        shipProgram.setVec3("uCameraPos", eyeX, eyeY, eyeZ)
        shipProgram.setFloat("uGlow", 0.65f)
        shipProgram.setFloat("uEmissive", 0.70f)
        meshCache.get(MeshKeys.OCTAHEDRON).draw()

        GLES30.glBlendFunc(GLES30.GL_SRC_ALPHA, GLES30.GL_ONE)
        drawGlowBillboard(
            center = floatArrayOf(edge[0], edge[1] + 0.05f, edge[2]),
            size = 0.75f,
            color = color,
            intensity = 1.0f,
            falloff = 2.2f,
            viewProj = vpMatrix,
            eyeX = eyeX,
            eyeY = eyeY,
            eyeZ = eyeZ,
        )
        GLES30.glBlendFunc(GLES30.GL_SRC_ALPHA, GLES30.GL_ONE_MINUS_SRC_ALPHA)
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

    private fun projectPoint(x: Float, y: Float, z: Float, vp: FloatArray, w: Int, h: Int, projection: ScreenProjection?, index: Int) {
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
        val visible = clipW > 0f && ndcZ in -1f..1f
        projection.publish(index, sx, sy, visible)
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
        val right = floatArrayOf(viewMatrix[0], viewMatrix[4], viewMatrix[8])
        val up = floatArrayOf(viewMatrix[1], viewMatrix[5], viewMatrix[9])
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

        val m = FloatArray(16)
        m[0] = xx * width; m[1] = xy * width; m[2] = xz * width; m[3] = 0f
        m[4] = yx * width; m[5] = yy * width; m[6] = yz * width; m[7] = 0f
        m[8] = zx * length; m[9] = zy * length; m[10] = zz * length; m[11] = 0f
        m[12] = start[0]; m[13] = start[1]; m[14] = start[2]; m[15] = 1f

        val beamProgram = programs?.beam ?: return
        val beamMvp = FloatArray(16)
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
    private fun orbitAngle(planet: Planet, index: Int): Double =
        OrbitalMotion.staticAngleRad(index, planet.id)

    /** Позиция планеты в 3D-пространстве системы (статичный орбитальный угол). */
    private fun planetWorldPos(planet: Planet, index: Int): FloatArray {
        val radius = OrbitalMotion.radius(planet.orbit)
        val angle = orbitAngle(planet, index)
        return floatArrayOf(
            (cos(angle) * radius).toFloat(),
            (0.15 * sin(angle * 0.7 + index)).toFloat(),
            (sin(angle) * radius).toFloat(),
        )
    }

    /** Статичная 3D-позиция сигнала/аномалии (без орбитального движения). */
    private fun anomalyWorldPos(anomaly: SpaceAnomaly, index: Int): FloatArray {
        val (ax, ay, az) = OrbitalMotion.staticAnomalyPosition(index, anomaly)
        return floatArrayOf(ax, ay, az)
    }

    /**
     * Тонкая орбитальная линия ровно по центру планеты.
     * Глубина отключена, чтобы линия не «пропадала» под текстурой диска.
     */
    private fun drawOrbitRing(radius: Float, alpha: Float = 0.32f, dash: Float = 0f) {
        val ringProgram = programs?.ring ?: return
        val m = FloatArray(16)
        Matrix.setIdentityM(m, 0)
        // Кольцо лежит в плоскости орбит (y = 0) и совпадает с центром планеты.
        Matrix.scaleM(m, 0, radius, 1f, radius)
        val mvp = FloatArray(16)
        Matrix.multiplyMM(mvp, 0, vpMatrix, 0, m, 0)
        GLES30.glDisable(GLES30.GL_DEPTH_TEST)
        GLES30.glDepthMask(false)
        ringProgram.use()
        ringProgram.setMat4("uMvp", mvp)
        ringProgram.setMat4("uModel", m)
        ringProgram.setVec3("uColor", accent.r, accent.g, accent.b)
        ringProgram.setFloat("uAlpha", alpha)
        ringProgram.setFloat("uDash", dash)
        meshCache.get(MeshKeys.RING).draw()
        GLES30.glDepthMask(true)
        GLES30.glEnable(GLES30.GL_DEPTH_TEST)
    }

    private companion object {
        /** Минимальная дистанция ручного зума (включая фокус на планете). */
        const val MIN_ZOOM_DISTANCE = 1.15f

        /** Максимальная дистанция обзорного зума. */
        const val MAX_ZOOM_DISTANCE = 18.0f

        /** Дистанция плавного зума при фокусировке камеры на выбранной планете. */
        const val FOCUS_ZOOM_DISTANCE = 1.45f

        /** Смещение камеры вправо (в NDC), чтобы планета читалась крупно в левой части экрана рядом со шторкой. */
        const val FOCUS_SCREEN_SHIFT_NDC = 0.40f

        /** tan(22.5°) для перспективной камеры с FOV = 45°. */
        const val TAN_HALF_FOV = 0.41421356f

        /** Радиус условной границы системы для маркеров межсистемных флотов. */
        const val SYSTEM_EDGE_RADIUS = 7.5f

        /** Период, после которого фаза заворачивается (сутки в секундах). */
        const val SIMULATION_WRAP_SECONDS = 86_400.0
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
