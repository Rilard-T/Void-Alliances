package com.voidalliances.app.render

import android.content.res.AssetManager
import android.opengl.GLES30
import android.util.Log
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.nio.FloatBuffer
import java.nio.IntBuffer
import kotlin.math.cos
import kotlin.math.sin
import kotlin.math.sqrt

/**
 * Geometry key. A key is deliberately just a string so the same renderer can be
 * fed by procedural geometry today and by pipeline-authored assets later.
 * Replace [ProceduralMeshProvider] with [ObjAssetMeshProvider] (or any other
 * implementation) and the scene code does not change.
 */
object MeshKeys {
    const val PLANET = "planet"
    const val STAR = "star"
    const val RING = "ring"
    const val QUAD = "quad"
    const val BEAM = "beam"
    const val OCTAHEDRON = "octahedron"
    const val SHIP_INTERCEPTOR = "ship_interceptor"
    const val SHIP_FIGHTER = "ship_fighter"
    const val SHIP_BOMBER = "ship_bomber"
    const val SHIP_CARRIER = "ship_carrier"
    const val SHIP_CARGO = "ship_cargo"
    const val TURRET = "turret"
    const val POD = "pod"
    const val BRIDGE = "bridge"
    const val BRIDGE_COCKPIT_FRAME = "bridge_cockpit_frame"
    const val BRIDGE_COCKPIT_CONSOLE = "bridge_cockpit_console"
    const val BUILDING_HQ = "building_hq"
    const val BUILDING_MINE = "building_mine"
    const val BUILDING_YARD = "building_yard"
    const val BUILDING_TECH = "building_tech"

    private val PROCEDURAL_PRIMITIVES = setOf(
        PLANET, STAR, RING, QUAD, BEAM, OCTAHEDRON,
        SHIP_INTERCEPTOR, SHIP_FIGHTER, SHIP_BOMBER, SHIP_CARRIER, SHIP_CARGO,
        TURRET, POD, BRIDGE, BRIDGE_COCKPIT_FRAME, BRIDGE_COCKPIT_CONSOLE,
        BUILDING_HQ, BUILDING_MINE, BUILDING_YARD, BUILDING_TECH,
    )

    fun isProceduralPrimitive(key: String): Boolean = key in PROCEDURAL_PRIMITIVES
}

/** CPU-side mesh: positions, per-vertex normals, UVs and 32-bit indices. */
class MeshData(
    val positions: FloatArray,
    val normals: FloatArray,
    val uvs: FloatArray,
    val indices: IntArray,
) {
    val vertexCount: Int get() = positions.size / 3
}

/**
 * Source of geometry for the render layer. Implementations may be procedural,
 * loaded from `.obj` assets, or produced by a glTF/GLB importer.
 *
 * Contract: mesh-space units ≈ 1.0 for one "ship length"; +X is the nose,
 * +Y is up. Renderers scale/rotate the mesh themselves.
 */
interface MeshProvider {
    fun mesh(key: String): MeshData
}

/**
 * Default geometry: low-poly stylised ships and a UV sphere. Enough for the
 * vertical slice without any assets, and a fallback for [ObjAssetMeshProvider].
 */
class ProceduralMeshProvider : MeshProvider {
    private val cache = mutableMapOf<String, MeshData>()

    override fun mesh(key: String): MeshData = cache.getOrPut(key) {
        when (key) {
            MeshKeys.PLANET, MeshKeys.STAR -> sphere(64, 40)
            MeshKeys.RING -> ring(0.992f, 1.0f, 192)
            MeshKeys.QUAD -> quad()
            MeshKeys.BEAM -> beam()
            MeshKeys.OCTAHEDRON -> octahedron()
            MeshKeys.SHIP_INTERCEPTOR -> interceptor()
            MeshKeys.SHIP_FIGHTER -> fighter()
            MeshKeys.SHIP_BOMBER -> bomber()
            MeshKeys.SHIP_CARRIER -> carrier()
            MeshKeys.SHIP_CARGO -> cargo()
            MeshKeys.TURRET -> turret()
            MeshKeys.POD -> pod()
            MeshKeys.BRIDGE -> bridge()
            MeshKeys.BRIDGE_COCKPIT_FRAME -> bridgeCockpitFrame()
            MeshKeys.BRIDGE_COCKPIT_CONSOLE -> bridgeCockpitConsole()
            MeshKeys.BUILDING_HQ -> buildingHq()
            MeshKeys.BUILDING_MINE -> buildingMine()
            MeshKeys.BUILDING_YARD -> buildingYard()
            MeshKeys.BUILDING_TECH -> buildingTech()
            else -> sphere(16, 12)
        }
    }

