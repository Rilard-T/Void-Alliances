package com.voidalliances.app.render

import android.content.res.AssetManager
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.opengl.GLES30
import android.opengl.GLUtils
import android.util.Log

/**
 * An OpenGL ES 3.0 texture owned by a [TextureProvider].
 * [NONE] is the "untextured" stand-in: binding it leaves the unit empty, which
 * is what the shader expects when `uHasTexture == 0`.
 */
class GpuTexture(val id: Int) {

    fun bind(unit: Int) {
        GLES30.glActiveTexture(GLES30.GL_TEXTURE0 + unit)
        GLES30.glBindTexture(GLES30.GL_TEXTURE_2D, id)
    }

    fun delete() {
        if (id != 0) GLES30.glDeleteTextures(1, intArrayOf(id), 0)
    }

    companion object {
        val NONE = GpuTexture(0)
    }
}

/**
 * Source of texture maps for the scenes. Mirrors [MeshProvider]: the renderer
 * asks for a map by asset path and never touches bitmap decoding, so a future
 * KTX/ASTC pipeline only replaces this implementation.
 */
interface TextureProvider {
    /** Texture at [assetPath] (`models/aegis_fighter_diffuse.png`) or null if absent. */
    fun texture(assetPath: String): GpuTexture?

    /** Drops cached texture references after an EGL context loss without touching GL state. */
    fun clear() = Unit

    /** Frees every texture this provider uploaded. Must run on the GL thread. */
    fun release()
}

/** Used when a scene runs without assets (previews, unit tests). */
object NoTextureProvider : TextureProvider {
    override fun texture(assetPath: String): GpuTexture? = null
    override fun release() = Unit
}

/**
 * Decodes PNG/JPEG maps from the APK assets and uploads them as mipmapped
 * ES 3.0 textures. Failures are cached as `null` so a missing file costs one
 * `open()` attempt and then silently degrades to the flat faction material.
 *
 * Must be created and used on the GL thread: [release] deletes GL objects.
 */
class AssetTextureProvider(
    private val assets: AssetManager,
    private val anisotropy: Boolean = true,
) : TextureProvider {

    private val cache = HashMap<String, GpuTexture?>()

    override fun texture(assetPath: String): GpuTexture? =
        cache.getOrPut(assetPath) { load(assetPath) }

    private fun load(assetPath: String): GpuTexture? {
        val bitmap = AssetDataCache.getOrLoadBitmap(assets, assetPath) ?: return null
        // Do not recycle bitmap: it is shared from the process-wide AssetDataCache.
        return runCatching { upload(bitmap) }.getOrElse { error ->
            Log.w(TAG, "Texture upload failed for $assetPath ($error)")
            null
        }
    }

    private fun upload(bitmap: Bitmap): GpuTexture {
        val ids = IntArray(1)
        GLES30.glGenTextures(1, ids, 0)
        GLES30.glBindTexture(GLES30.GL_TEXTURE_2D, ids[0])
        GLUtils.texImage2D(GLES30.GL_TEXTURE_2D, 0, bitmap, 0)
        GLES30.glGenerateMipmap(GLES30.GL_TEXTURE_2D)
        GLES30.glTexParameteri(GLES30.GL_TEXTURE_2D, GLES30.GL_TEXTURE_MIN_FILTER, GLES30.GL_LINEAR_MIPMAP_LINEAR)
        GLES30.glTexParameteri(GLES30.GL_TEXTURE_2D, GLES30.GL_TEXTURE_MAG_FILTER, GLES30.GL_LINEAR)
        GLES30.glTexParameteri(GLES30.GL_TEXTURE_2D, GLES30.GL_TEXTURE_WRAP_S, GLES30.GL_REPEAT)
        GLES30.glTexParameteri(GLES30.GL_TEXTURE_2D, GLES30.GL_TEXTURE_WRAP_T, GLES30.GL_REPEAT)
        GLES30.glBindTexture(GLES30.GL_TEXTURE_2D, 0)
        return GpuTexture(ids[0])
    }

    override fun clear() {
        cache.clear()
    }

    override fun release() {
        cache.values.forEach { it?.delete() }
        cache.clear()
    }

    private companion object {
        const val TAG = "AssetTextureProvider"
    }
}
