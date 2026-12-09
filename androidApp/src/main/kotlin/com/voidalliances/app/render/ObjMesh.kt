package com.voidalliances.app.render

import java.io.InputStream
import kotlin.math.cos
import kotlin.math.sin
import kotlin.math.sqrt

/**
 * Wavefront `.obj` → [MeshData], tuned for the ship models in `assets/models`.
 *
 * Accepted input:
 *  - `v` with 3 or 4 components, `vt` with 2 or 3, `vn`;
 *  - faces in any of the `v`, `v/vt`, `v//vn`, `v/vt/vn` forms, including
 *    negative (relative to the end of the list) indices;
 *  - n-gons, fan-triangulated into triangles.
 *
 * Missing data is filled instead of failing: a face without `vn` gets a flat
 * geometric normal, a face without `vt` gets `(0, 0)`. Assets authored by
 * different tools therefore load through the same path.
 *
 * Two post-processes make an arbitrary asset usable by the renderers:
 *  - [fitToUnitCube] centres the model on the origin and scales it so its
 *    longest side is `1.0`. Ship scale is then applied per class by
 *    [ShipAssetCatalog], so a 300 m carrier and a 12 m interceptor share one
 *    code path.
 *  - [orientToNosePlusX] rotates the mesh so the nose points along `+X`, which
 *    is the contract the scene code rotates around. The current model set is
 *    authored nose-along-`-Z` (Blender front view), so the fix is a -90° yaw
 *    about Y. If a future asset set is authored the other way round, flip
 *    [NOSE_AXIS_SIGN] and nothing else needs to change.
 *
 * Texture coordinates are flipped vertically to match the bitmap row order used
 * by [AssetTextureProvider] (`Bitmap` row 0 is the top of the image, but GL
 * treats it as `t = 0`).
 */
object ObjParser {

    /** -1 => the nose sits at -Z in the source file; +1 => at +Z. */
    private const val NOSE_AXIS_SIGN = -1f

    fun parse(stream: InputStream): MeshData =
        parse(stream.bufferedReader().readText())

