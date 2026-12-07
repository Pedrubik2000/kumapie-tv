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
    private val player: ExoPlayer,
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
    private var pending: List<Long>? = null

    fun seed(startsMs: List<Long>) {
        if (startsMs.isNotEmpty()) pending = startsMs
    }

    private val ahead = java.util.concurrent.ConcurrentLinkedQueue<Long>()

    var waitingFit by mutableStateOf(false)

    fun addAhead(startsMs: List<Long>) {
        ahead.addAll(startsMs)
    }
    private var triedOthers = false

    init {
        player.trackSelectionParameters = player.trackSelectionParameters.buildUpon()
            .setTrackTypeDisabled(C.TRACK_TYPE_TEXT, false).setPreferredTextLanguages("ja", "en").setSelectUndeterminedTextLanguage(true).build()
        player.addListener(this)
    }

    override fun onTracksChanged(tracks: Tracks) {
        if (tracks.isEmpty || source.isNotEmpty() || needJimaku) return
        val ja = tracks.groups.any { g ->
            g.type == C.TRACK_TYPE_TEXT && (0 until g.length).any { g.getTrackFormat(it).language.orEmpty().startsWith("ja") }
        }
        if (ja) source = "file" else needJimaku = true
        canFit = tracks.groups.any { it.type == C.TRACK_TYPE_TEXT && it.length > 0 }
        dialogue(tracks)?.let { (g, i) -> if (!g.isTrackSelected(i)) player.trackSelectionParameters = player.trackSelectionParameters.buildUpon()
            .setOverrideForType(androidx.media3.common.TrackSelectionOverride(g.mediaTrackGroup, i)).build() }
        android.util.Log.i("LiveLines", "text tracks: " + tracks.groups.filter { it.type == C.TRACK_TYPE_TEXT }.joinToString { g ->
            (0 until g.length).joinToString { "${g.getTrackFormat(it).language} '${g.getTrackFormat(it).label.orEmpty()}'" } } +
            "; fit listens to " + dialogue(tracks)?.let { (g, i) -> "'${g.getTrackFormat(i).label.orEmpty()}'" })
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
        if (cueGroup.cues.any { it !in shown }) addRef(refs, heard, cueGroup.presentationTimeUs.takeIf { it != C.TIME_UNSET }?.div(1000) ?: player.currentPosition, player.currentPosition / 1000.0)
        shown = cueGroup.cues
        if (englishTrack) {
            val texts = cueGroup.cues.filterNot(::top).map { io.github.pedrubik2000.kumapie.data.Jimaku.notes(io.github.pedrubik2000.kumapie.data.Jimaku.plain(it.text?.toString().orEmpty())) }
                .filter { it.isNotEmpty() }.distinct()
            val (grown, open) = grow(english, englishOpen, texts, player.currentPosition / 1000.0)
            if (grown != english) english = grown
            englishOpen = open
        }
        if (needJimaku) return
        if (source == "file") line = cueGroup.cues.flatMap { it.text?.toString().orEmpty().lines() }
            .map(io.github.pedrubik2000.kumapie.data.Jimaku::spoken).filter { it.isNotEmpty() }.joinToString("\n").ifBlank { null }
    }

    suspend fun run() = kotlinx.coroutines.coroutineScope {
        val got = japanese(runCatching { jimaku() }.getOrDefault(emptyList()))
        if (got.isNotEmpty()) { starts = said(got); lines = got }
        while (source.isEmpty() && !needJimaku) delay(50)
        if (got.isEmpty()) { noLines = needJimaku; return@coroutineScope }
        if (needJimaku) source = "jimaku"
        while (true) {
            if (feed(ahead, refs, heard, fitted == null) > 0) tried = -1
            pending?.let { ms ->
                pending = null
                if (fitted == null) { ms.forEach { addRef(refs, heard, it, it / 1000.0) }; seeded = true; tried = -1 }
            }
            if (fitted == null && refs.size >= MIN_REFS && (refs.size % 2 == 0 || tried < 0) && refs.size != tried) {
                tried = refs.size
                val all = refs.toList()
                val (to, whole) = starts to seeded
                val f = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.Default) { first(all, to, whole) }
                if (whole) { pieced = all.size; if (f.pieces == null) otherCut = true else pieces = f.pieces }
                f.offset?.let { if (replaceable(hand(), offset, guess)) offset = it; fitted = it; android.util.Log.i("LiveLines", "fitted $it s from ${refs.size} lines") }
            }
            if (fitted == null && !triedOthers && refs.size >= OTHERS_AFTER) {
                triedOthers = true
                for (i in 1..3) {
                    val other = japanese(runCatching { others(i) }.getOrDefault(emptyList())).takeIf { it.isNotEmpty() } ?: break
                    val all = refs.toList()
                    val whole = seeded
                    val f = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.Default) { first(all, said(other), whole).offset } ?: continue
                    pieced = 0
                    otherCut = false
                    pieces = emptyList()
                    android.util.Log.i("LiveLines", "file ${i + 1} fitted $f s from ${refs.size} lines (the first didn't)")
                    starts = said(other)
                    lines = other
                    if (replaceable(hand(), offset, guess)) offset = f
                    fitted = f
                    switched(other)
                    break
                }
            }
            if (fitted != null && refs.size >= pieced + PIECE_EVERY) {
                pieced = refs.size
                val heard = refs.toList()
                val got = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.Default) { pieces(heard, starts) }
                if (got == null) otherCut = true else pieces = got
            }
            val at = player.currentPosition / 1000.0
            unfitted = otherCut || pieces.lastOrNull { it.first <= at }?.let { it.second == null } == true
            if (source == "jimaku") {
                val t = at - offset - pieceShift(pieces, fitted, at)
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

        class First(val offset: Double?, val pieces: List<Pair<Double, Double?>>?)

        fun first(refs: List<Double>, starts: List<Double>, whole: Boolean): First {
            val p = if (whole) pieces(refs, starts) else null
            return First(p?.firstOrNull()?.second ?: fit(refs, starts), p)
        }

        fun pieceShift(pieces: List<Pair<Double, Double?>>, fitted: Double?, at: Double): Double =
            if (fitted == null) 0.0 else (pieces.lastOrNull { it.first <= at && it.second != null }?.second ?: fitted) - fitted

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

        private const val MIN_REFS = 8
        private const val OTHERS_AFTER = 30
        private const val CHUNK = 180.0

        fun place(japanese: List<Double>, other: List<Double>): List<Double>? {
            if (other.isEmpty()) return null
            val chunks = (0..(other.max() / CHUNK).toInt()).mapNotNull { c ->
                val t0 = c * CHUNK
                val part = other.filter { it >= t0 && it < t0 + CHUNK }.takeIf { it.isNotEmpty() } ?: return@mapNotNull null
                c to fit(part, japanese.filter { it >= t0 - 60 && it < t0 + CHUNK + 60 })
            }
            val fitted = chunks.filter { it.second != null }
            if (fitted.size * 2 < chunks.size) return null
            val near = { c: Int -> fitted.minBy { kotlin.math.abs(it.first - c) }.second!! }
            val gap = { t: Double -> japanese.minOf { kotlin.math.abs(it - t) } }
            return other.map { t ->
                val c = (t / CHUNK).toInt()
                val own = near(c)
                t - (if (gap(t - own) > 0.5) listOf(own, near(c - 1), near(c + 1)).minBy { gap(t - it) } else own)
            }
        }

        fun fit(refs: List<Double>, starts: List<Double>): Double? {
            if (refs.isEmpty()) return null
            val proposed = HashMap<Long, Int>()
            for (r in refs) starts.filter { kotlin.math.abs(r - it) <= 180 }.map { Math.round((r - it) * 10) }.toSet()
                .forEach { proposed.merge(it, 1, Int::plus) }
            fun hits(bin: Long) = refs.count { r -> starts.any { kotlin.math.abs(r - it - bin / 10.0) <= 0.15 } }
            val scored = proposed.entries.sortedByDescending { it.value }.take(40).map { it.key to hits(it.key) }.sortedByDescending { it.second }
            val (bin, n) = scored.firstOrNull() ?: return null
            val other = scored.filter { kotlin.math.abs(it.first - bin) > 3 }.maxOfOrNull { it.second } ?: 0
            val (lo, hi) = refs.min() - bin / 10.0 - 1 to refs.max() - bin / 10.0 + 1
            val possible = minOf(refs.size, starts.count { it in lo..hi })
            val big = kotlin.math.abs(bin) > BIG * 10
            val (from, to) = refs.min() - 180 to refs.max() + 180
            val chance = refs.size * (1 - kotlin.math.exp(-2 * 0.15 * starts.count { it in from..to } / (to - from)))
            val clear = refs.size >= 20 && n * 3 >= refs.size * 2 && (if (n < 30) n >= other * 4 else n * 2 >= other * 5) && n >= chance * 3 + 6
            val loose = n >= chance * 3 + 6
            return if (n >= 6 && (n * 2 >= possible || loose) && (if (big) clear else n * 2 >= other * 3)) bin / 10.0 else null
        }

        fun pieces(refs: List<Double>, starts: List<Double>): List<Pair<Double, Double?>>? {
            val chunks = refs.sorted().groupBy { (it / PIECE).toInt() }.values.filter { it.size >= MIN_REFS }
                .map { c -> c to fit(c, starts.filter { it in c.first() - 200..c.last() + 200 }) }
            val fitted = chunks.count { it.second != null }
            if (fitted == 0) return emptyList()
            if (fitted * 2 < chunks.size) return null
            val out = ArrayList<Pair<Double, Double?>>()
            var last = -1
            for ((i, c) in chunks.withIndex()) {
                val o = c.second ?: continue
                val prev = out.lastOrNull()?.second
                if (prev == null) out += 0.0 to o
                else if (kotlin.math.abs(o - prev) > 0.3) out += split(chunks.subList(last, i + 1).flatMap { it.first }, starts, prev, o) to o
                last = i
            }
            if (last < chunks.size - 1) out += chunks[last + 1].first.first() to null
            val offsets = out.mapNotNull { it.second }
            return out.takeIf { offsets.size <= PIECES && offsets.max() - offsets.min() <= SPAN }
        }

        private fun split(refs: List<Double>, starts: List<Double>, a: Double, b: Double): Double {
            fun on(r: Double, o: Double) = starts.any { kotlin.math.abs(r - it - o) <= 0.15 }
            val before = refs.runningFold(0) { n, r -> n + if (on(r, a)) 1 else 0 }
            val after = refs.reversed().runningFold(0) { n, r -> n + if (on(r, b)) 1 else 0 }.reversed()
            val k = (1 until refs.size).maxByOrNull { before[it] + after[it] } ?: return refs.first()
            return (refs[k - 1] + refs[k]) / 2
        }

        private const val BIG = 30.0

        fun replaceable(hand: Boolean, offset: Double, guess: Double?) = !hand && (offset == 0.0 || offset == guess)
        private const val PIECE = 240.0
        private const val PIECE_EVERY = 20
        private const val PIECES = 4
        private const val SPAN = 300.0
    }

    fun stop() {
        player.removeListener(this)
        player.trackSelectionParameters = player.trackSelectionParameters.buildUpon().setTrackTypeDisabled(C.TRACK_TYPE_TEXT, true).build()
        line = null
    }
}
