package com.voidalliances.core.ota

import java.io.File
import java.nio.file.Files
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

class Sha256Test {

    @Test
    fun `matches well known digests`() {
        assertEquals(
            "e3b0c44298fc1c149afbf4c8996fb92427ae41e4649b934ca495991b7852b855",
            Sha256.of(ByteArray(0)),
        )
        assertEquals(
            "ba7816bf8f01cfea414140de5dae2223b00361a396177a9cb410ff61f20015ad",
            Sha256.of("abc".toByteArray()),
        )
    }

    @Test
    fun `hashing a file equals hashing its bytes`() {
        val file = Files.createTempFile("sha", ".bin").toFile()
        try {
            file.writeBytes("void alliances".toByteArray())
            assertEquals(Sha256.of("void alliances".toByteArray()), Sha256.of(file))
            assertTrue(Sha256.matches(file, Sha256.of(file)))
            assertTrue(Sha256.matches(file, Sha256.of(file)!!.uppercase()))
            assertFalse(Sha256.matches(file, "b".repeat(64)))
            assertFalse(Sha256.matches(File(file, "missing"), "c".repeat(64)))
        } finally {
            file.delete()
        }
    }

    @Test
    fun `rejects malformed digests`() {
        assertNull(Sha256.normalize(null))
        assertNull(Sha256.normalize(""))
        assertNull(Sha256.normalize("abc"))
        assertNull(Sha256.normalize("z".repeat(64)))
        assertEquals("a".repeat(64), Sha256.normalize("A".repeat(64)))
    }
}
