package io.github.pedrubik2000.kumapie.desktop

import io.github.pedrubik2000.kumapie.i18n.tr
import android.content.SharedPreferences
import io.github.pedrubik2000.kumapie.data.Addons
import io.github.pedrubik2000.kumapie.data.isLast
import io.github.pedrubik2000.kumapie.data.Backend
import io.github.pedrubik2000.kumapie.data.EpisodeDetail
import io.github.pedrubik2000.kumapie.data.Scene
import io.github.pedrubik2000.kumapie.data.Settings
import io.github.pedrubik2000.kumapie.data.forgetFile
import io.github.pedrubik2000.kumapie.data.notAnEpisode
import io.github.pedrubik2000.kumapie.data.rememberFile
import io.github.pedrubik2000.kumapie.data.Span
import io.github.pedrubik2000.kumapie.data.Lang
import io.github.pedrubik2000.kumapie.lang.MinedCard
import io.github.pedrubik2000.kumapie.lang.OwnCards
import io.github.pedrubik2000.kumapie.lang.Progress
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kumahub.srs.JdbcSqlDb
import kumahub.srs.Srs
import kumahub.srs.WordKey
import java.io.File

object Store {
    private val context = android.content.Context()
    val dbFile = File(android.content.Context.dataDir, "srs/pedro/${Srs.LANG}.db")
    val own: OwnCards by lazy {
        val s = Srs(JdbcSqlDb(dbFile.apply { parentFile.mkdirs() }), "PC")
        val prefs = Settings(context).prefs
        val y by lazy { io.github.pedrubik2000.kumapie.lang.YomitanDictionaries.get(context) }
        OwnCards(s, { io.github.pedrubik2000.kumapie.lang.SettingsSync.limits(prefs).copy(markLeeches = PcHub.on) },
            io.github.pedrubik2000.kumapie.lang.CardRanks(s, { io.github.pedrubik2000.kumapie.lang.CardFrequency.order(prefs) }, { y.all.value.any { it.enabled && it.freq > 0 } }) { y.query(Lang.JAPANESE, it) })
            .also { o -> kotlin.concurrent.thread(isDaemon = true, name = "card-ranks") { runCatching { o.ranks?.fill() } } }
    }
    val srs: Srs get() = own.srs

    val mediaDir = File(android.content.Context.dataDir, "media")
    private val IMG = Regex("<img src=\"([^\"]+)\"")
    private val SOUND = Regex("""\[audio:([^\]]+)]""")

    fun picture(fields: String): File? = media(fields, "Image", IMG)
    fun audio(fields: String): File? = media(fields, "Sentence Audio", SOUND)

    private fun media(fields: String, field: String, pattern: Regex): File? =
        runCatching { org.json.JSONObject(fields).optString(field) }.getOrNull()?.let { pattern.find(it)?.groupValues?.get(1) }
            ?.let { File(mediaDir, it) }?.takeIf { it.isFile }

    class AlreadyThere : IllegalStateException(tr("Already in your reviews"))
    val progress: Progress by lazy { Progress(context.filesDir, Settings(context)) }

    fun cardWords(word: String, reading: String): List<String> = listOf(OwnCards.text(MinedCard.word(word, MinedCard.reading(word, reading), null)), WordKey.furigana(word, reading))

    fun mine(episode: EpisodeDetail, scene: Scene, line: Int, word: String, surface: String, reading: String, meaning: String,
             audio: File?, picture: File?, mono: String? = null): Long = synchronized(srs.mineLock) {
        val anki = CardsTo.anki
        if (!anki && cardWords(word, reading).any { srs.cardId(it) != null }) throw AlreadyThere()
        val fields = MinedCard.sceneWord(episode.show, episode.title, scene, line.coerceIn(0, scene.cues.lastIndex), word, word, surface.ifEmpty { word }, reading, null, meaning, mono)
        val stem = "${episode.id.replace(Regex("[^A-Za-z0-9_-]"), "_")}_${scene.ms}_${System.currentTimeMillis()}"
        keep(audio, "$stem.ogg")?.let { fields["Sentence Audio"] = "[audio:$it]" }
        keep(picture, "$stem.jpg")?.let { fields["Image"] = "<img src=\"$it\">" }
        val tags = MinedCard.tags(episode.show, Lang.JAPANESE, true).joinToString(" ")
        if (!anki) return@synchronized own.add(fields, tags)
        try { runCatching { CardsTo.send(fields, tags, mediaDir) }.getOrElse { throw if (CardsTo.duplicate(it)) AlreadyThere() else it } }
        finally { mediaDir.listFiles { f -> f.name.startsWith(stem) }?.forEach { it.delete() } }
    }

