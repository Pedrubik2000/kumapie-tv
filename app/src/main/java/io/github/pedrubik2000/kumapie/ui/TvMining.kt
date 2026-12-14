package io.github.pedrubik2000.kumapie.ui

import android.app.Activity
import android.content.Context
import android.graphics.Bitmap
import android.os.Build
import android.view.PixelCopy
import android.view.SurfaceView
import android.util.Log
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.width
import androidx.media3.ui.PlayerView
import io.github.pedrubik2000.kumapie.data.Lang
import io.github.pedrubik2000.kumapie.data.Settings
import io.github.pedrubik2000.kumapie.i18n.tr
import io.github.pedrubik2000.kumapie.lang.minedNote
import io.github.pedrubik2000.kumapie.lang.removeMined
import io.github.pedrubik2000.kumapie.lang.Japanese
import io.github.pedrubik2000.kumapie.lang.LangKit
import io.github.pedrubik2000.kumapie.lang.Language
import io.github.pedrubik2000.kumapie.lang.Languages
import io.github.pedrubik2000.kumapie.lang.Miner
import io.github.pedrubik2000.kumapie.lang.SensePick
import io.github.pedrubik2000.kumapie.lang.YomitanDictionaries
import io.github.pedrubik2000.kumapie.player.SceneController
import io.github.pedrubik2000.kumapie.player.screenFrame
import io.github.pedrubik2000.kumapie.player.WordPicker
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import java.io.File
import kotlin.coroutines.resume

internal fun japaneseKnown(context: Context, settings: Settings) = TvMining.languages(context, settings).japanese.known
internal fun tvLanguages(context: Context, settings: Settings) = TvMining.languages(context, settings)

internal object TvMining {
    @Volatile private var kit: LangKit? = null
    private val ready: LangKit get() = requireNotNull(kit) { "TvMining.languages(context, settings) first" }
    val languages: Languages get() = ready.languages
    val yomitan: YomitanDictionaries get() = ready.yomitan
    private val work = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    val mined = HashMap<String, Long>()
    var note by mutableStateOf<Pair<String, String?>?>(null)
    @Volatile var fetching: String? = null
    @Volatile var failed: Pair<String, Long>? = null
    @Volatile var unsupported: String? = null
    internal var installer: suspend (Lang, (String) -> Unit) -> List<String> = { lang, progress -> yomitan.installRecommended(lang, progress) }
    @Volatile var reading = false
    @Volatile var undo: Pair<String, Long>? = null
    val pendingUndo: MutableSet<String> = java.util.concurrent.ConcurrentHashMap.newKeySet()
    const val UNDO_MS = 5_000L

    fun armUndo(key: String) {
        undo = key to System.currentTimeMillis() + UNDO_MS
        note = tr("Added · hold ↑ again to undo") to null
    }

    fun undoOpen(key: String) = undo?.let { it.first == key && System.currentTimeMillis() < it.second } == true

    @Volatile var removeAsk: Pair<String, Long>? = null

    fun armRemove(key: String, own: Boolean) {
        removeAsk = key to System.currentTimeMillis() + UNDO_MS
        note = tr(if (own) "Already in your reviews · hold ↑ again to remove" else "In Anki · hold ↑ again to remove") to null
    }

    fun removeOpen(key: String) = removeAsk?.let { it.first == key && System.currentTimeMillis() < it.second } == true

    fun longNote(text: String) = text == tr("Added · hold ↑ again to undo") || text == tr("Already in your reviews · hold ↑ again to remove") || text == tr("In Anki · hold ↑ again to remove")

    fun backend(context: Context, settings: Settings, lang: String) = io.github.pedrubik2000.kumapie.lang.NoPcBackend(
        io.github.pedrubik2000.kumapie.lang.Progress.of(context), lang, { languages(context, settings).of(lang) },
        { surface, _ -> "tts:$surface" }, { languages(context, settings).japanese.say(it, "", online = false) })

    fun languages(context: Context, settings: Settings): Languages {
        if (kit == null) {
            kit = LangKit.get(context, settings)
            MineQueue.drain(context, settings)
            if (yomitan.of(Lang.JAPANESE).isNotEmpty() && yomitan.lacksRecommended(Lang.JAPANESE)) fetchJapanese(context, settings)
        }
        return languages
    }

