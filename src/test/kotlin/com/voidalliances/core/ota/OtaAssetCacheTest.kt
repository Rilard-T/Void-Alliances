package com.voidalliances.core.ota

import java.io.File
import java.nio.file.Files
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

class OtaAssetCacheTest {

    private val tempDirs = mutableListOf<File>()

    private fun cache(): OtaAssetCache {
        val dir = Files.createTempDirectory("ota-cache-test").toFile()
        tempDirs += dir
        return OtaAssetCache(dir)
    }

    private fun asset(
        path: String = "textures/planets/planet_ice.png",
        bytes: ByteArray = "planet".toByteArray(),
        size: Long = bytes.size.toLong(),
        archivePath: String? = null,
    ) = OtaAsset(
        path = path,
        url = "https://cdn.example.com/$path",
        sha256 = Sha256.of(bytes),
        size = size,
        archivePath = archivePath,
    )

    @AfterTest
    fun cleanup() {
        tempDirs.forEach { it.deleteRecursively() }
    }

    @Test
    fun `commits verified bytes atomically and serves them`() {
        val cache = cache()
        val bytes = "planet-v2".toByteArray()
        val entry = asset(bytes = bytes)
        assertTrue(cache.commitBytes(entry, bytes) is OtaCommitResult.Committed)
        assertTrue(cache.saveManifest(OtaManifest(7, "r7", assets = listOf(entry))))

        assertEquals("planet-v2", cache.readBytes(entry.path)?.decodeToString())
        assertEquals(1, cache.stats().storedAssets)
        assertEquals(bytes.size.toLong(), cache.stats().storedBytes)
        assertEquals(7, cache.stats().version)
        // No partial file survives a successful commit.
        assertFalse(File(cache.root, OtaAssetCache.STAGING_DIR).walk().any { it.isFile })
    }

    @Test
    fun `rejects a payload whose sha256 does not match`() {
        val cache = cache()
        val good = "good".toByteArray()
        val entry = asset(bytes = good)
        assertTrue(cache.commitBytes(entry, good) is OtaCommitResult.Committed)
        cache.saveManifest(OtaManifest(1, "r1", assets = listOf(entry)))

        val rejected = cache.commitBytes(entry, "evil".toByteArray())
        assertTrue(rejected is OtaCommitResult.Rejected)
        // The previously valid asset is untouched.
        assertEquals("good", cache.readBytes(entry.path)?.decodeToString())
    }

    @Test
    fun `rejects a payload with the wrong size and keeps the old file`() {
        val cache = cache()
        val bytes = "0123456789".toByteArray()
        val entry = asset(bytes = bytes)
        cache.commitBytes(entry, bytes)
        cache.saveManifest(OtaManifest(1, "r1", assets = listOf(entry)))
        val wrongSize = entry.copy(size = bytes.size.toLong() + 1)
        assertTrue(cache.commitBytes(wrongSize, bytes) is OtaCommitResult.Rejected)
        assertEquals(10, cache.readBytes(entry.path)?.size)
    }

    @Test
    fun `staged download is verified then moved and staging is cleaned`() {
        val cache = cache()
        val bytes = "downloaded".toByteArray()
        val entry = asset(bytes = bytes)
        val staged = cache.newStagingFile()
        staged.writeBytes(bytes)

        assertTrue(cache.commitStagedFile(entry, staged) is OtaCommitResult.Committed)
        cache.saveManifest(OtaManifest(1, "r1", assets = listOf(entry)))
        assertFalse(staged.exists())
        assertEquals("downloaded", cache.readBytes(entry.path)?.decodeToString())
    }

    @Test
    fun `corrupt cached file is discarded instead of being served`() {
        val cache = cache()
        val bytes = "trusted".toByteArray()
        val entry = asset(bytes = bytes)
        cache.commitBytes(entry, bytes)
        cache.saveManifest(OtaManifest(2, "r2", assets = listOf(entry)))

        // Simulate disk corruption behind the cache's back and a fresh process.
        val fresh = OtaAssetCache(cache.root)
        val file = assertNotNull(fresh.targetFile(entry.path))
        file.writeBytes("tampered".toByteArray())

        assertNull(fresh.readBytes(entry.path))
        assertFalse(file.exists(), "corrupt file is evicted so the APK fallback wins")
    }

    @Test
    fun `assets without a manifest entry are never served`() {
        val cache = cache()
        val entry = asset()
        cache.commitBytes(entry, "planet".toByteArray())
        // No manifest saved yet: a stray file must not become a texture.
        assertNull(cache.readBytes(entry.path))
    }

    @Test
    fun `pending assets list only missing or changed files`() {
        val cache = cache()
        val first = asset(path = "textures/planets/planet_terran.png", bytes = "a".toByteArray())
        val second = asset(path = "bridges/bridge_aegis.png", bytes = "b".toByteArray())
        cache.commitBytes(first, "a".toByteArray())
        val pending = cache.pendingAssets(OtaManifest(1, "", assets = listOf(first, second)))
        assertEquals(listOf(second.path), pending.map { it.path })
    }

    @Test
    fun `archive members are extracted into the mirrored path`() {
        val cache = cache()
        val memberBytes = "bridge-art".toByteArray()
        val zip = cache.newStagingFile(".zip")
        ZipOutputStream(zip.outputStream()).use { out ->
            out.putNextEntry(ZipEntry("art/bridge_aegis.png"))
            out.write(memberBytes)
            out.closeEntry()
        }
        val archiveUrl = "https://cdn.example.com/bridges.zip"
        val archiveEntry = OtaAsset(
            path = "bridges/bridge_aegis.png",
            sha256 = Sha256.of(memberBytes)!!,
            size = memberBytes.size.toLong(),
            archive = archiveUrl,
            archivePath = "art/bridge_aegis.png",
        )
        assertTrue(cache.commitArchiveMember(archiveEntry, zip) is OtaCommitResult.Committed)
        cache.saveManifest(
            OtaManifest(
                version = 1,
                archives = listOf(OtaArchive(archiveUrl, Sha256.of(zip)!!)),
                assets = listOf(archiveEntry),
            )
        )
        assertEquals("bridge-art", cache.readBytes(archiveEntry.path)?.decodeToString())

        val missing = archiveEntry.copy(archivePath = "art/missing.png")
        assertTrue(cache.commitArchiveMember(missing, zip) is OtaCommitResult.Rejected)
        zip.delete()
    }

    @Test
    fun `reset returns to bundled assets`() {
        val cache = cache()
        val entry = asset()
        cache.commitBytes(entry, "planet".toByteArray())
        cache.saveManifest(OtaManifest(3, "r3", assets = listOf(entry)))
        assertNotNull(cache.readBytes(entry.path))

        cache.reset()

        assertNull(cache.readBytes(entry.path))
        assertNull(cache.cachedManifest())
        assertTrue(cache.stats().isEmpty)
    }

    @Test
    fun `manifest cache survives a corrupt json file`() {
        val cache = cache()
        cache.root.mkdirs()
        cache.manifestFile.writeText("{broken")
        assertNull(cache.cachedManifest())
        assertTrue(cache.stats().isEmpty)
    }
}