    // ------------------------------------------------------------------ shapes

    fun sphere(segments: Int, rings: Int): MeshData {
        val positions = ArrayList<Float>()
        val normals = ArrayList<Float>()
        val uvs = ArrayList<Float>()
        val indices = ArrayList<Int>()

        for (y in 0..rings) {
            val v = y.toFloat() / rings
            val theta = v * Math.PI.toFloat()
            val sinTheta = sin(theta)
            val cosTheta = cos(theta)
            for (x in 0..segments) {
                val u = x.toFloat() / segments
                val phi = u * Math.PI.toFloat() * 2f
                val nx = sinTheta * cos(phi)
                val ny = cosTheta
                val nz = sinTheta * sin(phi)
                positions += nx; positions += ny; positions += nz
                normals += nx; normals += ny; normals += nz
                uvs += u; uvs += 1f - v
            }
        }
        for (y in 0 until rings) {
            for (x in 0 until segments) {
                val a = y * (segments + 1) + x
                val b = a + segments + 1
                // CCW снаружи: с GL_CULL_FACE(GLES30.GL_BACK) видна только
                // лицевая полусфера, а не изнанка дальнего полушария.
                indices += a; indices += a + 1; indices += b
                indices += a + 1; indices += b + 1; indices += b
            }
        }
        return MeshData(positions.toFloatArray(), normals.toFloatArray(), uvs.toFloatArray(), indices.toIntArray())
    }

    private fun ring(inner: Float, outer: Float, segments: Int): MeshData {
        val positions = ArrayList<Float>()
        val normals = ArrayList<Float>()
        val uvs = ArrayList<Float>()
        val indices = ArrayList<Int>()
        for (i in 0..segments) {
            val a = i.toFloat() / segments * Math.PI.toFloat() * 2f
            val ca = cos(a)
            val sa = sin(a)
            positions += ca * inner; positions += 0f; positions += sa * inner
            positions += ca * outer; positions += 0f; positions += sa * outer
            normals += 0f; normals += 1f; normals += 0f
            normals += 0f; normals += 1f; normals += 0f
            uvs += 0f; uvs += i.toFloat() / segments
            uvs += 1f; uvs += i.toFloat() / segments
        }
        for (i in 0 until segments) {
            val a = i * 2
            indices += a; indices += a + 1; indices += a + 2
            indices += a + 1; indices += a + 3; indices += a + 2
        }
        return MeshData(positions.toFloatArray(), normals.toFloatArray(), uvs.toFloatArray(), indices.toIntArray())
    }

    private fun quad(): MeshData = MeshData(
        floatArrayOf(-1f, -1f, 0f, 1f, -1f, 0f, 1f, 1f, 0f, -1f, 1f, 0f),
        floatArrayOf(0f, 0f, 1f, 0f, 0f, 1f, 0f, 0f, 1f, 0f, 0f, 1f),
        floatArrayOf(0f, 0f, 1f, 0f, 1f, 1f, 0f, 1f),
        intArrayOf(0, 1, 2, 0, 2, 3),
    )

