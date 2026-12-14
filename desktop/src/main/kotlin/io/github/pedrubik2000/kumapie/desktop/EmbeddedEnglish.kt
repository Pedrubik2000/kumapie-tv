package io.github.pedrubik2000.kumapie.desktop

import io.github.pedrubik2000.kumapie.data.Jimaku
import io.github.pedrubik2000.kumapie.lang.MkvIndex
import io.github.pedrubik2000.kumapie.player.LiveLines
import io.github.pedrubik2000.kumapie.player.SceneController
import java.io.EOFException
import java.io.File
import java.io.InputStream
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext

internal class EmbeddedEnglish(private val url: String, private val track: MkvIndex.Track, private val scale: Long, private val points: List<Pair<Long, Long>>, private val end: Long) {
    private val got = HashMap<Long, Mkv.Cue>()
    private var from = -1L
    private var nextPos = 0L
    private var nextMs = -1L
    private var landed = 0

    fun lines(nowMs: Long): List<Jimaku.Line>? {
        if ((nowMs < from && from != points.first().first) || nowMs > nextMs) {
            val (ms, at) = points.lastOrNull { it.first <= nowMs } ?: points.first()
            from = ms; nextPos = at; nextMs = ms
        }
        if (nextMs - nowMs > AHEAD - EVERY) return null
        (MkvIndex.open(url, nextPos, null) ?: throw EOFException()).use { scan(Reader(it, nextPos), nowMs + AHEAD) }
        if (got.size == landed) return null
        landed = got.size
        return cues(Mkv.Track(track.number, track.codec, track.language, null, got.values.toMutableList()))
    }

    private fun scan(r: Reader, limit: Long) {
        var clusterAt = nextPos
        var last: Mkv.Cue? = null
        var dur = -1L
        var ticks = 0L
        while (r.pos < end) {
            val at = r.pos
            val id = r.vint(true) ?: if (end == Long.MAX_VALUE) break else throw EOFException()
            val size = r.vint(false) ?: throw EOFException()
            when (id) {
                CLUSTER -> { clusterAt = at; continue }
                GROUP -> { last = null; dur = -1; continue }
            }
            if (size == Long.MAX_VALUE) break
            when (id) {
                TIME -> {
                    ticks = r.number(size)
                    val ms = ticks * scale / 1_000_000
                    nextPos = clusterAt; nextMs = ms
                    if (ms > limit) return
                }
                LENGTH -> { dur = r.number(size) * scale / 1_000_000; last?.duration = dur }
                BLOCK, SIMPLE -> {
                    val stop = r.pos + size
                    val t = r.vint(false)
                    val rel = (r.byte() shl 8 or r.byte()).toShort().toLong()
                    r.byte()
                    if (t == track.number) last = Mkv.Cue((ticks + rel) * scale / 1_000_000, if (id == SIMPLE) -1 else dur, r.bytes(stop - r.pos)).also { got[at] = it }
                    else r.skip(stop - r.pos)
                }
                else -> r.skip(size)
            }
        }
        nextPos = r.pos; nextMs = Long.MAX_VALUE
    }

    private class Reader(private val s: InputStream, var pos: Long) {
        fun byte(): Int = s.read().also { if (it < 0) throw EOFException() else pos++ }
        fun vint(keep: Boolean): Long? {
            val first = s.read().takeIf { it > 0 } ?: return null
            pos++
            val n = Integer.numberOfLeadingZeros(first) - 23
            var v = (if (keep) first else first and (0xFF shr n)).toLong()
            repeat(n - 1) { v = v shl 8 or byte().toLong() }
            return if (!keep && v == (1L shl 7 * n) - 1) Long.MAX_VALUE else v
        }
        fun number(n: Long) = bytes(n).fold(0L) { a, b -> a shl 8 or (b.toLong() and 0xFF) }
        fun bytes(n: Long): ByteArray { if (n !in 0..MAX_BLOCK) throw EOFException(); return s.readNBytes(n.toInt()).also { if (it.size < n) throw EOFException(); pos += n } }
        fun skip(n: Long) { s.skipNBytes(n); pos += n }
    }

