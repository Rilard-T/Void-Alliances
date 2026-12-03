package com.voidalliances.core.ota

import java.io.File
import java.io.InputStream
import java.nio.file.Files
import java.nio.file.StandardCopyOption
import java.util.concurrent.ConcurrentHashMap
import java.util.zip.ZipFile

/** Snapshot shown in the settings UI. */
data class OtaCacheStats(
    val version: Int = 0,
    val revision: String = "",
    val declaredAssets: Int = 0,
    val storedAssets: Int = 0,
    val storedBytes: Long = 0,
) {
    val isEmpty: Boolean get() = version == 0 || storedAssets == 0
}

sealed interface OtaCommitResult {
    data object Committed : OtaCommitResult
    data class Rejected(val reason: String) : OtaCommitResult
}

/**
 * On-disk OTA asset cache rooted at `<filesDir>/ota_assets`.
 *
 * Layout:
 * ```
 * ota_assets/
 *   manifest_cache.json        the manifest whose files are all present
 *   textures/planets/…png      mirrors the APK asset tree
 *   bridges/…png
 *   .staging/                  partial downloads, never served
 * ```
 *
 * Every write goes to a temporary file and is moved into place with
 * `ATOMIC_MOVE` only after its size and SHA-256 match the manifest, so a broken
 * network or a truncated server response can never leave a corrupt asset that
 * the renderer would pick up. Reads re-verify the digest once per process, so a
 * file corrupted outside the app (or by a power cut) degrades to the APK asset.
 *
 * The class is deliberately Android-free: it only uses `java.io`/`java.nio` and
 * is exercised by plain JVM unit tests.
 */
class OtaAssetCache(val root: File) {

    private val stagingDir = File(root, STAGING_DIR)

    /** path -> sha256 already verified in this process (avoid re-hashing every frame). */
    private val verified = ConcurrentHashMap<String, String>()

    val manifestFile: File get() = File(root, MANIFEST_CACHE_NAME)

    /** Manifest currently backing the cache, or null when nothing valid is stored. */
    fun cachedManifest(): OtaManifest? {
        if (!manifestFile.isFile) return null
        val text = runCatching { manifestFile.readText() }.getOrNull() ?: return null
        return OtaManifestParser.parseOrNull(text)
    }

    /** Persists [manifest] atomically; the cache is only usable once this succeeds. */
    fun saveManifest(manifest: OtaManifest): Boolean =
        atomicWrite(manifestFile, OtaManifestParser.encode(manifest).toByteArray())

    /** File for [path] after digest verification, or null to fall back to the APK. */
    fun verifiedFile(path: String): File? = verifiedFile(path, cachedManifest()?.assets?.firstOrNull { it.path == path })

    fun verifiedFile(asset: OtaAsset): File? = verifiedFile(asset.path, asset)

    /** Absolute target for [path] inside the cache, or null for an unsafe key. */
    fun targetFile(path: String): File? = OtaPaths.resolve(root, path)

    /** True when [asset] is already stored and matches its declared hash and size. */
    fun isSatisfied(asset: OtaAsset): Boolean = verifiedFile(asset) != null

    /** Entries of [manifest] that still have to be downloaded. */
    fun pendingAssets(manifest: OtaManifest): List<OtaAsset> =
        manifest.assets.filterNot { isSatisfied(it) }

    fun readBytes(path: String): ByteArray? = runCatching { verifiedFile(path)?.readBytes() }.getOrNull()

    fun openStream(path: String): InputStream? = runCatching { verifiedFile(path)?.inputStream() }.getOrNull()

    /** Fresh temporary file for a download, always inside the cache directory tree. */
    fun newStagingFile(suffix: String = ".tmp"): File {
        stagingDir.mkdirs()
        return File.createTempFile("dl_", suffix, stagingDir)
    }

    /**
     * Verifies a staged download and moves it to [asset]'s path.
     *
     * The temporary file is deleted on every failure path, so `.staging` never
     * grows with broken downloads.
     */
    fun commitStagedFile(asset: OtaAsset, staged: File): OtaCommitResult {
        if (!staged.isFile) return reject(staged, "временный файл отсутствует")
        val expectedSize = asset.size
        if (expectedSize >= 0 && staged.length() != expectedSize) {
            return reject(staged, "размер ${staged.length()} != $expectedSize")
        }
        val expectedHash = Sha256.normalize(asset.sha256)
            ?: return reject(staged, "некорректный SHA-256 в манифесте")
        val actual = Sha256.of(staged) ?: return reject(staged, "не удалось прочитать загрузку")
        if (actual != expectedHash) return reject(staged, "SHA-256 не совпадает")
        return moveIntoPlace(asset.path, staged, expectedHash)
    }

    /** Stores [bytes] as [path] after checking them against the manifest entry. */
    fun commitBytes(asset: OtaAsset, bytes: ByteArray): OtaCommitResult {
        if (asset.size >= 0 && bytes.size.toLong() != asset.size) {
            return OtaCommitResult.Rejected("размер ${bytes.size} != ${asset.size}")
        }
        val expected = Sha256.normalize(asset.sha256)
            ?: return OtaCommitResult.Rejected("некорректный SHA-256 в манифесте")
        if (Sha256.of(bytes) != expected) return OtaCommitResult.Rejected("SHA-256 не совпадает")
        return writeAsset(asset.path, bytes, expected)
    }

