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
    private var startNudge = 0.0
    private var lent = false
    private var borrowed = false

    @Volatile private var closed = false
    private val fileRemembered = java.util.concurrent.atomic.AtomicBoolean()

    fun firstFile() = !fileRemembered.getAndSet(true)
    @Volatile private var seeded = false
    private val indexDone = kotlinx.coroutines.CompletableDeferred<kotlinx.coroutines.Job?>()
    private val t0 = android.os.SystemClock.elapsedRealtime()
    private val sync = io.github.pedrubik2000.kumapie.data.AniListSync(prefs)

    private val songs = prefs.getBoolean(io.github.pedrubik2000.kumapie.data.Settings.SONG_LYRICS, true)

    val live = LiveLines(player, jimaku = {
        runCatching { Jimaku.lines(prefs.getString("jimaku_key", "").orEmpty(), show, null, episodeNumber(id), file, duration = ::duration, songs = songs) }
            .onFailure { onError(it.message) }.getOrDefault(emptyList()).map { Triple(it.start, it.end, it.text) }
    }, others = { skip ->
        Jimaku.lines(prefs.getString("jimaku_key", "").orEmpty(), show, null, episodeNumber(id), file, skip, songs = songs).map { Triple(it.start, it.end, it.text) }
    }, switched = { l -> Jimaku.keep(show, null, episodeNumber(id), file, l.map { Jimaku.Line(it.first, it.second, it.third) }, fitted = true, songs = songs) }).also {
        cleanOffsets(prefs)
        if (keepsPlace) prefs.edit().putString(fileKey(id), file).apply()
        startNudge = nudge(prefs, id)
        lent = ownOffset(prefs.all, id, file) == null
        val start = startOffset(prefs.all, id, file)
        borrowed = lent && start != 0.0
        it.offset = start + startNudge
        it.guess = it.offset
        it.hand = { handed(prefs, id) }
    }

    /**
     * The file's own line starts from its index, so the fit doesn't wait to hear them ([MkvIndex]); nothing when the
     * file can't say. Not cancelled on leave: a pause in the first seconds would lose it for the whole episode.
     * When the index has no line starts (Cues for the video only), [MkvAhead] reads them from the blocks of the first
     * minutes, as [LiveLines.addAhead]; not when the episode already has a fitted offset of its own. It lasts as long as
     * the stream does ([close]), not a pause: the waiting screen is up while it runs, and a pause must not lose it.
     */
    init {
        kotlinx.coroutines.CoroutineScope(kotlinx.coroutines.Dispatchers.IO).launch {
            val index = MkvIndex.read(video)
            android.util.Log.i("kumapie", "mkv index: " + index.starts.size + " line starts, " + index.frameRate + " fps, " + (android.os.SystemClock.elapsedRealtime() - t0) + " ms after open")
            kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.Main) { live.seed(index.starts); frameRate.value = index.frameRate }
            val settled = isTrue(prefs.all[offKey(id, file) + FIT]) || handed(prefs, id)
            val ahead = index.ahead?.takeIf { !settled && !closed }?.let { a ->
                launch { MkvAhead.run(video, a, live::addAhead) { closed || live.fitted != null || live.noLines || !isActive } }
            }
            seeded = index.starts.isNotEmpty()
            indexDone.complete(ahead)
        }
    }

    /** The stream is left for good (not paused): the read-ahead stops. */
    fun close() {
        closed = true
    }

    private suspend fun waitForFit() {
        val cap = fitWait(!lent, borrowed, true)
        if (cap == 0L) return
        kotlinx.coroutines.withTimeoutOrNull(cap) {
            val reading = kotlinx.coroutines.withTimeoutOrNull(INDEX_WAIT) { indexDone.await() }
            if (reading == null) { if (seeded) kotlinx.coroutines.withTimeoutOrNull(LANDING) { while (live.fitted == null) delay(50) }; return@withTimeoutOrNull }
            live.waitingFit = true
            try {
                while (live.fitted == null && reading.isActive && !live.noLines) delay(100)
                kotlinx.coroutines.withTimeoutOrNull(LANDING) { while (live.fitted == null && !live.noLines) delay(50) }
            } finally { live.waitingFit = false }
        }
    }

    /** The video's frame rate as its file says it, known before a frame is shown: the TV's display mode can change while the stream still loads. */
    val frameRate = androidx.compose.runtime.mutableStateOf<Float?>(null)

    private var lastMs = 0L
    private var lastDurationMs = 0L

    var built: Double? = null
        private set

    private val englishFiles = addons?.let { a ->
        kotlinx.coroutines.CoroutineScope(kotlinx.coroutines.Dispatchers.IO).async { runCatching { a.englishFiles(type, id) }.getOrDefault(emptyList()) }
    }

    val step = androidx.compose.runtime.mutableStateOf<String?>(null)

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
        waitForFit()
        val tLines = android.os.SystemClock.elapsedRealtime()
        val english = runCatching { englishFiles?.await()?.let { Addons.fitEnglish(it, LiveLines.said(live.lines).map { it + live.offset }, duration) } }.getOrNull().orEmpty()
        addonPlaced = english.isNotEmpty()
        val tEnglish = android.os.SystemClock.elapsedRealtime()
        var ep: EpisodeDetail? = null
        while (ep == null) {
            ep = EpisodeBuilder.fromLines(context, "alone:$id", show, title, video, duration, live.lines, live.offset, position(), english)
            if (ep == null) { onWait(); delay(5_000) }
        }
        val built0 = ep
        val tBuilt = android.os.SystemClock.elapsedRealtime()
        val known = languages.of(built0.lang).known
        val laps = Laps()
        laps("saved wait") { wait(tr("Loading your saved cards…"), CAP_SAVED_MS, saved) }
        // This open's read already done: the second pass below would colour the same (~1 s, tablet 2026-12-03).
        val readBefore = reading?.isCompleted == true
        ep = laps("due+paint") { kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.Default) { known.run { refreshDue(); apply(built0) } } }
        built = live.offset - startNudge
        saveOffset()
        live.stopUnlessFitting()
        val warm = laps("lookup warm") { LookupWarm.run(languages, ep) }
        laps("font wait") { wait(tr("Loading the subtitle font…"), CAP_FONT_MS, font) }
        if (!readBefore && laps("read wait") { wait(tr("Reading all your cards…"), CAP_READ_MS, reading ?: known.startRead()) }) {
            ep = laps("repaint") { kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.Default) { known.apply(built0) } }
        }
        step.value = null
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
        built = fitted
        saveOffset()
        fitApplied = true
        return true
    }

    fun englishLanded(ctl: io.github.pedrubik2000.kumapie.player.SceneController) {
        if (!useEmbedded(addonPlaced, live.english)) return
        val placed = withEnglish(ctl.scenes, live.english, live.englishOpen)
        if (placed.map { it.english } != ctl.scenes.map { it.english }) ctl.rejoin(placed, emptySet())
    }

    private var addonPlaced = false

    private var fitApplied = false
    private var moved = 1

    fun piecesLanded(shift: (Double, Double) -> Unit) {
        if (!fitApplied || handed(prefs, id)) return
        moved = moves(live.pieces, moved, shift)
    }

    private fun saveOffset() {
        if (lent && live.fitted == null) return
        prefs.edit().putFloat(offKey(id, file), (built ?: (live.offset - startNudge)).toFloat())
            .apply { if (live.fitted != null) putBoolean(offKey(id, file) + FIT, true) }.apply()
    }

    private suspend fun duration(): Double? = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.Main) {
        kotlinx.coroutines.withTimeoutOrNull(DURATION_WAIT) {
            while (player.duration == androidx.media3.common.C.TIME_UNSET) delay(50)
            player.duration / 1000.0
        }
    }

    fun savePlace(positionMs: Long, durationMs: Long) {
        if (!keepsPlace || !worthSaving(positionMs, durationMs)) return
        lastMs = positionMs
        lastDurationMs = durationMs
        sync.watchingAt(id, type, positionMs, durationMs)
        val at = place(positionMs / 1000.0, durationMs / 1000.0)
        addons?.played(id, at, durationMs / 1000.0) ?: prefs.edit().putFloat("alone_pos_$id", at.toFloat()).apply()
        cleanOffsets(prefs)
        prefs.edit().putString(fileKey(id), file).apply()
    }

    suspend fun keepPlace() {
        while (true) { delay(PLACE_EVERY); savePlace(player.currentPosition, player.duration) }
    }

    fun leave() {
        savePlace(player.currentPosition, player.duration)
        if (keepsPlace) addons?.left(id, type, lastMs, lastDurationMs)
        if (built == null) saveOffset()
    }

    companion object {
        const val PLACE_EVERY = 5_000L

        const val CAP_SAVED_MS = 5_000L

        const val CAP_FONT_MS = 5_000L

        const val CAP_READ_MS = 10_000L

        const val DURATION_WAIT = 3_000L

        const val FIT_WAIT = 20_000L

        const val BORROWED_WAIT = 6_000L

        /** The index read is not waited for longer than this, and a fit from lines just handed over gets this long to land. */
        const val INDEX_WAIT = 3_000L

        const val LANDING = 600L

        /** How long the first build waits for the fit while lines are read ahead: not with an offset of its own, a short while with a neighbour's, the whole cap with none; never when nothing is read ahead. */
        fun fitWait(own: Boolean, borrowed: Boolean, reading: Boolean): Long = if (!reading || own) 0 else if (borrowed) BORROWED_WAIT else FIT_WAIT

        fun offKey(id: String, file: String = "") = "alone_off_" + id.removePrefix("alone:") + if (file.isEmpty()) "" else "|$file"

        fun fitNote(live: LiveLines): String? = if (live.source == "jimaku" && (live.fitted == null || live.unfitted)) tr("not fitted to this video") else null

        fun moves(pieces: List<Pair<Double, Double?>>, done: Int, shift: (Double, Double) -> Unit): Int {
            val p = pieces.mapNotNull { (from, o) -> o?.let { from to it } }
            for (k in done until p.size) shift(p[k].second - p[k - 1].second, p[k].first + p[k - 1].second - p[k].second)
            return maxOf(done, p.size)
        }

        fun shift(ctl: io.github.pedrubik2000.kumapie.player.SceneController, prefs: SharedPreferences, by: Double) {
            ctl.shift(by)
            nudge(prefs, ctl.episode.id, by)
        }

        fun nudge(prefs: SharedPreferences, id: String, by: Double) {
            val total = nudge(prefs, id) + by
            prefs.edit().putFloat(nudgeKey(prefs, id), total.toFloat()).putBoolean(handKey(prefs, id), isHand(total)).apply()
        }

        fun clearNudge(prefs: SharedPreferences, id: String): Double {
            val was = nudge(prefs, id)
            prefs.edit().remove(nudgeKey(prefs, id)).remove(handKey(prefs, id)).apply()
            return was
        }

        fun reset(ctl: io.github.pedrubik2000.kumapie.player.SceneController, prefs: SharedPreferences) {
            ctl.shift(-clearNudge(prefs, ctl.episode.id))
        }

        fun isHand(total: Double) = kotlin.math.abs(total) > 1.0

        fun isTrue(v: Any?) = v == true || v == "true"

        fun flag(prefs: SharedPreferences, key: String) = isTrue(prefs.all[key])

        fun staleOffsets(all: Map<String, *>): List<String> = all.filter { (k, v) ->
            k.startsWith("alone_off_") && !k.endsWith("|hand") && !k.endsWith("|nudge") && v is Float && kotlin.math.abs(v) > 30f && !isTrue(all[k + "|hand"])
        }.keys.toList()

        fun cleanOffsets(prefs: SharedPreferences) {
            if (prefs.all["alone_off_clean"] == true) return
            prefs.edit().apply { staleOffsets(prefs.all).forEach(::remove) }.putBoolean("alone_off_clean", true).apply()
        }

        private fun handKey(prefs: SharedPreferences, id: String) = keptKey(prefs, id) + "|hand"

        private fun nudgeKey(prefs: SharedPreferences, id: String) = keptKey(prefs, id) + "|nudge"

        fun handed(prefs: SharedPreferences, id: String) = flag(prefs, handKey(prefs, id))

        private fun keptKey(prefs: SharedPreferences, id: String) = offKey(id, prefs.getString(fileKey(id), "").orEmpty())

        fun nudge(prefs: SharedPreferences, id: String): Double = prefs.getFloat(nudgeKey(prefs, id), 0f).toDouble()

        fun kept(prefs: SharedPreferences, id: String): Double = nudge(prefs, id)

        fun fileKey(id: String) = "alone_file_" + io.github.pedrubik2000.kumapie.data.Addons.titleOf(id.removePrefix("alone:"))

        fun prefetch(context: android.content.Context, prefs: SharedPreferences, going: List<Pair<io.github.pedrubik2000.kumapie.data.Show, io.github.pedrubik2000.kumapie.data.Episode>>, max: Int = 5) {
            val key = prefs.getString("jimaku_key", "").orEmpty()
            val model = JapaneseModel(context)
            if (key.isBlank() || !model.splitterReady) return
            for ((show, e) in going.take(max)) runCatching {
                val t = android.os.SystemClock.elapsedRealtime()
                val lines = kotlinx.coroutines.runBlocking { Jimaku.lines(key, show.title, null, episodeNumber(e.id), prefs.getString(fileKey(e.id), "").orEmpty(), songs = prefs.getBoolean(io.github.pedrubik2000.kumapie.data.Settings.SONG_LYRICS, true)) }
                if (lines.isNotEmpty()) model.words(lines.map { it.text }, background = true)
                android.util.Log.i("kumapie", "prefetched ${show.title} ${e.id}: ${lines.size} lines in ${android.os.SystemClock.elapsedRealtime() - t} ms")
            }
        }

        fun useEmbedded(addonPlaced: Boolean, embedded: List<Jimaku.Line>) = !addonPlaced && embedded.isNotEmpty()

        fun withEnglish(scenes: List<io.github.pedrubik2000.kumapie.data.Scene>, cues: List<Jimaku.Line>, open: Set<Int> = emptySet()): List<io.github.pedrubik2000.kumapie.data.Scene> {
            val spans = scenes.map { it.start to it.end }
            val by = cues.withIndex().groupBy { (i, c) -> Jimaku.owner(spans, c.start, if (i in open) c.start + 0.001 else c.end) }
            return scenes.mapIndexed { i, s ->
                s.copy(english = by[i].orEmpty().map { it.value }.sortedBy { it.start }.map { io.github.pedrubik2000.kumapie.data.Line(it.start, it.end, it.text) })
            }
        }

        fun episodeNumber(id: String) = id.substringAfterLast(':').toIntOrNull()

        fun place(at: Double, length: Double) = if (at > length - 120) 0.0 else at

        fun worthSaving(positionMs: Long, durationMs: Long) = positionMs > 0 && durationMs > 0 && !io.github.pedrubik2000.kumapie.data.notAnEpisode(durationMs)

        /**
         * The episode's own saved offset: one a fit gave (marked "|fit", so a fitted 0 counts) or any other than 0 (older
         * saves, a hand's); null when there is none: a 0 without the mark is written before any fit.
         */
        fun ownOffset(all: Map<String, *>, id: String, file: String): Double? =
            (all[offKey(id, file)] as? Float)?.takeIf { it != 0f || isTrue(all[offKey(id, file) + FIT]) }?.toDouble()

        /**
         * Where an episode's lines start before its own fit lands: [ownOffset], else the offset of the nearest episode
         * (the earlier one of two as near) of the same show whose video file has the same name but for its digits and
         * its checksum (the same release: Baby Steps 5 to 9, HorribleSubs, are all -1.1 s against Jimaku's Netflix
         * files, and each episode's fit needs about two minutes of lines when the file's index has no line starts).
         * A borrowed offset is never saved as the episode's own ([saveOffset]), so it is not lent on.
         */
        fun startOffset(all: Map<String, *>, id: String, file: String): Double {
            ownOffset(all, id, file)?.let { return it }
            val bare = id.removePrefix("alone:")
            if (bare.count { it == ':' } < 2 || file.isEmpty()) return 0.0
            val episode = episodeNumber(bare) ?: return 0.0
            val show = bare.substringBeforeLast(':')
            return all.entries.mapNotNull { (k, v) ->
                val rest = k.removePrefix("alone_off_$show:").takeIf { it != k } ?: return@mapNotNull null
                val n = rest.substringBefore('|').toIntOrNull() ?: return@mapNotNull null
                if (n == episode || v !is Float || shape(rest.substringAfter('|', "")) != shape(file)) return@mapNotNull null
                if (v == 0f && !isTrue(all[k + FIT])) null else n to v.toDouble()
            }.minWithOrNull(compareBy({ kotlin.math.abs(it.first - episode) }, { it.first }))?.second ?: 0.0
        }

        private const val FIT = "|fit"

        private val CHECKSUM = Regex("""[\[(][0-9A-Fa-f]{8}[\])]""")

        private fun shape(file: String) = file.replace(CHECKSUM, "").filterNot(Char::isDigit)

        fun lateShift(built: Double?, offset: Double, fitted: Double?): Double? =
            if (built == null || fitted == null) null else offset - built
    }
}
