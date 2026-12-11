package com.example.vaku.core.util

import android.content.ContentResolver
import android.net.Uri
import java.io.IOException
import java.security.MessageDigest

object FileHasher {

    /**
     * SHA-256 of the raw file bytes, as lowercase hex. Streams with a 256 KB buffer, so memory use is constant.
     * Returns null if the file can't be read (deleted meanwhile, no permission...).
     */
    fun sha256(resolver: ContentResolver, uri: Uri): String? {
        return try {
            val digest = MessageDigest.getInstance("SHA-256")
            val stream = resolver.openInputStream(uri) ?: return null
            stream.use { input ->
                val buffer = ByteArray(256 * 1024)
                while (true) {
                    val n = input.read(buffer)
                    if (n < 0) break
                    digest.update(buffer, 0, n)
                }
            }
            digest.digest().joinToString("") { "%02x".format(it) }
        } catch (_: IOException) {
            null
        } catch (_: SecurityException) {
            null
        }
    }
}