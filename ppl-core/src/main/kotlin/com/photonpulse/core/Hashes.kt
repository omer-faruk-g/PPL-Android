package com.photonpulse.core

import java.io.File
import java.security.MessageDigest

object Hashes {
    private fun hex(b: ByteArray) = b.joinToString("") { "%02x".format(it) }
    fun sha256(b: ByteArray): String = hex(MessageDigest.getInstance("SHA-256").digest(b))

    /** Dosyanın SHA-1, SHA-256 ve SHA-512 özetleri tek okumada. */
    data class FileDigest(val size: Long, val sha1: String, val sha256: String, val sha512: String)

    fun file(f: File): FileDigest {
        val d1 = MessageDigest.getInstance("SHA-1")
        val d256 = MessageDigest.getInstance("SHA-256")
        val d512 = MessageDigest.getInstance("SHA-512")
        var size = 0L
        f.inputStream().use { input ->
            val buf = ByteArray(64 * 1024)
            while (true) {
                val n = input.read(buf)
                if (n < 0) break
                d1.update(buf, 0, n); d256.update(buf, 0, n); d512.update(buf, 0, n)
                size += n
            }
        }
        return FileDigest(size, hex(d1.digest()), hex(d256.digest()), hex(d512.digest()))
    }
}
