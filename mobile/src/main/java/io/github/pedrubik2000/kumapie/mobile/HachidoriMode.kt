package io.github.pedrubik2000.kumapie.mobile

import android.app.Activity
import android.content.Context
import android.view.ViewGroup
import io.github.pedrubik2000.hachidori.AnkiTarget
import io.github.pedrubik2000.hachidori.Hachidori
import io.github.pedrubik2000.hachidori.HachidoriStoreProvider
import io.github.pedrubik2000.hachidori.LocalBackend
import io.github.pedrubik2000.kumapie.data.Lang
import io.github.pedrubik2000.kumapie.i18n.tr
import io.github.pedrubik2000.kumapie.lang.AppAnkiConnect
import io.github.pedrubik2000.kumapie.lang.KnownWords
import io.github.pedrubik2000.kumapie.lang.YomitanDictionaries
import androidx.activity.ComponentActivity
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.lifecycle.lifecycleScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

object HachidoriMode {
    private const val RELEASE = "https://github.com/Pedrubik2000/hachidori/releases/download/android-0.5.7/hachidori-android-0.5.7.zip"
    private const val RELEASE_SHA = "446a8d801ca15e76f1a5f4419a1db1a2c131b26576934343a8d30bb97395a6c6"

    fun of(context: Context): Hachidori = Hachidori.get(context).also {
        if (it.backend == null) it.backend = LocalBackend.get(context, YomitanDictionaries.get(context).base)
    }

    fun wireSettings(context: Context) {
        val app = context.applicationContext
        io.github.pedrubik2000.kumapie.lang.HdSync.store = { theirs -> io.github.pedrubik2000.hachidori.HachidoriSettings.exchange(LocalBackend.get(app, YomitanDictionaries.get(app).base), theirs) }
        io.github.pedrubik2000.kumapie.lang.HdSync.changed = { Hachidori.get(app).dictionariesChanged() }
        io.github.pedrubik2000.kumapie.lang.HdSync.log = { android.util.Log.w("kumapie", it) }
        io.github.pedrubik2000.hachidori.SettingsSignal.listen { if (!io.github.pedrubik2000.kumapie.lang.HdSync.receiving) io.github.pedrubik2000.kumapie.lang.QuickSync.changed(app) }
    }

    class Scene(val line: String, val surface: String, val cut: suspend (surface: String) -> Map<String, String>) {
        @Volatile var ready: kotlinx.coroutines.Deferred<Map<String, String>>? = null
    }

    @Volatile var scene: Scene? = null
    val browsed = kotlinx.coroutines.flow.MutableStateFlow<Long?>(null)

    fun addScene(context: Context, id: Long, f: Map<String, String>) {
        val word = f["Word"].orEmpty()
        val s = scene
        val sentence = f["Sentence"].orEmpty().filterNot(Char::isWhitespace)
        if (s == null || sentence.isEmpty() || sentence !in s.line.filterNot(Char::isWhitespace)) return noLine(context, word, "no line")
        val srs = io.github.pedrubik2000.kumapie.lang.Cards.get(context).srs
        srs.background.launch {
            runCatching { s.cut(s.surface.takeIf { it in f["Sentence"].orEmpty() } ?: word) }
                .onSuccess { cut -> srs.update(id, cut.filterKeys { it != "Word" && it != KnownWords.DEF_BI && !(it in io.github.pedrubik2000.kumapie.lang.SrsCards.MEDIA_FIELDS && f[it].orEmpty().isNotBlank()) }, null) }
                .onFailure { noLine(context, word, it.toString()) }
        }
    }

    fun sceneBytes(context: Context, field: String): ByteArray? {
        val d = scene?.ready ?: return null
        val cut = runCatching { kotlinx.coroutines.runBlocking { kotlinx.coroutines.withTimeoutOrNull(CUT_WAIT_MS) { d.await() } } }.getOrNull() ?: return null
        val name = MEDIA_NAME.find(cut[field].orEmpty())?.groupValues?.get(1)?.takeIf { !it.endsWith(".m4a") } ?: return null
        val bytes = io.github.pedrubik2000.kumapie.lang.CardMedia.file(context, name)?.readBytes() ?: return null
        if (field != "Image") return bytes
        val bmp = android.graphics.BitmapFactory.decodeByteArray(bytes, 0, bytes.size) ?: return null
        return java.io.ByteArrayOutputStream().also { bmp.compress(android.graphics.Bitmap.CompressFormat.JPEG, 90, it) }.toByteArray()
    }

    private val MEDIA_NAME = Regex("""(?:src="|\[audio:)([^"\]]+)""")

    private fun noLine(context: Context, word: String, why: String) {
        android.util.Log.w("kumapie", "Hachidori card $word without its line: $why")
        android.os.Handler(android.os.Looper.getMainLooper()).post {
            android.widget.Toast.makeText(context, tr("%s has no line audio or picture, so it won't come up in Review.", word), android.widget.Toast.LENGTH_LONG).show()
        }
    }

    fun mineTo(activity: Activity, app: Boolean): Boolean {
        val h = of(activity)
        val before = h.ankiTarget
        h.ankiTarget = if (app) AnkiTarget.APP else AnkiTarget.ANKICONNECT
        val preset = attach(activity) && h.presetAnki(Lang.JAPANESE.deck, Lang.JAPANESE.noteTypes.first(), PRESET, listOf("hachidori", MARK), refresh = true)
        if (preset) activity.getSharedPreferences(PREFS, 0).edit().putInt(PRESET_KEY, PRESET.hashCode()).apply()
        val ok = preset || (!app && runCatching { activity.packageManager.getPackageInfo(ANKICONNECT, 0) }.isSuccess)
        if (!ok) h.ankiTarget = before
        return ok
    }

