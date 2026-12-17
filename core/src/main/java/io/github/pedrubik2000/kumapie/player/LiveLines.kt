package io.github.pedrubik2000.kumapie.player

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableDoubleStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.media3.common.C
import androidx.media3.common.Player
import androidx.media3.common.Tracks
import androidx.media3.common.text.CueGroup
import androidx.media3.exoplayer.ExoPlayer
import kotlinx.coroutines.delay

class LiveLines(
    private val player: ExoPlayer?,
    private val others: suspend (Int) -> List<Triple<Double, Double, String>> = { emptyList() },
    private val switched: (List<Triple<Double, Double, String>>) -> Unit = {},
    private val jimaku: suspend () -> List<Triple<Double, Double, String>>,
) : Player.Listener {
    var line by mutableStateOf<String?>(null)
        private set

    var source by mutableStateOf("")
        private set
    var offset by mutableDoubleStateOf(0.0)

    var guess: Double? = null

    var hand: () -> Boolean = { false }

    var fitted by mutableStateOf<Double?>(null)
        private set

    var pieces by mutableStateOf(emptyList<Pair<Double, Double?>>())
        private set

    var unfitted by mutableStateOf(false)
        private set
    private var otherCut = false
    private var pieced = 0

    var noLines by mutableStateOf(false)
        private set
    private var needJimaku = false
    private var starts = emptyList<Double>()

    var lines by mutableStateOf(emptyList<Triple<Double, Double, String>>())
        private set
    var canFit by mutableStateOf(false)
        private set
    var english by mutableStateOf(emptyList<io.github.pedrubik2000.kumapie.data.Jimaku.Line>())
        private set
    var englishTrack by mutableStateOf(false)
        private set
    var englishOpen by mutableStateOf(emptySet<Int>())
        private set
    private val heard = HashSet<Long>()
    private val refs = ArrayList<Double>()
    val refCount get() = refs.size
    private var shown = emptyList<androidx.media3.common.text.Cue>()
    private var tried = 0
    private var seeded = false
    @Volatile private var pending: List<Long>? = null

    fun seed(startsMs: List<Long>) {
        if (startsMs.isNotEmpty()) pending = startsMs
    }

    private val ahead = java.util.concurrent.ConcurrentLinkedQueue<Long>()

    var waitingFit by mutableStateOf(false)

    fun addAhead(startsMs: List<Long>) {
        ahead.addAll(startsMs)
    }
    private var triedOthers = false
    private val offered = kotlinx.coroutines.channels.Channel<List<Triple<Double, Double, String>>>(kotlinx.coroutines.channels.Channel.CONFLATED)

    fun offer(found: List<Triple<Double, Double, String>>) { offered.trySend(found) }

    private fun takeOffered() = offered.tryReceive().getOrNull()?.let { japanese(it) }?.takeIf { it.isNotEmpty() }?.let { swap ->
        starts = said(swap); lines = swap; fitted = null; pieces = emptyList(); pieced = 0; otherCut = false; triedOthers = true; tried = -1
    }

    init {
        player?.let {
            it.trackSelectionParameters = it.trackSelectionParameters.buildUpon()
                .setTrackTypeDisabled(C.TRACK_TYPE_TEXT, false).setPreferredTextLanguages("ja", "en").setSelectUndeterminedTextLanguage(true).build()
            it.addListener(this)
        }
    }

    private val position get() = player?.currentPosition ?: 0L

    @Volatile var japaneseRefs = false

    @Volatile var fitHow = ""
        private set
    @Volatile var fitMs: Long? = null
        private set
    @Volatile var textTrack = ""
        private set
    @Volatile var audio = ""
        private set
    private val runAt = System.currentTimeMillis()

    private fun landed(how: String) {
        fitHow = how
        fitMs = System.currentTimeMillis() - runAt
    }

    private val lead get() = if (needJimaku && !japaneseRefs) LineFit.LEAD_IN else 0.0

    private fun led(pieces: List<Pair<Double, Double?>>) = pieces.map { (at, o) -> at to o?.plus(lead) }

    fun withoutPlayer() {
        needJimaku = true
        canFit = true
        tracksKnown = true
    }

    override fun onTracksChanged(tracks: Tracks) {
        if (tracks.isEmpty || source.isNotEmpty() || needJimaku) return
        val ja = tracks.groups.any { g ->
            g.type == C.TRACK_TYPE_TEXT && (0 until g.length).any { g.getTrackFormat(it).language.orEmpty().startsWith("ja") }
        }
        if (ja) source = "file" else needJimaku = true
        canFit = tracks.groups.any { it.type == C.TRACK_TYPE_TEXT && it.length > 0 }
        dialogue(tracks)?.let { (g, i) -> if (!g.isTrackSelected(i)) player?.let { it.trackSelectionParameters = it.trackSelectionParameters.buildUpon()
            .setOverrideForType(androidx.media3.common.TrackSelectionOverride(g.mediaTrackGroup, i)).build() } }
        android.util.Log.i("LiveLines", "text tracks: " + tracks.groups.filter { it.type == C.TRACK_TYPE_TEXT }.joinToString { g ->
            (0 until g.length).joinToString { "${g.getTrackFormat(it).language} '${g.getTrackFormat(it).label.orEmpty()}'" } } +
            "; fit listens to " + dialogue(tracks)?.let { (g, i) -> "'${g.getTrackFormat(i).label.orEmpty()}'" })
        textTrack = dialogue(tracks)?.let { (g, i) -> trackName(g.getTrackFormat(i)) }.orEmpty()
        audio = tracks.groups.filter { it.type == C.TRACK_TYPE_AUDIO && it.isSelected }
            .flatMap { g -> (0 until g.length).filter(g::isTrackSelected).map { g.getTrackFormat(it).language.orEmpty() } }.firstOrNull { it.isNotEmpty() }.orEmpty()
        englishTrack = needJimaku && dialogue(tracks)?.let { (g, i) -> g.getTrackFormat(i).let { f -> f.language.orEmpty().startsWith("en") || f.label.orEmpty().contains("english", true) } } == true
        tracksKnown = true
        if (stopWhenKnown && !canFit) stop()
    }

    var tracksKnown = false
        private set
    private var stopWhenKnown = false

    fun stopUnlessFitting() {
        if (!tracksKnown) stopWhenKnown = true
        else if (!canFit) stop()
    }

    override fun onPositionDiscontinuity(oldPosition: Player.PositionInfo, newPosition: Player.PositionInfo, reason: Int) {
        if (englishOpen.isEmpty()) return
        english = stop(english, englishOpen, oldPosition.positionMs / 1000.0)
        englishOpen = emptySet()
    }

    override fun onCues(cueGroup: CueGroup) {
        if (cueGroup.cues.any { it !in shown }) addRef(refs, heard, cueGroup.presentationTimeUs.takeIf { it != C.TIME_UNSET }?.div(1000) ?: position, position / 1000.0)
        shown = cueGroup.cues
        if (englishTrack) {
            val texts = cueGroup.cues.filterNot(::top).map { io.github.pedrubik2000.kumapie.data.Jimaku.notes(io.github.pedrubik2000.kumapie.data.Jimaku.plain(it.text?.toString().orEmpty())) }
                .filter { it.isNotEmpty() }.distinct()
            val (grown, open) = grow(english, englishOpen, texts, position / 1000.0)
            if (grown != english) english = grown
            englishOpen = open
        }
        if (needJimaku) return
        if (source == "file") line = cueGroup.cues.flatMap { it.text?.toString().orEmpty().lines() }
            .map(io.github.pedrubik2000.kumapie.data.Jimaku::spoken).filter { it.isNotEmpty() }.joinToString("\n").ifBlank { null }
    }

    suspend fun run() = kotlinx.coroutines.coroutineScope {
        var got = japanese(runCatching { jimaku() }.getOrDefault(emptyList()))
        if (got.isNotEmpty()) { starts = said(got); lines = got }
        while (source.isEmpty() && !needJimaku) delay(50)
        if (got.isEmpty()) {
            noLines = needJimaku
            if (!needJimaku) return@coroutineScope
            while (got.isEmpty()) got = japanese(offered.receive())
            noLines = false
            starts = said(got)
            lines = got
        }
        if (needJimaku) source = "jimaku"
        while (true) {
            takeOffered(); if (feed(ahead, refs, heard, fitted == null) > 0) tried = -1
            pending?.let { ms -> pending = null
                if (fitted == null) { ms.forEach { addRef(refs, heard, it, it / 1000.0) }; seeded = true; tried = -1 }
            }
            if (fitted == null && refs.size >= LineFit.MIN_REFS && (refs.size % 2 == 0 || tried < 0) && refs.size != tried) {
                tried = refs.size
                val all = refs.toList()
                val (to, whole) = starts to seeded
                val f = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.Default) { LineFit.first(all, to, whole) }
                if (whole) { pieced = all.size; if (f.pieces == null) otherCut = true else pieces = led(f.pieces) }
                f.offset?.plus(lead)?.let { if (LineFit.replaceable(hand(), offset, guess)) offset = it; fitted = it; landed((if (whole) "video's own lines" else "lines heard") + ", ${all.size}"); android.util.Log.i("LiveLines", "fitted $it s from ${refs.size} lines") }
            }
            if (fitted == null && !triedOthers && refs.size >= OTHERS_AFTER) {
                triedOthers = true
                for (i in 1..3) {
                    val other = japanese(runCatching { others(i) }.getOrDefault(emptyList())).takeIf { it.isNotEmpty() } ?: break
                    val all = refs.toList()
                    val whole = seeded
                    val f = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.Default) { LineFit.first(all, said(other), whole).offset }?.plus(lead) ?: continue
                    pieced = 0
                    otherCut = false
                    pieces = emptyList()
                    android.util.Log.i("LiveLines", "file ${i + 1} fitted $f s from ${refs.size} lines (the first didn't)")
                    starts = said(other)
                    lines = other
                    if (LineFit.replaceable(hand(), offset, guess)) offset = f
                    fitted = f; landed("Jimaku file ${i + 1}, ${all.size} lines")
                    switched(other)
                    break
                }
            }
            if (fitted != null && refs.size >= pieced + PIECE_EVERY) {
                pieced = refs.size
                val heard = refs.toList()
                val got = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.Default) { LineFit.pieces(heard, starts) }
                if (got == null) otherCut = true else pieces = led(got)
            }
            val at = position / 1000.0
            unfitted = otherCut || pieces.lastOrNull { it.first <= at }?.let { it.second == null } == true
            if (source == "jimaku") {
                val t = at - offset - LineFit.pieceShift(pieces, fitted, at)
                line = lines.lastOrNull { it.first <= t }?.takeIf { t < it.second }?.third
            }
            delay(100)
        }
    }

    companion object {
        fun dialogue(tracks: Tracks): Pair<Tracks.Group, Int>? = tracks.groups.filter { it.type == C.TRACK_TYPE_TEXT }
            .flatMap { g -> (0 until g.length).map { g to it } }
            .filter { (g, i) -> g.getTrackFormat(i).let { f -> f.selectionFlags and C.SELECTION_FLAG_FORCED == 0 && !notDialogue(f.label.orEmpty()) } }
            .maxByOrNull { (g, i) -> if (g.getTrackFormat(i).language.orEmpty().startsWith("ja")) 1 else 0 }

        fun trackName(f: androidx.media3.common.Format): String {
            val picture = f.sampleMimeType in setOf(androidx.media3.common.MimeTypes.APPLICATION_PGS, androidx.media3.common.MimeTypes.APPLICATION_DVBSUBS,
                androidx.media3.common.MimeTypes.APPLICATION_VOBSUB)
            return listOf(f.language.orEmpty(), f.label?.let { "'$it'" }.orEmpty(), if (picture) "picture" else "text").filter { it.isNotEmpty() }.joinToString(" ")
        }

        fun notDialogue(label: String) = Regex("""sign|song|forced|karaoke|\bop\b|\bed\b""",RegexOption.IGNORE_CASE).containsMatchIn(label)

        fun stop(cues: List<io.github.pedrubik2000.kumapie.data.Jimaku.Line>, open: Set<Int>, at: Double) =
            cues.mapIndexed { i, c -> if (i in open) c.copy(end = maxOf(at, c.start + 0.1)) else c }

        fun top(c: androidx.media3.common.text.Cue) = c.lineType == androidx.media3.common.text.Cue.LINE_TYPE_FRACTION && c.line != androidx.media3.common.text.Cue.DIMEN_UNSET && c.line < 0.5f

        fun grow(cues: List<io.github.pedrubik2000.kumapie.data.Jimaku.Line>, open: Set<Int>, texts: List<String>, now: Double):
            Pair<List<io.github.pedrubik2000.kumapie.data.Jimaku.Line>, Set<Int>> {
            val out = cues.toMutableList()
            val still = HashSet<Int>()
            for (i in open) {
                val c = out[i]
                if (c.text in texts) still += i else if (now > c.start) out[i] = c.copy(end = maxOf(now, c.start + 0.1))
            }
            for (t in texts) {
                if (still.any { out[it].text == t }) continue
                val j = out.indexOfLast { it.text == t && now >= it.start - 3 && now <= it.end }
                if (j >= 0) out[j] = out[j].copy(start = minOf(out[j].start, now))
                else out += io.github.pedrubik2000.kumapie.data.Jimaku.Line(now, now + 5, t)
                still += if (j >= 0) j else out.lastIndex
            }
            return out to still
        }

        fun feed(queue: java.util.Queue<Long>, refs: MutableList<Double>, heard: MutableSet<Long>, keep: Boolean): Int {
            var n = 0
            while (true) { val ms = queue.poll() ?: return n; if (keep && addRef(refs, heard, ms, ms / 1000.0)) n++ }
        }

        fun addRef(refs: MutableList<Double>, heard: MutableSet<Long>, startMs: Long, at: Double): Boolean =
            heard.add(startMs).also { if (it) refs.add(refs.binarySearch(at).let { i -> if (i < 0) -i - 1 else i }, at) }

        fun said(lines: List<Triple<Double, Double, String>>) = lines.filterNot { it.third.startsWith("♪") }.map { it.first }

        fun japanese(lines: List<Triple<Double, Double, String>>) =
            io.github.pedrubik2000.kumapie.data.Jimaku.japanese(lines.map { io.github.pedrubik2000.kumapie.data.Jimaku.Line(it.first, it.second, it.third) })
                .orEmpty().map { Triple(it.start, it.end, it.text) }

        private const val OTHERS_AFTER = 30
        private const val PIECE_EVERY = 20
    }

    fun stop() {
        player?.let {
            it.removeListener(this)
            it.trackSelectionParameters = it.trackSelectionParameters.buildUpon().setTrackTypeDisabled(C.TRACK_TYPE_TEXT, true).build()
        }
        line = null
    }
}