    /** Cross-shaped beam quad along +Z, uv.x across the beam, uv.y along it. */
    private fun beam(): MeshData = MeshData(
        floatArrayOf(
            -0.5f, 0f, 0f, 0.5f, 0f, 0f, 0.5f, 0f, 1f, -0.5f, 0f, 1f,
            0f, -0.5f, 0f, 0f, 0.5f, 0f, 0f, 0.5f, 1f, 0f, -0.5f, 1f,
        ),
        floatArrayOf(
            0f, 1f, 0f, 0f, 1f, 0f, 0f, 1f, 0f, 0f, 1f, 0f,
            1f, 0f, 0f, 1f, 0f, 0f, 1f, 0f, 0f, 1f, 0f, 0f,
        ),
        floatArrayOf(0f, 0f, 1f, 0f, 1f, 1f, 0f, 1f, 0f, 0f, 1f, 0f, 1f, 1f, 0f, 1f),
        intArrayOf(0, 1, 2, 0, 2, 3, 4, 5, 6, 4, 6, 7),
    )

    private fun octahedron(): MeshData {
        val p = floatArrayOf(
            1f, 0f, 0f, -1f, 0f, 0f, 0f, 1f, 0f,
            0f, -1f, 0f, 0f, 0f, 1f, 0f, 0f, -1f,
        )
        val idx = intArrayOf(
            0, 2, 4, 4, 2, 1, 1, 2, 5, 5, 2, 0,
            0, 4, 3, 4, 1, 3, 1, 5, 3, 5, 0, 3,
        )
        val normals = FloatArray(p.size) { p[it] }
        val uvs = FloatArray(6 * 2) { 0.5f }
        return MeshData(p, normals, uvs, idx)
    }

    private fun bezelBuilder(): MeshBuilder = MeshBuilder()

    /** Fighter: long fuselage, forward-swept thin wings and a cockpit ridge. */
    private fun fighter(): MeshData = bezelBuilder().apply {
        addBox(0f, 0f, 0f, 1.9f, 0.24f, 0.42f)
        addBox(0.15f, 0.12f, 0f, 0.7f, 0.18f, 0.26f)
        addBox(-0.15f, 0f, 0f, 0.9f, 0.08f, 1.9f)
        addBox(-0.85f, 0f, 0f, 0.45f, 0.16f, 0.55f)
        addBox(0.95f, 0f, 0f, 0.45f, 0.08f, 0.12f)
    }.build()

    /** Interceptor: narrow dart with two sharp fins. */
    private fun interceptor(): MeshData = bezelBuilder().apply {
        addBox(0.1f, 0f, 0f, 2.2f, 0.18f, 0.3f)
        addBox(-0.4f, 0.05f, 0.4f, 1.0f, 0.06f, 0.22f, rotZ = -0.16f)
        addBox(-0.4f, 0.05f, -0.4f, 1.0f, 0.06f, 0.22f, rotZ = -0.16f)
        addBox(0.95f, 0.05f, 0f, 0.36f, 0.1f, 0.1f)
    }.build()

    /** Bomber: fat armoured hull, twin engine pods and a wide payload bay. */
    private fun bomber(): MeshData = bezelBuilder().apply {
        addBox(0f, 0f, 0f, 2.0f, 0.5f, 0.8f)
        addBox(-0.2f, 0.28f, 0f, 1.1f, 0.25f, 0.5f)
        addBox(-0.15f, 0f, 0f, 1.2f, 0.1f, 2.2f)
        addBox(-0.7f, 0f, 0.55f, 0.7f, 0.3f, 0.3f)
        addBox(-0.7f, 0f, -0.55f, 0.7f, 0.3f, 0.3f)
        addBox(0.85f, -0.15f, 0f, 0.5f, 0.2f, 0.5f)
    }.build()

    /** Carrier: long flat deck with an island superstructure and hangar mouth. */
    private fun carrier(): MeshData = bezelBuilder().apply {
        addBox(0f, 0f, 0f, 3.6f, 0.3f, 1.15f)
        addBox(-0.3f, 0.28f, 0.35f, 1.5f, 0.28f, 0.5f)
        addBox(-0.9f, 0.58f, 0.35f, 0.5f, 0.32f, 0.4f)
        addBox(0.6f, 0.22f, -0.3f, 1.2f, 0.12f, 0.55f)
        addBox(-1.45f, -0.05f, 0f, 0.35f, 0.2f, 0.7f)
        addBox(1.2f, 0.05f, 0.5f, 0.7f, 0.15f, 0.2f)
        addBox(1.2f, 0.05f, -0.5f, 0.7f, 0.15f, 0.2f)
    }.build()

