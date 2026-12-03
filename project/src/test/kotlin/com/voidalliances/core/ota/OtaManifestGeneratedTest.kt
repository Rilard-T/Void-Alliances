package com.voidalliances.core.ota

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import java.io.File

class OtaManifestGeneratedTest {

    @Test
    fun `generated manifest matches real asset files`() {
        val manifestFile = File("ota/ota-manifest.json")
        assertTrue(manifestFile.isFile, "run tools/generate_ota_manifest.py first")

        val result = OtaManifestParser.parse(manifestFile.readText())
        val manifest = (result as? OtaManifestResult.Valid)?.manifest
        assertTrue(manifest != null, result.toString())
        assertTrue(manifest.version > 0)
        assertTrue(manifest.assets.isNotEmpty())

        val assetsRoot = File("androidApp/src/main/assets")
        for (asset in manifest.assets) {
            val file = File(assetsRoot, asset.path)
            assertTrue(file.isFile, "missing asset file: ${asset.path}")
            assertEquals(file.length(), asset.size, "size mismatch: ${asset.path}")
            assertEquals(Sha256.of(file), asset.sha256, "sha256 mismatch: ${asset.path}")
            if (asset.isArchiveMember) {
                assertTrue(
                    asset.archive?.startsWith("https://github.com/Rilard-T/Void-Alliances/releases/") == true,
                    "bad archive URL: ${asset.archive}",
                )
                assertTrue(
                    manifest.archiveFor(asset)?.url?.startsWith("https://github.com/Rilard-T/Void-Alliances/releases/") == true,
                    "archive not declared: ${asset.path}",
                )
            } else {
                assertTrue(
                    asset.url.startsWith("https://github.com/Rilard-T/Void-Alliances/releases/"),
                    "bad release URL: ${asset.url}",
                )
            }
        }
    }
}
