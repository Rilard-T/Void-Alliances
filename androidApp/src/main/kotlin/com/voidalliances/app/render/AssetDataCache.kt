package com.voidalliances.app.render

import android.content.res.AssetManager
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.util.LruCache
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
import java.io.InputStream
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
/**
 * Over-the-air layer consulted before the APK assets. Implementations return a
 * stream only for a verified cached file, so a missing/disabled cache is simply
 * a null and the bundled asset wins.
 */
interface OtaAssetSource {
    fun open(assetPath: String): InputStream?
}

object AssetDataCache {

    private const val TAG = "AssetDataCache"
    // [V68b-2] Ограничиваем параллельный парсинг `.obj` на холодном старте (≤ 2),
    // чтобы не создавать пик аллокаций и не триггерить lowmemorykiller.
    private const val MAX_PRELOAD_CONCURRENCY = 2
    private val preloadDispatcher = Dispatchers.Default.limitedParallelism(MAX_PRELOAD_CONCURRENCY)

    private val meshes = ConcurrentHashMap<String, MeshData>()
    // [V65f] Компактный буфер предзагрузки (16 МБ вместо 64 МБ): хранит только
    // IO-предзагруженные битмапы кораблей до первой заливки в GPU, после чего
    // `takeOrDecodeBitmap` забирает владение и немедленно освобождает Bitmap.
    private val bitmaps = object : LruCache<String, Bitmap>(16 * 1024 * 1024) {
        override fun sizeOf(key: String, value: Bitmap): Int = value.byteCount.coerceAtLeast(1)

        override fun entryRemoved(
            evicted: Boolean,
            key: String,
            oldValue: Bitmap,
            newValue: Bitmap?,
        ) {
            if (evicted && oldValue !== newValue && !oldValue.isRecycled) {
                oldValue.recycle()
            }
        }
    }
    private val missingAssets = ConcurrentHashMap<String, Boolean>()
    private val locks = ConcurrentHashMap<String, Any>()
    private val preloadStarted = AtomicBoolean(false)

    @Volatile
    private var otaSource: OtaAssetSource? = null

    /**
     * Bumped whenever downloaded assets change. Renderers compare it against
     * their own copy and drop GPU textures / decoded bitmaps, so a fresh pack is
     * picked up without restarting the app and without leaking GL objects.
     */
    @Volatile
    var otaGeneration: Long = 0L
        private set

    @Volatile
    var isPreloaded: Boolean = false
        private set

    /**
     * True while the initial OTA sync is populating an empty cache.
     * Suppresses expected [java.io.FileNotFoundException] warnings for OTA-only
     * textures until the sync completes.
     */
    @Volatile
    var isInitialOtaSyncActive: Boolean = false
        private set

    fun setInitialOtaSyncActive(active: Boolean) {
        isInitialOtaSyncActive = active
    }

    /** Installs the OTA lookup; pass null to disable it and use APK assets only. */
    fun installOtaSource(source: OtaAssetSource?) {
        otaSource = source
    }

    /**
     * Drops cached decoded bitmaps and "missing" markers for a new OTA
     * generation. GL textures are released by their owning provider on the GL
     * thread, which also re-uploads from the new bytes.
     */
    fun notifyOtaChanged() {
        otaGeneration += 1
        bitmaps.evictAll()
        missingAssets.clear()
        Log.i(TAG, "OTA assets changed (generation $otaGeneration)")
    }