    private fun cargo(): MeshData = bezelBuilder().apply {
        addBox(0f, 0f, 0f, 2.4f, 0.6f, 0.8f)
        addBox(0.6f, 0.35f, 0f, 0.7f, 0.35f, 0.55f)
        addBox(-1.0f, 0.1f, 0.35f, 0.4f, 0.25f, 0.25f)
        addBox(-1.0f, 0.1f, -0.35f, 0.4f, 0.25f, 0.25f)
    }.build()

    private fun turret(): MeshData = bezelBuilder().apply {
        addBox(0f, -0.15f, 0f, 0.5f, 0.3f, 0.5f)
        addBox(0f, 0.08f, 0f, 0.4f, 0.2f, 0.4f)
        addBox(0.35f, 0.08f, 0.12f, 0.6f, 0.06f, 0.06f)
        addBox(0.35f, 0.08f, -0.12f, 0.6f, 0.06f, 0.06f)
    }.build()

    private fun pod(): MeshData = bezelBuilder().apply {
        addBox(0f, 0f, 0f, 0.7f, 0.45f, 0.45f)
        addBox(0.45f, 0f, 0f, 0.35f, 0.3f, 0.3f)
        addBox(-0.4f, 0f, 0f, 0.22f, 0.55f, 0.55f)
    }.build()

    /** Foreground geometry for the bridge-cockpit camera. */
    private fun bridge(): MeshData = bezelBuilder().apply {
        addBox(0f, -0.25f, -0.2f, 3.4f, 0.18f, 1.2f)
        addBox(-0.7f, 0.05f, 0f, 1.1f, 0.22f, 0.8f)
        addBox(0.6f, 0f, 0.35f, 0.9f, 0.14f, 0.2f)
        addBox(-1.35f, 0.35f, 0f, 0.22f, 0.5f, 0.22f)
        addBox(1.2f, 0.2f, -0.25f, 0.25f, 0.35f, 0.25f)
    }.build()

    /**
     * 3D armored viewport frame & pillars in camera space (camera at origin looking along -Z).
     * Built with perspective depth (-0.38..-1.05) and clean central battle aperture.
     */
    private fun bridgeCockpitFrame(): MeshData = bezelBuilder().apply {
        // Upper armored header & canopy visor overhang.
        addBox(0f, 0.54f, -0.82f, 1.85f, 0.12f, 0.42f)
        addBox(0f, 0.46f, -0.96f, 1.45f, 0.05f, 0.12f)
        // Left & right angled viewport pillars receding forward in -Z.
        addBox(-0.82f, 0.08f, -0.78f, 0.10f, 0.96f, 0.26f, rotY = 0.22f, rotZ = -0.24f)
        addBox(0.82f, 0.08f, -0.78f, 0.10f, 0.96f, 0.26f, rotY = -0.22f, rotZ = 0.24f)
        // Outer lateral structural ribs for cockpit enclosure.
        addBox(-1.05f, 0.02f, -0.52f, 0.14f, 1.10f, 0.38f, rotY = 0.30f)
        addBox(1.05f, 0.02f, -0.52f, 0.14f, 1.10f, 0.38f, rotY = -0.30f)
        // Slanted lower console housing (matte armored base).
        addBox(0f, -0.44f, -0.74f, 1.86f, 0.18f, 0.56f, rotZ = 0f)
        addBox(-0.62f, -0.34f, -0.76f, 0.54f, 0.10f, 0.36f, rotY = 0.20f)
        addBox(0.62f, -0.34f, -0.76f, 0.54f, 0.10f, 0.36f, rotY = -0.20f)
    }.build()