    /**
     * Extracts [OtaAsset.archivePath] from an already verified archive and stores
     * it under [OtaAsset.path].
     *
     * The archive digest is checked by the caller; the extracted member is then
     * verified against its own [OtaAsset.sha256]/[OtaAsset.size] before the
     * atomic write, so a swapped archive cannot inject a foreign texture.
     */
    fun commitArchiveMember(asset: OtaAsset, archive: File): OtaCommitResult {
        val memberPath = asset.archivePath
            ?: return OtaCommitResult.Rejected("у ${asset.path} нет archivePath")
        val bytes = runCatching {
            ZipFile(archive).use { zip ->
                val entry = zip.getEntry(memberPath)
                    ?: return OtaCommitResult.Rejected("в архиве нет $memberPath")
                zip.getInputStream(entry).use { it.readBytes() }
            }
        }.getOrElse { error ->
            return OtaCommitResult.Rejected("не удалось распаковать архив: ${error.message}")
        }
        return commitBytes(asset, bytes)
    }

    /** Drops one cached file and forgets its verification. */
    fun discard(path: String) {
        verified.remove(path)
        targetFile(path)?.let { file -> runCatching { file.delete() } }
    }

    /** Removes every downloaded asset and the manifest, returning to the APK set. */
    fun reset() {
        verified.clear()
        runCatching { manifestFile.delete() }
        runCatching {
            root.listFiles()?.forEach { child ->
                if (child.name == MANIFEST_CACHE_NAME) return@forEach
                child.deleteRecursively()
            }
        }
    }

    fun stats(): OtaCacheStats {
        val manifest = cachedManifest() ?: return OtaCacheStats()
        var stored = 0
        var bytes = 0L
        manifest.assets.forEach { asset ->
            val file = targetFile(asset.path)
            if (file != null && file.isFile) {
                stored += 1
                bytes += file.length()
            }
        }
        return OtaCacheStats(
            version = manifest.version,
            revision = manifest.revision,
            declaredAssets = manifest.assets.size,
            storedAssets = stored,
            storedBytes = bytes,
        )
    }

    /**
     * Resolves, verifies and (on mismatch) deletes a cached asset.
     *
     * [entry] comes either from the cached manifest or from a freshly fetched
     * one, which lets the downloader skip files that are already correct.
     */
    fun verifiedFile(path: String, entry: OtaAsset?): File? {
        val file = targetFile(path) ?: return null
        if (!file.isFile) return null
        // Without a manifest entry there is nothing to verify against: the file
        // is untrusted and must not be served.
        val asset = entry ?: return null
        if (asset.size >= 0 && file.length() != asset.size) {
            discard(path)
            return null
        }
        val expected = Sha256.normalize(asset.sha256) ?: return null
        if (verified[path] != expected) {
            val actual = Sha256.of(file) ?: return null
            if (actual != expected) {
                discard(path)
                return null
            }
            verified[path] = expected
        }
        return file
    }

    private fun writeAsset(path: String, bytes: ByteArray, verifiedHash: String?): OtaCommitResult {
        val target = targetFile(path)
            ?: return OtaCommitResult.Rejected("недопустимый путь $path")
        if (!atomicWrite(target, bytes)) return OtaCommitResult.Rejected("не удалось записать $path")
        if (verifiedHash != null) verified[path] = verifiedHash
        return OtaCommitResult.Committed
    }

    private fun moveIntoPlace(path: String, staged: File, expectedHash: String): OtaCommitResult {
        val target = targetFile(path)
            ?: return reject(staged, "недопустимый путь $path")
        return runCatching {
            target.parentFile?.mkdirs()
            moveAtomic(staged, target)
            verified[path] = expectedHash
            OtaCommitResult.Committed
        }.getOrElse { error ->
            reject(staged, "не удалось заменить $path: ${error.message}")
        }
    }

    private fun reject(staged: File, reason: String): OtaCommitResult {
        runCatching { staged.delete() }
        return OtaCommitResult.Rejected(reason)
    }

    private fun atomicWrite(target: File, bytes: ByteArray): Boolean {
        target.parentFile?.mkdirs()
        stagingDir.mkdirs()
        val temp = File.createTempFile(target.name + "_", ".part", stagingDir)
        return runCatching {
            temp.writeBytes(bytes)
            moveAtomic(temp, target)
            true
        }.getOrElse {
            runCatching { temp.delete() }
            false
        }
    }

    companion object {
        const val MANIFEST_CACHE_NAME = "manifest_cache.json"
        const val STAGING_DIR = ".staging"

        /**
         * Replaces [target] with [source] atomically where the filesystem allows
         * it, falling back to a rename so an interrupted copy never leaves a
         * half-written asset in place.
         */
        private fun moveAtomic(source: File, target: File) {
            target.parentFile?.mkdirs()
            val moved = runCatching {
                Files.move(
                    source.toPath(),
                    target.toPath(),
                    StandardCopyOption.REPLACE_EXISTING,
                    StandardCopyOption.ATOMIC_MOVE,
                )
            }.isSuccess
            if (moved) return
            if (target.exists() && !target.delete()) error("cannot replace ${target.name}")
            if (!source.renameTo(target)) error("cannot move ${source.name}")
        }
    }
}