    var presetFailed by androidx.compose.runtime.mutableStateOf(false)
        private set

    fun route(activity: Activity) {
        val h = of(activity)
        if (!on(activity)) return
        val app = !io.github.pedrubik2000.kumapie.lang.CardsTo.anki(io.github.pedrubik2000.kumapie.data.Settings(activity).prefs)
        if ((h.ankiTarget == AnkiTarget.APP) != app || activity.getSharedPreferences(PREFS, 0).getInt(PRESET_KEY, 0) != PRESET.hashCode()) presetFailed = !mineTo(activity, app)
    }

    private val PRESET = mapOf("Word" to "{expression}", "Sentence" to "{cloze-prefix}{cloze-body}{cloze-suffix}", KnownWords.DEF_BI to "{main-definition}",
        "Image" to "{screenshot}", "Sentence Audio" to "{sentence-audio}")
    private const val ANKICONNECT = "io.github.pedrubik2000.ankiconnect"
    private const val PREFS = "hachidori_host"
    private const val PRESET_KEY = "preset3"
    const val MARK = "kumapie::android"

    fun removeNotes(context: Context, ids: List<Long>): Boolean {
        if (ids.isEmpty()) return false
        if (!io.github.pedrubik2000.kumapie.lang.CardsTo.anki(io.github.pedrubik2000.kumapie.data.Settings(context).prefs)) {
            val srs = io.github.pedrubik2000.kumapie.lang.Cards.get(context).srs
            return ids.map(srs::remove).all { it }
        }
        val info = anki("notesInfo", org.json.JSONObject().put("notes", org.json.JSONArray(ids))) as? org.json.JSONArray ?: return false
        val ours = (0 until info.length()).map(info::getJSONObject).filter { n -> n.optJSONArray("tags")?.let { t -> (0 until t.length()).any { t.getString(it) == MARK } } == true }
        if (ours.size != ids.size) return false
        anki("deleteNotes", org.json.JSONObject().put("notes", org.json.JSONArray(ours.map { it.getLong("noteId") })))
        return true
    }

    private fun anki(action: String, params: org.json.JSONObject): Any? {
        val c = java.net.URL("http://127.0.0.1:8765").openConnection() as java.net.HttpURLConnection
        try {
            c.connectTimeout = 3_000; c.readTimeout = 10_000; c.doOutput = true
            c.setRequestProperty("Content-Type", "application/json")
            c.outputStream.use { it.write(org.json.JSONObject().put("action", action).put("version", 6).put("params", params).toString().toByteArray()) }
            val o = org.json.JSONObject(c.inputStream.bufferedReader().readText())
            if (!o.isNull("error")) throw java.io.IOException("$action: ${o.get("error")}")
            return o.opt("result")
        } finally { c.disconnect() }
    }
    private const val CUT_WAIT_MS = 8_000L

    fun on(context: Context): Boolean = Hachidori.get(context).let { it.enabled && it.extensions.current() != null }

    suspend fun install(context: Context): Result<Unit> = withContext(Dispatchers.IO) {
        runCatching { of(context).extensions.let { if (it.version()?.endsWith(RELEASE_SHA.take(8)) != true) it.installFromUrl(RELEASE, RELEASE_SHA) }; Unit }
    }

    fun refresh(activity: ComponentActivity) {
        val h = Hachidori.get(activity)
        if (!h.enabled) return
        activity.lifecycleScope.launch {
            install(activity)
            route(activity)
        }
    }

    fun show(activity: Activity, segments: List<String>, seg: Int, char: Int, word: androidx.compose.ui.geometry.Rect): Boolean {
        val sentence = segments.joinToString("")
        val offset = segments.take(seg).sumOf { it.length } + char
        if (offset !in sentence.indices || !attach(activity)) return false
        return of(activity).showPopup(sentence, offset, android.graphics.Rect(word.left.toInt(), word.top.toInt(), word.right.toInt(), word.bottom.toInt()), true)
    }

    fun attach(activity: Activity): Boolean =
        on(activity) && of(activity).attach(activity, activity.findViewById<ViewGroup>(android.R.id.content))
}

class HachidoriStore : HachidoriStoreProvider() {
    override fun onCreate(): Boolean {
        YomitanDictionaries.listLock = io.github.pedrubik2000.hachidori.DictionaryListLock
        context?.applicationContext?.let { app ->
            Hachidori.get(app).run {
                appAnki = AppAnkiConnect(app, { id, f -> HachidoriMode.addScene(app, id, f) }) { n -> HachidoriMode.browsed.value = n }::answer
                scenePicture = { HachidoriMode.sceneBytes(app, "Image") }
                sceneAudio = { HachidoriMode.sceneBytes(app, "Sentence Audio") }
                removeNotes = { ids -> HachidoriMode.removeNotes(app, ids) }
            }
        }
        return super.onCreate()
    }
    override val allowedCertificates = setOf("1ab292450fd9b9d6788c4315ff84f6ab6e17725dac069b06ebcd10f616d937c7")
}