    fun parse(text: String, fitToUnitCube: Boolean = true): MeshData {
        val positions = ArrayList<Float>()
        val texcoords = ArrayList<Float>()
        val normals = ArrayList<Float>()

        // Output is de-indexed: every triangle corner becomes one vertex, which
        // keeps the VAO upload trivial and lets a corner carry its own normal.
        val outPositions = ArrayList<Float>()
        val outNormals = ArrayList<Float>()
        val outUvs = ArrayList<Float>()
        val indices = ArrayList<Int>()
        var anyCornerWithoutNormal = false

        text.lineSequence().forEach { raw ->
            val line = raw.trim()
            if (line.isEmpty() || line.startsWith("#")) return@forEach
            val parts = line.split(WHITESPACE)
            when (parts[0]) {
                "v" -> if (parts.size >= 4) {
                    positions.add(parts[1].toFloatOrNull() ?: 0f)
                    positions.add(parts[2].toFloatOrNull() ?: 0f)
                    positions.add(parts[3].toFloatOrNull() ?: 0f)
                }

                "vt" -> if (parts.size >= 3) {
                    texcoords.add(parts[1].toFloatOrNull() ?: 0f)
                    texcoords.add(parts[2].toFloatOrNull() ?: 0f)
                }

                "vn" -> if (parts.size >= 4) {
                    normals.add(parts[1].toFloatOrNull() ?: 0f)
                    normals.add(parts[2].toFloatOrNull() ?: 0f)
                    normals.add(parts[3].toFloatOrNull() ?: 1f)
                }

                "f" -> {
                    val corners = parts.drop(1).mapNotNull { token -> corner(token, positions, texcoords, normals) }
                    if (corners.size < 3) return@forEach
                    // Fan triangulation: works for quads and n-gons alike.
                    for (i in 1 until corners.size - 1) {
                        val baseTri = listOf(corners[0], corners[i], corners[i + 1])
                        // Выравниваем обход треугольника по вертексным нормалям `vn`
                        // в сторону CCW: ~1% зеркальных панелей в мешах имеет CW-обход,
                        // из-за чего при GL_CULL_FACE появлялись дыры и Z-fighting.
                        val tri = if (baseTri.all { it.normal >= 0 }) {
                            val p0 = baseTri[0].position
                            val p1 = baseTri[1].position
                            val p2 = baseTri[2].position
                            val e1x = positions[p1] - positions[p0]
                            val e1y = positions[p1 + 1] - positions[p0 + 1]
                            val e1z = positions[p1 + 2] - positions[p0 + 2]
                            val e2x = positions[p2] - positions[p0]
                            val e2y = positions[p2 + 1] - positions[p0 + 1]
                            val e2z = positions[p2 + 2] - positions[p0 + 2]
                            val gx = e1y * e2z - e1z * e2y
                            val gy = e1z * e2x - e1x * e2z
                            val gz = e1x * e2y - e1y * e2x
                            val n0 = baseTri[0].normal
                            val n1 = baseTri[1].normal
                            val n2 = baseTri[2].normal
                            val anx = normals[n0] + normals[n1] + normals[n2]
                            val any = normals[n0 + 1] + normals[n1 + 1] + normals[n2 + 1]
                            val anz = normals[n0 + 2] + normals[n1 + 2] + normals[n2 + 2]
                            if (gx * anx + gy * any + gz * anz < 0f) {
                                listOf(corners[0], corners[i + 1], corners[i])
                            } else {
                                baseTri
                            }
                        } else {
                            baseTri
                        }
                        if (tri.any { it.normal < 0 }) anyCornerWithoutNormal = true
                        tri.forEach { corner ->
                            indices.add(outPositions.size / 3)
                            outPositions.vertex(positions, corner.position, 0f, 0f, 0f)
                            outUvs.add(texcoords.getOrElse(corner.texcoord) { 0f })
                            outUvs.add(1f - texcoords.getOrElse(corner.texcoord + 1) { 0f })
                            if (corner.normal >= 0) {
                                outNormals.vertex(normals, corner.normal, 0f, 0f, 1f)
                            } else {
                                outNormals.add(0f); outNormals.add(0f); outNormals.add(0f)
                            }
                        }
                    }
                }
            }
        }

        require(outPositions.isNotEmpty()) { "OBJ has no usable faces" }

        val meshPositions = outPositions.toFloatArray()
        if (fitToUnitCube) fitToUnitCube(meshPositions)
        orientToNosePlusX(meshPositions)

        val meshNormals = outNormals.toFloatArray()
        orientToNosePlusX(meshNormals)
        if (anyCornerWithoutNormal) {
            deriveFlatNormals(meshPositions, indices, meshNormals)
        }
        normalise(meshNormals)

        // [V11-03] Оболочка моделей из `assets/models` не замкнута (тысячи
        // граничных рёбер), поэтому сквозь просветы между панелями видно фон.
        // Замкнутое ядро внутри корпуса перекрывает просветы и само скрыто
        // обшивкой.
        val core = hullCore(meshPositions)
        return dropDuplicateTriangles(
            meshPositions + core.positions,
            meshNormals + core.normals,
            outUvs.toFloatArray() + core.uvs,
        )
    }

    // --------------------------------------------------------------- internals

    private data class Corner(val position: Int, val texcoord: Int, val normal: Int)

    /** Resolves one `p[/t][/n]` token to 0-based offsets, or -1 when absent. */
    private fun corner(
        token: String,
        positions: List<Float>,
        texcoords: List<Float>,
        normals: List<Float>,
    ): Corner? {
        val pieces = token.split('/')
        val p = resolve(pieces.getOrNull(0), positions.size / 3) ?: return null
        val t = resolve(pieces.getOrNull(1), texcoords.size / 2) ?: -1
        val n = resolve(pieces.getOrNull(2), normals.size / 3) ?: -1
        return Corner(p * 3, t * 2, n * 3)
    }

