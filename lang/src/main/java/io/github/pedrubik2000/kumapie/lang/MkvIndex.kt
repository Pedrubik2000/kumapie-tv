package io.github.pedrubik2000.kumapie.lang

import io.github.pedrubik2000.kumapie.player.LiveLines
import java.io.InputStream
import java.net.HttpURLConnection
import java.net.URL

object MkvIndex {
    class Track(val number: Long, val type: Long, val codec: String, val name: String, val language: String, val forced: Boolean, val frameNs: Long = 0)

    class Chapter(val start: Double, val end: Double?, val names: List<String>)

    class Index(val starts: List<Long>, val frameRate: Float?, val ahead: Ahead? = null, val japanese: Boolean = false)

    class Ahead(val track: Long, val scale: Long, val from: Long, val exact: Boolean)

    class Head(val cues: Long?, val tracksAt: Long?, val scale: Long, val tracks: List<Track>?, val firstCluster: Long? = null, val next: Long? = null, val chapters: Long? = null, val segment: Long = 0, val end: Long = Long.MAX_VALUE)

    private class El(val id: Long, val from: Int, val to: Int, val whole: Boolean, val start: Int = 0)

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
        var chapters: Long? = null
        for (e in elements(b, segment.from, b.size)) when (e.id) {
            SEEK_HEAD -> if (e.whole) for (seek in elements(b, e.from, e.to).filter { it.id == SEEK }) {
                val parts = elements(b, seek.from, seek.to)
                val at = parts.firstOrNull { it.id == SEEK_POSITION }?.let { segment.from + number(b, it) } ?: continue
                when (parts.firstOrNull { it.id == SEEK_ID }?.let { number(b, it) }) { CUES -> cues = at; TRACKS -> tracksAt = at; CLUSTER -> cluster = at; CHAPTERS -> chapters = at }
            }
            INFO -> if (e.whole) elements(b, e.from, e.to).firstOrNull { it.id == TIMESTAMP_SCALE }?.let { scale = number(b, it) }
            TRACKS -> if (e.whole) tracks = tracks(b, e.from, e.to)
            CLUSTER -> { cluster = e.start.toLong(); break }
            else -> if (!e.whole) next = e.start.toLong()
        }
        val size = vint(b, segment.start, true)?.let { (_, j) -> vint(b, j, false) }?.first ?: Long.MAX_VALUE
        return Head(cues, tracksAt, scale, tracks, cluster, next, chapters, segment.from.toLong(), if (size == Long.MAX_VALUE) size else segment.from + size)
    }

    fun tracks(b: ByteArray, from: Int = 0, to: Int = b.size): List<Track> = elements(b, from, to).filter { it.id == TRACK_ENTRY && it.whole }.map { t ->
        val parts = elements(b, t.from, t.to)
        fun one(id: Long) = parts.firstOrNull { it.id == id }
        Track(one(TRACK_NUMBER)?.let { number(b, it) } ?: 0, one(TRACK_TYPE)?.let { number(b, it) } ?: 0, one(CODEC)?.let { text(b, it) }.orEmpty(),
            one(NAME)?.let { text(b, it) }.orEmpty(), (one(LANGUAGE_BCP47) ?: one(LANGUAGE))?.let { text(b, it) } ?: "und", one(FORCED)?.let { number(b, it) } == 1L, one(FRAME_DURATION)?.let { number(b, it) } ?: 0)
    }

    fun chapters(b: ByteArray, from: Int = 0, to: Int = b.size): List<Chapter> = elements(b, from, to).filter { it.id == EDITION && it.whole }.flatMap { ed ->
        elements(b, ed.from, ed.to).filter { it.id == CHAPTER_ATOM && it.whole }.mapNotNull { a ->
            val parts = elements(b, a.from, a.to)
            val start = parts.firstOrNull { it.id == CHAPTER_START }?.let { number(b, it) } ?: return@mapNotNull null
            val names = parts.filter { it.id == CHAPTER_DISPLAY && it.whole }.mapNotNull { d -> elements(b, d.from, d.to).firstOrNull { it.id == CHAP_STRING }?.let { text(b, it) } }
            Chapter(start / 1e9, parts.firstOrNull { it.id == CHAPTER_END }?.let { number(b, it) / 1e9 }, names)
        }
    }.sortedBy { it.start }

    fun chapters(url: String): List<Chapter> = runCatching {
        if (!readable(url)) return emptyList()
        val at = head(read(url, 0, HEAD) ?: return emptyList())?.chapters ?: return emptyList()
        element(url, at, MAX_CHAPTERS)?.let { chapters(it) }.orEmpty()
    }.getOrDefault(emptyList())

    fun dialogue(tracks: List<Track>): Track? {
        val subs = tracks.filter { it.type == SUBTITLES && it.codec.startsWith("S_TEXT") }
        val spoken = subs.filter { !it.forced && !LiveLines.notDialogue(it.name) }
        return spoken.firstOrNull { it.language.startsWith("ja") || it.language == "jpn" } ?: spoken.firstOrNull() ?: subs.singleOrNull()?.takeIf { tracks.all(Track::forced) && !LiveLines.notDialogue(it.name) }
    }

    fun timed(tracks: List<Track>): List<Track> {
        val spoken = tracks.filter { it.type == SUBTITLES && (it.codec.startsWith("S_TEXT") || it.codec == PGS) && !it.forced && !LiveLines.notDialogue(it.name) }
        return spoken.filter(::japanese).ifEmpty { spoken }
    }

    private fun japanese(t: Track) = t.language.startsWith("ja") || t.language == "jpn"

    fun times(b: ByteArray, track: Long, scale: Long): List<Long> = elements(b, 0, b.size).filter { it.id == CUE_POINT && it.whole }.mapNotNull { p ->
        val parts = elements(b, p.from, p.to)
        val time = parts.firstOrNull { it.id == CUE_TIME }?.let { number(b, it) } ?: return@mapNotNull null
        time.takeIf { parts.any { pos -> pos.id == CUE_POSITIONS && elements(b, pos.from, pos.to).any { it.id == CUE_TRACK && number(b, it) == track } } }
    }.map { it * scale / 1_000_000 }.toSortedSet().toList()

    fun clusters(b: ByteArray, scale: Long, segment: Long): List<Pair<Long, Long>> = elements(b, 0, b.size).filter { it.id == CUE_POINT && it.whole }.mapNotNull { p ->
        val parts = elements(b, p.from, p.to)
        val time = parts.firstOrNull { it.id == CUE_TIME }?.let { number(b, it) } ?: return@mapNotNull null
        val at = parts.filter { it.id == CUE_POSITIONS }.firstNotNullOfOrNull { pos -> elements(b, pos.from, pos.to).firstOrNull { it.id == CUE_CLUSTER_POSITION } } ?: return@mapNotNull null
        time * scale / 1_000_000 to segment + number(b, at)
    }.distinct().sortedBy { it.first }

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

    fun frameRate(tracks: List<Track>): Float? =
        tracks.firstOrNull { it.type == VIDEO && it.frameNs > 0 }?.let { 1e9f / it.frameNs }?.takeIf { it > 10f && it < 121f }?.let(::standard)

    fun standard(fps: Float): Float = RATES.minBy { kotlin.math.abs(it - fps) }.takeIf { kotlin.math.abs(it - fps) <= it * 0.015f } ?: fps
    private val RATES = listOf(24000f / 1001, 24f, 25f, 30000f / 1001, 30f, 48000f / 1001, 48f, 50f, 60000f / 1001, 60f, 120000f / 1001, 120f)

    fun read(url: String): Index = runCatching {
        val none = Index(emptyList(), null)
        if (!readable(url)) return none
        val h = head(read(url, 0, HEAD) ?: return none) ?: return none
        val tracks = h.tracks ?: element(url, h.tracksAt ?: return none, MAX_TRACKS)?.let { tracks(it) } ?: return none
        val fps = frameRate(tracks)
        val picks = timed(tracks)
        val track = dialogue(tracks) ?: picks.firstOrNull() ?: return Index(emptyList(), fps)
        val ahead = (h.firstCluster ?: h.next)?.let { Ahead(track.number, h.scale, it, h.firstCluster != null) }
        val empty = Index(emptyList(), fps, ahead, japanese(track))
        val cues = runCatching { element(url, h.cues ?: return empty, MAX_CUES) }.getOrNull() ?: return empty
        val (best, starts) = (picks + track).distinct().map { it to spoken(times(cues, it.number, h.scale)) }
            .maxWith(compareBy({ (t, s) -> if (t.codec == PGS) s.size / 2 else s.size }, { (t, _) -> t.codec != PGS }))
        if (starts.isEmpty()) empty else Index(starts, fps, null, japanese(best))
    }.getOrDefault(Index(emptyList(), null))

    fun starts(url: String): List<Long> = read(url).starts

    internal fun element(url: String, at: Long, max: Int): ByteArray? = open(url, at, null)?.use { s ->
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

    private fun readable(url: String) = url.startsWith("http") || url.startsWith("file:")

    internal fun open(url: String, at: Long, n: Int?): InputStream? {
        if (url.startsWith("file:")) return java.io.File(java.net.URI(url)).takeIf { it.isFile }?.let { f -> java.io.FileInputStream(f).also { it.channel.position(at) } }
        val c = (URL(url).openConnection() as HttpURLConnection).apply {
            connectTimeout = TIMEOUT; readTimeout = TIMEOUT
            setRequestProperty("Range", "bytes=$at-" + (n?.let { at + it - 1 } ?: ""))
            io.github.pedrubik2000.kumapie.data.UrlHeaders.of(url).forEach(::setRequestProperty)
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
    private const val CHAPTERS = 0x1043A770L
    private const val EDITION = 0x45B9L
    private const val CHAPTER_ATOM = 0xB6L
    private const val CHAPTER_START = 0x91L
    private const val CHAPTER_END = 0x92L
    private const val CHAPTER_DISPLAY = 0x80L
    private const val CHAP_STRING = 0x85L
    private const val MAX_CHAPTERS = 64 * 1024
    private const val CUES = 0x1C53BB6BL
    private const val CUE_POINT = 0xBBL
    private const val CUE_TIME = 0xB3L
    private const val CUE_POSITIONS = 0xB7L
    private const val CUE_TRACK = 0xF7L
    private const val CUE_CLUSTER_POSITION = 0xF1L
    private const val SUBTITLES = 17L
    private const val VIDEO = 1L
    private const val FRAME_DURATION = 0x23E383L
    private const val HEAD = 256 * 1024
    private const val PGS = "S_HDMV/PGS"
    private const val MAX_TRACKS = 1024 * 1024
    private const val MAX_CUES = 8 * 1024 * 1024
    private const val TIMEOUT = 30_000
    private const val RUN = 4
    internal const val FRAME = 120L
}
