package com.voidalliances.app.render

import android.content.res.AssetManager
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.util.Log
import com.voidalliances.core.combat.CombatantType
import com.voidalliances.core.model.Faction
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.atomic.AtomicBoolean

/**
 * Thread-safe singleton CPU cache for parsed `.obj` meshes ([MeshData]) and
 * decoded PNG textures ([Bitmap]).
 *
 * Preloading runs once on [Dispatchers.IO] at application startup so opening a 3D
 * battle or base scene never stalls the GL thread on disk I/O or asset decoding:
 * the GL thread only performs fast VBO and texture uploads from ready memory buffers.
 */
object AssetDataCache {

    private const val TAG = "AssetDataCache"
    private const val MAX_PRELOAD_CONCURRENCY = 3

    private val meshes = ConcurrentHashMap<String, MeshData>()
    private val bitmaps = ConcurrentHashMap<String, Bitmap>()
    private val missingAssets = ConcurrentHashMap<String, Boolean>()
    private val locks = ConcurrentHashMap<String, Any>()
    private val preloadStarted = AtomicBoolean(false)

    @Volatile
    var isPreloaded: Boolean = false
        private set

    fun preloadAllAsync(assets: AssetManager, scope: CoroutineScope) {
        if (!preloadStarted.compareAndSet(false, true)) return
        scope.launch(Dispatchers.IO) {
            runCatching {
                val semaphore = Semaphore(MAX_PRELOAD_CONCURRENCY)
                val shipCombatants = listOf(
                    CombatantType.INTERCEPTOR,
                    CombatantType.FIGHTER,
                    CombatantType.BOMBER,
                    CombatantType.CARRIER,
                    CombatantType.CARGO,
                    CombatantType.ORBITAL_DEFENSE,
                )
                val allAssets = Faction.entries.flatMap { faction ->
                    shipCombatants.mapNotNull { type ->
                        ShipAssetCatalog.forCombatant(faction, type)
                    }
                }
                coroutineScope {
                    allAssets.map { asset ->
                        async(Dispatchers.IO) {
                            semaphore.withPermit {
                                getOrLoadMesh(assets, asset.modelPath)
                                asset.diffusePath?.let { getOrLoadBitmap(assets, it) }
                                asset.emissivePath?.let { getOrLoadBitmap(assets, it) }
                            }
                        }
                    }.awaitAll()
                }
                isPreloaded = true
                Log.i(TAG, "Preloaded ${meshes.size} OBJ meshes and ${bitmaps.size} textures on IO dispatcher")
            }.onFailure { error ->
                Log.w(TAG, "Background asset preload failed: $error")
            }
        }
    }

    fun getOrLoadMesh(assets: AssetManager, assetPath: String): MeshData? {
        meshes[assetPath]?.let { return it }
        if (missingAssets.containsKey(assetPath)) return null
        val lock = locks.getOrPut(assetPath) { Any() }
        return synchronized(lock) {
            meshes[assetPath]?.let { return@synchronized it }
            if (missingAssets.containsKey(assetPath)) return@synchronized null
            runCatching {
                assets.open(assetPath).use { stream -> ObjParser.parse(stream) }
            }.onSuccess { data ->
                meshes[assetPath] = data
            }.onFailure { error ->
                missingAssets[assetPath] = true
                Log.w(TAG, "Mesh $assetPath unavailable ($error)")
            }.getOrNull()
        }
    }

    fun getOrLoadBitmap(assets: AssetManager, assetPath: String): Bitmap? {
        bitmaps[assetPath]?.let { return it }
        if (missingAssets.containsKey(assetPath)) return null
        val lock = locks.getOrPut(assetPath) { Any() }
        return synchronized(lock) {
            bitmaps[assetPath]?.let { return@synchronized it }
            if (missingAssets.containsKey(assetPath)) return@synchronized null
            runCatching {
                val options = BitmapFactory.Options().apply {
                    inPreferredConfig = Bitmap.Config.RGB_565
                    inMutable = false
                }
                assets.open(assetPath).use { stream ->
                    BitmapFactory.decodeStream(stream, null, options)
                }
            }.onSuccess { bmp ->
                if (bmp != null) {
                    bitmaps[assetPath] = bmp
                } else {
                    missingAssets[assetPath] = true
                }
            }.onFailure { error ->
                missingAssets[assetPath] = true
                Log.w(TAG, "Bitmap $assetPath unavailable ($error)")
            }.getOrNull()
        }
    }
}