    /** Illuminated holographic command console surface & tactical bezel inside the lower bridge. */
    private fun bridgeCockpitConsole(): MeshData = bezelBuilder().apply {
        // Main center holographic deck slanted gently toward the bridge officer.
        addBox(0f, -0.34f, -0.72f, 0.72f, 0.03f, 0.28f)
        // Left & right angled auxiliary status displays.
        addBox(-0.58f, -0.29f, -0.75f, 0.34f, 0.025f, 0.22f, rotY = 0.24f)
        addBox(0.58f, -0.29f, -0.75f, 0.34f, 0.025f, 0.22f, rotY = -0.24f)
        // Overhead telemetry trim strip under upper visor.
        addBox(0f, 0.43f, -0.92f, 0.95f, 0.018f, 0.04f)
    }.build()

    /** Planetary surface HQ citadel rising along +Y from the sphere surface (y=0). */
    private fun buildingHq(): MeshData = bezelBuilder().apply {
        addBox(0f, 0.15f, 0f, 1.2f, 0.3f, 1.2f)
        addBox(0f, 0.55f, 0f, 0.72f, 0.55f, 0.72f)
        addBox(0f, 1.08f, 0f, 0.34f, 0.60f, 0.34f)
        addBox(0f, 1.48f, 0f, 0.12f, 0.35f, 0.12f)
        addBox(0.55f, 0.32f, 0f, 0.32f, 0.42f, 0.42f)
        addBox(-0.55f, 0.32f, 0f, 0.32f, 0.42f, 0.42f)
    }.build()

    /** Resource extractor / storage rig along +Y. */
    private fun buildingMine(): MeshData = bezelBuilder().apply {
        addBox(0f, 0.14f, 0f, 1.05f, 0.28f, 0.95f)
        addBox(-0.22f, 0.48f, 0f, 0.38f, 0.46f, 0.45f)
        addBox(0.24f, 0.40f, 0.15f, 0.36f, 0.32f, 0.36f)
        addBox(0.24f, 0.40f, -0.18f, 0.26f, 0.52f, 0.26f)
    }.build()

    /** Shipyard / barracks gantry frame along +Y. */
    private fun buildingYard(): MeshData = bezelBuilder().apply {
        addBox(0f, 0.12f, 0f, 1.25f, 0.24f, 0.9f)
        addBox(-0.42f, 0.48f, 0f, 0.24f, 0.58f, 0.75f)
        addBox(0.42f, 0.48f, 0f, 0.24f, 0.58f, 0.75f)
        addBox(0f, 0.74f, 0f, 1.05f, 0.16f, 0.36f)
    }.build()

    /** Scanner / tech lab / defense spire along +Y. */
    private fun buildingTech(): MeshData = bezelBuilder().apply {
        addBox(0f, 0.15f, 0f, 0.95f, 0.30f, 0.95f)
        addBox(0f, 0.50f, 0f, 0.56f, 0.45f, 0.56f)
        addBox(0f, 0.88f, 0f, 0.18f, 0.45f, 0.18f)
        addBox(0.18f, 0.92f, 0f, 0.46f, 0.12f, 0.36f, rotZ = 0.45f)
    }.build()
}

/**
 * Reads Wavefront `.obj` models from `assets/<directory>/` and falls back to
 * [procedural] when that file is absent.
 *
 * Keys come from [ShipAssetCatalog] (`aegis_carrier`, `kryos_fighter`, ...), so
 * the renderer only ever asks for a pair that exists in the catalog. Parsing is
 * lazy: the first frame that draws a key triggers one decode, and the result is
 * cached for the lifetime of the GL context. A missing download never blanks a
 * scene — the procedural twin is drawn instead.
 *
 * GLB/glTF is intentionally not handled here: a binary importer can implement
 * [MeshProvider] and be injected the same way.
 */
class ObjAssetMeshProvider(
    private val assets: AssetManager,
    private val procedural: MeshProvider = ProceduralMeshProvider(),
    private val directory: String = "models",
) : MeshProvider {

    private val cache = mutableMapOf<String, MeshData>()

    override fun mesh(key: String): MeshData = cache.getOrPut(key) {
        if (MeshKeys.isProceduralPrimitive(key)) {
            return@getOrPut procedural.mesh(key)
        }
        val normalizedKey = key.removeSuffix("_defense")
        AssetDataCache.getOrLoadMesh(assets, "$directory/$normalizedKey.obj")
            ?: procedural.mesh(ShipAssetCatalog.proceduralKeyFor(normalizedKey))
    }

    private companion object {
        const val TAG = "ObjAssetMeshProvider"
    }
}

