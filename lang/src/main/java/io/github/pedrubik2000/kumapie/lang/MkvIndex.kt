package io.github.pedrubik2000.kumapie.lang

import io.github.pedrubik2000.kumapie.player.LiveLines
import java.io.InputStream
import java.net.HttpURLConnection
import java.net.URL

/**
 * When the lines of a Matroska video's own subtitle track start, read from the file's index (Cues) alone: two or three
 * HTTP Range requests (the head, the Cues element; a few MB of a file of GBs), nothing downloaded, nothing played.
 * mkvmerge writes a Cues entry for every subtitle block, so the whole episode's line starts are known before the
 * first line is spoken and [LiveLines.fit] doesn't wait to hear them (Pedro, 2026-11-28: "annoying to have to wait 6
 * lines to get good subtitles"). Empty when the file can't say: not Matroska, no Cues for its subtitle track (some
 * muxers index the video only), a Japanese track (its own lines are shown, nothing to fit), a server without Range.
 * Times are whole milliseconds cut as ExoPlayer cuts them, so a line heard later is the same one, not a second one.
 * ponytail: text tracks only (S_TEXT/...): a picture track (PGS) has a block where a line ends too. Add when a file needs it.
 * ponytail: the first offset is the first [LiveLines.pieces] stretch's, one per 240 s window and never cut inside
 * one: a cold open timed apart from the rest takes the rest's offset (and reads "fitted") when it has under 8 lines
 * or fewer lines than the rest of its window. A fit on the earliest lines alone, as a stretch of its own, if a file needs it.
 */
object MkvIndex {
    class Track(val number: Long, val type: Long, val codec: String, val name: String, val language: String, val forced: Boolean, val frameNs: Long = 0)

    /**
     * [starts]: the dialogue track's line starts (ms); [frameRate]: the video track's, from its frame duration (null: not said, or not a video's rate);
     * [ahead]: where [MkvAhead] can read them from the blocks themselves when the Cues have none (null: not needed, or no dialogue track).
     */
    class Index(val starts: List<Long>, val frameRate: Float?, val ahead: Ahead? = null)

    /** The dialogue track's number, the file's timestamp scale, and a byte [from] where a Cluster starts ([exact]) or the first element the head read cut short, to walk on from. */
    class Ahead(val track: Long, val scale: Long, val from: Long, val exact: Boolean)

    /** [cues] / [tracksAt]: where those elements start in the file (null: not in the SeekHead); [tracks]: already in the head read; [firstCluster]: where the first Cluster starts, [next]: where the head's last, cut-short element does. */
    class Head(val cues: Long?, val tracksAt: Long?, val scale: Long, val tracks: List<Track>?, val firstCluster: Long? = null, val next: Long? = null)

    private class El(val id: Long, val from: Int, val to: Int, val whole: Boolean, val start: Int = 0)

    /** An EBML number at [i]: (value, next index); [keep] the length marker (element ids). Null: cut off. */
    internal fun vint(b: ByteArray, i: Int, keep: Boolean): Pair<Long, Int>? {
        if (i >= b.size) return null
        val first = b[i].toInt() and 0xFF
        val n = (1..8).firstOrNull { first and (0x80 shr (it - 1)) != 0 } ?: return null
        if (i + n > b.size) return null
        var v = (if (keep) first else first and (0xFF shr n)).toLong()
        for (k in 1 until n) v = (v shl 8) or (b[i + k].toLong() and 0xFF)
        val unknown = !keep && v == (1L shl (7 * n)) - 1
        return (if (unknown) Long.MAX_VALUE else v) to i + n
    }

    /** The elements of [b] from [from] to [to]; one that runs past [to] comes cut ([El.whole] false) and ends the walk. */
    private fun elements(b: ByteArray, from: Int, to: Int): List<El> {
        val out = ArrayList<El>()
        var i = from
        while (i < to) {
            val (id, j) = vint(b, i, true) ?: break
            val (size, data) = vint(b, j, false) ?: break
            if (data > to) break
            val end = if (size > to - data) Long.MAX_VALUE else data + size
            out += El(id, data, minOf(end, to.toLong()).toInt(), end <= to, i)
            if (end > to) break
            i = end.toInt()
        }
        return out
    }

    private fun number(b: ByteArray, e: El): Long = (e.from until e.to).fold(0L) { v, i -> (v shl 8) or (b[i].toLong() and 0xFF) }

    private fun text(b: ByteArray, e: El) = String(b, e.from, e.to - e.from, Charsets.UTF_8).trimEnd('\u0000')