    fun preloadAllAsync(assets: AssetManager, scope: CoroutineScope) {
        if (!preloadStarted.compareAndSet(false, true)) return
        scope.launch(preloadDispatcher) {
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
                        async(preloadDispatcher) {
                            semaphore.withPermit {
                                getOrLoadMesh(assets, asset.modelPath)
                                asset.diffusePath?.let { getOrLoadBitmap(assets, it) }
                                asset.emissivePath?.let { getOrLoadBitmap(assets, it) }
                            }
                        }
                    }.awaitAll()
                }
                isPreloaded = true
                Log.i(TAG, "Preloaded ${meshes.size} OBJ meshes and ${bitmaps.size()} textures (max concurrency=$MAX_PRELOAD_CONCURRENCY)")
            }
        }
    }

    fun preloadPlanetTextures(assets: AssetManager, scope: CoroutineScope, planets: List<com.voidalliances.core.model.Planet>) {
        if (planets.isEmpty()) return
        scope.launch(Dispatchers.IO) {
            runCatching {
                planets.forEach { planet ->
                    val textures = PlanetTextureCatalog.forPlanet(planet)
                    getOrLoadBitmap(assets, textures.dayMap)
                    textures.normalMap?.let { getOrLoadBitmap(assets, it) }
                    textures.maskMap?.let { getOrLoadBitmap(assets, it) }
                    textures.cloudMap?.let { getOrLoadBitmap(assets, it) }
                }
            }.onFailure { error ->
                Log.w(TAG, "Planet texture preload failed: $error")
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
                decodeBitmap(assets, assetPath)
            }.onSuccess { bmp ->
                if (bmp != null) {
                    bitmaps.put(assetPath, bmp)
                } else {
                    missingAssets[assetPath] = true
                }
            }.onFailure { error ->
                missingAssets[assetPath] = true
                val suppressOtaNoise = isInitialOtaSyncActive && error is java.io.FileNotFoundException
                if (!suppressOtaNoise) {
                    Log.w(TAG, "Bitmap $assetPath unavailable ($error)")
                }
            }.getOrNull()
        }
    }

    /**
     * [V65f] Забирает предзагруженный `Bitmap` из staging-кэша (с передачей
     * исключительного владения вызывающему) или декодирует его напрямую с диска/OTA
     * БЕЗ удержания в CPU-кэше. Вызывающий обязан вызвать `bitmap.recycle()`
     * сразу после `GLUtils.texImage2D`.
     */
    fun takeOrDecodeBitmap(
        assets: AssetManager,
        assetPath: String,
        lowRam: Boolean = false,
    ): Bitmap? {
        if (missingAssets.containsKey(assetPath)) return null
        val lock = locks.getOrPut(assetPath) { Any() }
        return synchronized(lock) {
            if (missingAssets.containsKey(assetPath)) return@synchronized null
            val staged = bitmaps.remove(assetPath)
            if (staged != null && !staged.isRecycled) {
                return@synchronized staged
            }
            runCatching {
                decodeBitmap(assets, assetPath, lowRam = lowRam)
            }.onSuccess { bmp ->
                if (bmp == null) missingAssets[assetPath] = true
            }.onFailure { error ->
                missingAssets[assetPath] = true
                val suppressOtaNoise = isInitialOtaSyncActive && error is java.io.FileNotFoundException
                if (!suppressOtaNoise) {
                    Log.w(TAG, "Bitmap $assetPath unavailable ($error)")
                }
            }.getOrNull()
        }
    }

    /**
     * Decodes an OTA-cached texture when one is present and verified, otherwise
     * the copy bundled in the APK. A broken download (bad PNG, unreadable file)
     * degrades to the bundled asset instead of failing the scene.
     */
    private fun decodeBitmap(
        assets: AssetManager,
        assetPath: String,
        lowRam: Boolean = false,
    ): Bitmap? {
        // Cloud RGBA maps and 8-bit data maps (normals, packed RGB masks) require
        // full ARGB_8888 precision; opaque diffuse maps stay compact in RGB_565.
        val needsFullPrecision = assetPath.contains("clouds_") ||
            assetPath.endsWith("_mask.webp") ||
            assetPath.endsWith("_normal.webp")
        val options = BitmapFactory.Options().apply {
            inPreferredConfig = if (needsFullPrecision) Bitmap.Config.ARGB_8888 else Bitmap.Config.RGB_565
            inScaled = false
            inMutable = false
            // [V65f] На low-RAM устройствах даунсемплим 2K albedo-карты планет в 1K,
            // не снижая чёткость на флагманах вроде Galaxy S23.
            if (lowRam && assetPath.startsWith("textures/planets/") && assetPath.endsWith("_albedo.webp")) {
                inSampleSize = 2
            }
        }
        val cached = runCatching { otaSource?.open(assetPath) }.getOrNull()
        if (cached != null) {
            val decoded = cached.use { stream -> BitmapFactory.decodeStream(stream, null, options) }
            if (decoded != null) return decoded
            Log.w(TAG, "OTA bitmap $assetPath did not decode, using the APK copy")
        }
        return assets.open(assetPath).use { stream ->
            BitmapFactory.decodeStream(stream, null, options)
        }
    }
}