    companion object {
        private const val AHEAD = 60_000L
        private const val EVERY = 20_000L
        private const val EVERY_POLL = 1_000L
        private const val MAX_WAIT = 60_000L
        private const val HEAD = 256 * 1024
        private const val MAX_TRACKS = 1024 * 1024
        private const val MAX_CUES = 8 * 1024 * 1024
        private const val MAX_BLOCK = 1L shl 20
        private const val CLUSTER = 0x1F43B675L
        private const val GROUP = 0xA0L
        private const val TIME = 0xE7L
        private const val BLOCK = 0xA1L
        private const val SIMPLE = 0xA3L
        private const val LENGTH = 0x9BL
        private val TEXT = setOf("S_TEXT/UTF8", "S_TEXT/ASS", "S_TEXT/SSA")
        private val JAPANESE = Regex("""(?i)jap|jpn|日本""")
        private val KANA = Regex("[\u3040-\u30FF]")

        fun pick(tracks: List<MkvIndex.Track>) = tracks.firstOrNull {
            it.type == 17L && it.codec in TEXT && !it.forced && !LiveLines.notDialogue(it.name) && !JAPANESE.containsMatchIn(it.name) &&
                (it.language.startsWith("en") || ENGLISH.containsMatchIn(it.name))
        }

        private fun head(url: String) = MkvIndex.open(url, 0, HEAD)?.use { it.readNBytes(HEAD) }?.let(MkvIndex::head)

        private fun cues(t: Mkv.Track) = english(Jimaku.cues(if (t.codec == "S_TEXT/UTF8") "x.srt" else "x.ass", Mkv.text(t).toByteArray(), Jimaku::plain))

        internal fun dialogue(english: List<Jimaku.Line>, japanese: List<Double>): Boolean {
            val from = english.minOfOrNull { it.start } ?: return false
            val to = english.maxOf { it.end }
            return english.size * 3 >= japanese.count { it in from..to }
        }

        internal fun english(lines: List<Jimaku.Line>) = lines.takeIf { l -> l.count { KANA.containsMatchIn(it.text) } * 2 < l.size }.orEmpty()

        private fun english(url: String): Pair<MkvIndex.Head, MkvIndex.Track>? {
            val h = head(url) ?: return null
            return pick(h.tracks ?: MkvIndex.element(url, h.tracksAt ?: return null, MAX_TRACKS)?.let { MkvIndex.tracks(it) } ?: return null)?.let { h to it }
        }

        fun whole(url: String): List<Jimaku.Line>? {
            val (_, track) = english(url) ?: return null
            val t = Mkv.read(File(java.net.URI(url))).firstOrNull { it.number == track.number } ?: return null
            return cues(t).ifEmpty { null }
        }

        suspend fun follow(url: String, ctl: SceneController, found: () -> Unit) {
            fun land(lines: List<Jimaku.Line>) = ctl.rejoin(Jimaku.withEnglish(ctl.scenes, lines), emptySet())
            fun enough(lines: List<Jimaku.Line>) = dialogue(lines, ctl.scenes.flatMap { s -> s.cues.map { it.start } })
            if (url.startsWith("file:")) {
                val lines = withContext(Dispatchers.IO) { runCatching { whole(url) }.getOrNull() }?.takeIf(::enough) ?: return
                found()
                land(lines)
                return
            }
            val english = withContext(Dispatchers.IO) { runCatching { open(url) }.getOrNull() } ?: return
            var shown = false
            var wait = EVERY_POLL
            while (true) {
                val now = (ctl.position * 1000).toLong()
                val got = withContext(Dispatchers.IO) { runCatching { english.lines(now) } }
                got.getOrNull()?.takeIf { it.isNotEmpty() && (shown || enough(it)) }?.let { if (!shown) { shown = true; found() }; land(it) }
                wait = if (got.isFailure) minOf(wait * 2, MAX_WAIT) else EVERY_POLL
                delay(wait)
            }
        }

        fun open(url: String): EmbeddedEnglish? {
            val (h, track) = english(url) ?: return null
            val points = MkvIndex.clusters(MkvIndex.element(url, h.cues ?: return null, MAX_CUES) ?: return null, h.scale, h.segment)
            return if (points.isEmpty()) null else EmbeddedEnglish(url, track, h.scale, points, h.end)
        }
    }
}
