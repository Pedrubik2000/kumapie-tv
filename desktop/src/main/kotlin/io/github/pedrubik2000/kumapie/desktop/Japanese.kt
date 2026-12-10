package io.github.pedrubik2000.kumapie.desktop

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import io.github.pedrubik2000.kumapie.lang.JapaneseModel
import io.github.pedrubik2000.kumapie.lang.SplitterManifest
import io.github.pedrubik2000.kumapie.lang.matches
import io.github.pedrubik2000.kumapie.lang.sha256Of
import java.io.File
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL
import java.util.concurrent.atomic.AtomicBoolean
import java.util.zip.ZipInputStream
import kotlin.concurrent.thread

object Japanese {
    val context = android.content.Context()
    val model = JapaneseModel(context)

    var status by mutableStateOf<String?>(null)
        private set
    private val running = AtomicBoolean()

    fun fetchInBackground() {
        if (model.splitterReady || !running.compareAndSet(false, true)) return
        thread(isDaemon = true) {
            runCatching { download { status = it } }
                .onSuccess { status = null }
                .onFailure { status = "Couldn't download the Japanese dictionary: ${it.message}" }
            running.set(false)
        }
    }

    private fun download(status: (String) -> Unit) {
        val dir = model.dic.parentFile.apply { mkdirs() }
        if (!model.isReady) sudachi(dir, status)
        if (model.splitterFiles.all { it.exists() }) return
        val manifest = SplitterManifest.parse(URL(SplitterManifest.BASE + SplitterManifest.NAME).readText())
        for (entry in manifest.files) {
            val f = File(dir, entry.name)
            if (!f.exists()) get(SplitterManifest.BASE + entry.name, f, status) { entry.matches(it) }
        }
    }

    private fun sudachi(dir: File, status: (String) -> Unit) {
        val wheel = File(dir, "sudachidict-core.whl")
        val tmp = File(dir, model.dic.name + ".tmp")
        try {
            get(JapaneseModel.URL, wheel, status) { sha256Of(it) == JapaneseModel.WHEEL_SHA256 }
            ZipInputStream(wheel.inputStream().buffered()).use { zip ->
                while (true) {
                    val entry = zip.nextEntry ?: break
                    if (entry.name == "sudachidict_core/resources/system.dic") { tmp.outputStream().use { zip.copyTo(it) }; break }
                }
            }
            if (tmp.length() < 10_000_000 || !tmp.renameTo(model.dic)) throw IOException("the download has no Sudachi dictionary")
        } finally { wheel.delete(); tmp.delete() }
    }

    private fun get(url: String, to: File, status: (String) -> Unit, ok: (File) -> Boolean) {
        val part = File(to.path + ".part")
        val c = URL(url).openConnection() as HttpURLConnection
        c.connectTimeout = 15_000
        c.readTimeout = 60_000
        try {
            if (c.responseCode != 200) throw IOException("${to.name}: HTTP ${c.responseCode}")
            val total = c.contentLengthLong / 1_000_000
            var done = 0L
            c.inputStream.use { i -> part.outputStream().use { o ->
                val buf = ByteArray(256 * 1024)
                while (true) {
                    val n = i.read(buf)
                    if (n < 0) break
                    o.write(buf, 0, n)
                    done += n
                    status("Downloading the Japanese dictionary: ${done / 1_000_000} of $total MB")
                }
            } }
            if (!ok(part) || !part.renameTo(to)) throw IOException("${to.name}: the download is damaged")
        } finally { c.disconnect(); part.delete() }
    }
}