    fun miner(context: Context, settings: Settings): Miner = languages(context, settings).let { ready.miner }
    fun fetchJapanese(context: Context, settings: Settings) {
        if (fetching != null) return
        fetching = tr("Downloading the Japanese dictionaries…")
        work.launch {
            failed = null
            runCatching {
                val lines = installer(Lang.JAPANESE) { fetching = it }
                lines.forEach { Log.i("kumapie", "ja dictionary: $it") }
                if (yomitan.of(Lang.JAPANESE).isEmpty() && lines.isNotEmpty()) error(lines.joinToString("; "))
            }
                .onFailure { Log.w("kumapie", "Japanese dictionaries: $it"); failed = (it.message ?: it.toString()) to System.currentTimeMillis() }
            fetching = null
            MineQueue.drain(context, settings)
        }
    }
}

fun dictionariesState(context: Context, settings: Settings): String {
    TvMining.unsupported?.let { return tr("Dictionaries can't run on this device: %s", it) }
    TvMining.languages(context, settings)
    TvMining.fetching?.let { return it }
    if (TvMining.yomitan.of(Lang.JAPANESE).isNotEmpty()) return tr("✓ ready")
    val (why, at) = TvMining.failed ?: return tr("Starting…")
    if (System.currentTimeMillis() - at > 15_000) TvMining.fetchJapanese(context, settings)
    return tr("Couldn't download them (%s). Trying again…", why)
}

suspend fun startJapaneseDictionaries(context: Context, settings: Settings) = withContext(Dispatchers.IO) {
    TvMining.unsupported = io.github.pedrubik2000.kumapie.lang.dictionaryEngineError()
    if (TvMining.unsupported != null) return@withContext
    TvMining.languages(context, settings)
    if (TvMining.yomitan.of(Lang.JAPANESE).isEmpty()) TvMining.fetchJapanese(context, settings)
}

internal fun removeMinedCard(context: Context, settings: Settings, ctl: SceneController, key: String, note: Long, scope: CoroutineScope) {
    scope.launch(Dispatchers.IO) {
        val language = TvMining.languages(context, settings).of(ctl.lang)
        val ok = language.known.removeMined(note)
        withContext(Dispatchers.Main) {
            if (ok) { TvMining.mined.remove(key); repaint(language, ctl) }
            TvMining.note = tr(if (ok) "Card removed" else "Couldn't remove the card") to null
        }
    }
}

private fun takeBack(context: Context, settings: Settings, ctl: SceneController, key: String, scope: CoroutineScope) {
    TvMining.undo = null
    val note = TvMining.mined[key] ?: 0L
    if (note == 0L) { TvMining.pendingUndo += key; TvMining.note = tr("Card removed") to null }
    else removeMinedCard(context, settings, ctl, key, note, scope)
}

private fun holdOnCarded(context: Context, settings: Settings, ctl: SceneController, key: String, pkg: String, scope: CoroutineScope): Boolean {
    if (TvMining.undoOpen(key)) { takeBack(context, settings, ctl, key, scope); return true }
    TvMining.mined[key]?.takeIf { it != 0L && pkg != io.github.pedrubik2000.kumapie.lang.SrsCards.PKG }?.let { note ->
        val preview = android.content.Intent("com.ichi2.anki.kuma3.OPEN_SCREEN").setPackage(pkg)
            .putExtra("screen", "preview").putExtra("note_id", note)
        runCatching { context.startActivity(preview) }.onFailure { TvMining.note = (it.message ?: it.toString()) to null }
        return true
    }
    val note = TvMining.languages.of(ctl.lang).known.minedNote(key) ?: return false
    if (!TvMining.removeOpen(key)) TvMining.armRemove(key, pkg == io.github.pedrubik2000.kumapie.lang.SrsCards.PKG)
    else { TvMining.removeAsk = null; removeMinedCard(context, settings, ctl, key, note, scope) }
    return true
}

