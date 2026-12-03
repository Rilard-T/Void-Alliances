package com.voidalliances.app.ota

import android.util.Log
import com.voidalliances.app.debug.DevLog
import com.voidalliances.core.ota.OtaArchive
import com.voidalliances.core.ota.OtaAsset
import com.voidalliances.core.ota.OtaAssetCache
import com.voidalliances.core.ota.OtaCommitResult
import com.voidalliances.core.ota.OtaManifestParser
import com.voidalliances.core.ota.OtaManifestResult
import com.voidalliances.core.ota.Sha256
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.net.HttpURLConnection
import java.net.URL

/** Download progress reported to the settings UI. */
data class OtaProgress(
    val completed: Int,
    val total: Int,
    val currentAsset: String?,
    val downloadedBytes: Long = 0,
    val totalBytes: Long = 0,
) {
    val fraction: Float? get() = when {
        totalBytes > 0 -> (downloadedBytes.toFloat() / totalBytes).coerceIn(0f, 1f)
        total > 0 -> (completed.toFloat() / total).coerceIn(0f, 1f)
        else -> null
    }
}

sealed interface OtaSyncResult {
    data class UpToDate(val version: Int, val assets: Int) : OtaSyncResult
    data class Updated(val version: Int, val downloaded: Int, val bytes: Long) : OtaSyncResult
    data class Failed(val message: String) : OtaSyncResult
}

/**
 * Fetches a manifest and every asset it lists into an [OtaAssetCache].
 *
 * Runs entirely on [Dispatchers.IO] with explicit connect/read timeouts, so a
 * slow or dead server never blocks the UI or the GL thread. Each payload is
 * streamed to a staging file, hashed, and only then moved into place; a failure
 * keeps whatever was already valid and leaves the APK assets serving the rest.
 *
 * `.zip` packs are downloaded once per URL and verified against the manifest's
 * archive digest before any member is extracted. Progress is reported both while
 * the bytes are being received and while members are being committed.
 */
