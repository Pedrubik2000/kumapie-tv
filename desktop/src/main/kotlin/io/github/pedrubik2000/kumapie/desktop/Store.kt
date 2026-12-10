package io.github.pedrubik2000.kumapie.desktop

import android.content.SharedPreferences
import io.github.pedrubik2000.kumapie.data.Addons
import io.github.pedrubik2000.kumapie.data.Backend
import io.github.pedrubik2000.kumapie.data.EpisodeDetail
import io.github.pedrubik2000.kumapie.data.Scene
import io.github.pedrubik2000.kumapie.data.Settings
import io.github.pedrubik2000.kumapie.data.forgetFile
import io.github.pedrubik2000.kumapie.data.notAnEpisode
import io.github.pedrubik2000.kumapie.data.rememberFile
import io.github.pedrubik2000.kumapie.data.Span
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
    val srs: Srs by lazy { Srs(JdbcSqlDb(dbFile.apply { parentFile.mkdirs() }), "PC") }

    val mediaDir = File(android.content.Context.dataDir, "media")
    private val IMG = Regex("<img src=\"([^\"]+)\"")
    private val SOUND = Regex("""\[audio:([^\]]+)]""")

    fun picture(fields: String): File? = media(fields, "Image", IMG)
    fun audio(fields: String): File? = media(fields, "Sentence Audio", SOUND)

    private fun media(fields: String, field: String, pattern: Regex): File? =
        runCatching { org.json.JSONObject(fields).optString(field) }.getOrNull()?.let { pattern.find(it)?.groupValues?.get(1) }
            ?.let { File(mediaDir, it) }?.takeIf { it.isFile }

    class AlreadyThere : IllegalStateException("Already in your reviews")
    val progress: Progress by lazy { Progress(context.filesDir, Settings(context)) }

    fun cardWord(word: String, reading: String): String = WordKey.furigana(word, reading)


    fun mine(episode: EpisodeDetail, scene: Scene, line: Int, word: String, surface: String, reading: String, meaning: String,
             audio: File?, picture: File?, mono: String? = null): Long = synchronized(srs.mineLock) {
        val cardWord = cardWord(word, reading)
        if (srs.cardId(cardWord) != null) throw AlreadyThere()
        val sentence = scene.cues.getOrNull(line)?.text ?: scene.cues.joinToString("") { it.text }
        val bold = surface.takeIf { it.isNotEmpty() && it in sentence } ?: word
        val at = sentence.indexOf(bold)
        val marked = if (at < 0) esc(sentence) else esc(sentence.substring(0, at)) + "<b>" + esc(bold) + "</b>" + esc(sentence.substring(at + bold.length))
        val notes = scene.english.joinToString(" ") { it.text }
        val context = "Mined in kumapie: ${episode.show} · ${episode.title}, at ${scene.ms / 60_000}:${"%02d".format(scene.ms / 1000 % 60)}."
        val stem = "${episode.id.replace(Regex("[^A-Za-z0-9_-]"), "_")}_${scene.ms}_${System.currentTimeMillis()}"
        val fields = org.json.JSONObject().put("Notes", esc(notes)).put("Context", esc(context))
        mono?.takeIf { it.isNotBlank() }?.let { fields.put("Definition (monolingual)", esc(it)) }
        keep(audio, "$stem.ogg")?.let { fields.put("Sentence Audio", "[audio:$it]") }
        keep(picture, "$stem.jpg")?.let { fields.put("Image", "<img src=\"$it\">") }
        srs.addCard(cardWord, marked, meaning, episode.show, episode.title, scene.index, fields.toString(), "kumapie ja::word").id
    }

    fun local(e: EpisodeDetail, resume: Double?): EpisodeDetail {
        val marks = srs.myMarks()
        val due = srs.db.query("SELECT word, due FROM cards WHERE (' ' || tags || ' ') NOT LIKE '% ${Srs.DELETED} %'") { it.string(0) to (if (it.isNull(1)) null else it.long(1)) }.toMap()
        val words = e.words.mapValues { (key, w) ->
            val mark = marks[key]?.first
            val card = cardWord(key, w.reading).let { k -> if (k in due) Srs.state(due[k]) else w.card }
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

    private fun esc(s: String) = s.replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;")
}

class StreamBackend(private val addons: Addons, private val prefs: SharedPreferences, private val query: Map<String, String>) : Backend by NoAudio {
    private val id = query["id"].orEmpty()
    private val type = query["type"] ?: "series"
    @Volatile private var lengthMs = 0L

    fun opened(ok: Boolean, durationMs: Long) {
        lengthMs = durationMs
        if (ok && !notAnEpisode(durationMs)) prefs.rememberFile(query) else prefs.forgetFile(id)
    }

    private fun place(pos: Double, durationMs: Long) {
        if (durationMs > 0) lengthMs = durationMs
        val length = lengthMs / 1000.0
        if (pos <= 0 || lengthMs <= 0 || notAnEpisode(lengthMs)) return
        addons.played(id, if (pos > length - 120) 0.0 else pos, length)
        addons.sync.watchingAt(id, type, (pos * 1000).toLong(), lengthMs)
    }

    fun leave(pos: Double, durationMs: Long) {
        place(pos, durationMs)
        addons.left(id, type, (pos * 1000).toLong(), lengthMs)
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
