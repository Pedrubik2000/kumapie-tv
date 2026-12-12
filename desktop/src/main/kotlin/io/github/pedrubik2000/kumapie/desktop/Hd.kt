package io.github.pedrubik2000.kumapie.desktop

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import io.github.pedrubik2000.hachidori.HachidoriPc
import io.github.pedrubik2000.hachidori.PcRemote
import io.github.pedrubik2000.hachidori.PcStore
import java.io.File
import java.net.InetSocketAddress
import java.net.Socket

object Hd {
    val pc = HachidoriPc()
    private val switcher = java.util.concurrent.Executors.newSingleThreadExecutor { Thread(it, "hachidori-switch").apply { isDaemon = true } }
    private val home = File(System.getenv("APPDATA")?.takeIf { it.isNotBlank() } ?: System.getProperty("user.home"), "kumapie")
    var on by mutableStateOf(File(home, "hachidori/hachidori-enabled").isFile)
        private set
    var ready by mutableStateOf(false)
        private set
    var showing by mutableStateOf(false)
        private set
    var box by mutableStateOf<java.awt.Rectangle?>(null)
        private set
    var problem by mutableStateOf<String?>(null)
        private set

    fun start() = Thread {
        runCatching { launch() }.onFailure { problem = "Hachidori didn't start: ${it.message}"; System.err.println("hachidori: $it") }
    }.apply { isDaemon = true }.start()

    private fun launch() {
        val ext = System.getProperty("kumapie.hdext")?.let(::File)?.takeIf { File(it, "manifest.json").isFile }
            ?: return run { problem = "Hachidori isn't packaged in this build" }
        val dll = System.getProperty("java.library.path").orEmpty().split(File.pathSeparator).map { File(it, "hachidori_native.dll") }.firstOrNull { it.isFile }
            ?: return run { problem = "hachidori_native.dll is missing" }
        val taken = runCatching { Socket().use { it.connect(InetSocketAddress("127.0.0.1", PcStore.PC_PORT), 500) } }.isSuccess
        val store = if (taken) PcRemote() else PcStore(PcStore.defaultDir(), dll, languages = File(ext, "vendor/languages")).also { it.serve() }
        pc.log = { System.err.println("hachidori: $it") }
        pc.onPopupShown = { showing = true }
        pc.onPopupHidden = { showing = false; box = null }
        pc.onPopupBounds = { box = it }
        pc.start(File(home, "hachidori"), ext, store, File(home, "jcef"), osrPopup = false, app = "kumapie")
        ready = true
    }

    fun flip() {
        if (!ready) return
        on = !on
        val want = on
        switcher.execute { runCatching { pc.enabled = want }.onFailure { on = false; runCatching { pc.enabled = false }; problem = "Hachidori didn't start: ${it.message}" } }
    }

    fun show(segments: List<String>, seg: Int, x: Int, y: Int): Boolean {
        if (!on || !ready) return false
        val sentence = segments.joinToString("")
        return pc.showPopup(sentence, segments.take(seg).sumOf { it.length }, x, y, true)
    }
}