    fun local(e: EpisodeDetail, resume: Double?): EpisodeDetail {
        val marks = srs.myMarks()
        val due = srs.db.query("SELECT word, due FROM cards WHERE (' ' || tags || ' ') NOT LIKE '% ${Srs.DELETED} %'") { it.string(0) to (if (it.isNull(1)) null else it.long(1)) }.toMap()
        val words = e.words.mapValues { (key, w) ->
            val mark = marks[key]?.first
            val card = cardWords(key, w.reading).firstOrNull { it in due }?.let { Srs.state(due[it]) } ?: w.card
            val status = when (mark) { true -> "k"; false -> if (w.status == "k" && w.marked) "u" else w.status; null -> w.status }
            w.copy(marked = mark ?: w.marked, status = status, card = card)
        }
        return e.copy(words = words, resume = resume)
    }

    private fun keep(file: File?, name: String): String? = file?.takeIf { it.length() > 0 }?.let {
        mediaDir.mkdirs()
        it.copyTo(File(mediaDir, name), overwrite = true)
        it.delete()
        name
    }
}

internal suspend fun Addons.checkFinale(type: String, episode: String): Boolean {
    val last = isLast(type, episode)
    if (last) lastOfSeries(episode)
    return last
}

class StreamBackend(private val addons: Addons, private val prefs: SharedPreferences, private val query: Map<String, String>) : Backend by NoAudio {
    private val id = query["id"].orEmpty()
    private val type = query["type"] ?: "series"
    @Volatile private var lengthMs = 0L

    suspend fun translations(durationMs: Long, spoken: () -> List<Double>): List<io.github.pedrubik2000.kumapie.data.Jimaku.Line> {
        val files = withContext(Dispatchers.IO) { addons.englishFiles(type, id) }
        if (files.isEmpty()) return emptyList()
        val starts = spoken()
        return withContext(Dispatchers.Default) { Addons.fitEnglish(files, starts, durationMs / 1000.0) }
    }

    fun opened(ok: Boolean, durationMs: Long) {
        lengthMs = durationMs
        if (ok && !notAnEpisode(durationMs) && !io.github.pedrubik2000.kumapie.lang.EpisodeSource.ours(query["url"])) prefs.rememberFile(query) else prefs.forgetFile(id)
    }

    private fun place(pos: Double, durationMs: Long) {
        if (durationMs > 0) lengthMs = durationMs
        val length = lengthMs / 1000.0
        if (finished || pos <= 0 || lengthMs <= 0 || notAnEpisode(lengthMs)) return
        addons.played(id, if (pos > length - 120) 0.0 else pos, length)
        addons.sync.watchingAt(id, type, (pos * 1000).toLong(), lengthMs)
    }

    @Volatile private var finished = false

    fun reachedEnd(durationMs: Long, requestSync: () -> Unit = PcSync::syncNow) {
        if (finished) return
        if (durationMs > 0) lengthMs = durationMs
        if (lengthMs <= 0 || notAnEpisode(lengthMs)) return
        finished = true
        addons.played(id, 0.0, lengthMs / 1000.0)
        addons.done(id, type)
        requestSync()
    }

    fun leave(pos: Double, durationMs: Long, requestSync: () -> Unit = PcSync::syncNow) {
        if (finished) return
        place(pos, durationMs)
        addons.left(id, type, (pos * 1000).toLong(), lengthMs)
        if (lengthMs > 0 && !notAnEpisode(lengthMs)) requestSync()
    }

    override suspend fun progress(episode: String, pos: Double, watched: Double, ranges: List<Span>, done: Boolean) = withContext(Dispatchers.IO) {
        Store.progress.record(episode, pos, watched, "ja", ranges, done)
        place(pos, 0)
    }

    override suspend fun lookup(word: String, scene: String): Int = withContext(Dispatchers.IO) { Store.progress.lookup(word) }

    override suspend fun markKnown(word: String, known: Boolean, scene: String): String = withContext(Dispatchers.IO) {
        Store.progress.mark(word, known)
        Store.srs.mark(word, known)
        if (known) "k" else "u"
    }
}

private object NoAudio : Backend {
    override suspend fun progress(episode: String, pos: Double, watched: Double, ranges: List<Span>, done: Boolean) = Unit
    override suspend fun lookup(word: String, scene: String) = 0
    override suspend fun markKnown(word: String, known: Boolean, scene: String) = ""
    override fun wordAudio(surface: String, lang: String) = ""
    override fun definitionAudio(scene: String, line: Int, word: String) = ""
}
