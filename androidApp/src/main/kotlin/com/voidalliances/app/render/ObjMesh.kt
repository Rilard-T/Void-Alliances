package com.voidalliances.app.render

import java.io.InputStream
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
        stream.bufferedReader().use { reader ->
            val state = ParseState()
            while (true) {
                val line = reader.readLine() ?: break
                state.parseLine(line, 0, line.length)
            }
            state.finish(fitToUnitCube = true)
        }

    fun parse(text: String, fitToUnitCube: Boolean = true): MeshData {
        val state = ParseState()
        val len = text.length
        var lineStart = 0
        while (lineStart < len) {
            var lineEnd = text.indexOf('\n', lineStart)
            if (lineEnd < 0) lineEnd = len
            state.parseLine(text, lineStart, lineEnd)
            lineStart = lineEnd + 1
        }
        return state.finish(fitToUnitCube = fitToUnitCube)
    }

    // --------------------------------------------------------------- internals

    private class FloatList(initialCapacity: Int = 256) {
        var data = FloatArray(initialCapacity)
            private set
        var size = 0
            private set

        fun add(value: Float) {
            if (size == data.size) {
                data = data.copyOf(data.size * 2)
            }
            data[size++] = value
        }

        fun getOrElse(index: Int, fallback: Float): Float =
            if (index in 0 until size) data[index] else fallback

        fun toFloatArray(): FloatArray = data.copyOf(size)
    }

    private class IntList(initialCapacity: Int = 256) {
        var data = IntArray(initialCapacity)
            private set
        var size = 0
            private set

        fun add(value: Int) {
            if (size == data.size) {
                data = data.copyOf(data.size * 2)
            }
            data[size++] = value
        }

        fun toIntArray(): IntArray = data.copyOf(size)
    }

    /**
     * [V68b-2] Zero-regex, zero-boxing stateful `.obj` parser.
     * Avoids `Regex`/`Matcher` (`operator new` SIGSEGV under memory pressure)
     * and per-vertex boxed `List<Float>`/`Corner` allocations.
     */
    private class ParseState {
        private val positions = FloatList(1024)
        private val texcoords = FloatList(1024)
        private val normals = FloatList(1024)

        private val outPositions = FloatList(2048)
        private val outNormals = FloatList(2048)
        private val outUvs = FloatList(1536)
        private val indices = IntList(1024)
        private var anyCornerWithoutNormal = false

        private var facePos = IntArray(16)
        private var faceUv = IntArray(16)
        private var faceNorm = IntArray(16)

        fun parseLine(line: String, start: Int, end: Int) {
            var pos = skipSpaces(line, start, end)
            if (pos >= end) return
            val first = line[pos]
            if (first == '#') return

            val cmdEnd = nextTokenEnd(line, pos, end)
            val cmdLen = cmdEnd - pos
            pos = cmdEnd

            when {
                cmdLen == 1 && first == 'v' -> {
                    val s1 = skipSpaces(line, pos, end); if (s1 >= end) return
                    val e1 = nextTokenEnd(line, s1, end)
                    val s2 = skipSpaces(line, e1, end); if (s2 >= end) return
                    val e2 = nextTokenEnd(line, s2, end)
                    val s3 = skipSpaces(line, e2, end); if (s3 >= end) return
                    val e3 = nextTokenEnd(line, s3, end)
                    positions.add(parseFloatSpan(line, s1, e1, 0f))
                    positions.add(parseFloatSpan(line, s2, e2, 0f))
                    positions.add(parseFloatSpan(line, s3, e3, 0f))
                }

                cmdLen == 2 && first == 'v' && line[cmdEnd - 1] == 't' -> {
                    val s1 = skipSpaces(line, pos, end); if (s1 >= end) return
                    val e1 = nextTokenEnd(line, s1, end)
                    val s2 = skipSpaces(line, e1, end); if (s2 >= end) return
                    val e2 = nextTokenEnd(line, s2, end)
                    texcoords.add(parseFloatSpan(line, s1, e1, 0f))
                    texcoords.add(parseFloatSpan(line, s2, e2, 0f))
                }

                cmdLen == 2 && first == 'v' && line[cmdEnd - 1] == 'n' -> {
                    val s1 = skipSpaces(line, pos, end); if (s1 >= end) return
                    val e1 = nextTokenEnd(line, s1, end)
                    val s2 = skipSpaces(line, e1, end); if (s2 >= end) return
                    val e2 = nextTokenEnd(line, s2, end)
                    val s3 = skipSpaces(line, e2, end); if (s3 >= end) return
                    val e3 = nextTokenEnd(line, s3, end)
                    normals.add(parseFloatSpan(line, s1, e1, 0f))
                    normals.add(parseFloatSpan(line, s2, e2, 0f))
                    normals.add(parseFloatSpan(line, s3, e3, 1f))
                }

                cmdLen == 1 && first == 'f' -> parseFace(line, pos, end)
            }
        }

        private fun parseFace(line: String, start: Int, end: Int) {
            val posCount = positions.size / 3
            val uvCount = texcoords.size / 2
            val normCount = normals.size / 3
            var faceCount = 0
            var pos = start
            while (pos < end) {
                val tokStart = skipSpaces(line, pos, end)
                if (tokStart >= end) break
                val tokEnd = nextTokenEnd(line, tokStart, end)
                pos = tokEnd

                val slash1 = indexOfChar(line, '/', tokStart, tokEnd)
                val pEnd = if (slash1 >= 0) slash1 else tokEnd
                val pIdx = resolveIndex(parseIntSpan(line, tokStart, pEnd), posCount)
                if (pIdx < 0) continue

                var tIdx = -1
                var nIdx = -1
                if (slash1 >= 0 && slash1 + 1 < tokEnd) {
                    val slash2 = indexOfChar(line, '/', slash1 + 1, tokEnd)
                    val tEnd = if (slash2 >= 0) slash2 else tokEnd
                    if (tEnd > slash1 + 1) {
                        tIdx = resolveIndex(parseIntSpan(line, slash1 + 1, tEnd), uvCount)
                    }
                    if (slash2 >= 0 && slash2 + 1 < tokEnd) {
                        nIdx = resolveIndex(parseIntSpan(line, slash2 + 1, tokEnd), normCount)
                    }
                }

                if (faceCount == facePos.size) {
                    val newCap = facePos.size * 2
                    facePos = facePos.copyOf(newCap)
                    faceUv = faceUv.copyOf(newCap)
                    faceNorm = faceNorm.copyOf(newCap)
                }
                facePos[faceCount] = pIdx * 3
                faceUv[faceCount] = if (tIdx >= 0) tIdx * 2 else -1
                faceNorm[faceCount] = if (nIdx >= 0) nIdx * 3 else -1
                faceCount++
            }
            if (faceCount < 3) return

            val posData = positions.data
            val normData = normals.data
            val p0 = facePos[0]
            val t0 = faceUv[0]
            val n0 = faceNorm[0]

            // Fan triangulation: works for quads and n-gons alike.
            for (i in 1 until faceCount - 1) {
                var p1 = facePos[i]
                var t1 = faceUv[i]
                var n1 = faceNorm[i]
                var p2 = facePos[i + 1]
                var t2 = faceUv[i + 1]
                var n2 = faceNorm[i + 1]

                // Выравниваем обход треугольника по вертексным нормалям `vn`
                // в сторону CCW: ~1% зеркальных панелей в мешах имеет CW-обход,
                // из-за чего при GL_CULL_FACE появлялись дыры и Z-fighting.
                if (n0 >= 0 && n1 >= 0 && n2 >= 0) {
                    val e1x = posData[p1] - posData[p0]
                    val e1y = posData[p1 + 1] - posData[p0 + 1]
                    val e1z = posData[p1 + 2] - posData[p0 + 2]
                    val e2x = posData[p2] - posData[p0]
                    val e2y = posData[p2 + 1] - posData[p0 + 1]
                    val e2z = posData[p2 + 2] - posData[p0 + 2]
                    val gx = e1y * e2z - e1z * e2y
                    val gy = e1z * e2x - e1x * e2z
                    val gz = e1x * e2y - e1y * e2x
                    val anx = normData[n0] + normData[n1] + normData[n2]
                    val any = normData[n0 + 1] + normData[n1 + 1] + normData[n2 + 1]
                    val anz = normData[n0 + 2] + normData[n1 + 2] + normData[n2 + 2]
                    if (gx * anx + gy * any + gz * anz < 0f) {
                        val tp = p1; p1 = p2; p2 = tp
                        val tt = t1; t1 = t2; t2 = tt
                        val tn = n1; n1 = n2; n2 = tn
                    }
                } else {
                    anyCornerWithoutNormal = true
                }

                emitCorner(p0, t0, n0)
                emitCorner(p1, t1, n1)
                emitCorner(p2, t2, n2)
            }
        }

        private fun emitCorner(pOff: Int, tOff: Int, nOff: Int) {
            indices.add(outPositions.size / 3)
            outPositions.add(positions.getOrElse(pOff, 0f))
            outPositions.add(positions.getOrElse(pOff + 1, 0f))
            outPositions.add(positions.getOrElse(pOff + 2, 0f))
            if (tOff >= 0) {
                outUvs.add(texcoords.getOrElse(tOff, 0f))
                outUvs.add(1f - texcoords.getOrElse(tOff + 1, 0f))
            } else {
                outUvs.add(0f)
                outUvs.add(1f)
            }
            if (nOff >= 0) {
                outNormals.add(normals.getOrElse(nOff, 0f))
                outNormals.add(normals.getOrElse(nOff + 1, 0f))
                outNormals.add(normals.getOrElse(nOff + 2, 1f))
            } else {
                outNormals.add(0f)
                outNormals.add(0f)
                outNormals.add(0f)
            }
        }

        fun finish(fitToUnitCube: Boolean): MeshData {
            require(outPositions.size > 0) { "OBJ has no usable faces" }

            val meshPositions = outPositions.toFloatArray()
            if (fitToUnitCube) fitToUnitCube(meshPositions)
            orientToNosePlusX(meshPositions)

            val meshNormals = outNormals.toFloatArray()
            orientToNosePlusX(meshNormals)
            if (anyCornerWithoutNormal) {
                deriveFlatNormals(meshPositions, indices.data, indices.size, meshNormals)
            }
            normalise(meshNormals)

            // [V11-03-реверс] Процедурное ядро корпуса удалено: труба на 88% габарита
            // срезов перекрывала тонкие панели `.obj` и рисовала гладкий брусок
            // вместо корабля. Рисуем только исходный меш, просветы допустимы.
            return dropDuplicateTriangles(meshPositions, meshNormals, outUvs.toFloatArray())
        }
    }

    private fun skipSpaces(s: String, start: Int, end: Int): Int {
        var i = start
        while (i < end && s[i] <= ' ') i++
        return i
    }

    private fun nextTokenEnd(s: String, start: Int, end: Int): Int {
        var i = start
        while (i < end && s[i] > ' ') i++
        return i
    }

    private fun indexOfChar(s: String, ch: Char, start: Int, end: Int): Int {
        var i = start
        while (i < end) {
            if (s[i] == ch) return i
            i++
        }
        return -1
    }

    /** OBJ indices are 1-based; negative values count back from the last entry. Returns -1 when invalid. */
    private fun resolveIndex(raw: Int, count: Int): Int {
        if (raw == 0) return -1
        val index = if (raw < 0) count + raw else raw - 1
        return if (index in 0 until count) index else -1
    }

    /** Zero-allocation integer parser for OBJ index spans; returns 0 on invalid/empty input. */
    private fun parseIntSpan(s: String, start: Int, end: Int): Int {
        if (start >= end) return 0
        var i = start
        var neg = false
        val c0 = s[i]
        if (c0 == '-') {
            neg = true
            i++
        } else if (c0 == '+') {
            i++
        }
        if (i >= end) return 0
        var acc = 0
        while (i < end) {
            val d = s[i] - '0'
            if (d !in 0..9) return 0
            acc = acc * 10 + d
            i++
        }
        return if (neg) -acc else acc
    }

    /** Zero-allocation ASCII float parser for OBJ coordinates, with safe fallback for exotic exponents. */
    private fun parseFloatSpan(s: String, start: Int, end: Int, fallback: Float): Float {
        if (start >= end) return fallback
        var i = start
        var neg = false
        val c0 = s[i]
        if (c0 == '-') {
            neg = true
            i++
        } else if (c0 == '+') {
            i++
        }
        if (i >= end) return fallback

        var mantissa = 0L
        var digits = 0
        var fracDigits = 0
        var seenDot = false
        while (i < end) {
            val c = s[i]
            if (c in '0'..'9') {
                if (digits < 15) {
                    mantissa = mantissa * 10L + (c - '0')
                    digits++
                    if (seenDot) fracDigits++
                } else if (!seenDot) {
                    // Integer part exceeds 15 digits; delegate to JDK parser.
                    return s.substring(start, end).toFloatOrNull() ?: fallback
                }
                i++
            } else if (c == '.' && !seenDot) {
                seenDot = true
                i++
            } else if (c == 'e' || c == 'E') {
                return s.substring(start, end).toFloatOrNull() ?: fallback
            } else {
                return fallback
            }
        }
        if (digits == 0) return fallback
        var value = mantissa.toDouble()
        if (fracDigits > 0) {
            value /= POW10[fracDigits]
        }
        val result = if (neg) -value else value
        return result.toFloat()
    }

    private val POW10 = doubleArrayOf(
        1.0, 1e1, 1e2, 1e3, 1e4, 1e5, 1e6, 1e7, 1e8, 1e9, 1e10, 1e11, 1e12, 1e13, 1e14, 1e15,
    )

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
        val outPositions = FloatList(positions.size.coerceAtLeast(9))
        val outNormals = FloatList(normals.size.coerceAtLeast(9))
        val outUvs = FloatList(uvs.size.coerceAtLeast(6))
        val indices = IntList((triCount * 3).coerceAtLeast(3))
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
    private fun deriveFlatNormals(positions: FloatArray, indices: IntArray, indexCount: Int, normals: FloatArray) {
        var i = 0
        while (i + 2 < indexCount) {
            val ia = indices[i] * 3; val ib = indices[i + 1] * 3; val ic = indices[i + 2] * 3
            val ax = positions[ia]; val ay = positions[ia + 1]; val az = positions[ia + 2]
            val e1x = positions[ib] - ax; val e1y = positions[ib + 1] - ay; val e1z = positions[ib + 2] - az
            val e2x = positions[ic] - ax; val e2y = positions[ic + 1] - ay; val e2z = positions[ic + 2] - az
            var nx = e1y * e2z - e1z * e2y
            var ny = e1z * e2x - e1x * e2z
            var nz = e1x * e2y - e1y * e2x
            val length = sqrt(nx * nx + ny * ny + nz * nz)
            if (length > 1e-6f) { nx /= length; ny /= length; nz /= length } else { nx = 0f; ny = 0f; nz = 1f }
            if (normals[ia] == 0f && normals[ia + 1] == 0f && normals[ia + 2] == 0f) {
                normals[ia] = nx; normals[ia + 1] = ny; normals[ia + 2] = nz
            }
            if (normals[ib] == 0f && normals[ib + 1] == 0f && normals[ib + 2] == 0f) {
                normals[ib] = nx; normals[ib + 1] = ny; normals[ib + 2] = nz
            }
            if (normals[ic] == 0f && normals[ic + 1] == 0f && normals[ic + 2] == 0f) {
                normals[ic] = nx; normals[ic + 1] = ny; normals[ic + 2] = nz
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

    /** Допуск сварки вершин для дедупликации (доли единичного габарита модели). */
    private const val WELD_EPS = 1e-4f

}
