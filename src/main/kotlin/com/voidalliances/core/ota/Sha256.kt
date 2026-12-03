package com.voidalliances.core.ota

import java.io.File
import java.io.InputStream
import java.security.MessageDigest

/**
 * Hex SHA-256 helpers shared by the manifest validator, the cache and the
 * downloader. Kept dependency-free (`java.security` only) so the integrity checks
 * are identical on the JVM unit tests and on Android.
 */
object Sha256 {

    private val HEX = "0123456789abcdef".toCharArray()
    private val HEX_64 = Regex("^[0-9a-fA-F]{64}$")

    /** Lower-case hex digest of [bytes]. */
    fun of(bytes: ByteArray): String {
        val digest = MessageDigest.getInstance("SHA-256").digest(bytes)
        return toHex(digest)
    }

    /** Lower-case hex digest of [file], or null when it cannot be read. */
    fun of(file: File): String? = runCatching {
        val digest = MessageDigest.getInstance("SHA-256")
        file.inputStream().use { stream -> digestStream(digest, stream) }
        toHex(digest.digest())
    }.getOrNull()

    /** True when the file exists and matches [expectedHex]. */
    fun matches(file: File, expectedHex: String?): Boolean {
        val expected = normalize(expectedHex) ?: return false
        return of(file)?.equals(expected, ignoreCase = false) == true
    }

    fun matches(bytes: ByteArray, expectedHex: String?): Boolean {
        val expected = normalize(expectedHex) ?: return false
        return of(bytes).equals(expected, ignoreCase = false)
    }

    /** Canonical lower-case form of a hex digest, or null if it is not SHA-256 shaped. */
    fun normalize(hex: String?): String? {
        val value = hex?.trim() ?: return null
        if (!HEX_64.matches(value)) return null
        return value.lowercase()
    }

    private fun digestStream(digest: MessageDigest, stream: InputStream) {
        val buffer = ByteArray(DEFAULT_BUFFER_SIZE)
        while (true) {
            val read = stream.read(buffer)
            if (read <= 0) break
            digest.update(buffer, 0, read)
        }
    }

    private fun toHex(bytes: ByteArray): String {
        val out = CharArray(bytes.size * 2)
        for (index in bytes.indices) {
            val value = bytes[index].toInt() and 0xFF
            out[index * 2] = HEX[value ushr 4]
            out[index * 2 + 1] = HEX[value and 0x0F]
        }
        return String(out)
    }
}
