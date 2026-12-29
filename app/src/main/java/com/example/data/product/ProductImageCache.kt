package com.example.data.product

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.io.File
import java.net.HttpURLConnection
import java.net.URL
import java.security.MessageDigest

/**
 * Keeps one copy of each product image on the phone. The same URL is only downloaded once, broken links are
 * skipped, and only real image files (JPEG, PNG, WebP, GIF) up to [MAX_BYTES] are stored.
 */
class ProductImageCache(
    private val dir: File,
    private val fetch: suspend (String) -> ByteArray? = ::download
) {
    private val lock = Mutex()

    fun fileFor(url: String): File = File(dir, sha256(url).take(40) + ".img")

    /** The saved file for [url], downloading it first if needed. Null when the image is unavailable. */
    suspend fun ensure(url: String): File? {
        if (!url.startsWith("https://")) return null
        val file = fileFor(url)
        if (file.isFile && file.length() > 0) return file
        return lock.withLock {
            if (file.isFile && file.length() > 0) return@withLock file
            val bytes = fetch(url) ?: return@withLock null
            if (bytes.isEmpty() || bytes.size > MAX_BYTES || !looksLikeImage(bytes)) return@withLock null
            withContext(Dispatchers.IO) {
                dir.mkdirs()
                val tmp = File(dir, file.name + ".tmp")
                tmp.writeBytes(bytes)
                if (!tmp.renameTo(file)) { tmp.delete(); return@withContext null }
                file
            }
        }
    }

    suspend fun deleteAll(paths: List<String>) = withContext(Dispatchers.IO) {
        paths.forEach { runCatching { File(it).delete() } }
        dir.listFiles()?.forEach { runCatching { it.delete() } }
    }

    companion object {
        const val MAX_BYTES = 3 * 1024 * 1024

        fun looksLikeImage(b: ByteArray): Boolean {
            if (b.size < 12) return false
            fun at(i: Int) = b[i].toInt() and 0xFF
            val jpeg = at(0) == 0xFF && at(1) == 0xD8
            val png = at(0) == 0x89 && at(1) == 0x50 && at(2) == 0x4E && at(3) == 0x47
            val gif = at(0) == 0x47 && at(1) == 0x49 && at(2) == 0x46
            val webp = at(0) == 0x52 && at(1) == 0x49 && at(2) == 0x46 && at(3) == 0x46 &&
                at(8) == 0x57 && at(9) == 0x45 && at(10) == 0x42 && at(11) == 0x50
            return jpeg || png || gif || webp
        }

        private fun sha256(text: String): String =
            MessageDigest.getInstance("SHA-256").digest(text.toByteArray()).joinToString("") { "%02x".format(it) }

        private suspend fun download(url: String): ByteArray? = withContext(Dispatchers.IO) {
            runCatching {
                val conn = URL(url).openConnection() as HttpURLConnection
                conn.connectTimeout = 8_000
                conn.readTimeout = 8_000
                conn.instanceFollowRedirects = true
                try {
                    if (conn.responseCode !in 200..299) return@runCatching null
                    val len = conn.contentLength
                    if (len > MAX_BYTES) return@runCatching null
                    conn.inputStream.use { input ->
                        val out = java.io.ByteArrayOutputStream()
                        val buf = ByteArray(8192)
                        while (true) {
                            val n = input.read(buf)
                            if (n < 0) break
                            out.write(buf, 0, n)
                            if (out.size() > MAX_BYTES) return@runCatching null
                        }
                        out.toByteArray()
                    }
                } finally {
                    conn.disconnect()
                }
            }.getOrNull()
        }
    }
}
