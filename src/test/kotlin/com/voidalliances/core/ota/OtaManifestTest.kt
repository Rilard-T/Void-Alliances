package com.voidalliances.core.ota

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

class OtaManifestTest {

    private val hash = "a".repeat(64)

    private fun validJson(assets: String = """{"path":"textures/planets/planet_ice.png","url":"https://cdn.example.com/planet_ice.png","size":12,"sha256":"$hash"}""") =
        """
        {
          "version": 4,
          "revision": "2026-12-02",
          "assets": [$assets]
        }
        """.trimIndent()

    @Test
    fun `parses a valid manifest`() {
        val result = OtaManifestParser.parse(validJson())
        val manifest = (result as? OtaManifestResult.Valid)?.manifest
        assertNotNull(manifest)
        assertEquals(4, manifest.version)
        assertEquals("2026-12-02", manifest.revision)
        assertEquals(1, manifest.assets.size)
        val asset = manifest.assets.single()
        assertEquals("textures/planets/planet_ice.png", asset.path)
        assertEquals(12L, asset.size)
        assertEquals(hash, asset.sha256)
        assertNull(asset.archivePath)
    }

    @Test
    fun `accepts archive members and unknown fields`() {
        val json = """
            {
              "version": 1,
              "futureField": {"nested": true},
              "archives": [
                {
                  "url": "https://cdn.example.com/bridges.zip",
                  "sha256": "$hash",
                  "size": 812345
                }
              ],
              "assets": [
                {
                  "path": "bridges/bridge_aegis.png",
                  "archive": "https://cdn.example.com/bridges.zip",
                  "archivePath": "bridge_aegis.png",
                  "sha256": "$hash",
                  "size": 41002,
                  "note": "ignored"
                }
              ]
            }
        """.trimIndent()
        val manifest = OtaManifestParser.parseOrNull(json)
        assertNotNull(manifest)
        val asset = manifest.assets.single()
        assertEquals("bridge_aegis.png", asset.archivePath)
        assertTrue(asset.isArchiveMember)
        assertEquals(812345L, manifest.archiveFor(asset)?.size)
    }

    @Test
    fun `rejects path traversal and absolute paths`() {
        listOf("../escape.png", "/system/etc/passwd", "textures/../../x.png", "textures\\planet.png", "a//b.png").forEach { bad ->
            val result = OtaManifestParser.parse(
                validJson("""{"path":"$bad","url":"https://cdn.example.com/a.png","sha256":"$hash"}""")
            )
            assertTrue(result is OtaManifestResult.Invalid, "path $bad must be rejected")
        }
    }

    @Test
    fun `rejects malformed hashes urls sizes and duplicates`() {
        val cases = listOf(
            """{"path":"a.png","url":"https://cdn.example.com/a.png","sha256":"deadbeef"}""",
            """{"path":"a.png","url":"ftp://cdn.example.com/a.png","sha256":"$hash"}""",
            """{"path":"a.png","url":"https://cdn.example.com/a.png","sha256":"$hash","size":-5}""",
            """{"path":"a.png","sha256":"$hash","archive":"https://cdn.example.com/a.zip","archivePath":"../x.png"}""",
            """{"path":"a.png","sha256":"$hash","archive":"https://cdn.example.com/a.zip","archivePath":"x.png"}""",
            """{"path":"a.png","url":"https://cdn.example.com/a.png","sha256":"$hash","archivePath":"x.png"}""",
            """{"path":"a.png","url":"https://cdn.example.com/a.png","sha256":"$hash","archive":"https://cdn.example.com/a.zip","archivePath":"x.png"}""",
            """{"path":"a.png","url":"https://cdn.example.com/a.png","sha256":"$hash"},
               {"path":"a.png","url":"https://cdn.example.com/b.png","sha256":"$hash"}""",
        )
        cases.forEach { assets ->
            val result = OtaManifestParser.parse(validJson(assets))
            assertTrue(result is OtaManifestResult.Invalid, "must reject: $assets")
        }
    }

    @Test
    fun `rejects broken json and empty payloads`() {
        assertTrue(OtaManifestParser.parse("") is OtaManifestResult.Invalid)
        assertTrue(OtaManifestParser.parse("{not json") is OtaManifestResult.Invalid)
        assertTrue(OtaManifestParser.parse("""{"assets":[]}""") is OtaManifestResult.Invalid)
        assertTrue(OtaManifestParser.parse("""{"version":0}""") is OtaManifestResult.Invalid)
    }

    @Test
    fun `encodes and decodes round trip`() {
        val original = OtaManifest(
            version = 9,
            revision = "r9",
            assets = listOf(
                OtaAsset("textures/planets/planet_terran.png", "https://cdn.example.com/t.png", hash, 10),
                OtaAsset("content/balance.json", "https://cdn.example.com/c.json", hash),
            ),
        )
        val decoded = OtaManifestParser.parse(OtaManifestParser.encode(original))
        assertEquals(original, (decoded as OtaManifestResult.Valid).manifest)
    }

    @Test
    fun `sanitize allows apk-like keys only`() {
        assertEquals("textures/planets/planet_ice.png", OtaPaths.sanitize(" textures/planets/planet_ice.png "))
        assertEquals("content/balance.json", OtaPaths.sanitize("content/balance.json"))
        listOf("", " ", "/etc/passwd", "../x", "a/../b", "a\\b", "a//b", "a b.png", "a: b").forEach { bad ->
            assertNull(OtaPaths.sanitize(bad), "must reject '$bad'")
        }
    }
}
