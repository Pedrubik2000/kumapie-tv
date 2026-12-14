package io.github.pedrubik2000.kumapie.ui

import android.content.Context
import android.util.Log
import androidx.media3.ui.PlayerView
import io.github.pedrubik2000.kumapie.data.Cue
import io.github.pedrubik2000.kumapie.data.EpisodeDetail
import io.github.pedrubik2000.kumapie.data.Line
import io.github.pedrubik2000.kumapie.data.Scene
import io.github.pedrubik2000.kumapie.data.Segment
import io.github.pedrubik2000.kumapie.data.Settings
import io.github.pedrubik2000.kumapie.i18n.tr
import io.github.pedrubik2000.kumapie.lang.removeMined
import io.github.pedrubik2000.kumapie.lang.Headword
import io.github.pedrubik2000.kumapie.lang.Miner
import io.github.pedrubik2000.kumapie.lang.SensePick
import io.github.pedrubik2000.kumapie.lang.WordCard
import io.github.pedrubik2000.kumapie.player.PlayedAudio
import io.github.pedrubik2000.kumapie.player.SceneController
import io.github.pedrubik2000.kumapie.player.screenFrame
import io.github.pedrubik2000.kumapie.player.WordPicker
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.lang.ref.WeakReference
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.atomic.AtomicLong

internal data class MineJob(
    val id: String,
    val episode: EpisodeDetail,
    val scene: Scene,
    val line: Int,
    val offset: Int,
    val surface: String,
    val key: String,
    val lemma: String,
    val reading: String,
    val audio: String? = null,
    val headword: String = "",
    val headwordReading: String = "",
) {
    fun json(): String = JSONObject().put("id", id).put("line", line).put("offset", offset).put("surface", surface).put("key", key)
        .put("lemma", lemma).put("reading", reading).put("audio", audio).put("headword", headword).put("headwordReading", headwordReading)
        .put("episode", JSONObject().put("id", episode.id).put("show", episode.show).put("title", episode.title)
            .put("lang", episode.lang).put("video", episode.video))
        .put("scene", JSONObject().put("id", scene.id).put("index", scene.index).put("start", scene.start).put("end", scene.end)
            .put("target", scene.target).put("seen", scene.seen)
            .put("cues", JSONArray(scene.cues.map { c ->
                JSONObject().put("start", c.start).put("end", c.end)
                    .put("segments", JSONArray(c.segments.map { JSONObject().put("text", it.text).put("word", it.word) }))
            }))
            .put("english", JSONArray(scene.english.map { JSONObject().put("start", it.start).put("end", it.end).put("text", it.text) })))
        .toString()

    companion object {
        private fun JSONObject.str(name: String): String? = if (isNull(name)) null else getString(name)

        private fun <T> JSONArray.list(item: (JSONObject) -> T): List<T> = (0 until length()).map { item(getJSONObject(it)) }

        fun of(text: String): MineJob {
            val o = JSONObject(text)
            val e = o.getJSONObject("episode")
            val s = o.getJSONObject("scene")
            val scene = Scene(
                id = s.getString("id"), index = s.getInt("index"), start = s.getDouble("start"), end = s.getDouble("end"),
                target = s.getBoolean("target"), level = null, seen = s.getBoolean("seen"),
                cues = s.getJSONArray("cues").list { c ->
                    Cue(c.getDouble("start"), c.getDouble("end"), c.getJSONArray("segments").list { Segment(it.getString("text"), it.str("word")) })
                },
                english = s.getJSONArray("english").list { Line(it.getDouble("start"), it.getDouble("end"), it.getString("text")) },
                meanings = emptyMap(),
            )
            val episode = EpisodeDetail(id = e.getString("id"), show = e.getString("show"), title = e.getString("title"), lang = e.getString("lang"),
                duration = 0.0, video = e.getString("video"), resume = null, scenes = emptyList(), words = emptyMap())
            return MineJob(o.getString("id"), episode, scene, o.getInt("line"), o.getInt("offset"), o.getString("surface"), o.getString("key"),
                o.getString("lemma"), o.getString("reading"), o.str("audio"), o.optString("headword"), o.optString("headwordReading"))
        }
    }
}

