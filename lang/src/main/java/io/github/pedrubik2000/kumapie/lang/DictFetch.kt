package io.github.pedrubik2000.kumapie.lang

import java.io.File
import java.io.IOException

/** Downloads for [YomitanDictionaries]: dictionary indexes and zips, with kumapie's User-Agent. Blocking. */
internal object DictFetch {
    fun text(url: String): String = open(url).use { it.readBytes().toString(Charsets.UTF_8) }

    /** [url] into [out]; [progress] gets the megabytes so far, once per megabyte. */
    fun download(url: String, out: File, progress: (Long) -> Unit) {
        open(url).use { input ->
            out.outputStream().use { output ->
                val buf = ByteArray(1 shl 16)
                var total = 0L
                var shown = -1L
                while (true) {
                    val n = input.read(buf)
                    if (n < 0) break
                    output.write(buf, 0, n)
                    total += n
                    if (total / 1_000_000 != shown) { shown = total / 1_000_000; progress(shown) }
                }
            }
        }
    }

    private fun open(url: String): java.io.InputStream {
        val conn = java.net.URL(url).openConnection() as java.net.HttpURLConnection
        conn.connectTimeout = 15_000
        conn.readTimeout = 60_000
        conn.setRequestProperty("User-Agent", AssetWorker.USER_AGENT)
        if (conn.responseCode != 200) throw IOException("HTTP ${conn.responseCode}")
        return conn.inputStream
    }
}
