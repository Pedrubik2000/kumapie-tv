package io.github.pedrubik2000.kumapie.desktop

import io.github.pedrubik2000.kumapie.i18n.tr
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import io.github.pedrubik2000.hachidori.HachidoriPc
import io.github.pedrubik2000.hachidori.PcHost
import io.github.pedrubik2000.hachidori.PcSettingsWindow
import io.github.pedrubik2000.hachidori.PcShared
import io.github.pedrubik2000.hachidori.PcStore
import io.github.pedrubik2000.hachidori.SETTINGS
import io.github.pedrubik2000.kumapie.data.Settings
import io.github.pedrubik2000.kumapie.lang.AnkiConnect
import io.github.pedrubik2000.kumapie.lang.AudioSources
import io.github.pedrubik2000.kumapie.lang.HdSync
import io.github.pedrubik2000.kumapie.lang.followHachidori
import org.json.JSONArray
import org.json.JSONObject
import java.io.File

object Hd {
    private const val LISTS_JOINED = "hd_lists_joined"
    val pc = HachidoriPc().also { it.removeNotes = CardRemoval::removeNotes }
    private val switcher = java.util.concurrent.Executors.newSingleThreadExecutor { Thread(it, "hachidori-switch").apply { isDaemon = true } }
    private val home = File(System.getenv("APPDATA")?.takeIf { it.isNotBlank() } ?: System.getProperty("user.home"), "kumapie")
    private val offMark = File(home, "hachidori/hachidori-off")
    val on = true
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
    }, { id, _ -> CardRemoval.mined(id) })

    fun peek(request: String, reply: String) {
        if (JSONObject(request).optString("action") != "addNote") return
        (JSONObject(reply).opt("result") as? Number)?.let { CardRemoval.mined(it.toLong()) }
    }

    fun start() = Thread {
        runCatching { launch() }.onFailure { failed(it) }
    }.apply { isDaemon = true }.start()

    private fun failed(t: Throwable) {
        problem = tr("Hachidori didn't start: %s", startReason(t))
        t.printStackTrace()
    }

    private fun launch() {
        val ext = PcHost.extension(System.getProperty("kumapie.hdext"), System.getProperty("compose.application.resources.dir")?.let { "$it/hachidori-ext" })
            ?: return run { problem = tr("Hachidori isn't packaged in this build") }
        val dll = System.getProperty("java.library.path").orEmpty().split(File.pathSeparator).map { File(it, "hachidori_native.dll") }.firstOrNull { it.isFile }
            ?: return run { problem = tr("hachidori_native.dll is missing") }
        pc.log = { System.err.println("hachidori: $it") }
        val store = PcShared(PcStore.defaultDir(), log = pc.log) { PcStore(PcDicts.yomitan.base, dll, languages = File(ext, "vendor/languages")) }
        engine = store
        Runtime.getRuntime().addShutdownHook(Thread { runCatching { store.close() } })
        pc.onPopupShown = { showing = true }
        pc.onPopupHidden = { showing = false; HdImage.clear() }
        val settings = Settings(android.content.Context())
        val prefs = settings.prefs
        HdShare.joined = { prefs.getBoolean(LISTS_JOINED, false) }
        HdShare.join = { prefs.edit().putBoolean(LISTS_JOINED, true).apply() }
        HdShare.wire { theirs -> JSONObject(store.call(SETTINGS, JSONArray(listOf(theirs.toString())).toString())) }
        HdSync.changed = { pc.dictionariesChanged() }
        HdSync.log = pc.log
        io.github.pedrubik2000.hachidori.SettingsSignal.listen {
            if (!HdSync.receiving) { pc.syncSettings(); PcSync.syncNow() }
            if (ready) prepareProfile(settings)
        }
        io.github.pedrubik2000.kumapie.lang.YomitanDictionaries.listLock = io.github.pedrubik2000.hachidori.DictionaryListLock
        pc.onPopupFrame = HdImage::take
        pc.onPopupCursor = HdImage::cursor
        runCatching { offMark.delete() }
        HdPrep.watch(File(home, "jcef"))
        pc.start(File(home, "hachidori"), ext, store, File(home, "jcef"), osrPopup = false, enable = true, app = "kumapie", imagePopup = true)
        CardsTo.chosenDeck = pc::ankiDeck
        CardsTo.route()
        ready = true
        prepareProfile(settings)
        followProfile()
    }

    private val options = File(home, "files/hachidori-settings.json")
    private var read: Pair<Long, JSONObject?> = 0L to null

    private var prepared: String? = null

    private fun prepareProfile(settings: Settings) = switcher.execute {
        val profile = activeProfile()
        if (prepared == profile) return@execute
        prepared = profile
        if (option("popupWidthPx") == null) updatePopup("popupWidthPx") { settings.popupWidth.coerceIn(280, 1200) }
        if (option("popupHeightPx") == null) updatePopup("popupHeightPx") { settings.popupHeight.coerceIn(200, 900) }
        val order = settings.prefs.getString(AudioSources.KEY, null)
        val sources = option("audioSources") as? JSONArray
        if (order != null || usesAppAudio(sources)) updateAudio(order.orEmpty())
    }

    @Synchronized private fun activeProfile(): String {
        val stamp = options.lastModified()
        if (stamp != read.first) runCatching { JSONObject(options.readText()) }.getOrNull()?.let { read = stamp to it }
        return popupProfile(read.second)
    }

    @Synchronized fun option(name: String): Any? {
        val profile = activeProfile()
        return read.second?.optJSONObject("hd.p.$profile.$name")?.opt("v")
    }

    fun updatePopup(name: String, value: (Any?) -> Any) {
        val exchange = HdSync.local ?: return
        val profile = activeProfile()
        switcher.execute {
            runCatching {
                val file = exchange(JSONObject())
                if (popupProfile(file) != profile) return@execute
                val change = popupChange(file, name, System.currentTimeMillis(), value)
                val key = "hd.p.$profile.$name"
                if (change.getJSONObject(key).get("v").toString() == file.optJSONObject(key)?.opt("v")?.toString()) return@execute
                exchange(change)
                pc.syncSettings()
            }.onFailure { pc.log("popup settings: $it") }
        }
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

    private val settings = PcSettingsWindow(pc) { tr("Hachidori settings") }

    fun openSettings() = settings.open()

    fun show(segments: List<String>, seg: Int, char: Int, x: Int, y: Int): Boolean {
        val why = when {
            !on -> "Hachidori is off in kumapie"
            !ready -> "Hachidori is still starting" + (problem?.let { " ($it)" } ?: "")
            PcDicts.yomitan.all.value.none { it.enabled } -> "no dictionary is on"
            else -> null
        }
        if (why != null) { System.err.println("hachidori: popup not shown: $why"); return false }
        val sentence = segments.joinToString("")
        return pc.showPopup(sentence, segments.take(seg).sumOf { it.length } + char, x, y, true)
    }

    fun matchLength(segments: List<String>, seg: Int, char: Int): Int? {
        val s = engine?.takeIf { on && ready } ?: return null
        return PcHost.matchLength(s, segments.joinToString("").drop(segments.take(seg).sumOf { it.length } + char))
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
