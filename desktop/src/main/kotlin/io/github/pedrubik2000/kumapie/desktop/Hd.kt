package io.github.pedrubik2000.kumapie.desktop

import io.github.pedrubik2000.kumapie.i18n.tr
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import io.github.pedrubik2000.hachidori.HachidoriPc
import io.github.pedrubik2000.hachidori.PcShared
import io.github.pedrubik2000.hachidori.PcStore
import io.github.pedrubik2000.hachidori.SETTINGS
import io.github.pedrubik2000.kumapie.data.Settings
import io.github.pedrubik2000.kumapie.lang.AnkiConnect
import io.github.pedrubik2000.kumapie.lang.HdSync
import io.github.pedrubik2000.kumapie.lang.followHachidori
import org.json.JSONArray
import org.json.JSONObject
import java.io.File

object Hd {
    val pc = HachidoriPc()
    private val switcher = java.util.concurrent.Executors.newSingleThreadExecutor { Thread(it, "hachidori-switch").apply { isDaemon = true } }
    private val home = File(System.getenv("APPDATA")?.takeIf { it.isNotBlank() } ?: System.getProperty("user.home"), "kumapie")
    private val offMark = File(home, "hachidori/hachidori-off")
    private val enabledMark = File(home, "hachidori/hachidori-enabled")
    private val fresh = (!enabledMark.isFile && !offMark.isFile && Setup.due(Settings(android.content.Context())))
        .also { if (it) runCatching { enabledMark.parentFile.mkdirs(); enabledMark.writeText("1") } }
    var on by mutableStateOf(fresh || enabledMark.isFile)
        private set
    var ready by mutableStateOf(false)
        private set
    var showing by mutableStateOf(false)
        private set
    var problem by mutableStateOf<String?>(null)
        private set
    @Volatile private var engine: PcShared? = null
    @Volatile var scene:(() -> Pair<String, List<String>>?)? = null
    private val cards = AnkiConnect.Own({ Store.own }, Store.mediaDir, File(home, "hachidori").apply { mkdirs() })
    val plain = AnkiConnect(cards, urls = false)
    val anki = AnkiConnect(object : AnkiConnect.Store by cards {
        override fun mine(f: Map<String, String>, tags: String): Long {
            val (context, more) = scene?.invoke() ?: return cards.mine(f, tags)
            return cards.mine(f + ("Context" to context), (tags.split(' ') + more).filter { it.isNotEmpty() }.distinct().joinToString(" "))
        }
    })

    fun start() = Thread {
        runCatching { launch() }.onFailure { failed(it) }
    }.apply { isDaemon = true }.start()

    private fun failed(t: Throwable) {
        problem = tr("Hachidori didn't start: %s", startReason(t))
        t.printStackTrace()
    }

    private fun launch() {
        val ext = listOfNotNull(System.getProperty("kumapie.hdext"), System.getProperty("compose.application.resources.dir")?.let { "$it/hachidori-ext" })
            .map(::File).firstOrNull { File(it, "manifest.json").isFile }
            ?: return run { problem = tr("Hachidori isn't packaged in this build") }
        val dll = System.getProperty("java.library.path").orEmpty().split(File.pathSeparator).map { File(it, "hachidori_native.dll") }.firstOrNull { it.isFile }
            ?: return run { problem = tr("hachidori_native.dll is missing") }
        pc.log = { System.err.println("hachidori: $it") }
        val store = PcShared(PcStore.defaultDir(), log = pc.log) { PcStore(PcDicts.yomitan.base, dll, languages = File(ext, "vendor/languages")) }
        engine = store
        Runtime.getRuntime().addShutdownHook(Thread { runCatching { store.close() } })
        pc.onPopupShown = { showing = true }
        pc.onPopupHidden = { showing = false; HdImage.clear() }
        HdSync.local = { theirs -> JSONObject(store.call(SETTINGS, JSONArray(listOf(theirs.toString())).toString())) }
        HdSync.changed = { pc.dictionariesChanged() }
        HdSync.log = pc.log
        io.github.pedrubik2000.kumapie.lang.YomitanDictionaries.listLock = io.github.pedrubik2000.hachidori.DictionaryListLock
        pc.onPopupFrame = HdImage::take
        pc.onPopupCursor = HdImage::cursor
        pc.start(File(home, "hachidori"), ext, store, File(home, "jcef"), osrPopup = false, enable = true.takeIf { fresh }, app = "kumapie", imagePopup = true)
        CardsTo.route()
        ready = true
        followProfile()
    }

    private val options = File(home, "files/hachidori-settings.json")
    private var read: Pair<Long, JSONObject?> = 0L to null

    private fun option(name: String): Any? {
        val stamp = options.lastModified()
        if (stamp != read.first) runCatching { JSONObject(options.readText()) }.getOrNull()?.let { read = stamp to it }
        val o = read.second ?: return null
        val profile = o.optJSONObject("local.activeProfile")?.optString("v")?.ifEmpty { null } ?: "ja"
        return o.optJSONObject("hd.p.$profile.$name")?.opt("v")
    }

    var scanHeld by mutableStateOf(false)
        private set

