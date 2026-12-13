package io.github.pedrubik2000.kumapie.desktop

import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.pedrubik2000.kumapie.data.Lang
import kotlinx.coroutines.launch
import io.github.pedrubik2000.kumapie.lang.AnkiConnect
import io.github.pedrubik2000.kumapie.lang.MinedCard
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.net.HttpURLConnection
import java.net.URI

internal object CardsTo {
    const val KEY = "cards_to"
    private const val DECK = "pc_anki_deck"
    private const val COPIED = "pc_cards_copied_to_anki"
    private const val PRESET = "pc_hd_anki_preset"
    private const val URL = "http://127.0.0.1:8765"
    val model: String = Lang.JAPANESE.noteTypes.first()
    val preset = mapOf("Word" to "{expression}", "Sentence" to "{cloze-prefix}{cloze-body}{cloze-suffix}", MinedCard.DEF_BI to "{main-definition}",
        "Image" to "{screenshot}", "Sentence Audio" to "{sentence-audio}")

    private val prefs by lazy { io.github.pedrubik2000.kumapie.data.Settings(android.content.Context()).prefs }
    var anki by mutableStateOf(prefs.getString(KEY, null) == "anki")
        private set
    var deck by mutableStateOf(prefs.getString(DECK, null) ?: Lang.JAPANESE.deck)
        private set
    val copied: Boolean get() = prefs.getBoolean(COPIED, false)

    fun refresh() { (prefs.getString(KEY, null) == "anki").let { if (it != anki) { anki = it; route() } } }

    fun choose(toAnki: Boolean) {
        prefs.edit().putString(KEY, if (toAnki) "anki" else "kumapie").apply()
        anki = toAnki
        route()
    }

    fun pickDeck(name: String) {
        prefs.edit().putString(DECK, name).apply()
        deck = name
        route()
    }

    var presetFailed by mutableStateOf(false)
        private set

    fun route() {
        Hd.pc.appAnki = if (anki) null else Hd.anki::answer
        val target = if (anki) deck else Lang.JAPANESE.deck
        val mark = "$target|$model|${preset.hashCode()}"
        if (prefs.getString(PRESET, null) == mark) return
        presetFailed = !Hd.pc.presetAnki(target, model, preset) && Hd.pc.enabled
        if (!presetFailed && Hd.pc.enabled) prefs.edit().putString(PRESET, mark).apply()
    }

    fun decks(): List<String> = call("deckNames", JSONObject()).let { a -> (a as JSONArray).let { (0 until it.length()).map(it::getString) } }

    fun send(fields: Map<String, String>, tags: String, media: File): Long {
        val sent = fields.mapValues { (_, v) -> anki(v, media) }
        val note = JSONObject().put("deckName", deck).put("modelName", model).put("fields", JSONObject(sent))
            .put("tags", JSONArray(tags.split(' ').filter { it.isNotEmpty() })).put("options", JSONObject().put("allowDuplicate", false))
        return (call("addNote", JSONObject().put("note", note)) as Number).toLong()
    }

    fun copyAll(notes: List<AnkiConnect.Note>, media: File): Int {
        var n = 0
        notes.forEach { note ->
            runCatching { send(note.fields, note.tags.joinToString(" "), media) }.onSuccess { n++ }
                .onFailure { if (!duplicate(it)) throw it }
        }
        prefs.edit().putBoolean(COPIED, true).apply()
        return n
    }

    fun duplicate(t: Throwable) = t.message.orEmpty().contains("duplicate", ignoreCase = true)

    internal fun anki(value: String, media: File, store: (File) -> Unit = ::storeFile): String =
        value.replace(AUDIO) { m -> m.groupValues[1].also { attach(it, media, store) }.let { "[sound:$it]" } }
            .also { v -> IMG.findAll(v).forEach { attach(it.groupValues[1], media, store) } }

