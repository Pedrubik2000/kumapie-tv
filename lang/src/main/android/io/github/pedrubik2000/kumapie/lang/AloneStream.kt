package io.github.pedrubik2000.kumapie.lang

import android.content.SharedPreferences
import androidx.media3.exoplayer.ExoPlayer
import io.github.pedrubik2000.kumapie.data.Addons
import io.github.pedrubik2000.kumapie.data.EpisodeDetail
import io.github.pedrubik2000.kumapie.data.Jimaku
import io.github.pedrubik2000.kumapie.i18n.tr
import io.github.pedrubik2000.kumapie.player.LiveLines
import kotlinx.coroutines.async
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

class AloneStream(
    private val prefs: SharedPreferences, private val addons: Addons?, private val player: ExoPlayer,
    val id: String, val type: String, val show: String, val title: String, val video: String, private val file: String,
    val keepsPlace: Boolean = true,
    onError: (String?) -> Unit,
) {
    private val fileRemembered = java.util.concurrent.atomic.AtomicBoolean()

    fun firstFile() = !fileRemembered.getAndSet(true)
    private val t0 = android.os.SystemClock.elapsedRealtime()
    private val sync = io.github.pedrubik2000.kumapie.data.AniListSync(prefs)

    private val songs = prefs.getBoolean(io.github.pedrubik2000.kumapie.data.Settings.SONG_LYRICS, true)

    val live = LiveLines(player, jimaku = {
        runCatching { Jimaku.lines(prefs.getString("jimaku_key", "").orEmpty(), show, null, episodeNumber(id), file, duration = ::duration, songs = songs, id = id, prefs = prefs) }
            .onFailure { failed(it.message); onError(it.message) }.getOrDefault(emptyList()).map { Triple(it.start, it.end, it.text) }
    }, others = { skip ->
        Jimaku.lines(prefs.getString("jimaku_key", "").orEmpty(), show, null, episodeNumber(id), file, skip, songs = songs, id = id, prefs = prefs).map { Triple(it.start, it.end, it.text) }
    }, switched = { l -> Jimaku.keep(show, null, episodeNumber(id), file, l.map { Jimaku.Line(it.first, it.second, it.third) }, fitted = true, songs = songs) })

    private val fit = Fitter(prefs, id, file, keepsPlace, live)

    private val torrent = video.startsWith("${io.github.pedrubik2000.kumapie.torrent.TorrentRef.SCHEME}://")

    private suspend fun local(v: String): String? = if (!torrent) v else kotlinx.coroutines.withTimeoutOrNull(TORRENT_OPEN_MS) {
        var url: String? = null
        while (url == null) { url = runCatching { io.github.pedrubik2000.kumapie.torrent.TorrentEngine.local(v) }.getOrNull(); if (url == null) delay(250) }
        url
    }

    private val current: () -> Play = { play() }

    init {
        Plays.current = current
        fit.start(kotlinx.coroutines.CoroutineScope(kotlinx.coroutines.Dispatchers.IO), video, resolve = ::local) { index ->
            android.util.Log.i("kumapie", "mkv index: " + index.starts.size + " line starts, " + index.frameRate + " fps, " + (android.os.SystemClock.elapsedRealtime() - t0) + " ms after open")
            kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.Main) { frameRate.value = index.frameRate }
        }
    }

    private val errors = java.util.concurrent.CopyOnWriteArrayList<String>()
    @Volatile private var lengthS: Double? = null
    var addon = ""

    fun failed(message: String?) { message?.takeIf { it.isNotBlank() }?.let(errors::add) }

    fun play(): Play = Plays.of(live, show, episodeNumber(id), video, addon,
        Jimaku.inUse(show, null, episodeNumber(id), file, songs), addonPlaced, lengthS, nudge(prefs, id), errors)

    private val recorded = java.util.concurrent.atomic.AtomicBoolean()

    fun close() {
        fit.close()
        if (Plays.current === current) Plays.current = null
        if (!recorded.getAndSet(true)) runCatching { Plays.sink?.invoke(play()) }
    }

    private suspend fun waitForFit() {
        step.value = tr("Aligning subtitles…")
        stage.value = Stage.ALIGN
        if (!fit.waitForFit(torrent)) android.util.Log.i("kumapie", "start fit: none before play" + if (torrent) " (torrent, waited up to 30 s)" else "")
    }

    val frameRate = androidx.compose.runtime.mutableStateOf<Float?>(null)

    private var lastMs = 0L
    private var lastDurationMs = 0L

    val built get() = fit.built

    private val englishFiles = addons?.let { a ->
        kotlinx.coroutines.CoroutineScope(kotlinx.coroutines.Dispatchers.IO).async { runCatching { a.englishFiles(type, id) }.getOrDefault(emptyList()) }
    }

    val step = androidx.compose.runtime.mutableStateOf<String?>(null)

    enum class Stage { ALIGN, WORDS, CARDS, DONE }

    val stage = androidx.compose.runtime.mutableStateOf<Stage?>(null)

    private var saved: kotlinx.coroutines.Deferred<Boolean>? = null
    private var font: kotlinx.coroutines.Deferred<Unit>? = null
    @Volatile private var reading: kotlinx.coroutines.Deferred<Boolean>? = null

    fun warm(languages: Languages, loadFont: suspend () -> Unit) {
        if (saved != null) return
        val known = languages.of(io.github.pedrubik2000.kumapie.data.Lang.JAPANESE).known
        val io = kotlinx.coroutines.CoroutineScope(kotlinx.coroutines.Dispatchers.IO)
        saved = io.async { Laps().let { l -> l("load") { known.loadCards() }.also { android.util.Log.i("kumapie", "cards file: $l"); reading = known.startRead() } } }
        font = io.async { runCatching { loadFont() }; Unit }
    }

    private suspend fun wait(text: String, ms: Long, job: kotlinx.coroutines.Deferred<*>?): Boolean {
        step.value = text
        return job == null || kotlinx.coroutines.withTimeoutOrNull(ms) { job.join() } != null
    }

    suspend fun build(context: android.content.Context, languages: Languages, duration: Double, position: () -> Double, onWait: () -> Unit): EpisodeDetail {
        if (duration > 0) lengthS = duration
        waitForFit()
        stage.value = Stage.WORDS
        val tLines = android.os.SystemClock.elapsedRealtime()
        val english = runCatching { englishFiles?.await()?.let { Addons.fitEnglish(it, LiveLines.said(live.lines).map { it + live.offset }, duration) } }.getOrNull().orEmpty()
        addonPlaced = english.isNotEmpty()
        val tEnglish = android.os.SystemClock.elapsedRealtime()
        var ep: EpisodeDetail? = null
        while (ep == null) {
            ep = EpisodeBuilder.fromLines(context, io.github.pedrubik2000.kumapie.data.StreamedEpisode.id(id), show, title, video, duration, live.lines, live.offset, position(), english)
            if (ep == null) { onWait(); delay(5_000) }
        }
        val built0 = ep
        val tBuilt = android.os.SystemClock.elapsedRealtime()
        val known = languages.of(built0.lang).known
        val laps = Laps()
        stage.value = Stage.CARDS
        val plain = prefs.getBoolean(io.github.pedrubik2000.kumapie.data.Settings.PLAIN_WORDS, false)
        if (!plain) laps("saved wait") { wait(tr("Loading your saved cards…"), CAP_SAVED_MS, saved) }
        val readBefore = reading?.isCompleted == true
        ep = laps("due+paint") { kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.Default) { known.run { refreshDue(); apply(built0) } } }
        fit.built = live.offset - fit.startNudge
        fit.save()
        live.stopUnlessFitting()
        val warm = laps("lookup warm") { LookupWarm.run(languages, ep) }
        laps("font wait") { wait(tr("Loading the subtitle font…"), CAP_FONT_MS, font) }
        if (!plain && !readBefore && laps("read wait") { wait(tr("Reading all your cards…"), CAP_READ_MS, reading ?: known.startRead()) }) {
            ep = laps("repaint") { kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.Default) { known.apply(built0) } }
        }
        step.value = null
        stage.value = Stage.DONE
        android.util.Log.i("kumapie", "words ready: lookup warm $warm ms, lines ${tLines - t0} ms after open, english ${tEnglish - tLines}, " +
            "build ${android.os.SystemClock.elapsedRealtime() - tEnglish} (builder ${tBuilt - tEnglish}, colours ${android.os.SystemClock.elapsedRealtime() - tBuilt}: $laps; ${live.source}, ${live.lines.size} lines, ${if (live.canFit) "fit later" else "no track to fit"}; cards read ${known.cardsRead}, readBefore $readBefore)")
        return ep.copy(video = video, resume = position())
    }

    fun fitLanded(shift: (Double) -> Unit): Boolean {
        if (fitApplied) return true
        if (handed(prefs, id)) return false
        val fitted = live.fitted ?: return false
        val by = lateShift(built, fitted, fitted) ?: return false
        if (by != 0.0) shift(by)
        android.util.Log.i("kumapie", "late fit: $fitted s from ${live.refCount} lines, lines moved $by s")
        live.offset = fitted + nudge(prefs, id)
        fit.built = fitted
        fit.save()
        fitApplied = true
        return true
    }

    fun englishLanded(ctl: io.github.pedrubik2000.kumapie.player.SceneController) {
        if (!useEmbedded(addonPlaced, live.english)) return
        val placed = Jimaku.withEnglish(ctl.scenes, live.english, live.englishOpen)
        if (placed.map { it.english } != ctl.scenes.map { it.english }) ctl.rejoin(placed, emptySet())
    }

    private var addonPlaced = false

    private var fitApplied = false
    private var moved = 1

    fun piecesLanded(shift: (Double, Double) -> Unit) {
        if (!fitApplied || handed(prefs, id)) return
        moved = moves(live.pieces, moved, shift)
    }

    private suspend fun duration(): Double? = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.Main) {
        kotlinx.coroutines.withTimeoutOrNull(DURATION_WAIT) {
            while (player.duration == androidx.media3.common.C.TIME_UNSET) delay(50)
            player.duration / 1000.0
        }
    }

    fun savePlace(positionMs: Long, durationMs: Long) {
        if (durationMs > 0) lengthS = durationMs / 1000.0
        if (!keepsPlace || !worthSaving(positionMs, durationMs)) return
        lastMs = positionMs
        lastDurationMs = durationMs
        sync.watchingAt(id, type, positionMs, durationMs)
        val at = place(positionMs / 1000.0, durationMs / 1000.0)
        addons?.played(id, at, durationMs / 1000.0) ?: prefs.edit().putFloat("alone_pos_$id", at.toFloat()).apply()
        cleanOffsets(prefs)
        prefs.edit().putString(fileKey(id), file).apply()
    }

    suspend fun keepPlace(suspended: () -> Boolean = { false }) {
        while (true) { delay(PLACE_EVERY); if (!suspended()) savePlace(player.currentPosition, player.duration) }
    }

    fun leave() {
        savePlace(player.currentPosition, player.duration)
        if (keepsPlace) addons?.left(id, type, lastMs, lastDurationMs)
        if (built == null) fit.save()
    }

    companion object : FitKeys() {
        const val PLACE_EVERY = 30_000L

        const val CAP_SAVED_MS = 5_000L

        const val TORRENT_OPEN_MS = 180_000L

        const val CAP_FONT_MS = 5_000L

        const val CAP_READ_MS = 10_000L

        const val DURATION_WAIT = 3_000L

        fun fitNote(live: LiveLines): String? = if (live.source == "jimaku" && (live.fitted == null || live.unfitted)) tr("not fitted to this video") else null

        fun moves(pieces: List<Pair<Double, Double?>>, done: Int, shift: (Double, Double) -> Unit): Int {
            val p = pieces.mapNotNull { (from, o) -> o?.let { from to it } }
            for (k in done until p.size) shift(p[k].second - p[k - 1].second, p[k].first + p[k - 1].second - p[k].second)
            return maxOf(done, p.size)
        }


        fun prefetch(context: android.content.Context, prefs: SharedPreferences, going: List<Pair<io.github.pedrubik2000.kumapie.data.Show, io.github.pedrubik2000.kumapie.data.Episode>>, max: Int = 5) {
            val key = prefs.getString("jimaku_key", "").orEmpty()
            val model = JapaneseModel(context)
            if (key.isBlank() || !model.splitterReady) return
            for ((show, e) in going.take(max)) runCatching {
                val t = android.os.SystemClock.elapsedRealtime()
                val lines = kotlinx.coroutines.runBlocking { Jimaku.lines(key, show.title, null, episodeNumber(e.id), prefs.getString(fileKey(e.id), "").orEmpty(), songs = prefs.getBoolean(io.github.pedrubik2000.kumapie.data.Settings.SONG_LYRICS, true), id = e.id, prefs = prefs) }
                if (lines.isNotEmpty()) model.words(lines.map { it.text }, background = true)
                android.util.Log.i("kumapie", "prefetched ${show.title} ${e.id}: ${lines.size} lines in ${android.os.SystemClock.elapsedRealtime() - t} ms")
            }
        }

        fun useEmbedded(addonPlaced: Boolean, embedded: List<Jimaku.Line>) = !addonPlaced && embedded.isNotEmpty()

        fun place(at: Double, length: Double) = if (at > length - 120) 0.0 else at

        fun worthSaving(positionMs: Long, durationMs: Long) = positionMs > 0 && durationMs > 0 && !io.github.pedrubik2000.kumapie.data.notAnEpisode(durationMs)

        fun lateShift(built: Double?, offset: Double, fitted: Double?): Double? =
            if (built == null || fitted == null) null else offset - built
    }
}