    fun hoverMode(): Boolean = (option("lookupMode") as? String ?: "activationSticky") == "hover"

    fun scans(): Boolean = hoverMode() || scanHeld

    fun scanDelayMs(): Long = (option("scanDelayMs") as? Number)?.toLong()?.coerceIn(0, 5000) ?: 0L

    private fun activationCode(): Int? = keyCodeOf(option("activationKey") as? String ?: "Shift")

    init {
        java.awt.Toolkit.getDefaultToolkit().addAWTEventListener({ e ->
            if (e.id == java.awt.event.WindowEvent.WINDOW_LOST_FOCUS) { scanHeld = false; return@addAWTEventListener }
            val k = e as? java.awt.event.KeyEvent ?: return@addAWTEventListener
            if (HdImage.over && showing && k.keyCode != java.awt.event.KeyEvent.VK_ESCAPE) HdImage.key(k)
            if (k.id == java.awt.event.KeyEvent.KEY_TYPED || k.keyCode != activationCode()) return@addAWTEventListener
            val down = k.id == java.awt.event.KeyEvent.KEY_PRESSED
            if (down != scanHeld) scanHeld = down
        }, java.awt.AWTEvent.KEY_EVENT_MASK or java.awt.AWTEvent.WINDOW_FOCUS_EVENT_MASK)
    }

    fun followProfile() = switcher.execute { runCatching { PcDicts.yomitan.followHachidori() }.onFailure { System.err.println("hachidori: profile: $it") } }

    fun flip() {
        if (!ready) return
        on = !on
        val want = on
        if (!want) javax.swing.SwingUtilities.invokeLater { settingsWindow?.dispose() }
        switcher.execute { runCatching { pc.enabled = want; if (want) { offMark.delete(); CardsTo.route() } else runCatching { offMark.parentFile.mkdirs(); offMark.writeText("1") } }.onFailure { on = false; runCatching { pc.enabled = false }; failed(it) } }
    }

    private var settingsWindow: javax.swing.JFrame? = null

    fun openSettings() = javax.swing.SwingUtilities.invokeLater {
        settingsWindow?.let { it.state = java.awt.Frame.NORMAL; it.toFront(); return@invokeLater }
        val c = pc.settingsComponent() ?: return@invokeLater
        settingsWindow = javax.swing.JFrame(tr("Hachidori settings")).apply {
            contentPane.add(c)
            setSize(1000, 759)
            setLocationRelativeTo(null)
            defaultCloseOperation = javax.swing.WindowConstants.DISPOSE_ON_CLOSE
            addWindowListener(object : java.awt.event.WindowAdapter() {
                override fun windowClosed(e: java.awt.event.WindowEvent?) { settingsWindow = null; pc.closeSettings() }
            })
            isVisible = true
            javax.swing.Timer(1000) { if (width == 1000 && height == 759) setSize(1000, 760) }.apply { isRepeats = false; start() }
        }
    }

    fun show(segments: List<String>, seg: Int, char: Int, x: Int, y: Int): Boolean {
        if (!on || !ready || PcDicts.yomitan.all.value.none { it.enabled }) return false
        val sentence = segments.joinToString("")
        return pc.showPopup(sentence, segments.take(seg).sumOf { it.length } + char, x, y, true)
    }

    fun matchLength(segments: List<String>, seg: Int, char: Int): Int? {
        val s = engine?.takeIf { on && ready } ?: return null
        val text = segments.joinToString("").drop(segments.take(seg).sumOf { it.length } + char)
        if (text.isEmpty()) return null
        val reply = runCatching { JSONObject(s.call("hdw_lookup", JSONArray(listOf(text, "1", "16", "{\"language\":\"ja\"}")).toString())) }.getOrNull()
        return reply?.optJSONArray("results")?.optJSONObject(0)?.optString("matched")?.length?.takeIf { it > 0 }
    }
}

internal fun startReason(t: Throwable): String {
    val root = generateSequence(t) { it.cause }.take(16).last()
    return root.message?.takeIf { it.isNotBlank() }?.let { "${root.javaClass.simpleName}: $it" } ?: root.javaClass.simpleName
}

internal fun keyCodeOf(name: String): Int? = when (name) {
    "Control" -> java.awt.event.KeyEvent.VK_CONTROL
    "Meta" -> java.awt.event.KeyEvent.VK_WINDOWS
    "Backspace" -> java.awt.event.KeyEvent.VK_BACK_SPACE
    "PageUp" -> java.awt.event.KeyEvent.VK_PAGE_UP
    "PageDown" -> java.awt.event.KeyEvent.VK_PAGE_DOWN
    "ArrowUp", "ArrowDown", "ArrowLeft", "ArrowRight" -> java.awt.event.KeyEvent::class.java.getField("VK_" + name.removePrefix("Arrow").uppercase()).getInt(null)
    else -> if (name.length == 1) java.awt.event.KeyEvent.getExtendedKeyCodeForChar(name[0].code).takeIf { it != java.awt.event.KeyEvent.VK_UNDEFINED }
        else runCatching { java.awt.event.KeyEvent::class.java.getField("VK_" + name.uppercase()).getInt(null) }.getOrNull()
}