fun mineWord(context: Context, api: io.github.pedrubik2000.kumapie.data.Backend, settings: Settings, ctl: SceneController, picker: WordPicker, scope: CoroutineScope, view: PlayerView?, alt: io.github.pedrubik2000.kumapie.lang.Headword? = null) {
    fun say(text: String, tail: String? = null) { TvMining.note = text to tail }
    val segment = picker.selected
    val key = segment?.word ?: return say(tr("Pick a word first"))
    val miner = TvMining.miner(context, settings)
    val japanese = TvMining.languages.of(ctl.lang) is Japanese
    if (japanese && ownCards(context, settings, ctl.lang)) {
        if (TvMining.yomitan.of(Lang.JAPANESE).isEmpty()) TvMining.fetchJapanese(context, settings)
    } else if (japanese) {
        TvMining.fetching?.let { return say(it) }
        if (TvMining.yomitan.of(Lang.JAPANESE).isEmpty()) {
            TvMining.fetchJapanese(context, settings)
            return say(tr("Downloading the Japanese dictionaries (once): hold ↑ again after"))
        }
    }
    val anki = io.github.pedrubik2000.kumapie.lang.Cards.get(context)
    val pkg = TvMining.languages.of(ctl.lang).known.ankiApp() ?: return say(tr("No kuma3 Anki on this device."))
    if (!anki.hasPermission(pkg)) {
        (context as? Activity)?.requestPermissions(arrayOf(anki.permission(pkg)), 1)
        return say(tr("Allow kumapie to use Anki, then hold ↑ again"))
    }
    if (alt != null && !(japanese && pkg == io.github.pedrubik2000.kumapie.lang.SrsCards.PKG)) return say(tr("Only the line's word can be added here"))
    if (alt == null && holdOnCarded(context, settings, ctl, key, pkg, scope)) return
    val scene = ctl.scene
    val line = picker.line
    val word = ctl.words[key]
    val def = scene.def(line, key)
    val lemma = def?.lemma?.takeIf { it.isNotBlank() } ?: word?.lemma?.takeIf { it.isNotBlank() }
    loggedWord(ctl, picker, key).let { e -> scope.launch(Dispatchers.IO) { io.github.pedrubik2000.kumapie.lang.WordLog.of(context).add(e, playableQuery(context, e.episode)) } }
    if (japanese && pkg == io.github.pedrubik2000.kumapie.lang.SrsCards.PKG) return MineQueue.press(context, settings, ctl, picker, view, key, lemma, alt)
    say(if (pkg == io.github.pedrubik2000.kumapie.lang.SrsCards.PKG) tr("Adding the card…") else tr("Adding to Anki…"))
    scope.launch {
        runCatching {
            val w = if (japanese) {
                val cue = scene.cues[line]
                val offset = cue.segments.take(picker.seg).sumOf { it.text.length }
                withContext(Dispatchers.IO) { io.github.pedrubik2000.kumapie.lang.WordCard.japaneseWord(TvMining.languages.japanese, cue.text, offset, segment.text, key, lemma ?: key, word?.reading.orEmpty(), SensePick.english(scene, line)) }
            } else withContext(Dispatchers.IO) {
                io.github.pedrubik2000.kumapie.lang.WordCard.auto(TvMining.languages.of(ctl.lang), TvMining.yomitan, ctl, line, segment.text, key)
            }
            val picture = runCatching { screenFrame(view, context.cacheDir) }.getOrNull()
            miner.mine(Miner.Request(ctl.episode, scene, line, w, picture)) {}
        }
            .onSuccess {
                TvMining.mined[key] = miner.lastNote
                if (miner.lastNote != 0L) TvMining.armUndo(key) else say(it)
                ctl.words[key]?.let { w -> ctl.words[key] = w.copy(card = "b") }
                val language = TvMining.languages(context, settings).of(ctl.lang)
                runCatching { language.known.mined(miner.lastNote, ctl, pcColours(ctl)) }.onFailure { Log.w("kumapie", "mined card not read: $it") }
            }
            .onFailure { say(it.message ?: it.toString()) }
    }
}