    /** OBJ indices are 1-based; negative values count back from the last entry. */
    private fun resolve(token: String?, count: Int): Int? {
        val raw = token?.toIntOrNull() ?: return null
        if (raw == 0) return null
        val index = if (raw < 0) count + raw else raw - 1
        return index.takeIf { it in 0 until count }
    }

    private fun ArrayList<Float>.vertex(
        source: List<Float>,
        offset: Int,
        fallbackX: Float,
        fallbackY: Float,
        fallbackZ: Float,
    ) {
        add(source.getOrElse(offset) { fallbackX })
        add(source.getOrElse(offset + 1) { fallbackY })
        add(source.getOrElse(offset + 2) { fallbackZ })
    }

    /** Centres the mesh and scales it so its longest side is exactly 1.0. */
    private fun fitToUnitCube(positions: FloatArray) {
        if (positions.isEmpty()) return
        var minX = Float.MAX_VALUE; var minY = Float.MAX_VALUE; var minZ = Float.MAX_VALUE
        var maxX = -Float.MAX_VALUE; var maxY = -Float.MAX_VALUE; var maxZ = -Float.MAX_VALUE
        var i = 0
        while (i < positions.size) {
            val x = positions[i]; val y = positions[i + 1]; val z = positions[i + 2]
            if (x < minX) minX = x; if (y < minY) minY = y; if (z < minZ) minZ = z
            if (x > maxX) maxX = x; if (y > maxY) maxY = y; if (z > maxZ) maxZ = z
            i += 3
        }
        val centerX = (minX + maxX) * 0.5f
        val centerY = (minY + maxY) * 0.5f
        val centerZ = (minZ + maxZ) * 0.5f
        val extent = maxOf(maxX - minX, maxY - minY, maxZ - minZ).coerceAtLeast(1e-5f)
        val scale = 1f / extent
        i = 0
        while (i < positions.size) {
            positions[i] = (positions[i] - centerX) * scale
            positions[i + 1] = (positions[i + 1] - centerY) * scale
            positions[i + 2] = (positions[i + 2] - centerZ) * scale
            i += 3
        }
    }

    /**
     * Yaw by -90° (or +90° when [NOSE_AXIS_SIGN] is positive) so the long Z
     * axis lands on X with the nose towards +X. Up (+Y) is untouched.
     */
    private fun orientToNosePlusX(vertices: FloatArray) {
        var i = 0
        while (i < vertices.size) {
            val x = vertices[i]
            val z = vertices[i + 2]
            vertices[i] = if (NOSE_AXIS_SIGN < 0f) -z else z
            vertices[i + 2] = if (NOSE_AXIS_SIGN < 0f) x else -x
            i += 3
        }
    }

    /**
     * Корабли рисуются двусторонне (без `GL_CULL_FACE`), поэтому дублирующиеся
     * копланарные треугольники (одни и те же 3 вершины с обратным обходом)
     * дают Z-fighting. Оставляем первое вхождение каждого треугольника.
     * Вершины сравниваются с допуском [WELD_EPS] в единичном масштабе.
     */
    private fun dropDuplicateTriangles(
        positions: FloatArray,
        normals: FloatArray,
        uvs: FloatArray,
    ): MeshData {
        val triCount = positions.size / 9
        val seen = HashSet<VertexTriple>(triCount)
        val outPositions = ArrayList<Float>(positions.size)
        val outNormals = ArrayList<Float>(normals.size)
        val outUvs = ArrayList<Float>(uvs.size)
        val indices = ArrayList<Int>(triCount * 3)
        for (t in 0 until triCount) {
            val base = t * 9
            if (!seen.add(VertexTriple.of(positions, base))) continue
            for (k in 0 until 9) {
                outPositions.add(positions[base + k])
                outNormals.add(normals[base + k])
            }
            for (k in 0 until 6) outUvs.add(uvs[t * 6 + k])
            indices.add(indices.size)
            indices.add(indices.size)
            indices.add(indices.size)
        }
        return MeshData(
            positions = outPositions.toFloatArray(),
            normals = outNormals.toFloatArray(),
            uvs = outUvs.toFloatArray(),
            indices = indices.toIntArray(),
        )
    }

