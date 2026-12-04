package com.voidalliances.app.render

import android.opengl.GLES30
import android.opengl.Matrix
import com.voidalliances.core.combat.BattleCameraMode
import com.voidalliances.core.combat.BattleReplay
import com.voidalliances.core.combat.BattleSide
import com.voidalliances.core.combat.CombatantType
import com.voidalliances.core.combat.PhaseTransition
import com.voidalliances.core.combat.ShieldImpact
import com.voidalliances.core.combat.SquadManeuver
import com.voidalliances.core.combat.TrajectoryPoint
import com.voidalliances.core.combat.UnitDestroyed
import com.voidalliances.core.combat.WeaponFire
import com.voidalliances.core.model.Biome
import com.voidalliances.app.debug.DevLog
import com.voidalliances.core.model.Faction
import com.voidalliances.core.model.ShipClass
import com.voidalliances.core.model.ShipTier
import com.voidalliances.core.model.ShipType
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.sin
import kotlin.math.sqrt

/**
 * Mutable playback state shared with Compose. The GL thread polls the volatile
 * fields every frame so the 3D scene stays in lockstep with the HUD.
 */
class BattleSceneState {
    @Volatile var playbackMs: Long = 0L
    @Volatile var speed: Int = 1
    @Volatile var cameraMode: BattleCameraMode = BattleCameraMode.BRIDGE_COCKPIT
    @Volatile var finished: Boolean = false
    @Volatile var orbitYaw: Float = 0.22f
    @Volatile var orbitPitch: Float = 0.30f
    @Volatile var orbitDistance: Float = 30.0f
    @Volatile var orbitYawVel: Float = 0f
    @Volatile var orbitPitchVel: Float = 0f
}

private data class SquadTrack(
    val squadId: String,
    val side: BattleSide,
    val combatantType: CombatantType,
    val shipType: ShipType?,
    val faction: Faction,
    val maneuverStartMs: Long,
    val maneuverDurationMs: Long,
    val startPos: FloatArray,
    val anchorPos: FloatArray,
    /** Серверная кубическая траектория: старт, две контрольные точки, финиш. */
    val trajectory: List<FloatArray>,
    val initialCount: Int,
    val phaseSeed: Float,
    val orbitSign: Float,
    /** Флагман атакующего (авианосец): с него идёт вид из рубки и он держит тыл. */
    val isFlagship: Boolean = false,
)