    /** The start of a Matroska file ([b], its first bytes): null when it isn't one. */
    fun head(b: ByteArray): Head? {
        val top = elements(b, 0, b.size)
        if (top.firstOrNull()?.id != EBML) return null
        val segment = top.getOrNull(1)?.takeIf { it.id == SEGMENT } ?: return null
        var cues: Long? = null
        var tracksAt: Long? = null
        var scale = 1_000_000L
        var tracks: List<Track>? = null
        var cluster: Long? = null
        var next: Long? = null
        for (e in elements(b, segment.from, b.size)) when (e.id) {
            SEEK_HEAD -> if (e.whole) for (seek in elements(b, e.from, e.to).filter { it.id == SEEK }) {
                val parts = elements(b, seek.from, seek.to)
                val at = parts.firstOrNull { it.id == SEEK_POSITION }?.let { segment.from + number(b, it) } ?: continue
                when (parts.firstOrNull { it.id == SEEK_ID }?.let { number(b, it) }) { CUES -> cues = at; TRACKS -> tracksAt = at; CLUSTER -> cluster = at }
            }
            INFO -> if (e.whole) elements(b, e.from, e.to).firstOrNull { it.id == TIMESTAMP_SCALE }?.let { scale = number(b, it) }
            TRACKS -> if (e.whole) tracks = tracks(b, e.from, e.to)
            CLUSTER -> { cluster = e.start.toLong(); break }
            else -> if (!e.whole) next = e.start.toLong()
        }
        return Head(cues, tracksAt, scale, tracks, cluster, next)
    }

    /** The entries of a Tracks element's content. */
    fun tracks(b: ByteArray, from: Int = 0, to: Int = b.size): List<Track> = elements(b, from, to).filter { it.id == TRACK_ENTRY && it.whole }.map { t ->
        val parts = elements(b, t.from, t.to)
        fun one(id: Long) = parts.firstOrNull { it.id == id }
        Track(one(TRACK_NUMBER)?.let { number(b, it) } ?: 0, one(TRACK_TYPE)?.let { number(b, it) } ?: 0, one(CODEC)?.let { text(b, it) }.orEmpty(),
            one(NAME)?.let { text(b, it) }.orEmpty(), (one(LANGUAGE_BCP47) ?: one(LANGUAGE))?.let { text(b, it) } ?: "eng", one(FORCED)?.let { number(b, it) } == 1L, one(FRAME_DURATION)?.let { number(b, it) } ?: 0)
    }

    /**
     * The track whose line starts to fit to, the one [LiveLines.dialogue] makes the player read: the first subtitle
     * track that isn't forced or signs/songs; a file's only subtitle track counts even when it says forced (HorribleSubs 2014: every
     * track of Baby Steps does, and it is what ExoPlayer plays). Null when there is none, when it isn't text (the player would hear
     * another track's lines than the index gave), or when the file has a Japanese track (its own lines are shown).
     */
    fun dialogue(tracks: List<Track>): Track? {
        val subs = tracks.filter { it.type == SUBTITLES }
        if (subs.any { it.language.startsWith("ja") || it.language == "jpn" }) return null
        val one = subs.firstOrNull { !it.forced && !LiveLines.notDialogue(it.name) } ?: subs.singleOrNull()?.takeIf { tracks.all(Track::forced) && !LiveLines.notDialogue(it.name) }
        return one?.takeIf { it.codec.startsWith("S_TEXT") }
    }

    /** The times (ms, ascending, each once) of the Cues content [b]'s entries for [track]. */
    fun times(b: ByteArray, track: Long, scale: Long): List<Long> = elements(b, 0, b.size).filter { it.id == CUE_POINT && it.whole }.mapNotNull { p ->
        val parts = elements(b, p.from, p.to)
        val time = parts.firstOrNull { it.id == CUE_TIME }?.let { number(b, it) } ?: return@mapNotNull null
        time.takeIf { parts.any { pos -> pos.id == CUE_POSITIONS && elements(b, pos.from, pos.to).any { it.id == CUE_TRACK && number(b, it) == track } } }
    }.map { it * scale / 1_000_000 }.toSortedSet().toList()

    /**
     * Without the typesetting: a sign that moves is a block per frame, hundreds of "lines" a few 1/100 s apart, which
     * drown the spoken ones in [LiveLines.fit]'s count. A run of [RUN] or more starts under [FRAME] s apart goes whole.
     */
    fun spoken(times: List<Long>): List<Long> {
        val out = ArrayList<Long>()
        var i = 0
        while (i < times.size) {
            var j = i
            while (j + 1 < times.size && times[j + 1] - times[j] < FRAME) j++
            if (j - i + 1 < RUN) out += times.subList(i, j + 1)
            i = j + 1
        }
        return out
    }

    /** The frames per second of [tracks]' video track; null when it doesn't say, or says something no video is (under 10, over 121). */
    fun frameRate(tracks: List<Track>): Float? =
        tracks.firstOrNull { it.type == VIDEO && it.frameNs > 0 }?.let { 1e9f / it.frameNs }?.takeIf { it > 10f && it < 121f }?.let(::standard)