suspend fun paintCards(context: Context, settings: Settings, ctl: SceneController, again: Boolean = true) {
    val language = TvMining.languages(context, settings).of(ctl.lang)
    language.known.noiseWhite(ctl)
    if (!runCatching { if (again) language.known.readCards() else language.known.readCardsOnce() }.onFailure { Log.w("kumapie", "cards: $it") }.getOrDefault(false)) return
    repaint(language, ctl)
    val due = ctl.words.filterValues { it.card == "d" }.keys
    Log.i("kumapie", "kuma3 queue: ${language.known.cardIndex.due?.size} cards (${language.known.cardIndex.due?.values?.groupingBy { it }?.eachCount()}); due words in this episode: " + ctl.episode.scenes.withIndex().flatMap { (i, s) ->
        s.cues.flatMap { it.segments }.mapNotNull { it.word }.filter { it in due }.distinct().map { "$it@${i + 1}" } }.take(40))
}

suspend fun openCards(context: Context, settings: Settings, ctl: SceneController) {
    MineQueue.current = java.lang.ref.WeakReference(ctl)
    val language = TvMining.languages(context, settings).of(ctl.lang)
    language.known.noiseWhite(ctl)
    if (settings.plainWords) {
        runCatching { language.known.readCards() }
        return
    }
    TvMining.reading = true
    try {
        val t0 = System.currentTimeMillis()
        val saved = runCatching { language.known.loadCards() }.getOrDefault(false)
        if (saved) {
            repaint(language, ctl)
            Log.i("kumapie", "saved cards: words coloured in ${System.currentTimeMillis() - t0} ms, ${ctl.words.values.count { it.card == "d" }} due in this episode")
            val synced = runCatching { language.known.syncAnki(90_000) }.onFailure { Log.w("kumapie", "kuma3 sync: $it") }.getOrDefault(false)
            paintCards(context, settings, ctl, again = synced)
        } else {
            paintCards(context, settings, ctl, again = false)
            if (runCatching { language.known.syncAnki(90_000) }.getOrDefault(false)) paintCards(context, settings, ctl)
        }
    } finally {
        TvMining.reading = false
    }
}

suspend fun syncAnki(context: Context, settings: Settings, ctl: SceneController, wait: Boolean, busy: () -> Boolean = { false }) {
    val language = TvMining.languages(context, settings).of(ctl.lang)
    val synced = runCatching { language.known.syncAnki(if (wait) 90_000 else 0) }.onFailure { Log.w("kumapie", "kuma3 sync: $it") }.getOrDefault(false)
    if (synced && !busy()) paintCards(context, settings, ctl)
}

fun moveRated(rating: TvRating) {
    val flow = rating.flow ?: return
    io.github.pedrubik2000.kumapie.data.Pending.track(kotlinx.coroutines.GlobalScope.launch(Dispatchers.IO) { flow.leave() })
}

fun syncAnkiLater(context: Context, settings: Settings, ctl: SceneController) {
    io.github.pedrubik2000.kumapie.data.Pending.track(kotlinx.coroutines.GlobalScope.launch(Dispatchers.IO) { syncAnki(context.applicationContext, settings, ctl, wait = false) })
    io.github.pedrubik2000.kumapie.lang.DeviceSync.soon(context.applicationContext)
}

internal fun repaint(language: Language, ctl: SceneController) = language.known.repaint(ctl, pcColours(ctl))

internal fun pcColours(ctl: SceneController) = !io.github.pedrubik2000.kumapie.data.StreamedEpisode.isOne(ctl.episode.id)

suspend fun joinNames(context: Context, settings: Settings, episode: io.github.pedrubik2000.kumapie.data.EpisodeDetail): io.github.pedrubik2000.kumapie.data.EpisodeDetail {
    val language = TvMining.languages(context, settings).of(episode.lang)
    return withContext(Dispatchers.Default) { language.joinNames(episode) }
}

private const val NOTE_MS = 3_500L

@Composable
internal fun BoxScope.MinedNote() {
    val note = TvMining.note
    LaunchedEffect(note) { if (note != null) { delay(if (TvMining.longNote(note.first)) TvMining.UNDO_MS else NOTE_MS); if (TvMining.note === note) TvMining.note = null } }
    if (note != null) TopNote(note.first, error = false, tail = note.second)
}
