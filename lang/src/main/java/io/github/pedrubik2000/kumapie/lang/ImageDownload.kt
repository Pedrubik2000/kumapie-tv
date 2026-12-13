package io.github.pedrubik2000.kumapie.lang

import java.io.ByteArrayOutputStream
import java.net.HttpURLConnection
import java.net.URL

object ImageDownload {
    private const val MAX_BYTES = 2 * 1024 * 1024

    fun bytes(url: String): ByteArray? = runCatching {
        if (!url.startsWith("https://") && !url.startsWith("http://")) return@runCatching null
        val c = URL(url).openConnection() as HttpURLConnection
        try {
            c.connectTimeout = 10_000
            c.readTimeout = 15_000
            c.setRequestProperty("User-Agent", USER_AGENT)
            if (c.responseCode != 200 || c.contentLengthLong > MAX_BYTES) return@runCatching null
            val out = ByteArrayOutputStream()
            c.inputStream.use { input ->
                val buf = ByteArray(16 * 1024)
                while (true) {
                    val n = input.read(buf)
                    if (n < 0) break
                    out.write(buf, 0, n)
                    if (out.size() > MAX_BYTES) return@runCatching null
                }
            }
            out.toByteArray()
        } finally {
            c.disconnect()
        }
    }.getOrNull()
}
