package io.github.pedrubik2000.kumapie.desktop

import io.github.pedrubik2000.kumapie.data.Api
import io.github.pedrubik2000.kumapie.data.Backend
import io.github.pedrubik2000.kumapie.data.EpisodeDetail
import io.github.pedrubik2000.kumapie.data.Scene
import io.github.pedrubik2000.kumapie.data.Settings
import io.github.pedrubik2000.kumapie.data.Show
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
             audio: File?, picture: File?): Long = synchronized(srs.mineLock) {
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

    fun local(shows: List<Show>): List<Show> {
        val view = progress.merged
        return shows.map { s ->
            s.copy(episodes = s.episodes.map { ep ->
                val pos = view.pos[ep.id]?.takeIf { (view.posAt[ep.id] ?: 0) >= ep.resumedAt } ?: return@map ep
                ep.copy(resume = pos, resumedAt = view.posAt[ep.id] ?: ep.resumedAt, watchedFlag = ep.watchedFlag || ep.id in view.done)
            })
        }
    }

    private fun keep(file: File?, name: String): String? = file?.takeIf { it.length() > 0 }?.let {
        mediaDir.mkdirs()
        it.copyTo(File(mediaDir, name), overwrite = true)
        it.delete()
        name
    }

    private fun esc(s: String) = s.replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;")
}

class PcBackend(private val api: Api, private val ownProgress: Boolean) : Backend by api {
    override suspend fun progress(episode: String, pos: Double, watched: Double, ranges: List<Span>, done: Boolean) =
        if (ownProgress) withContext(Dispatchers.IO) { Store.progress.record(episode, pos, watched, "ja", ranges, done) }
        else api.progress(episode, pos, watched, ranges, done)

    override suspend fun lookup(word: String, scene: String): Int = withContext(Dispatchers.IO) { Store.progress.lookup(word) }

    override suspend fun markKnown(word: String, known: Boolean, scene: String): String = withContext(Dispatchers.IO) {
        Store.progress.mark(word, known)
        Store.srs.mark(word, known)
        if (known) "k" else "u"
    }
}
