package io.github.pedrubik2000.kumapie.desktop

import io.github.pedrubik2000.kumapie.i18n.tr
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

internal object CardsTo {
    const val KEY = "cards_to"
    private const val COPIED = "pc_cards_copied_to_anki"
    private const val PRESET = "pc_hd_anki_preset"
    val model: String = Lang.JAPANESE.noteTypes.first()
    @Volatile var chosenDeck: () -> String? = { null }
    val deck: String get() = chosenDeck()?.ifBlank { null } ?: Lang.JAPANESE.deck
    val preset = mapOf("Word" to "{expression}", "Sentence" to "{cloze-prefix}{cloze-body}{cloze-suffix}", MinedCard.DEF_BI to "{main-definition}",
        "Image" to "{screenshot}", "Sentence Audio" to "{sentence-audio}")

    private val prefs by lazy { io.github.pedrubik2000.kumapie.data.Settings(android.content.Context()).prefs }
    var anki by mutableStateOf(prefs.getString(KEY, null) == "anki")
        private set
    val copied: Boolean get() = prefs.getBoolean(COPIED, false)

    fun refresh() { (prefs.getString(KEY, null) == "anki").let { if (it != anki) choose(it) } }

    fun choose(toAnki: Boolean) {
        prefs.edit().putString(KEY, if (toAnki) "anki" else "kumapie").apply()
        anki = toAnki
        if (!toAnki && !prefs.getBoolean(KnownSources.ANKI_ON, false)) KnownSources.clearAnki()
        route()
    }

    var presetFailed by mutableStateOf(false)
        private set

    fun route() {
        Hd.pc.appAnki = if (anki) null else Hd.anki::answer
        Hd.pc.ankiSeen = if (anki) Hd::peek else null
        if (!anki) return
        Thread { runCatching { KnownSources.readAnki(io.github.pedrubik2000.kumapie.data.Settings(android.content.Context()), extra = deck) } }.apply { isDaemon = true }.start()
        val mark = "${Lang.JAPANESE.deck}|$model|${preset.hashCode()}|${CardRemoval.MARK}"
        if (!Hd.pc.enabled || prefs.getString(PRESET, null) == mark) return
        presetFailed = !Hd.pc.presetAnki(deck, model, preset, listOf("hachidori", CardRemoval.MARK), refresh = true)
        if (!presetFailed) prefs.edit().putString(PRESET, mark).apply()
    }

    class Check(val deck: Boolean, val model: Boolean)

    fun check(): Check = Check(deck in names("deckNames"), model in names("modelNames"))

    fun createDeck() { KnownSources.call("createDeck", JSONObject().put("deck", deck)) }

    private fun names(action: String): List<String> = (KnownSources.call(action, JSONObject()) as JSONArray).let { a -> (0 until a.length()).map(a::getString) }

    internal fun wordQuery(word: String) = listOf("deck:$deck", "note:$model", "Word:$word")
        .joinToString(" ") { "\"" + it.replace(Regex("""[\\"*_]""")) { m -> "\\" + m.value } + "\"" }

    fun send(fields: Map<String, String>, tags: String, media: File): Long {
        fields["Word"]?.takeIf { it.isNotBlank() }?.let { w ->
            check((KnownSources.call("findNotes", JSONObject().put("query", wordQuery(w))) as JSONArray).length() == 0) { "cannot create note because it is a duplicate" }
        }
        val sent = fields.mapValues { (_, v) -> anki(v, media) }
        val note = JSONObject().put("deckName", deck).put("modelName", model).put("fields", JSONObject(sent))
            .put("tags", JSONArray(tags.split(' ').filter { it.isNotEmpty() } + CardRemoval.MARK)).put("options", JSONObject().put("allowDuplicate", true))
        return (KnownSources.call("addNote", JSONObject().put("note", note)) as Number).toLong()
    }

    fun fields(w: kumahub.srs.CardWire.Wire): Map<String, String> =
        mapOf("Word" to w.word, "Sentence" to w.sentence, MinedCard.DEF_BI to w.meaning) +
            JSONObject(w.fields.ifEmpty { "{}" }).let { o -> o.keys().asSequence().associateWith { o.getString(it) } }

    class Copied(val sent: Int, val failed: Int, val first: String?)

