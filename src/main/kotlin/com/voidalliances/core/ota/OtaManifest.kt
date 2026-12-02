package com.voidalliances.core.ota

import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import java.io.File

/**
 * Compact description of an over-the-air 2D asset pack.
 *
 * ```json
 * {
 *   "version": 7,
 *   "revision": "2026-12-02",
 *   "archives": [
 *     { "url": "https://example.com/ota/bridges.zip",
 *       "size": 812345, "sha256": "1ab3…" }
 *   ],
 *   "assets": [
 *     { "path": "textures/planets/planet_terran.png",
 *       "url": "https://example.com/ota/planet_terran.png",
 *       "size": 1843200, "sha256": "9f2c…" },
 *     { "path": "bridges/bridge_aegis.png",
 *       "archive": "https://example.com/ota/bridges.zip",
 *       "archivePath": "bridge_aegis.png",
 *       "size": 41002, "sha256": "77e0…" }
 *   ]
 * }
 * ```
 *
 * `path` mirrors the APK asset layout (`textures/planets/...`, `bridges/...`,
 * `content/...`), so a cached file can replace its bundled twin one-to-one.
 *
 * `sha256`/`size` always describe the file that lands in the cache. Assets
 * stored in a `.zip` name it with [OtaAsset.archive]; the pack's own hash is
 * listed in [OtaManifest.archives], so both the archive and every extracted
 * file are verified independently.
 */
@Serializable
data class OtaManifest(
    val version: Int,
    val revision: String = "",
    val archives: List<OtaArchive> = emptyList(),
    val assets: List<OtaAsset> = emptyList(),
) {
    val declaredBytes: Long get() = assets.filter { it.size > 0 }.sumOf { it.size }

    fun archiveFor(asset: OtaAsset): OtaArchive? =
        asset.archive?.let { url -> archives.firstOrNull { it.url == url } }
}

/** A `.zip` pack that several [OtaAsset] entries can share. */
@Serializable
data class OtaArchive(
    val url: String,
    val sha256: String,
    val size: Long = -1,
)

/** One downloadable asset inside [OtaManifest]. */
@Serializable
data class OtaAsset(
    /** Relative, APK-parallel key, e.g. `textures/planets/planet_ice.png`. */
    val path: String,
    /** Direct `http(s)` location for a standalone file; empty for archive members. */
    val url: String = "",
    /** SHA-256 of the file that is stored under [path], never of the archive. */
    val sha256: String,
    /** Expected file size in bytes, `-1` when the server does not publish it. */
    val size: Long = -1,
    /** URL of the `.zip` that contains this file, or null for a standalone file. */
    val archive: String? = null,
    /** Member name inside [archive]. */
    val archivePath: String? = null,
) {
    val isArchiveMember: Boolean get() = archive != null
}

/** Parse outcome; a malformed manifest must never crash the caller. */
sealed interface OtaManifestResult {
    data class Valid(val manifest: OtaManifest) : OtaManifestResult
    data class Invalid(val reason: String) : OtaManifestResult
}

/**
 * Strict but forward-compatible reader for [OtaManifest].
 *
 * Unknown JSON fields are ignored so a newer server can add metadata without
 * breaking older clients, while anything that could escape the cache directory
 * or bypass integrity checks is rejected outright.
 */
object OtaManifestParser {

    /** Sanity ceiling: a real pack has dozens of entries, not thousands. */
    const val MAX_ASSETS: Int = 512

    private val json = Json {
        ignoreUnknownKeys = true
        isLenient = false
        encodeDefaults = true
        prettyPrint = false
    }

    fun parseOrNull(text: String): OtaManifest? =
        (parse(text) as? OtaManifestResult.Valid)?.manifest