    private class CoreMesh(val positions: FloatArray, val normals: FloatArray, val uvs: FloatArray)

    /**
     * Замкнутое «ядро» внутри корпуса: трубчатая оболочка по срезам вдоль оси X
     * (нос), сечение — эллипс габарита среза, вписанный на [CORE_INSET] габарита.
     * Ядро целиком лежит внутри обшивки, но закрывает её просветы.
     */
    private fun hullCore(positions: FloatArray): CoreMesh {
        var minX = Float.MAX_VALUE
        var maxX = -Float.MAX_VALUE
        var i = 0
        while (i < positions.size) {
            if (positions[i] < minX) minX = positions[i]
            if (positions[i] > maxX) maxX = positions[i]
            i += 3
        }
        val span = (maxX - minX).coerceAtLeast(1e-3f)
        val ay = FloatArray(CORE_SLICES)
        val az = FloatArray(CORE_SLICES)
        i = 0
        while (i < positions.size) {
            val s = (((positions[i] - minX) / span) * CORE_SLICES).toInt().coerceIn(0, CORE_SLICES - 1)
            if (kotlin.math.abs(positions[i + 1]) > ay[s]) ay[s] = kotlin.math.abs(positions[i + 1])
            if (kotlin.math.abs(positions[i + 2]) > az[s]) az[s] = kotlin.math.abs(positions[i + 2])
            i += 3
        }
        // Пустой срез наследует соседний, иначе кольцо схлопнется в точку.
        for (s in 1 until CORE_SLICES) {
            if (ay[s] < 1e-5f) { ay[s] = ay[s - 1]; az[s] = az[s - 1] }
        }

        fun ringPoint(s: Int, k: Int): FloatArray {
            val a = k * 6.2831853f / CORE_SEGMENTS
            return floatArrayOf(
                minX + span * (s + 0.5f) / CORE_SLICES,
                ay[s] * CORE_INSET * cos(a),
                az[s] * CORE_INSET * sin(a),
            )
        }

        val outPos = ArrayList<Float>()
        val outNrm = ArrayList<Float>()
        val outUv = ArrayList<Float>()

        fun emit(p: FloatArray, n: FloatArray) {
            outPos.add(p[0]); outPos.add(p[1]); outPos.add(p[2])
            outNrm.add(n[0]); outNrm.add(n[1]); outNrm.add(n[2])
            outUv.add(0.5f); outUv.add(0.5f)
        }

        fun radialNormal(p: FloatArray): FloatArray {
            val len = sqrt(p[1] * p[1] + p[2] * p[2]).coerceAtLeast(1e-6f)
            return floatArrayOf(0f, p[1] / len, p[2] / len)
        }

        fun quad(a: FloatArray, b: FloatArray, c: FloatArray, d: FloatArray) {
            emit(a, radialNormal(a)); emit(b, radialNormal(b)); emit(d, radialNormal(d))
            emit(a, radialNormal(a)); emit(d, radialNormal(d)); emit(c, radialNormal(c))
        }

        for (s in 0 until CORE_SLICES - 1) {
            for (k in 0 until CORE_SEGMENTS) {
                val nk = (k + 1) % CORE_SEGMENTS
                quad(ringPoint(s, k), ringPoint(s, nk), ringPoint(s + 1, k), ringPoint(s + 1, nk))
            }
        }

        // Заглушки торцов: без них ядро снова открыто с носа и кормы.
        val startCenter = floatArrayOf(ringPoint(0, 0)[0], 0f, 0f)
        val endCenter = floatArrayOf(ringPoint(CORE_SLICES - 1, 0)[0], 0f, 0f)
        val backNormal = floatArrayOf(-1f, 0f, 0f)
        val frontNormal = floatArrayOf(1f, 0f, 0f)
        for (k in 0 until CORE_SEGMENTS) {
            val nk = (k + 1) % CORE_SEGMENTS
            emit(startCenter, backNormal)
            emit(ringPoint(0, nk), backNormal)
            emit(ringPoint(0, k), backNormal)
            emit(endCenter, frontNormal)
            emit(ringPoint(CORE_SLICES - 1, k), frontNormal)
            emit(ringPoint(CORE_SLICES - 1, nk), frontNormal)
        }

        return CoreMesh(outPos.toFloatArray(), outNrm.toFloatArray(), outUv.toFloatArray())
    }