internal object MineQueue {
    private class Live(val ctl: SceneController, val card: String?)

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val lock = Mutex()
    private val ids = AtomicLong()
    private val live = ConcurrentHashMap<String, Live>()
    private val failed: MutableSet<String> = ConcurrentHashMap.newKeySet()
    private const val MAX_TRIES = 3
    private val shooting: MutableSet<String> = ConcurrentHashMap.newKeySet()
    @Volatile var current = WeakReference<SceneController>(null)

    private fun dir(context: Context) = File(context.applicationContext.filesDir, "mine-jobs").apply { mkdirs() }

    private fun shot(context: Context, id: String) = File(context.applicationContext.filesDir, "mining/job-$id.webp")

    internal fun write(file: File, text: String) {
        val tmp = File(file.path + ".tmp")
        java.io.FileOutputStream(tmp).use { it.write(text.toByteArray()); it.fd.sync() }
        if (!tmp.renameTo(file)) error("can't write ${file.name}")
    }

    fun press(context: Context, settings: Settings, ctl: SceneController, picker: WordPicker, view: PlayerView?, key: String, lemma: String?, alt: Headword? = null) {
        val segment = picker.selected ?: return
        val t0 = android.os.SystemClock.elapsedRealtime()
        val scene = ctl.scene
        val line = picker.line
        val cue = scene.cues[line]
        val id = ids.updateAndGet { maxOf(it + 1, System.currentTimeMillis()) }.toString()
        val dir = dir(context)
        val (startMs, endMs) = Miner.lineMs(listOf(cue))
        val audio = PlayedAudio.now.range(startMs, endMs)?.let { pcm -> File(dir, "$id.wav").also { PlayedAudio.wav(pcm, it) } }
        if (audio == null) Log.i("kumapie", "mine: line $startMs-$endMs ms not in the played audio (${PlayedAudio.now.describe()})")
        val job = MineJob(id, ctl.episode, scene, line, cue.segments.take(picker.seg).sumOf { it.text.length }, segment.text, key,
            lemma ?: key, ctl.words[key]?.reading.orEmpty(), audio?.path, alt?.expression.orEmpty(), alt?.reading.orEmpty())
        shooting += id
        write(File(dir, "$id.json"), job.json())
        live[id] = Live(ctl, ctl.words[key]?.card)
        if (alt == null) {
            TvMining.mined[key] = 0L
            ctl.words[key]?.let { w -> ctl.words[key] = w.copy(card = "b") }
        }
        io.github.pedrubik2000.kumapie.lang.CardsTo.seen(context)
        if (alt == null && !io.github.pedrubik2000.kumapie.lang.CardsTo.hub(settings.prefs)) TvMining.armUndo(key) else TvMining.note = tr("Added to %s", ctl.lang.deck) to null
        Log.i("kumapie", "mine press: 'Added' after ${android.os.SystemClock.elapsedRealtime() - t0} ms, audio ${if (audio != null) "from played" else "to cut"}")
        val app = context.applicationContext
        scope.launch(Dispatchers.Main) {
            runCatching { screenFrame(view, app.filesDir, "job-$id.webp") }.onFailure { Log.w("kumapie", "mine job $id picture: $it") }
            shooting -= id
            drain(app, settings)
        }
    }

    fun drain(context: Context, settings: Settings) {
        val app = context.applicationContext
        if (TvMining.fetching != null) return
        scope.launch {
            lock.withLock {
                dir(app).listFiles { f -> f.extension == "json" && f.name !in failed && f.nameWithoutExtension !in shooting }.orEmpty()
                    .sortedBy { it.nameWithoutExtension.toLongOrNull() ?: Long.MAX_VALUE }.forEach { run(app, settings, it) }
            }
        }
    }

    private fun ctls(job: MineJob): List<SceneController> =
        listOfNotNull(live[job.id]?.ctl, current.get()?.takeIf { it.episode.id == job.episode.id }).distinct()