    private fun attach(name: String, media: File, store: (File) -> Unit) = File(media, name).takeIf { it.isFile }?.let(store)

    private fun storeFile(f: File) {
        call("storeMediaFile", JSONObject().put("filename", f.name).put("data", java.util.Base64.getEncoder().encodeToString(f.readBytes())))
    }

    private fun call(action: String, params: JSONObject): Any? {
        val c = URI(URL).toURL().openConnection() as HttpURLConnection
        c.connectTimeout = 3_000
        c.readTimeout = 30_000
        c.requestMethod = "POST"
        c.doOutput = true
        val body = runCatching { c.outputStream.use { it.write(JSONObject().put("action", action).put("version", 6).put("params", params).toString().toByteArray()) }; c.inputStream.use { it.readBytes().decodeToString() } }
            .getOrElse { throw IllegalStateException("Anki isn't open, or AnkiConnect isn't installed in it") }
        val r = JSONObject(body)
        r.opt("error").takeIf { it != null && it != JSONObject.NULL }?.let { throw IllegalStateException(it.toString()) }
        return r.opt("result")
    }

    private val AUDIO = Regex("""\[audio:([^\]]+)]""")
    private val IMG = Regex("""<img src="([^"]+)"""")
}

@androidx.compose.runtime.Composable
internal fun CardsToRows() {
    val scope = androidx.compose.runtime.rememberCoroutineScope()
    var decks by androidx.compose.runtime.remember { mutableStateOf<List<String>?>(null) }
    var note by androidx.compose.runtime.remember { mutableStateOf<String?>(null) }
    var mine by androidx.compose.runtime.remember { mutableStateOf<List<AnkiConnect.Note>>(emptyList()) }
    androidx.compose.runtime.LaunchedEffect(CardsTo.anki) {
        if (!CardsTo.anki) return@LaunchedEffect
        kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
            runCatching { CardsTo.decks() }.onSuccess { decks = it; note = null }.onFailure { note = it.message }
            if (!CardsTo.copied) mine = runCatching { AnkiConnect.Own({ Store.own }, Store.mediaDir, File(android.content.Context.dataDir, "tmp")).notes(null) }.getOrDefault(emptyList())
        }
    }
    Choice("Cards go to", "Add to reviews and Hachidori's + send new cards here", if (CardsTo.anki) "Anki" else "kumapie") { CardsTo.choose(!CardsTo.anki) }
    if (!CardsTo.anki) return
    Choice("Anki deck", "Click to pick the next deck", CardsTo.deck, decks?.takeIf { it.size > 1 }?.let { d -> { CardsTo.pickDeck(d[(d.indexOf(CardsTo.deck) + 1) % d.size]) } })
    if (decks != null && CardsTo.deck !in decks.orEmpty()) Line("Anki has no deck called ${CardsTo.deck}: click Anki deck to pick one.", Look.body.copy(color = Look.accent, fontSize = 13.sp), Modifier.padding(start = 20.dp, top = 4.dp))
    if (CardsTo.presetFailed) Line("Couldn't set Hachidori's Anki fields: open Hachidori's settings › Anki.", Look.body.copy(color = Look.accent, fontSize = 13.sp), Modifier.padding(start = 20.dp, top = 4.dp))
    if (mine.isNotEmpty() && !CardsTo.copied) Choice("Copy my ${mine.size} kumapie cards to Anki", "Once. They stay in kumapie, hidden while cards go to Anki", "Copy") {
        note = "Copying…"
        scope.launch(kotlinx.coroutines.Dispatchers.IO) {
            runCatching { CardsTo.copyAll(mine, Store.mediaDir) }.onSuccess { n -> note = "Copied $n cards to ${CardsTo.deck}"; mine = emptyList() }.onFailure { note = it.message }
        }
    }
    note?.let { Line(it, Look.body.copy(color = Look.muted, fontSize = 13.sp), Modifier.padding(start = 20.dp, top = 4.dp), maxLines = 2) }
}