    /** Три вершины треугольника, отсортированные для сравнения без учёта обхода. */
    private data class VertexTriple(val a: Long, val b: Long, val c: Long) {
        companion object {
            fun of(positions: FloatArray, offset: Int): VertexTriple {
                val v0 = code(positions, offset)
                val v1 = code(positions, offset + 3)
                val v2 = code(positions, offset + 6)
                // Сортировка трёх значений, чтобы обход треугольника не влиял на ключ.
                val (x, y, z) = if (v0 <= v1) {
                    if (v1 <= v2) Triple(v0, v1, v2)
                    else if (v0 <= v2) Triple(v0, v2, v1)
                    else Triple(v2, v0, v1)
                } else {
                    if (v0 <= v2) Triple(v1, v0, v2)
                    else if (v1 <= v2) Triple(v1, v2, v0)
                    else Triple(v2, v1, v0)
                }
                return VertexTriple(x, y, z)
            }

            private fun code(positions: FloatArray, offset: Int): Long {
                val qx = Math.round(positions[offset] / WELD_EPS)
                val qy = Math.round(positions[offset + 1] / WELD_EPS)
                val qz = Math.round(positions[offset + 2] / WELD_EPS)
                return (qx.toLong() shl 42) xor (qy.toLong() shl 21) xor qz.toLong()
            }
        }
    }

    /** Area-weighted flat normals, used only when the file has no `vn`. */
    private fun deriveFlatNormals(positions: FloatArray, indices: List<Int>, normals: FloatArray) {
        var i = 0
        while (i + 2 < indices.size) {
            val ia = indices[i] * 3; val ib = indices[i + 1] * 3; val ic = indices[i + 2] * 3
            val ax = positions[ia]; val ay = positions[ia + 1]; val az = positions[ia + 2]
            val e1x = positions[ib] - ax; val e1y = positions[ib + 1] - ay; val e1z = positions[ib + 2] - az
            val e2x = positions[ic] - ax; val e2y = positions[ic + 1] - ay; val e2z = positions[ic + 2] - az
            var nx = e1y * e2z - e1z * e2y
            var ny = e1z * e2x - e1x * e2z
            var nz = e1x * e2y - e1y * e2x
            val length = sqrt(nx * nx + ny * ny + nz * nz)
            if (length > 1e-6f) { nx /= length; ny /= length; nz /= length } else { nx = 0f; ny = 0f; nz = 1f }
            listOf(ia, ib, ic).forEach { offset ->
                if (normals[offset] == 0f && normals[offset + 1] == 0f && normals[offset + 2] == 0f) {
                    normals[offset] = nx; normals[offset + 1] = ny; normals[offset + 2] = nz
                }
            }
            i += 3
        }
    }

    private fun normalise(vectors: FloatArray) {
        var i = 0
        while (i < vectors.size) {
            val length = sqrt(vectors[i] * vectors[i] + vectors[i + 1] * vectors[i + 1] + vectors[i + 2] * vectors[i + 2])
            if (length > 1e-6f) {
                vectors[i] /= length; vectors[i + 1] /= length; vectors[i + 2] /= length
            } else {
                vectors[i] = 0f; vectors[i + 1] = 0f; vectors[i + 2] = 1f
            }
            i += 3
        }
    }

    private val WHITESPACE = Regex("\\s+")

    /** Допуск сварки вершин для дедупликации (доли единичного габарита модели). */
    private const val WELD_EPS = 1e-4f

    /** Срезы и сегменты внутреннего ядра корпуса ([hullCore]). */
    private const val CORE_SLICES = 24
    private const val CORE_SEGMENTS = 12

    /** Отступ ядра внутрь от габарита модели, чтобы оно не выходило из обшивки. */
    private const val CORE_INSET = 0.88f
}