class BattleRenderer(
    private val replay: BattleReplay,
    private val biome: Biome,
    private val accent: Rgba,
    private val sceneState: BattleSceneState,
    meshProvider: MeshProvider = ProceduralMeshProvider(),
    private val textureProvider: TextureProvider = NoTextureProvider,
    private val attackerFaction: Faction = Faction.AEGIS,
    private val defenderFaction: Faction = Faction.KRYOS,
) : android.opengl.GLSurfaceView.Renderer {

    private val meshCache = MeshCache(meshProvider)
    private val materialProvider = DefaultMaterialProvider()

    private class Programs {
        val planet = GlProgram(Shaders.PLANET_VERT, Shaders.PLANET_FRAG)
        val atmosphere = GlProgram(Shaders.ATMOSPHERE_VERT, Shaders.ATMOSPHERE_FRAG)
        val starfield = GlProgram(Shaders.STARFIELD_VERT, Shaders.STARFIELD_FRAG)
        val ship = GlProgram(Shaders.SHIP_VERT, Shaders.SHIP_FRAG)
        val beam = GlProgram(Shaders.BEAM_VERT, Shaders.BEAM_FRAG)
        val shield = GlProgram(Shaders.SHIELD_VERT, Shaders.SHIELD_FRAG)
        val glow = GlProgram(Shaders.GLOW_VERT, Shaders.GLOW_FRAG)

        fun release() {
            planet.delete()
            atmosphere.delete()
            starfield.delete()
            ship.delete()
            beam.delete()
            shield.delete()
            glow.delete()
        }
    }

    private var programs: Programs? = null
    private var starfieldMesh: GpuMesh? = null
    /** Время последней попытки восстановить GL-состояние; защита от пересоздания каждый кадр. */
    private var lastGlRecreateMs: Long = 0L

    private val report = replay.report
    private val events = report.events.sortedBy { it.timestampMs }
    private val weaponFires = events.filterIsInstance<WeaponFire>()
    private val shieldImpacts = events.filterIsInstance<ShieldImpact>()
    private val unitDestructions = events.filterIsInstance<UnitDestroyed>()
    private val groundTransitions = events.filterIsInstance<PhaseTransition>().filter { it.newPhase.name == "GROUND_ASSAULT" }
    private val destroyedBySquad: Map<String, List<UnitDestroyed>> = unitDestructions.groupBy { it.squadId }
    private val squadTracks: List<SquadTrack>

    private var width: Int = 1
    private var height: Int = 1

    private var lastFrameNanos: Long = 0L
    /** Сглаженное направление каждого отряда (защита от разворотов за кадр). */
    private val smoothedForward = mutableMapOf<String, FloatArray>()
    private var orientationDtSec: Float = 0.016f
    private var localPlaybackMs: Long = 0L
    /** Сглаженное время отрисовки: гасит «ступеньки» на больших скоростях. */
    private var renderPlaybackMs: Double = 0.0

    private val viewMatrix = FloatArray(16)
    private val projMatrix = FloatArray(16)
    private val vpMatrix = FloatArray(16)
    private val modelMatrix = FloatArray(16)

    init {
        // Один отряд = один трек. Раньше повторный манёвр того же squadId
        // создавал второй корабль-«дубль», и на карте появлялись лишние модели.
        val maneuvers = events.filterIsInstance<SquadManeuver>().distinctBy { it.squadId }
        val tracks = mutableListOf<SquadTrack>()

        val perSideTypeIndex = mutableMapOf<Pair<BattleSide, CombatantType>, Int>()
        val perSideTypeTotal = mutableMapOf<Pair<BattleSide, CombatantType>, Int>()
        maneuvers.forEach { m ->
            val key = m.side to combatantOf(m)
            perSideTypeTotal[key] = (perSideTypeTotal[key] ?: 0) + 1
        }

        val allocatedBySquad = allocateInitialCounts(maneuvers)

        maneuvers.forEachIndexed { idx, maneuver ->
            val combatant = combatantOf(maneuver)
            val classKey = maneuver.side to combatant
            val classIdx = perSideTypeIndex[classKey] ?: 0
            perSideTypeIndex[classKey] = classIdx + 1
            val classTotal = perSideTypeTotal[classKey] ?: 1

            val anchor = computeEchelonAnchor(
                side = maneuver.side,
                combatant = combatant,
                slotIndex = classIdx,
                slotTotal = classTotal,
            )
            val faction = maneuver.faction ?: if (maneuver.side == BattleSide.ATTACKER) attackerFaction else defenderFaction
            // Именно серверная траектория задаёт строй: без неё все эскадрильи
            // сваливались в синтетические точки и визуально слипались.
            val trajectory = maneuverTrajectory(maneuver, anchor)
            tracks += SquadTrack(
                squadId = maneuver.squadId,
                side = maneuver.side,
                combatantType = combatant,
                shipType = maneuver.shipType,
                faction = faction,
                maneuverStartMs = maneuver.timestampMs,
                maneuverDurationMs = maneuver.durationMs.coerceAtLeast(1_200L),
                startPos = trajectory.first(),
                anchorPos = trajectory.last(),
                trajectory = trajectory,
                initialCount = allocatedBySquad[maneuver.squadId] ?: 1,
                phaseSeed = idx * 0.85f + stableHash(maneuver.squadId) * (2f * PI.toFloat()),
                orbitSign = if (classIdx % 2 == 0) 1f else -1f,
                isFlagship = maneuver.flagship || (
                    maneuver.shipType?.hull == ShipClass.CARRIER &&
                        tracks.none { it.isFlagship && it.side == maneuver.side }
                    ),
            )
        }

        // Никаких синтетических заглушек: каждый отряд берётся только из
        // серверного реплея и сохраняет свою фракцию и класс.

        squadTracks = tracks
    }

    /**
     * Точка флагмана: дальше всех от линии соприкосновения, в тылу строя.
     * Авианосец ведёт огонь поддержки с дистанции и не лезет в авангард.
     */
    private fun flagshipAnchor(): FloatArray {
        val base = computeEchelonAnchor(
            side = BattleSide.ATTACKER,
            combatant = CombatantType.CARRIER,
            slotIndex = 0,
            slotTotal = 1,
        )
        return floatArrayOf(base[0] * FLAGSHIP_REAR_MULTIPLIER, base[1] + 0.6f, base[2])
    }

    /**
     * Точка флагмана защитника: зеркально — в тылу своей группы.
     */
    private fun defenderFlagshipAnchor(): FloatArray {
        val base = computeEchelonAnchor(
            side = BattleSide.DEFENDER,
            combatant = CombatantType.CARRIER,
            slotIndex = 0,
            slotTotal = 1,
        )
        return floatArrayOf(base[0] * FLAGSHIP_REAR_MULTIPLIER, base[1] + 0.6f, base[2])
    }

    /**
     * Переводит серверные мировые координаты манёвра в масштаб боевой сцены.
     * Сервер считает бой в крупных единицах (сотни), камера реплея — в десятках.
     */
    private fun maneuverTrajectory(maneuver: SquadManeuver, fallback: FloatArray): List<FloatArray> {
        val points = maneuver.trajectoryControlPoints
        if (points.size < 4) return listOf(fallback, fallback, fallback, fallback)
        return points.take(4).map { point: TrajectoryPoint ->
            floatArrayOf(
                (point.x * TRAJECTORY_SCALE).toFloat(),
                (point.y * TRAJECTORY_SCALE).toFloat(),
                (point.z * TRAJECTORY_SCALE).toFloat(),
            )
        }
    }

    /**
     * Начальное количество единиц в отряде: корабли берутся из отчёта по типу
     * корпуса, десант — по типу войск, турели — из сумм отчёта по орбитальной
     * обороне. Раньше учитывались только корабли, и наземные отряды получали
     * по одной единице, сливаясь в одну точку.
     */
    private fun allocateInitialCounts(maneuvers: List<SquadManeuver>): Map<String, Int> {
        val result = mutableMapOf<String, Int>()

        fun distribute(list: List<SquadManeuver>, total: Int) {
            if (list.isEmpty()) return
            val destroyedPerSquad = list.associate { m ->
                m.squadId to (destroyedBySquad[m.squadId]?.sumOf { it.unitsLost } ?: 0)
            }
            val destroyedSum = destroyedPerSquad.values.sum()
            var remainingSurviving = (total - destroyedSum).coerceAtLeast(0)
            val base = IntArray(list.size) { i -> destroyedPerSquad[list[i].squadId] ?: 0 }
            var idx = 0
            while (remainingSurviving > 0) {
                base[idx % list.size]++
                remainingSurviving--
                idx++
            }
            list.forEachIndexed { i, m ->
                result[m.squadId] = base[i].coerceAtLeast(1)
            }
        }

        maneuvers.filter { it.shipType != null }
            .groupBy { it.side to it.shipType!!.blueprint }
            .forEach { (key, list) ->
                val (side, shipType) = key
                val survivingMap = if (side == BattleSide.ATTACKER) report.survivingAttackerShips else report.survivingDefenderShips
                val lostMap = if (side == BattleSide.ATTACKER) report.attackerLosses.ships else report.defenderLosses.ships
                val total = ((survivingMap[shipType] ?: 0) + (lostMap[shipType] ?: 0)).coerceAtLeast(list.size)
                distribute(list, total)
            }

        maneuvers.filter { it.troopType != null }
            .groupBy { it.side to it.troopType!! }
            .forEach { (key, list) ->
                val (side, troop) = key
                val survivingMap = if (side == BattleSide.ATTACKER) report.survivingAttackerTroops else report.survivingDefenderTroops
                val lostMap = if (side == BattleSide.ATTACKER) report.attackerLosses.troops else report.defenderLosses.troops
                val total = ((survivingMap[troop] ?: 0) + (lostMap[troop] ?: 0)).coerceAtLeast(list.size)
                distribute(list, total)
            }

        // Орбитальная оборона: все батареи в одном отряде.
        val turretManeuvers = maneuvers.filter { it.shipType == null && it.troopType == null }
        if (turretManeuvers.isNotEmpty()) {
            val turretTotal = report.survivingDefenderTurrets + report.defenderLosses.orbitalDefenseUnits
            turretManeuvers.forEach { result[it.squadId] = turretTotal.coerceAtLeast(1) }
        }

        maneuvers.forEach { m ->
            if (m.squadId !in result) result[m.squadId] = 1
        }
        return result
    }

    /** Тип бойца по событию манёвра: корабль, десант или орбитальная батарея. */
    private fun combatantOf(m: SquadManeuver): CombatantType =
        m.shipType?.let { CombatantType.of(it) }
            ?: m.troopType?.let { CombatantType.of(it) }
            ?: CombatantType.ORBITAL_DEFENSE

    /**
     * 2.5x wider echelon spacing so attacker & defender fleets engage across a vast orbital arena
     * rather than clumping together in the center.
     */
    private fun computeEchelonAnchor(
        side: BattleSide,
        combatant: CombatantType,
        slotIndex: Int,
        slotTotal: Int,
    ): FloatArray {
        val sideSign = if (side == BattleSide.ATTACKER) -1f else 1f
        val (xDist, yBase, zSpread) = when (combatant) {
            // Авианосец/транспорт — тыл строя: дальше от центра, чем боевые корпуса.
            CombatantType.CARRIER, CombatantType.CARGO -> Triple(40.0f, 1.8f, 18.0f)
            CombatantType.ORBITAL_DEFENSE -> Triple(28.0f, -0.5f, 14.0f)
            CombatantType.BOMBER -> Triple(24.0f, 1.2f, 20.0f)
            CombatantType.FIGHTER -> Triple(18.0f, -0.35f, 22.0f)
            else -> Triple(14.0f, 2.0f, 24.0f)
        }
        val centeredOffset = if (slotTotal <= 1) {
            0f
        } else {
            (slotIndex.toFloat() / (slotTotal - 1).toFloat()) * 2f - 1f
        }
        val z = centeredOffset * zSpread + (if (side == BattleSide.ATTACKER) -0.9f else 0.9f)
        val y = yBase + ((slotIndex % 2) * 2 - 1) * 0.95f
        return floatArrayOf(sideSign * xDist, y, z)
    }

    fun applyDrag(dx: Float, dy: Float) {
        if (sceneState.cameraMode != BattleCameraMode.THIRD_PERSON_ORBIT) return
        sceneState.orbitYaw -= dx * 0.006f
        sceneState.orbitPitch = (sceneState.orbitPitch + dy * 0.006f).coerceIn(-0.9f, 0.9f)
        sceneState.orbitYawVel = (-dx * 0.003f).coerceIn(-0.04f, 0.04f)
        sceneState.orbitPitchVel = (dy * 0.003f).coerceIn(-0.04f, 0.04f)
    }

    fun applyZoom(scaleFactor: Float) {
        if (sceneState.cameraMode != BattleCameraMode.THIRD_PERSON_ORBIT) return
        sceneState.orbitDistance = (sceneState.orbitDistance / scaleFactor).coerceIn(12f, 56f)
    }

    fun fling(vx: Float, vy: Float) {
        if (sceneState.cameraMode != BattleCameraMode.THIRD_PERSON_ORBIT) return
        sceneState.orbitYawVel = (sceneState.orbitYawVel - vx * 0.00018f).coerceIn(-0.045f, 0.045f)
        sceneState.orbitPitchVel = (sceneState.orbitPitchVel + vy * 0.00018f).coerceIn(-0.045f, 0.045f)
    }

    @Volatile var isReleased: Boolean = false

    override fun onSurfaceCreated(gl: javax.microedition.khronos.opengles.GL10?, config: javax.microedition.khronos.egl.EGLConfig?) {
        isReleased = false
        GLES30.glClearColor(0.01f, 0.015f, 0.03f, 1f)
        GLES30.glEnable(GLES30.GL_DEPTH_TEST)
        GLES30.glDepthFunc(GLES30.GL_LEQUAL)
        GLES30.glEnable(GLES30.GL_BLEND)
        GLES30.glBlendFunc(GLES30.GL_SRC_ALPHA, GLES30.GL_ONE_MINUS_SRC_ALPHA)
        GLES30.glDisable(GLES30.GL_CULL_FACE)
        meshCache.clear()
        textureProvider.clear()
        programs = Programs()
        lastFrameNanos = 0L

        // Build starfield once so the viewport is populated from frame 0.
        val rng = java.util.Random(101)
        val starCount = 260
        val positions = FloatArray(starCount * 3)
        val normals = FloatArray(starCount * 3)
        val uvs = FloatArray(starCount * 2)
        for (i in 0 until starCount) {
            positions[i * 3] = rng.nextFloat() * 2f - 1f
            positions[i * 3 + 1] = rng.nextFloat() * 2f - 1f
            positions[i * 3 + 2] = 0f
            normals[i * 3] = 1f + rng.nextFloat() * 2.8f
            uvs[i * 2] = rng.nextFloat()
        }
        starfieldMesh = meshCache.put("battle_starfield", MeshData(positions, normals, uvs, IntArray(0)))

        // Fast GPU upload from memory-preloaded AssetDataCache buffers.
        meshCache.get(MeshKeys.PLANET)
        meshCache.get(MeshKeys.QUAD)
        meshCache.get(MeshKeys.BEAM)
        meshCache.get(MeshKeys.POD)
        squadTracks.forEach { track ->
            val asset = ShipAssetCatalog.forCombatant(track.faction, track.combatantType)
            meshCache.get(asset?.key ?: ShipAssetCatalog.proceduralKey(track.combatantType))
            asset?.diffusePath?.let(textureProvider::texture)
            asset?.emissivePath?.let(textureProvider::texture)
        }
    }

    override fun onSurfaceChanged(gl: javax.microedition.khronos.opengles.GL10?, w: Int, h: Int) {
        isReleased = false
        width = w
        height = h
        GLES30.glViewport(0, 0, w, h)
        val aspect = w.toFloat() / h.coerceAtLeast(1).toFloat()
        Matrix.perspectiveM(projMatrix, 0, 56f, aspect, 0.2f, 240f)
    }

    override fun onDrawFrame(gl: javax.microedition.khronos.opengles.GL10?) {
        if (isReleased) {
            isReleased = false
        }
        // Если GL-состояние ещё не готово (первый кадр, потеря контекста,
        // release()), восстанавливаем его один раз, а не каждый кадр:
        // иначе шейдеры будут пересобираться постоянно и сцена будет мерцать.
        if (programs == null || starfieldMesh == null) {
            val now = System.currentTimeMillis()
            if (now - lastGlRecreateMs > 500L) {
                lastGlRecreateMs = now
                try {
                    onSurfaceCreated(gl, null)
                } catch (t: Throwable) {
                    android.util.Log.e("BattleRenderer", "GL recreate failed", t)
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
        val planetProgram = progs.planet
        val atmosphereProgram = progs.atmosphere
        val starfieldProgram = progs.starfield
        val shipProgram = progs.ship
        val shieldProgram = progs.shield

        GLES30.glClear(GLES30.GL_COLOR_BUFFER_BIT or GLES30.GL_DEPTH_BUFFER_BIT)

        // Advance replay timer cleanly from t = 0 to duration and signal completion.
        val nowNanos = System.nanoTime()
        val duration = replay.durationMs.coerceAtLeast(1L)
        var frameDtMs = 16L
        if (lastFrameNanos == 0L) {
            lastFrameNanos = nowNanos
            localPlaybackMs = sceneState.playbackMs.coerceIn(0L, duration)
        } else {
            val dtMs = ((nowNanos - lastFrameNanos) / 1_000_000L).coerceIn(0L, 100L)
            frameDtMs = dtMs
            lastFrameNanos = nowNanos
            if (!sceneState.finished) {
                val speed = sceneState.speed.coerceAtLeast(1)
                val next = localPlaybackMs + dtMs * speed
                if (next >= duration) {
                    localPlaybackMs = duration
                    sceneState.playbackMs = duration
                    sceneState.finished = true
                } else {
                    localPlaybackMs = next
                    sceneState.playbackMs = next
                }
            }
        }
        // На ускоренных режимах (5x/20x/60x) шаг за кадр становится больше
        // длительности манёвра, и позиции выглядели ступеньками. Сглаженное
        // время догоняет реальное экспоненциально: движение остаётся плавным,
        // а расхождение с HUD — в пределах десятых долей секунды.
        val dtSec = (frameDtMs / 1000.0).coerceIn(0.001, 0.1)
        orientationDtSec = dtSec.toFloat()
        val targetMs = localPlaybackMs.toDouble()
        if (renderPlaybackMs <= 0.0 || renderPlaybackMs > targetMs + 250.0) {
            renderPlaybackMs = targetMs
        } else {
            val follow = 1.0 - kotlin.math.exp(-30.0 * dtSec)
            renderPlaybackMs += (targetMs - renderPlaybackMs) * follow
            if (targetMs - renderPlaybackMs < 0.5) renderPlaybackMs = targetMs
        }
        sceneState.playbackMs = renderPlaybackMs.toLong().coerceAtLeast(sceneState.playbackMs)

        val t = renderPlaybackMs.toLong()
        val cameraMode = sceneState.cameraMode

        // Starfield backdrop.
        GLES30.glDisable(GLES30.GL_DEPTH_TEST)
        GLES30.glBlendFunc(GLES30.GL_SRC_ALPHA, GLES30.GL_ONE)
        starfieldProgram.use()
        starfieldProgram.setFloat("uTime", t / 1000f)
        starfieldProgram.setFloat("uScale", height / 190f)
        starfieldMesh?.drawPoints()
        GLES30.glEnable(GLES30.GL_DEPTH_TEST)
        GLES30.glBlendFunc(GLES30.GL_SRC_ALPHA, GLES30.GL_ONE_MINUS_SRC_ALPHA)

        // Compute flagship impact shake once for both camera & cockpit inertia.
        var impactImpulseX = 0f
        var impactImpulseY = 0f
        shieldImpacts.forEach { ev ->
            val isAttackerHit = ev.targetSquadId.startsWith("attacker") || ev.targetSquadId.contains("aegis") || ev.targetSquadId.contains("vespera")
            if (isAttackerHit) {
                val age = t - ev.timestampMs
                if (age in 0..320) {
                    val k = (1f - age / 320f) * ev.hitIntensity.toFloat()
                    impactImpulseX += sin((t + ev.timestampMs).toDouble() * 0.045).toFloat() * k
                    impactImpulseY += cos((t + ev.timestampMs).toDouble() * 0.065).toFloat() * k
                }
            }
        }

        // Camera setup.
        val eyeX: Float; val eyeY: Float; val eyeZ: Float
        val centerX: Float; val centerY: Float; val centerZ: Float
        if (cameraMode == BattleCameraMode.THIRD_PERSON_ORBIT) {
            sceneState.orbitYaw += sceneState.orbitYawVel
            sceneState.orbitPitch = (sceneState.orbitPitch + sceneState.orbitPitchVel).coerceIn(-0.9f, 0.9f)
            sceneState.orbitYawVel *= 0.90f
            sceneState.orbitPitchVel *= 0.90f
            val cosP = cos(sceneState.orbitPitch)
            val sinP = sin(sceneState.orbitPitch)
            val cosY = cos(sceneState.orbitYaw)
            val sinY = sin(sceneState.orbitYaw)
            eyeX = sinY * cosP * sceneState.orbitDistance
            eyeY = sinP * sceneState.orbitDistance + 1.2f
            eyeZ = cosY * cosP * sceneState.orbitDistance
            centerX = 0f; centerY = 0.6f; centerZ = 0f
        } else {
            val driftZ = sin(t / 3800.0).toFloat() * 0.45f
            // Вид из рубки привязан к реальному положению флагмана в тылу:
            // камера стоит позади авианосца и смотрит на поле боя, а не
            // висит в произвольной точке карты.
            val fAnchor = flagshipAnchor()
            eyeX = fAnchor[0] + 8.0f + impactImpulseX * 0.14f
            eyeY = fAnchor[1] + 2.0f + impactImpulseY * 0.10f
            eyeZ = driftZ
            centerX = 0f
            centerY = 0.4f
            centerZ = 0f
        }
        Matrix.setLookAtM(viewMatrix, 0, eyeX, eyeY, eyeZ, centerX, centerY, centerZ, 0f, 1f, 0f)
        Matrix.multiplyMM(vpMatrix, 0, projMatrix, 0, viewMatrix, 0)

        // Background planet behind defender orbital defense line.
        Matrix.setIdentityM(modelMatrix, 0)
        Matrix.translateM(modelMatrix, 0, 36.0f, -5.0f, -13.0f)
        Matrix.scaleM(modelMatrix, 0, 12.5f, 12.5f, 12.5f)
        val planetMvp = FloatArray(16)
        Matrix.multiplyMM(planetMvp, 0, vpMatrix, 0, modelMatrix, 0)
        val planetMat = materialProvider.planet(biome)
        planetProgram.use()
        planetProgram.setMat4("uMvp", planetMvp)
        planetProgram.setMat4("uModel", modelMatrix)
        planetProgram.setInt("uBiome", SceneLayout.biomeIndex(biome))
        planetProgram.setFloat("uTime", t / 1000f)
        planetProgram.setFloat("uSeed", planetMat.seed)
        // Same oblique sun as the strategic map so the backdrop planet matches.
        planetProgram.setVec3("uLightDir", PlanetLighting.X, PlanetLighting.Y, PlanetLighting.Z)
        planetProgram.setVec3("uCameraPos", eyeX, eyeY, eyeZ)
        planetProgram.setVec3("uAtmosphere", planetMat.atmosphere.r, planetMat.atmosphere.g, planetMat.atmosphere.b)
        val planetTextures = PlanetTextureCatalog.wild(biome)
        val dayMap = textureProvider.texture(planetTextures.dayMap)
        val emissiveMap = planetTextures.emissiveMap?.let(textureProvider::texture)
        planetProgram.setInt("uHasTexture", if (dayMap != null) 1 else 0)
        planetProgram.setInt("uHasEmissive", if (emissiveMap != null) 1 else 0)
        planetProgram.setFloat("uEmissiveStrength", planetTextures.emissiveStrength)
        if (dayMap != null) {
            planetProgram.setInt("uDayMap", 0)
            dayMap.bind(0)
        }
        if (emissiveMap != null) {
            planetProgram.setInt("uEmissiveMap", 1)
            emissiveMap.bind(1)
        }
        meshCache.get(MeshKeys.PLANET).draw()

        // Atmosphere limb.
        GLES30.glDepthMask(false)
        GLES30.glBlendFunc(GLES30.GL_SRC_ALPHA, GLES30.GL_ONE)
        val atmModel = modelMatrix.copyOf()
        Matrix.scaleM(atmModel, 0, 1.05f, 1.05f, 1.05f)
        val atmMvp = FloatArray(16)
        Matrix.multiplyMM(atmMvp, 0, vpMatrix, 0, atmModel, 0)
        atmosphereProgram.use()
        atmosphereProgram.setMat4("uMvp", atmMvp)
        atmosphereProgram.setMat4("uModel", atmModel)
        atmosphereProgram.setVec3("uColor", planetMat.atmosphere.r, planetMat.atmosphere.g, planetMat.atmosphere.b)
        atmosphereProgram.setVec3("uCameraPos", eyeX, eyeY, eyeZ)
        atmosphereProgram.setFloat("uIntensity", 0.7f)
        meshCache.get(MeshKeys.PLANET).draw()
        GLES30.glDepthMask(true)
        GLES30.glBlendFunc(GLES30.GL_SRC_ALPHA, GLES30.GL_ONE_MINUS_SRC_ALPHA)

        // Squads (ships & orbital defense batteries) strictly nose-first along velocity.
        for (track in squadTracks) {
            // В виде из рубки мы находимся внутри флагмана: его модель не рисуем,
            // но при переключении в ORBIT VIEW он сразу появляется на карте.
            if (track.isFlagship && cameraMode == BattleCameraMode.BRIDGE_COCKPIT) continue
            val lostSoFar = destroyedBySquad[track.squadId]
                ?.filter { it.timestampMs <= t }
                ?.sumOf { it.unitsLost } ?: 0
            // Флагман — корабль наблюдения: он остаётся на карте даже после
            // тяжёлых потерь, иначе рубилка/обзор теряет точку отсчёта.
            val alive = if (track.isFlagship) 1
            else (track.initialCount - lostSoFar).coerceAtLeast(0)
            if (alive <= 0) continue

            val pos = if (track.isFlagship) flagshipAnchor() else squadPosition(track, t)
            val orientation = squadOrientation(track, t)
            val fwd = orientation.forward
            val up = orientation.up
            val right = orientation.right

            // Цвет корпуса — по фракции корабля, а не по стороне боя. Раньше все
            // атакующие были синими, а защитники красными, из-за чего корабли
            // одной расы выглядели «чужими» и читались как лишние модели.
            val shipColor = factionHullColor(track.faction)
            val asset = ShipAssetCatalog.forCombatant(track.faction, track.combatantType)
            val meshKey = asset?.key ?: ShipAssetCatalog.proceduralKey(track.combatantType)
            val diffuseMap = asset?.diffusePath?.let(textureProvider::texture)
            val emissiveMap = asset?.emissivePath?.let(textureProvider::texture)
            val textured = diffuseMap != null
            val shipScale = if (textured) {
                (asset?.classScale ?: SHIP_SCALE) * ASSET_SCALE_MULT
            } else {
                SHIP_SCALE
            }
            // Флагман (авианосец) заметно крупнее остальных кораблей, чтобы
            // читаться как центр флота и в 3D-режиме, и из кокпита.
            val flagshipScale = if (track.isFlagship) shipScale * 2.4f else shipScale

            val count = alive.coerceAtMost(6)
            // Шаг строя привязан к размеру корпуса: у крупных кораблей фиксированные
            // 1.35/0.95 единицы меньше самого меша, из-за чего они слипались.
            val lateralStep = (flagshipScale * 2.2f).coerceIn(3.0f, 5.5f)
            val verticalStep = (flagshipScale * 1.3f).coerceIn(2.0f, 3.5f)
            val aftStep = (flagshipScale * 1.2f).coerceIn(1.8f, 3.2f)
            for (i in 0 until count) {
                val (lat, vert, aft) = if (track.combatantType == CombatantType.ORBITAL_DEFENSE) {
                    val row = i - (count - 1) * 0.5f
                    Triple(row * lateralStep * 1.4f, (i % 2) * verticalStep - 0.5f, (i % 2) * aftStep * 0.6f)
                } else {
                    Triple(
                        ((i % 3) - 1) * lateralStep,
                        (i / 3) * verticalStep - verticalStep * 0.35f,
                        (i % 2) * -aftStep,
                    )
                }
                val wx = pos[0] + right[0] * lat + up[0] * vert + fwd[0] * aft
                val wy = pos[1] + right[1] * lat + up[1] * vert + fwd[1] * aft
                val wz = pos[2] + right[2] * lat + up[2] * vert + fwd[2] * aft

                val m = buildOrientedShipMatrix(wx, wy, wz, fwd, up, right, flagshipScale)
                val smvp = FloatArray(16)
                Matrix.multiplyMM(smvp, 0, vpMatrix, 0, m, 0)
                shipProgram.use()
                applyShipUniforms(shipProgram, smvp, m, shipColor, 0.08f, 0.05f, diffuseMap, emissiveMap, eyeX, eyeY, eyeZ)
                meshCache.get(meshKey).draw()
                // Engine glow / thruster bloom at the ship's tail.
                val enginePos = floatArrayOf(
                    wx - fwd[0] * 1.1f,
                    wy - fwd[1] * 1.1f,
                    wz - fwd[2] * 1.1f,
                )
                drawGlowBillboard(enginePos, 0.5f, shipColor, 0.30f, 2.6f, vpMatrix)
                // Engine trail (short streak behind the ship).
                val trailStart = floatArrayOf(
                    wx - fwd[0] * 3.2f,
                    wy - fwd[1] * 3.2f,
                    wz - fwd[2] * 3.2f,
                )
                GLES30.glBlendFunc(GLES30.GL_SRC_ALPHA, GLES30.GL_ONE)
                drawBeam(trailStart, enginePos, 0.12f, shipColor, 0.45f, vpMatrix)
                GLES30.glBlendFunc(GLES30.GL_SRC_ALPHA, GLES30.GL_ONE_MINUS_SRC_ALPHA)
            }
        }

        // Weapon fire beams + bolts.
        GLES30.glDisable(GLES30.GL_DEPTH_TEST)
        GLES30.glBlendFunc(GLES30.GL_SRC_ALPHA, GLES30.GL_ONE)
        weaponFires.forEach { ev ->
            val age = t - ev.timestampMs
            if (age !in 0..460) return@forEach
            val p0 = positionOfSquadOrTurret(ev.attackerSquadId, t) ?: return@forEach
            val p1 = positionOfSquadOrTurret(ev.targetSquadId, t) ?: return@forEach
            // Курсовая стрельба: INTERCEPTOR/FIGHTER/BOMBER стреляют только в узкий
            // фронтальный конус (до 30°). Круговой сектор — только у CARRIER и ORBITAL_DEFENSE.
            val circularFire = ev.attackerSquadId.contains("carrier") || ev.attackerSquadId.contains("orbital_defense")
            if (!circularFire) {
                val attackerTrack = squadTracks.firstOrNull { it.squadId == ev.attackerSquadId }
                if (attackerTrack != null) {
                    val orientation = squadOrientation(attackerTrack, t)
                    val fwd = orientation.forward
                    val toTarget = floatArrayOf(p1[0] - p0[0], p1[1] - p0[1], p1[2] - p0[2])
                    val toTargetNorm = normalize3(toTarget)
                    val cosAngle = (fwd[0] * toTargetNorm[0] + fwd[1] * toTargetNorm[1] + fwd[2] * toTargetNorm[2]).coerceIn(-1f, 1f)
                    val angleDeg = Math.toDegrees(kotlin.math.acos(cosAngle.toDouble())).toFloat()
                    if (angleDeg > 30f) return@forEach
                }
            }
            val beamMat = materialProvider.weapon(ev.weaponStyle, ev.vfxSkinId)
            val fade = 1f - age / 460f
            val intensity = beamMat.intensity * fade
            drawBeam(p0, p1, 0.16f, beamMat.color, intensity, vpMatrix)

            val boltFrac = (age / 260f).coerceIn(0f, 1f)
            val bx = p0[0] + (p1[0] - p0[0]) * boltFrac
            val by = p0[1] + (p1[1] - p0[1]) * boltFrac
            val bz = p0[2] + (p1[2] - p0[2]) * boltFrac
            drawGlowBillboard(floatArrayOf(bx, by, bz), 0.50f, beamMat.color, intensity * 0.9f, 2.2f, vpMatrix)

            if (age <= 140L) {
                drawGlowBillboard(p0, 0.40f, beamMat.color, (1f - age / 140f) * 0.8f, 2.5f, vpMatrix)
            } else if (age in 180L..420L) {
                val sparkFade = 1f - (age - 180L) / 240f
                drawGlowBillboard(p1, 0.55f, beamMat.color, sparkFade * 0.8f, 2.0f, vpMatrix)
            }
        }

        // Compact translucent shield impacts (half radius, reduced opacity so silhouettes stay crisp).
        shieldImpacts.forEach { ev ->
            val age = t - ev.timestampMs
            if (age !in 0..550) return@forEach
            val pos = positionOfSquadOrTurret(ev.targetSquadId, t) ?: return@forEach
            val shieldMat = materialProvider.shield(
                weaponFires.firstOrNull { it.targetSquadId == ev.targetSquadId }?.vfxSkinId,
                ev.hitIntensity.toFloat(),
            )
            val intensity = shieldMat.intensity * 0.30f * (1f - age / 550f)
            // Точечная вспышка попадания (без крупной сферы-пузыря).
            GLES30.glDepthMask(false)
            drawGlowBillboard(pos, 0.8f, shieldMat.color, intensity * 1.0f, 2.4f, vpMatrix)
            GLES30.glDepthMask(true)
        }

        // Explosions when units are destroyed.
        unitDestructions.forEach { ev ->
            val age = t - ev.timestampMs
            if (age !in 0..1150) return@forEach
            val pos = positionOfSquadOrTurret(ev.squadId, ev.timestampMs) ?: return@forEach
            val expMat = materialProvider.explosion(null)
            val frac = (age / 1150f).coerceIn(0f, 1f)
            val expScale = (1.1f + ev.explosionScale.toFloat() * 3.1f) * (0.45f + frac * 1.15f)
            val intensity = (1f - frac).coerceAtLeast(0f)
            drawGlowBillboard(pos, expScale * 1.5f, expMat.color, intensity * 1.0f, expMat.falloff, vpMatrix)
            drawGlowBillboard(pos, expScale * 0.8f, Rgba(1f, 0.96f, 0.85f), intensity * 0.8f, 3.0f, vpMatrix)
            for (s in 0 until 4) {
                val angle = s * 1.57f + ev.timestampMs * 0.01f
                val dist = frac * expScale * 1.5f
                val sp = floatArrayOf(
                    pos[0] + cos(angle) * dist,
                    pos[1] + sin(angle * 1.7f) * dist * 0.6f,
                    pos[2] + sin(angle) * dist,
                )
                drawGlowBillboard(sp, 0.30f * (1f - frac * 0.5f), Rgba(1f, 0.62f, 0.22f), intensity * 0.6f, 2.2f, vpMatrix)
            }
        }

        // Landing pods during ground assault transitions.
        groundTransitions.forEach { ev ->
            val age = t - ev.timestampMs
            if (age !in 0..3200) return@forEach
            val progress = (age / 3200f).coerceIn(0f, 1f)
            val eased = progress * progress
            val y = 9f - eased * 12.5f
            for (i in 0 until 4) {
                val x = -2.0f + i * 1.4f
                val z = 0.8f * (i % 2) - 0.4f
                Matrix.setIdentityM(modelMatrix, 0)
                Matrix.translateM(modelMatrix, 0, x, y, z)
                Matrix.scaleM(modelMatrix, 0, 0.35f, 0.35f, 0.35f)
                val pmvp = FloatArray(16)
                Matrix.multiplyMM(pmvp, 0, vpMatrix, 0, modelMatrix, 0)
                shipProgram.use()
                shipProgram.setMat4("uMvp", pmvp)
                shipProgram.setMat4("uModel", modelMatrix)
                shipProgram.setInt("uHasTexture", 0)
                shipProgram.setVec3("uColor", 0.28f, 0.32f, 0.40f)
                shipProgram.setVec3("uAccent", accent.r, accent.g, accent.b)
                shipProgram.setVec3("uLightDir", 0.4f, 0.6f, 0.5f)
                shipProgram.setVec3("uCameraPos", eyeX, eyeY, eyeZ)
                shipProgram.setFloat("uGlow", 0.06f)
                shipProgram.setFloat("uEmissive", 0.08f)
                meshCache.get(MeshKeys.POD).draw()
            }
        }

        GLES30.glEnable(GLES30.GL_DEPTH_TEST)
        GLES30.glBlendFunc(GLES30.GL_SRC_ALPHA, GLES30.GL_ONE_MINUS_SRC_ALPHA)
    }

    private fun positionOfSquadOrTurret(squadId: String, timeMs: Long): FloatArray? {
        val track = squadTracks.firstOrNull { it.squadId == squadId }
        if (track != null) return squadPosition(track, timeMs)
        // Никаких синтетических заглушек: если отряда нет в серверном реплее,
        // его позицию не выдумываем — оружейный огонь просто не рисуется.
        return null
    }

    /**
     * Положение эскадрильи на серверной кубической траектории.
     *
     * Событие `SquadManeuver` задаёт старт, две контрольные точки и финиш;
     * smoothstep убирает рывок на старте, а после прибытия остаётся лёгкий дрейф.
     */
    private fun squadPosition(track: SquadTrack, timeMs: Long): FloatArray {
        // Флагман всегда в тылу: его позиция не зависит от фазы и траектории.
        if (track.isFlagship) return if (track.side == BattleSide.ATTACKER) flagshipAnchor() else defenderFlagshipAnchor()
        val path = track.trajectory
        if (path.size < 4) return track.anchorPos
        val startAt = track.maneuverStartMs
        val duration = track.maneuverDurationMs.coerceAtLeast(1L)
        val u = if (timeMs <= startAt) 0f else ((timeMs - startAt).toFloat() / duration).coerceIn(0f, 1f)
        // Плавный старт без рывка: кубическая кривая Безье из события сервера.
        val eased = u * u * (3f - 2f * u)
        val position = cubicBezier(path[0], path[1], path[2], path[3], eased)

        val groundAssault = isGroundAssaultActive(timeMs)

        // После прибытия эскадрилья не «застывает»: она патрулирует вокруг
        // якорной точки, чтобы бой читался как живой. При наземной операции
        // корабли сдвигаются вперёд к планете, поддерживая десант.
        if (u >= 1f) {
            val dwellSec = (timeMs - startAt - duration).coerceAtLeast(0L) / 1000f
            // Истребители/перехватчики активно сближаются и заходят на виражи;
            // ударные/средние держат дистанцию с плавным дрейфом.
            val isLight = track.combatantType == CombatantType.INTERCEPTOR || track.combatantType == CombatantType.FIGHTER
            // Активное маневрирование в стиле GoF: широкие виражи, частые заходы.
            // Спокойное орбитальное поведение без быстрого вращения.
            val freq = if (isLight) 0.6f else 0.35f
            val phase = track.phaseSeed + dwellSec * freq
            val forwardShift = if (groundAssault) {
                if (track.side == BattleSide.ATTACKER) 8f else -8f
            } else 0f
            val orbitR = if (groundAssault) (if (isLight) 1.4f else 0.9f) else (if (isLight) 1.6f else 0.9f)
            position[0] = track.anchorPos[0] + forwardShift + cos(phase) * orbitR * 0.6f + sin(phase * 0.7f) * 0.32f
            position[1] = track.anchorPos[1] + sin(phase * 1.1f) * 0.6f + cos(phase * 0.5f) * 0.25f
            position[2] = track.anchorPos[2] + sin(phase) * orbitR * 0.7f + cos(phase * 0.8f) * 0.25f
        } else if (groundAssault) {
            val shift = if (track.side == BattleSide.ATTACKER) 4f * (1f - u) else -4f * (1f - u)
            position[0] += shift
        }
        return position
    }

    private fun isGroundAssaultActive(timeMs: Long): Boolean =
        groundTransitions.any { it.timestampMs <= timeMs }

    private fun cubicBezier(p0: FloatArray, p1: FloatArray, p2: FloatArray, p3: FloatArray, t: Float): FloatArray {
        val mt = 1f - t
        val a = mt * mt * mt
        val b = 3f * mt * mt * t
        val c = 3f * mt * t * t
        val d = t * t * t
        return floatArrayOf(
            a * p0[0] + b * p1[0] + c * p2[0] + d * p3[0],
            a * p0[1] + b * p1[1] + c * p2[1] + d * p3[1],
            a * p0[2] + b * p1[2] + c * p2[2] + d * p3[2],
        )
    }

    private class ShipOrientation(
        val forward: FloatArray,
        val up: FloatArray,
        val right: FloatArray,
    )

    private fun baseForwardOf(track: SquadTrack): FloatArray =
        floatArrayOf(if (track.side == BattleSide.ATTACKER) 1f else -1f, 0f, 0f)

    /**
     * Направление движения отряда по производной кубической кривой.
     *
     * Раньше ориентация считалась конечной разностью позиций, а позиция после
     * прибытия ещё и «дрейфовала» синусоидой — из-за этого вектор скорости
     * дрожал, и корабли хаотично крутились на месте. Производная Безье
     * аналитическая, а после прибытия берётся направление захода на точку.
     */
    private fun squadTangent(track: SquadTrack, timeMs: Long): FloatArray {
        val fallback = baseForwardOf(track)
        val path = track.trajectory
        if (path.size < 4) return fallback
        val duration = track.maneuverDurationMs.coerceAtLeast(1L)
        val u = if (timeMs <= track.maneuverStartMs) 0f
        else ((timeMs - track.maneuverStartMs).toFloat() / duration).coerceIn(0f, 1f)
        val eased = u * u * (3f - 2f * u)
        val travel = normalize3Or(
            floatArrayOf(path[3][0] - path[0][0], path[3][1] - path[0][1], path[3][2] - path[0][2]),
            fallback
        )

        val d = cubicBezierDerivative(path[0], path[1], path[2], path[3], eased)
        var dir = if (length3(d) > 1e-4f) normalize3(d) else travel
        // Никогда не летим задом наперёд: знак направления всегда совпадает
        // с общим направлением на точку рандеву.
        val dot = dir[0] * travel[0] + dir[1] * travel[1] + dir[2] * travel[2]
        if (dot < 0f) dir = travel
        return dir
    }

    private fun cubicBezierDerivative(p0: FloatArray, p1: FloatArray, p2: FloatArray, p3: FloatArray, t: Float): FloatArray {
        val mt = 1f - t
        val a = 3f * mt * mt
        val b = 6f * mt * t
        val c = 3f * t * t
        return floatArrayOf(
            a * (p1[0] - p0[0]) + b * (p2[0] - p1[0]) + c * (p3[0] - p2[0]),
            a * (p1[1] - p0[1]) + b * (p2[1] - p1[1]) + c * (p3[1] - p2[1]),
            a * (p1[2] - p0[2]) + b * (p2[2] - p1[2]) + c * (p3[2] - p2[2]),
        )
    }

    private fun squadOrientation(track: SquadTrack, timeMs: Long): ShipOrientation {
        val baseForward = baseForwardOf(track)
        val worldUp = floatArrayOf(0f, 1f, 0f)

        // Тяжёлые корпуса и турели не маневрируют: их нос смотрит по оси строя,
        // поэтому они не «закладывают виражи» и не крутятся на месте.
        if (track.combatantType == CombatantType.CARRIER ||
            track.combatantType == CombatantType.CARGO ||
            track.combatantType == CombatantType.ORBITAL_DEFENSE
        ) {
            val right = normalize3(cross3(baseForward, worldUp))
            val up = normalize3(cross3(right, baseForward))
            return ShipOrientation(baseForward, up, right)
        }

        val rawFwd = squadTangent(track, timeMs)
        // Ограниченная скорость разворота: направление догоняет целевое
        // экспоненциально, поэтому за один кадр корабль не может «перевернуться»
        // и не дёргается от шума траектории.
        val prev = smoothedForward[track.squadId]
        val k = 1f - kotlin.math.exp(-ORIENTATION_FOLLOW_RATE * orientationDtSec)
        val fwd = if (prev == null) rawFwd else normalize3(
            floatArrayOf(
                prev[0] + (rawFwd[0] - prev[0]) * k,
                prev[1] + (rawFwd[1] - prev[1]) * k,
                prev[2] + (rawFwd[2] - prev[2]) * k,
            )
        )
        smoothedForward[track.squadId] = fwd

        var right = cross3(fwd, worldUp)
        right = if (length3(right) > 1e-4f) normalize3(right) else floatArrayOf(0f, 0f, 1f)
        val upBase = normalize3(cross3(right, fwd))

        // Крен только от поперечного ускорения, с жёстким лимитом и без шума
        // позиции: борт не «трясётся» на месте.
        val prevDir = prev ?: fwd
        val turnCrossY = prevDir[2] * fwd[0] - prevDir[0] * fwd[2]
        val rollRad = (turnCrossY * TURN_BANK_GAIN).coerceIn(-0.25f, 0.25f)
        val cr = cos(rollRad)
        val sr = sin(rollRad)
        val upBanked = floatArrayOf(
            upBase[0] * cr + right[0] * sr,
            upBase[1] * cr + right[1] * sr,
            upBase[2] * cr + right[2] * sr,
        )
        val rightBanked = floatArrayOf(
            right[0] * cr - upBase[0] * sr,
            right[1] * cr - upBase[1] * sr,
            right[2] * cr - upBase[2] * sr,
        )
        return ShipOrientation(fwd, upBanked, rightBanked)
    }

    /** Цвет корпуса по фракции: сторона боя больше не перекрашивает корабли. */
    private fun factionHullColor(faction: Faction): Rgba = when (faction) {
        Faction.AEGIS -> Rgba(0.30f, 0.72f, 0.98f)
        Faction.KRYOS -> Rgba(0.36f, 0.92f, 0.62f)
        Faction.VESPERA -> Rgba(0.96f, 0.78f, 0.36f)
        Faction.PIRATES -> Rgba(0.92f, 0.34f, 0.30f)
    }

    /**
     * Builds the 4x4 model matrix directly from orthonormal basis vectors.
     * Note: ObjParser already normalizes all 18 .obj assets (and procedural hulls)
     * with nose along +X, up along +Y, and right along +Z — so +fwd/+up/+right
     * aligns every model strictly nose-first without any extra 180-degree inversion.
     */
    private fun buildOrientedShipMatrix(
        wx: Float,
        wy: Float,
        wz: Float,
        fwd: FloatArray,
        up: FloatArray,
        right: FloatArray,
        scale: Float,
    ): FloatArray {
        val m = FloatArray(16)
        m[0] = fwd[0] * scale; m[1] = fwd[1] * scale; m[2] = fwd[2] * scale; m[3] = 0f
        m[4] = up[0] * scale; m[5] = up[1] * scale; m[6] = up[2] * scale; m[7] = 0f
        m[8] = right[0] * scale; m[9] = right[1] * scale; m[10] = right[2] * scale; m[11] = 0f
        m[12] = wx; m[13] = wy; m[14] = wz; m[15] = 1f
        return m
    }

    private fun drawGlowBillboard(
        center: FloatArray,
        size: Float,
        color: Rgba,
        intensity: Float,
        falloff: Float,
        viewProj: FloatArray,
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
        val beamProgram = programs?.beam ?: return
        val dx = end[0] - start[0]
        val dy = end[1] - start[1]
        val dz = end[2] - start[2]
        val length = sqrt(dx * dx + dy * dy + dz * dz).coerceAtLeast(1e-4f)
        val zx = dx / length; val zy = dy / length; val zz = dz / length
        var ux = 0f; var uy = 1f; var uz = 0f
        if (abs(zy) > 0.99f) { ux = 1f; uy = 0f; uz = 0f }
        val cx = uy * zz - uz * zy
        val cy = uz * zx - ux * zz
        val cz = ux * zy - uy * zx
        val clen = sqrt(cx * cx + cy * cy + cz * cz).coerceAtLeast(1e-4f)
        val xx = cx / clen; val xy = cy / clen; val xz = cz / clen
        val yx = zy * xz - zz * xy
        val yy = zz * xx - zx * xz
        val yz = zx * xy - zy * xx
        val m = FloatArray(16)
        m[0] = xx * width; m[1] = xy * width; m[2] = xz * width; m[3] = 0f
        m[4] = yx * width; m[5] = yy * width; m[6] = yz * width; m[7] = 0f
        m[8] = zx * length; m[9] = zy * length; m[10] = zz * length; m[11] = 0f
        m[12] = start[0]; m[13] = start[1]; m[14] = start[2]; m[15] = 1f
        val beamMvp = FloatArray(16)
        Matrix.multiplyMM(beamMvp, 0, viewProj, 0, m, 0)
        beamProgram.use()
        beamProgram.setMat4("uMvp", beamMvp)
        beamProgram.setVec3("uColor", color.r, color.g, color.b)
        beamProgram.setFloat("uIntensity", intensity)
        beamProgram.setFloat("uTime", (System.currentTimeMillis() % 100000) / 1000f)
        meshCache.get(MeshKeys.BEAM).draw()
    }

    private fun applyShipUniforms(
        shipProgram: GlProgram,
        mvp: FloatArray,
        model: FloatArray,
        hullColor: Rgba,
        glow: Float,
        emissive: Float,
        diffuseMap: GpuTexture?,
        emissiveMap: GpuTexture?,
        eyeX: Float,
        eyeY: Float,
        eyeZ: Float,
    ) {
        shipProgram.setMat4("uMvp", mvp)
        shipProgram.setMat4("uModel", model)
        shipProgram.setVec3("uColor", hullColor.r, hullColor.g, hullColor.b)
        shipProgram.setVec3("uAccent", accent.r, accent.g, accent.b)
        shipProgram.setVec3("uLightDir", 0.4f, 0.6f, 0.5f)
        shipProgram.setVec3("uCameraPos", eyeX, eyeY, eyeZ)
        shipProgram.setFloat("uGlow", glow)
        shipProgram.setFloat("uEmissive", emissive)
        shipProgram.setInt("uHasTexture", if (diffuseMap != null) 1 else 0)
        if (diffuseMap != null) {
            shipProgram.setInt("uDiffuse", 0)
            shipProgram.setInt("uEmissiveMap", 1)
            shipProgram.setFloat("uEmissiveBoost", ENGINE_GLOW)
            diffuseMap.bind(0)
            (emissiveMap ?: GpuTexture.NONE).bind(1)
        }
    }

    fun release() {
        if (isReleased) return
        isReleased = true
        meshCache.release()
        textureProvider.release()
        starfieldMesh = null
        programs?.release()
        programs = null
    }

    private fun cross3(a: FloatArray, b: FloatArray): FloatArray = floatArrayOf(
        a[1] * b[2] - a[2] * b[1],
        a[2] * b[0] - a[0] * b[2],
        a[0] * b[1] - a[1] * b[0],
    )

    private fun length3(v: FloatArray): Float = sqrt(v[0] * v[0] + v[1] * v[1] + v[2] * v[2])

    private fun normalize3(v: FloatArray): FloatArray {
        val len = length3(v).coerceAtLeast(1e-4f)
        return floatArrayOf(v[0] / len, v[1] / len, v[2] / len)
    }

    private fun normalize3Or(v: FloatArray, fallback: FloatArray): FloatArray =
        if (length3(v) > 1e-4f) normalize3(v) else fallback

    private fun stableHash(id: String): Float {
        var h = 0x811c9dc5.toInt()
        for (c in id) {
            h = (h xor c.code) * 0x01000193
        }
        return (h and 0x7fffffff).toFloat() / 0x7fffffff.toFloat()
    }

    companion object {
        private const val SHIP_SCALE = 0.88f
        private const val ASSET_SCALE_MULT = 1.45f
        /** Масштаб серверных координат манёвра в координаты боевой сцены. */
        private const val TRAJECTORY_SCALE = 0.085
        private const val ENGINE_GLOW = 0.9f
        /** Насколько флагман отодвинут назад относительно обычного авианосца. */
        private const val FLAGSHIP_REAR_MULTIPLIER = 1.6f
        /** Скорость доворота носа к цели (1/с). */
        private const val ORIENTATION_FOLLOW_RATE = 8.0f
        /** Усиление крена на повороте. */
        private const val TURN_BANK_GAIN = 3.5f
    }
}