/** Small helper that composes boxes into a single mesh. */
internal class MeshBuilder {
    private val positions = ArrayList<Float>()
    private val normals = ArrayList<Float>()
    private val uvs = ArrayList<Float>()
    private val indices = ArrayList<Int>()

    /**
     * Adds an axis-aligned (optionally rotated) box.
     * Rotations are simple Y-then-Z Euler rotations, enough for stylised hulls.
     */
    fun addBox(
        cx: Float, cy: Float, cz: Float,
        sx: Float, sy: Float, sz: Float,
        rotY: Float = 0f, rotZ: Float = 0f,
    ): MeshBuilder {
        val hx = sx / 2f
        val hy = sy / 2f
        val hz = sz / 2f
        val corners = arrayOf(
            floatArrayOf(-hx, -hy, -hz), floatArrayOf(hx, -hy, -hz),
            floatArrayOf(hx, hy, -hz), floatArrayOf(-hx, hy, -hz),
            floatArrayOf(-hx, -hy, hz), floatArrayOf(hx, -hy, hz),
            floatArrayOf(hx, hy, hz), floatArrayOf(-hx, hy, hz),
        )
        val faces = arrayOf(
            intArrayOf(4, 5, 6, 7) to floatArrayOf(0f, 0f, 1f),
            intArrayOf(1, 0, 3, 2) to floatArrayOf(0f, 0f, -1f),
            intArrayOf(3, 2, 6, 7) to floatArrayOf(0f, 1f, 0f),
            intArrayOf(0, 1, 5, 4) to floatArrayOf(0f, -1f, 0f),
            intArrayOf(5, 1, 2, 6) to floatArrayOf(1f, 0f, 0f),
            intArrayOf(0, 4, 7, 3) to floatArrayOf(-1f, 0f, 0f),
        )
        val cosY = cos(rotY); val sinY = sin(rotY)
        val cosZ = cos(rotZ); val sinZ = sin(rotZ)

        fun transform(x: Float, y: Float, z: Float): FloatArray {
            val x1 = x * cosY + z * sinY
            val z1 = -x * sinY + z * cosY
            val x2 = x1 * cosZ - y * sinZ
            val y2 = x1 * sinZ + y * cosZ
            return floatArrayOf(x2 + cx, y2 + cy, z1 + cz)
        }

        fun transformNormal(x: Float, y: Float, z: Float): FloatArray {
            val x1 = x * cosY + z * sinY
            val z1 = -x * sinY + z * cosY
            val x2 = x1 * cosZ - y * sinZ
            val y2 = x1 * sinZ + y * cosZ
            return floatArrayOf(x2, y2, z1)
        }

        val faceUvs = arrayOf(
            0f to 0f,
            1f to 0f,
            1f to 1f,
            0f to 1f,
        )
        faces.forEach { (face, normal) ->
            val base = positions.size / 3
            val n = transformNormal(normal[0], normal[1], normal[2])
            face.forEachIndexed { cornerIdx, idx ->
                val p = transform(corners[idx][0], corners[idx][1], corners[idx][2])
                val (u, v) = faceUvs[cornerIdx]
                positions += p[0]; positions += p[1]; positions += p[2]
                normals += n[0]; normals += n[1]; normals += n[2]
                uvs += u; uvs += v
            }
            indices += base; indices += base + 1; indices += base + 2
            indices += base; indices += base + 2; indices += base + 3
        }
        return this
    }

    fun build(): MeshData = MeshData(
        positions.toFloatArray(),
        normals.toFloatArray(),
        uvs.toFloatArray(),
        indices.toIntArray(),
    )
}