    fun copyAll(notes: List<AnkiConnect.Note>, media: File): Copied {
        var sent = 0
        var failed = 0
        var first: String? = null
        notes.forEach { note ->
            runCatching { send(note.fields, note.tags.joinToString(" "), media) }.onSuccess { sent++ }
                .onFailure { if (!duplicate(it)) { failed++; first = first ?: it.message } }
        }
        if (failed == 0) prefs.edit().putBoolean(COPIED, true).apply()
        return Copied(sent, failed, first)
    }

    fun duplicate(t: Throwable) = t.message.orEmpty().contains("duplicate", ignoreCase = true)

    internal fun anki(value: String, media: File, store: (File) -> Unit = ::storeFile): String =
        value.replace(AUDIO) { m -> m.groupValues[1].also { attach(it, media, store) }.let { "[sound:$it]" } }
            .also { v -> IMG.findAll(v).forEach { attach(it.groupValues[1], media, store) } }

    private fun attach(name: String, media: File, store: (File) -> Unit) = File(media, name).takeIf { it.isFile }?.let(store)

    private fun storeFile(f: File) {
        KnownSources.call("storeMediaFile", JSONObject().put("filename", f.name).put("data", java.util.Base64.getEncoder().encodeToString(f.readBytes())))
    }


    private val AUDIO = Regex("""\[audio:([^\]]+)]""")
    private val IMG = Regex("""<img src="([^"]+)"""")
}

@androidx.compose.runtime.Composable
internal fun CardsToRows() {
    val scope = androidx.compose.runtime.rememberCoroutineScope()
    var check by androidx.compose.runtime.remember { mutableStateOf<CardsTo.Check?>(null) }
    var note by androidx.compose.runtime.remember { mutableStateOf<String?>(null) }
    var mine by androidx.compose.runtime.remember { mutableStateOf<List<AnkiConnect.Note>>(emptyList()) }
    var again by androidx.compose.runtime.remember { mutableStateOf(0) }
    androidx.compose.runtime.LaunchedEffect(CardsTo.anki, again) {
        if (!CardsTo.anki) return@LaunchedEffect
        kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
            runCatching { CardsTo.check() }.onSuccess { check = it; note = null }.onFailure { check = null; note = it.message }
            if (!CardsTo.copied) mine = runCatching { AnkiConnect.Own({ Store.own }, Store.mediaDir, File(android.content.Context.dataDir, "tmp")).notes(null) }.getOrDefault(emptyList())
        }
    }
    Choice(tr("Cards go to"), tr("Add to reviews and Hachidori's + send new cards here"), if (CardsTo.anki) "Anki" else "kumapie") { CardsTo.choose(!CardsTo.anki) }
    if (!CardsTo.anki) return
    val warn = Look.body.copy(color = Look.accent, fontSize = 13.sp)
    val c = check
    Choice(tr("Anki deck"), tr("Same deck and note type as on your tablet: %s", CardsTo.model), CardsTo.deck, null)
    if (c != null && !c.deck) Choice(tr("Anki has no %s deck", CardsTo.deck), tr("Click to make it in Anki"), tr("Make it")) {
        scope.launch(kotlinx.coroutines.Dispatchers.IO) { runCatching { CardsTo.createDeck() }.onFailure { note = it.message }; again++ }
    }
    if (c != null && !c.model) Line(tr("Anki has no %s note type, so cards can't be added. Import it into Anki first.", CardsTo.model), warn, Modifier.padding(start = 20.dp, top = 4.dp), maxLines = 2)
    if (CardsTo.presetFailed) Line(tr("Couldn't set Hachidori's Anki fields: open Hachidori's settings › Anki."), warn, Modifier.padding(start = 20.dp, top = 4.dp))
    if (mine.isNotEmpty() && !CardsTo.copied && c?.deck == true && c.model) Choice(tr("Copy my %d kumapie cards to Anki", mine.size), tr("Once. They stay in kumapie, hidden while cards go to Anki"), tr("Copy")) {
        note = tr("Copying…")
        scope.launch(kotlinx.coroutines.Dispatchers.IO) {
            runCatching { CardsTo.copyAll(mine, Store.mediaDir) }.onSuccess { r ->
                note = tr("Copied %1\$d cards to %2\$s", r.sent, CardsTo.deck) + if (r.failed > 0) tr("; %1\$d failed (%2\$s). Copy again to retry them.", r.failed, r.first) else ""
                if (r.failed == 0) mine = emptyList()
            }.onFailure { note = it.message }
        }
    }
    note?.let { Line(it, Look.body.copy(color = Look.muted, fontSize = 13.sp), Modifier.padding(start = 20.dp, top = 4.dp), maxLines = 2) }
}