    private suspend fun run(context: Context, settings: Settings, file: File) {
        val job = runCatching { MineJob.of(file.readText()) }.getOrElse {
            Log.w("kumapie", "mine job ${file.name} unreadable: $it")
            failed += file.name
            withContext(Dispatchers.Main) { TvMining.note = tr("Couldn't add a card: %s", file.name) to null }
            return
        }
        var error = runCatching { mine(context, settings, job) }.exceptionOrNull()
        if (error != null) {
            Log.w("kumapie", "mine job ${job.id}, trying again: $error")
            error = runCatching { mine(context, settings, job) }.exceptionOrNull()
        }
        val card = live[job.id]?.card
        val ctls = ctls(job)
        live.remove(job.id)
        if (error == null) return
        val tries = File(file.path + ".tries").let { t -> (t.takeIf { it.exists() }?.readText()?.toIntOrNull() ?: 0) + 1 }
        if (tries >= MAX_TRIES) File(dir(context), "dropped").apply { mkdirs() }.let { d -> file.renameTo(File(d, file.name)); File(file.path + ".tries").delete() }
        else write(File(file.path + ".tries"), "$tries")
        withContext(Dispatchers.Main) {
            Log.w("kumapie", "mine job ${job.id} kept ($tries of $MAX_TRIES starts): $error")
            failed += file.name
            if (job.headword.isEmpty()) {
                TvMining.pendingUndo.remove(job.key)
                if (TvMining.undo?.first == job.key) TvMining.undo = null
                TvMining.mined.remove(job.key)
                ctls.forEach { c -> c.words[job.key]?.takeIf { it.card == "b" }?.let { w -> c.words[job.key] = w.copy(card = card) } }
            }
            TvMining.note = "${job.surface}: ${error.message ?: error}" + (if (tries >= MAX_TRIES) " · " + tr("no card made") else "") to null
        }
    }

    private suspend fun mine(context: Context, settings: Settings, job: MineJob) {
        val languages = TvMining.languages(context, settings)
        val sense = SensePick.english(job.scene, job.line)
        val w = if (job.headword.isNotEmpty()) WordCard.japaneseAlternative(languages.japanese, job.headword, job.headwordReading,
            job.surface.takeIf { job.headword !in job.scene.cues[job.line].text } ?: job.headword, job.key, sense)
            ?: error("${job.headword} not in the dictionaries")
            else WordCard.japaneseWord(languages.japanese, job.scene.cues[job.line].text, job.offset, job.surface, job.key, job.lemma, job.reading, sense)
        val shot = shot(context, job.id)
        val picture = shot.takeIf { it.exists() }?.let { it.copyTo(File(context.cacheDir, "mining/job-shot.webp"), true) }
        val (said, note) = TvMining.miner(context, settings).mineCard(Miner.Request(job.episode, job.scene, job.line, w, picture, job.audio?.let(::File), strict = true)) {}
        val already = said == tr("Already in your reviews")
        if ((already || note == 0L) && TvMining.undo?.first == job.key) TvMining.undo = null
        listOfNotNull(shot.path, job.audio, File(dir(context), "${job.id}.json").path, File(dir(context), "${job.id}.json.tries").path).forEach { File(it).delete() }
        withContext(Dispatchers.Main) {
            if (job.headword.isEmpty()) TvMining.mined[job.key] = note
            if (already) TvMining.note = "${job.surface}: $said" to null
        }
        val language = languages.of(job.episode.lang)
        val known = language.known
        if (job.headword.isEmpty() && TvMining.pendingUndo.remove(job.key)) {
            if (note == 0L || already) { withContext(Dispatchers.Main) { TvMining.note = said to null }; return }
            val ok = known.removeMined(note)
            withContext(Dispatchers.Main) {
                if (ok) { TvMining.mined.remove(job.key); ctls(job).forEach { repaint(language, it) } }
                TvMining.note = tr(if (ok) "Card removed" else "Couldn't remove the card") to null
            }
            return
        }
        runCatching {
            val ctls = ctls(job)
            if (ctls.isEmpty()) known.addNote(note)
            else withContext(Dispatchers.Main) { ctls.forEach { known.mined(note, it, pcColours(it)) } }
        }.onFailure { Log.w("kumapie", "mined card not read: $it") }
    }
}