/** GPU copy of a [MeshData] mesh. Must be created/destroyed on the GL thread. */
class GpuMesh(
    val vao: Int,
    val indexCount: Int,
    val vertexCount: Int,
    private val vbos: IntArray = IntArray(0),
    private val ibo: Int = 0,
) {
    fun draw() {
        GLES30.glBindVertexArray(vao)
        GLES30.glDrawElements(GLES30.GL_TRIANGLES, indexCount, GLES30.GL_UNSIGNED_INT, 0)
        GLES30.glBindVertexArray(0)
    }

    /** For point clouds (starfield). */
    fun drawPoints() {
        GLES30.glBindVertexArray(vao)
        GLES30.glDrawArrays(GLES30.GL_POINTS, 0, vertexCount)
        GLES30.glBindVertexArray(0)
    }

    fun delete() {
        if (vao != 0) GLES30.glDeleteVertexArrays(1, intArrayOf(vao), 0)
        if (vbos.isNotEmpty()) GLES30.glDeleteBuffers(vbos.size, vbos, 0)
        if (ibo != 0) GLES30.glDeleteBuffers(1, intArrayOf(ibo), 0)
    }
}

/**
 * Uploads [MeshProvider] output into VAOs. Created once per renderer, on the GL
 * thread; [upload] is lazy so the first frame never blocks on unused meshes.
 */
class MeshCache(private val provider: MeshProvider) {

    private val meshes = mutableMapOf<String, GpuMesh>()

    fun get(key: String): GpuMesh = meshes.getOrPut(key) {
        upload(provider.mesh(key))
    }

    fun put(key: String, mesh: MeshData): GpuMesh {
        meshes.remove(key)?.delete()
        return upload(mesh).also { meshes[key] = it }
    }

    private fun upload(mesh: MeshData): GpuMesh {
        val vao = IntArray(1)
        GLES30.glGenVertexArrays(1, vao, 0)
        GLES30.glBindVertexArray(vao[0])

        val vbos = IntArray(3)
        GLES30.glGenBuffers(3, vbos, 0)

        fun uploadFloat(data: FloatArray, location: Int, size: Int) {
            GLES30.glBindBuffer(GLES30.GL_ARRAY_BUFFER, vbos[location])
            GLES30.glBufferData(
                GLES30.GL_ARRAY_BUFFER,
                data.size * 4,
                data.toFloatBuffer(),
                GLES30.GL_STATIC_DRAW,
            )
            GLES30.glEnableVertexAttribArray(location)
            GLES30.glVertexAttribPointer(location, size, GLES30.GL_FLOAT, false, 0, 0)
        }

        uploadFloat(mesh.positions, 0, 3)
        uploadFloat(mesh.normals, 1, 3)
        uploadFloat(mesh.uvs, 2, 2)

        val ibo = IntArray(1)
        if (mesh.indices.isNotEmpty()) {
            GLES30.glGenBuffers(1, ibo, 0)
            GLES30.glBindBuffer(GLES30.GL_ELEMENT_ARRAY_BUFFER, ibo[0])
            GLES30.glBufferData(
                GLES30.GL_ELEMENT_ARRAY_BUFFER,
                mesh.indices.size * 4,
                mesh.indices.toIntBuffer(),
                GLES30.GL_STATIC_DRAW,
            )
        }

        GLES30.glBindVertexArray(0)
        GLES30.glBindBuffer(GLES30.GL_ARRAY_BUFFER, 0)

        return GpuMesh(vao[0], mesh.indices.size, mesh.vertexCount, vbos, ibo[0])
    }

    /** Clears cached references after an EGL context loss without touching GL state. */
    fun clear() {
        meshes.clear()
    }

    fun release() {
        meshes.values.forEach { it.delete() }
        meshes.clear()
    }
}

private fun FloatArray.toFloatBuffer(): FloatBuffer =
    ByteBuffer.allocateDirect(size * 4)
        .order(ByteOrder.nativeOrder())
        .asFloatBuffer()
        .put(this)
        .apply { position(0) }

private fun IntArray.toIntBuffer(): IntBuffer =
    ByteBuffer.allocateDirect(size * 4)
        .order(ByteOrder.nativeOrder())
        .asIntBuffer()
        .put(this)
        .apply { position(0) }