    fun standard(fps: Float): Float = RATES.minBy { kotlin.math.abs(it - fps) }.takeIf { kotlin.math.abs(it - fps) <= it * 0.015f } ?: fps
    private val RATES = listOf(24000f / 1001, 24f, 25f, 30000f / 1001, 30f, 48000f / 1001, 48f, 50f, 60000f / 1001, 60f, 120000f / 1001, 120f)

    /** What [url]'s head and index say (see the class); nothing when the file can't say. Blocking: call off the main thread. */
    fun read(url: String): Index = runCatching {
        val none = Index(emptyList(), null)
        if (!url.startsWith("http")) return none
        val h = head(read(url, 0, HEAD) ?: return none) ?: return none
        val tracks = h.tracks ?: element(url, h.tracksAt ?: return none, MAX_TRACKS)?.let { tracks(it) } ?: return none
        val fps = frameRate(tracks)
        val track = dialogue(tracks) ?: return Index(emptyList(), fps)
        val ahead = (h.firstCluster ?: h.next)?.let { Ahead(track.number, h.scale, it, h.firstCluster != null) }
        val cues = runCatching { element(url, h.cues ?: return Index(emptyList(), fps, ahead), MAX_CUES) }.getOrNull() ?: return Index(emptyList(), fps, ahead)
        spoken(times(cues, track.number, h.scale)).let { Index(it, fps, ahead.takeIf { _ -> it.isEmpty() }) }
    }.getOrDefault(Index(emptyList(), null))

    /** The line starts (ms) of [url]'s dialogue track. */
    fun starts(url: String): List<Long> = read(url).starts

    /** The content of the element that starts at byte [at] of [url]; null over [max] bytes or cut off. */
    private fun element(url: String, at: Long, max: Int): ByteArray? = open(url, at, null)?.use { s ->
        val start = ByteArray(12)
        val got = fill(s, start)
        val (_, j) = vint(start, 0, true) ?: return null
        val (size, data) = vint(start, j, false) ?: return null
        if (size > max || data > got) return null
        val out = ByteArray(size.toInt())
        val kept = got - data
        System.arraycopy(start, data, out, 0, minOf(kept, out.size))
        if (out.size > kept && fill(s, out, kept) < out.size) return null
        out
    }

    private fun read(url: String, at: Long, n: Int): ByteArray? = open(url, at, n)?.use { s -> ByteArray(n).let { it.copyOf(fill(s, it)) } }

    private fun fill(s: InputStream, b: ByteArray, from: Int = 0): Int {
        var n = from
        while (n < b.size) { val r = s.read(b, n, b.size - n); if (r < 0) break; n += r }
        return n
    }

    /** [url] from byte [at] ([n] bytes, or to the end: the caller stops reading). Null unless the server answers the range (206; 200 only from 0). */
    internal fun open(url: String, at: Long, n: Int?): InputStream? {
        val c = (URL(url).openConnection() as HttpURLConnection).apply {
            connectTimeout = TIMEOUT; readTimeout = TIMEOUT
            setRequestProperty("Range", "bytes=$at-" + (n?.let { at + it - 1 } ?: ""))
        }
        val code = runCatching { c.responseCode }.getOrElse { c.disconnect(); throw it }
        if (code != HttpURLConnection.HTTP_PARTIAL && !(code == HttpURLConnection.HTTP_OK && at == 0L)) { c.disconnect(); return null }
        return object : java.io.FilterInputStream(c.inputStream) { override fun close() { runCatching { super.close() }; c.disconnect() } }
    }

    private const val EBML = 0x1A45DFA3L
    private const val SEGMENT = 0x18538067L
    private const val SEEK_HEAD = 0x114D9B74L
    private const val SEEK = 0x4DBBL
    private const val SEEK_ID = 0x53ABL
    private const val SEEK_POSITION = 0x53ACL
    private const val INFO = 0x1549A966L
    private const val TIMESTAMP_SCALE = 0x2AD7B1L
    private const val TRACKS = 0x1654AE6BL
    private const val TRACK_ENTRY = 0xAEL
    private const val TRACK_NUMBER = 0xD7L
    private const val TRACK_TYPE = 0x83L
    private const val CODEC = 0x86L
    private const val NAME = 0x536EL
    private const val LANGUAGE = 0x22B59CL
    private const val LANGUAGE_BCP47 = 0x22B59DL
    private const val FORCED = 0x55AAL
    internal const val CLUSTER = 0x1F43B675L
    private const val CUES = 0x1C53BB6BL
    private const val CUE_POINT = 0xBBL
    private const val CUE_TIME = 0xB3L
    private const val CUE_POSITIONS = 0xB7L
    private const val CUE_TRACK = 0xF7L
    private const val SUBTITLES = 17L
    private const val VIDEO = 1L
    private const val FRAME_DURATION = 0x23E383L
    private const val HEAD = 256 * 1024
    private const val MAX_TRACKS = 1024 * 1024
    private const val MAX_CUES = 8 * 1024 * 1024
    private const val TIMEOUT = 8_000
    private const val RUN = 4
    internal const val FRAME = 120L
}