class OtaDownloader(
    private val cache: OtaAssetCache,
    private val manifestUrl: String,
) {

    suspend fun sync(onProgress: (OtaProgress) -> Unit): OtaSyncResult = withContext(Dispatchers.IO) {
        if (manifestUrl.isBlank()) return@withContext OtaSyncResult.Failed("URL манифеста не задан")

        val manifestText = when (val fetched = fetchManifest()) {
            is ManifestFetch.Ok -> fetched.text
            is ManifestFetch.Error -> return@withContext OtaSyncResult.Failed(fetched.reason)
        }
        val remote = when (val parsed = OtaManifestParser.parse(manifestText)) {
            is OtaManifestResult.Valid -> parsed.manifest
            is OtaManifestResult.Invalid -> return@withContext OtaSyncResult.Failed(parsed.reason)
        }

        val cached = cache.cachedManifest()
        if (cached != null && remote.version < cached.version) {
            // Never downgrade: keep the newer, already verified pack.
            return@withContext OtaSyncResult.UpToDate(cached.version, cached.assets.size)
        }

        val pending = cache.pendingAssets(remote)
        if (pending.isEmpty()) {
            cache.saveManifest(remote)
            onProgress(OtaProgress(0, 0, null, 0, 0))
            return@withContext OtaSyncResult.UpToDate(remote.version, remote.assets.size)
        }

        val standaloneBytes = pending.filterNot { it.isArchiveMember }.sumOf { it.size.coerceAtLeast(0L) }
        val archiveUrls = pending.mapNotNull { it.archive }.distinct()
        val archiveBytes = archiveUrls.sumOf { url ->
            remote.archives.firstOrNull { it.url == url }?.size?.coerceAtLeast(0L)
                ?: pending.filter { it.archive == url }.sumOf { it.size.coerceAtLeast(0L) }
        }
        val totalBytes = (standaloneBytes + archiveBytes).coerceAtLeast(1L)

        var downloaded = 0
        var bytes = 0L
        var processed = 0
        onProgress(OtaProgress(processed, pending.size, null, bytes, totalBytes))

        fun step(asset: OtaAsset) {
            processed += 1
            onProgress(OtaProgress(processed, pending.size, asset.path, bytes, totalBytes))
        }

        // Standalone files first: one request per asset.
        for (asset in pending.filterNot { it.isArchiveMember }) {
            step(asset)
            val staged = cache.newStagingFile()
            try {
                val received = download(asset.url, staged, MAX_ASSET_BYTES) { current ->
                    onProgress(OtaProgress(processed, pending.size, asset.path, bytes + current, totalBytes))
                }
                if (asset.size >= 0 && received != asset.size) {
                    return@withContext OtaSyncResult.Failed(
                        "${asset.path}: получено $received байт из ${asset.size}, SHA-256 не проверялся"
                    )
                }
                when (val commit = cache.commitStagedFile(asset, staged)) {
                    is OtaCommitResult.Committed -> Unit
                    is OtaCommitResult.Rejected ->
                        return@withContext OtaSyncResult.Failed("${asset.path}: ${commit.reason}")
                }
                downloaded += 1
                bytes += received
                onProgress(OtaProgress(processed, pending.size, asset.path, bytes, totalBytes))
            } catch (error: Exception) {
                runCatching { staged.delete() }
                return@withContext OtaSyncResult.Failed("${asset.path}: ${describe(error)}")
            }
        }

        // Archive members: download each pack once, verify it, then extract members.
        pending.filter { it.isArchiveMember }
            .groupBy { it.archive.orEmpty() }
            .forEach { (archiveUrl, members) ->
                val archive = remote.archives.firstOrNull { it.url == archiveUrl }
                    ?: return@withContext OtaSyncResult.Failed("архив $archiveUrl не объявлен в манифесте")
                val archiveFile = cache.newStagingFile(".zip")
                try {
                    val received = download(archive.url, archiveFile, MAX_ARCHIVE_BYTES) { current ->
                        onProgress(OtaProgress(processed, pending.size, archive.url, bytes + current, totalBytes))
                    }
                    if (archive.size >= 0 && received != archive.size) {
                        error("архив ${archive.url}: получено $received байт из ${archive.size}, SHA-256 не проверялся")
                    }
                    val expectedHash = Sha256.normalize(archive.sha256)
                        ?: error("архив ${archive.url}: некорректный SHA-256")
                    val actualHash = Sha256.of(archiveFile)
                    if (actualHash != expectedHash) {
                        error("архив ${archive.url}: SHA-256 не совпадает (ожидался $expectedHash, получен $actualHash)")
                    }
                    DevLog.info(TAG, "OTA archive verified: url=${archive.url}, bytes=$received, sha256=$actualHash")

                    bytes += received
                    for (asset in members) {
                        step(asset)
                        when (val commit = cache.commitArchiveMember(asset, archiveFile)) {
                            is OtaCommitResult.Committed -> {
                                downloaded += 1
                                onProgress(OtaProgress(processed, pending.size, asset.path, bytes, totalBytes))
                            }
                            is OtaCommitResult.Rejected ->
                                return@withContext OtaSyncResult.Failed("${asset.path}: ${commit.reason}")
                        }
                    }
                } catch (error: Exception) {
                    return@withContext OtaSyncResult.Failed("архив ${archive.url}: ${describe(error)}")
                } finally {
                    runCatching { archiveFile.delete() }
                }
            }

        val remaining = cache.pendingAssets(remote)
        if (remaining.isNotEmpty()) {
            return@withContext OtaSyncResult.Failed(
                "не установлены ${remaining.size} из ${pending.size}: ${remaining.joinToString { it.path }}"
            )
        }

        onProgress(OtaProgress(pending.size, pending.size, null, bytes, totalBytes))
        // Files that disappeared from the manifest are no longer served.
        cached?.assets
            ?.filterNot { old -> remote.assets.any { it.path == old.path } }
            ?.forEach { stale -> cache.discard(stale.path) }
        cache.saveManifest(remote)
        DevLog.info(TAG, "OTA sync completed: downloaded=$downloaded, bytes=$bytes, totalBytes=$totalBytes")
        OtaSyncResult.Updated(remote.version, downloaded, bytes)
    }

    private fun download(url: String, target: File, maxBytes: Long, onProgress: (Long) -> Unit = {}): Long {
        var current = url
        var redirects = 0
        while (true) {
            val connection = (URL(current).openConnection() as HttpURLConnection).apply {
                requestMethod = "GET"
                connectTimeout = CONNECT_TIMEOUT_MS
                readTimeout = READ_TIMEOUT_MS
                instanceFollowRedirects = false
                setRequestProperty("Accept-Encoding", "identity")
                setRequestProperty("User-Agent", "VoidAlliances-OTA/1")
            }
            try {
                val code = connection.responseCode
                if (code in 300..399) {
                    val location = connection.getHeaderField("Location")
                        ?: error("HTTP $code без Location")
                    connection.disconnect()
                    if (redirects >= MAX_REDIRECTS) error("слишком много перенаправлений")
                    redirects += 1
                    current = URL(URL(current), location).toString()
                    continue
                }
                if (code !in 200..299) error("HTTP $code")
                val declared = connection.contentLengthLong
                if (declared in 1..maxBytes) {
                    // Keep the UI honest even before the first read callback.
                    onProgress(0)
                }
                if (declared > maxBytes) error("файл больше лимита (${declared} байт)")

                target.parentFile?.mkdirs()
                var total = 0L
                connection.inputStream.use { input ->
                    target.outputStream().use { output ->
                        val buffer = ByteArray(DEFAULT_BUFFER_SIZE)
                        while (true) {
                            val read = input.read(buffer)
                            if (read <= 0) break
                            total += read
                            if (total > maxBytes) error("файл больше лимита")
                            output.write(buffer, 0, read)
                            onProgress(total)
                        }
                        output.flush()
                    }
                }
                if (declared in 1..Long.MAX_VALUE && total != declared) {
                    error("получено $total байт из $declared")
                }
                return total
            } finally {
                runCatching { connection.disconnect() }
            }
        }
    }

    private fun fetchManifest(): ManifestFetch {
        val staged = cache.newStagingFile(".json")
        return try {
            download(manifestUrl, staged, MAX_MANIFEST_BYTES)
            ManifestFetch.Ok(staged.readText())
        } catch (error: Exception) {
            ManifestFetch.Error("манифест недоступен ($manifestUrl): ${describe(error)}")
        } finally {
            runCatching { staged.delete() }
        }
    }

    private fun describe(error: Exception): String =
        error.message ?: error::class.simpleName ?: "ошибка сети"

    private sealed interface ManifestFetch {
        data class Ok(val text: String) : ManifestFetch
        data class Error(val reason: String) : ManifestFetch
    }

    private companion object {
        const val TAG = "OtaDownloader"
        const val CONNECT_TIMEOUT_MS = 10_000
        const val READ_TIMEOUT_MS = 60_000
        const val MAX_MANIFEST_BYTES = 1L * 1024 * 1024
        const val MAX_REDIRECTS = 5
        const val MAX_ASSET_BYTES = 64L * 1024 * 1024
        const val MAX_ARCHIVE_BYTES = 256L * 1024 * 1024
    }
}