    fun parse(text: String): OtaManifestResult {
        if (text.isBlank()) return OtaManifestResult.Invalid("пустой манифест")
        if (text.length > MAX_MANIFEST_CHARS) return OtaManifestResult.Invalid("манифест слишком большой")

        val manifest = runCatching { json.decodeFromString(OtaManifest.serializer(), text) }
            .getOrElse { error -> return OtaManifestResult.Invalid("некорректный JSON: ${error.message}") }

        if (manifest.version <= 0) return OtaManifestResult.Invalid("version должна быть > 0")
        if (manifest.assets.size > MAX_ASSETS) {
            return OtaManifestResult.Invalid("слишком много ассетов (${manifest.assets.size})")
        }

        val seen = HashSet<String>(manifest.assets.size)
        for (asset in manifest.assets) {
            validateAsset(asset, manifest)?.let { return OtaManifestResult.Invalid(it) }
            if (!seen.add(asset.path)) {
                return OtaManifestResult.Invalid("дубликат пути ${asset.path}")
            }
        }
        val archiveUrls = HashSet<String>(manifest.archives.size)
        for (archive in manifest.archives) {
            if (!isHttpUrl(archive.url)) return OtaManifestResult.Invalid("недопустимый URL архива")
            if (Sha256.normalize(archive.sha256) == null) return OtaManifestResult.Invalid("некорректный SHA-256 архива")
            if (archive.size < -1) return OtaManifestResult.Invalid("некорректный размер архива")
            if (!archiveUrls.add(archive.url)) return OtaManifestResult.Invalid("дубликат архива") }
        return OtaManifestResult.Valid(manifest)
    }

    fun encode(manifest: OtaManifest): String =
        json.encodeToString(OtaManifest.serializer(), manifest)

    /** Null when [asset] is acceptable, otherwise a human-readable reason. */
    private fun validateAsset(asset: OtaAsset, manifest: OtaManifest): String? {
        if (OtaPaths.sanitize(asset.path) == null) return "недопустимый путь ассета '${asset.path}'"
        if (Sha256.normalize(asset.sha256) == null) return "некорректный SHA-256 для ${asset.path}"
        if (asset.size < -1) return "некорректный размер для ${asset.path}"

        val archive = asset.archive
        if (archive == null) {
            if (asset.archivePath != null) return "archivePath без archive для ${asset.path}"
            if (!isHttpUrl(asset.url)) return "недопустимый URL для ${asset.path}"
            return null
        }

        if (!isHttpUrl(archive)) return "недопустимый URL архива для ${asset.path}"
        if (manifest.archiveFor(asset) == null) return "архив для ${asset.path} не объявлен в archives"
        if (asset.url.isNotEmpty()) return "${asset.path}: укажите url или archive, но не оба"
        val member = asset.archivePath ?: return "${asset.path}: отсутствует archivePath"
        if (OtaPaths.sanitize(member) == null) return "недопустимый archivePath для ${asset.path}"
        return null
    }

    private fun isHttpUrl(url: String): Boolean {
        if (url.isBlank() || url.length > 2048 || url.any { it.isWhitespace() }) return false
        val lower = url.lowercase()
        return lower.startsWith("https://") || lower.startsWith("http://")
    }

    private const val MAX_MANIFEST_CHARS = 1_048_576
}

/**
 * Path handling shared by the manifest parser, the cache and the renderers.
 *
 * Only relative, slash-separated keys made of `[A-Za-z0-9._-]` survive, so a
 * hostile manifest can never write outside the OTA directory (`../`, absolute
 * paths, drive letters, encoded separators and symlink-ish tricks are dropped).
 */
object OtaPaths {

    private val SAFE = Regex("^[A-Za-z0-9._-]+(/[A-Za-z0-9._-]+)*$")

    /** Normalised relative key, or null when [raw] is not safe to store. */
    fun sanitize(raw: String): String? {
        val value = raw.trim()
        if (value.isEmpty() || value.length > 200) return null
        if (value.startsWith("/") || value.contains('\\') || value.contains('\u0000')) return null
        if (!SAFE.matches(value)) return null
        val segments = value.split('/')
        if (segments.any { it == "." || it == ".." || it.isEmpty() }) return null
        if (segments.any { it.length > 100 }) return null
        return value
    }

    /**
     * Resolves [raw] inside [root] and proves the result stays there, even if a
     * symlink or a stale directory already exists on disk.
     */
    fun resolve(root: File, raw: String): File? {
        val safe = sanitize(raw) ?: return null
        val rootPath = runCatching { root.canonicalFile }.getOrNull() ?: return null
        val target = File(rootPath, safe)
        val targetPath = runCatching { target.canonicalFile }.getOrNull() ?: return null
        val prefix = rootPath.path + File.separator
        if (targetPath.path != rootPath.path && !targetPath.path.startsWith(prefix)) return null
        return target
    }
}
