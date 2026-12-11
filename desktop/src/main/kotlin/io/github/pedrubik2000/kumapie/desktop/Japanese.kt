package io.github.pedrubik2000.kumapie.desktop

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import io.github.pedrubik2000.kumapie.lang.JapaneseDownload
import io.github.pedrubik2000.kumapie.lang.JapaneseModel
import io.github.pedrubik2000.kumapie.lang.fetchResumable
import java.io.File
import java.util.concurrent.atomic.AtomicBoolean
import kotlin.concurrent.fixedRateTimer
import kotlin.concurrent.thread

object Japanese {
    val context = android.content.Context()
    val model = JapaneseModel(context)

    var status by mutableStateOf<String?>(null)
        private set
    private val running = AtomicBoolean()

    fun fetchInBackground() {
        if (!running.compareAndSet(false, true)) return
        thread(isDaemon = true) {
            runCatching {
                val local = File(context.filesDir, "local")
                JapaneseDownload.run(model.dic, local, model::splitter, { url, part, quiet ->
                    fetchResumable(url, part) { done, total -> if (!quiet) status = "Downloading the Japanese dictionary: ${done / 1_000_000} of ${total / 1_000_000} MB" }
                }) { stage, _ -> status = stage }
            }
                .onSuccess { status = null }
                .onFailure { status = "Couldn't download the Japanese dictionary: ${it.message}" }
            running.set(false)
        }
    }

    fun keepFresh() {
        fixedRateTimer("japanese-fresh", daemon = true, initialDelay = 0, period = 24 * 60 * 60 * 1000L) { fetchInBackground() }
    }
}
