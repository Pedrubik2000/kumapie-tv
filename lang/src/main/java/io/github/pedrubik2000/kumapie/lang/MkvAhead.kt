package io.github.pedrubik2000.kumapie.lang

import android.util.Log
import java.io.InputStream

/**
 * The dialogue track's line starts of a Matroska video whose Cues don't index it (HorribleSubs 2014 files: Cues for the
 * video only, [MkvIndex.read] gives nothing), read from the blocks themselves: ONE more HTTP Range connection from the
 * first Cluster, forward, the dialogue track's block times kept and every other payload read and thrown away. The
 * fit needs 12-20 lines, which are in the first two or three minutes of the file; this gets them in seconds while
 * the waiting screen is up, instead of hearing them across the opening song (Pedro, 2026-12-01).
 * Times are whole milliseconds cut as [MkvIndex.times] cuts them, so a line ExoPlayer hands over later is the same ref.
 * A Cluster or BlockGroup is entered whatever its size says (so an unknown-size Cluster needs no end), so the walk is flat.
 * Lacing is not unpacked: a laced block counts as one line. Never throws.
 */
object MkvAhead {
    class Result(val starts: Int, val lastMs: Long, val bytes: Long, val why: String)

    private const val BLOCK_GROUP = 0xA0L
    private const val BLOCK = 0xA1L
    private const val SIMPLE_BLOCK = 0xA3L
    private const val TIMESTAMP = 0xE7L
    private const val MAX_MS = 300_000L
    private const val MAX_BYTES = 160L * 1024 * 1024
    private const val MAX_WALL_MS = 40_000L
    private const val BUFFER = 64 * 1024
    private const val HOPS = 32
    private const val HEADER = 16
    private const val STOPPED = "left or fitted"
    private const val EOF = "end of file"
    private const val LOST = "lost its place in the file"

    private class Reader(private val s: InputStream) {
        private val buf = ByteArray(BUFFER)
        private var pos = 0
        private var lim = 0
        var bytes = 0L
            private set
        var taken = 0L
            private set

        private fun fill(): Boolean {
            val n = s.read(buf, 0, buf.size)
            if (n <= 0) return false
            lim = n
            pos = 0
            bytes += n
            return true
        }

        fun byte(): Int {
            if (pos == lim && !fill()) return -1
            taken++
            return buf[pos++].toInt() and 0xFF
        }

        fun skip(n: Long): Boolean {
            var left = n
            while (left > 0) {
                if (pos == lim && !fill()) return false
                val k = minOf(left, (lim - pos).toLong()).toInt()
                pos += k
                taken += k
                left -= k
            }
            return true
        }

        fun vint(keep: Boolean): Long? {
            val first = byte()
            if (first < 0) return null
            val n = (1..8).firstOrNull { first and (0x80 shr (it - 1)) != 0 } ?: return null
            var v = (if (keep) first else first and (0xFF shr n)).toLong()
            for (k in 1 until n) v = (v shl 8) or (byte().also { if (it < 0) return null }).toLong()
            return if (!keep && v == (1L shl (7 * n)) - 1) Long.MAX_VALUE else v
        }

        fun number(size: Long): Long? {
            var v = 0L
            repeat(size.toInt()) { v = (v shl 8) or (byte().also { if (it < 0) return null }).toLong() }
            return v
        }
    }

    private class Lines(val emit: (List<Long>) -> Unit) {
        val all = java.util.TreeSet<Long>()
        val sent = java.util.TreeSet<Long>()

        fun flush(nowMs: Long, final: Boolean) {
            val list = all.toList()
            if (list.isEmpty()) return
            var upTo = list.size
            if (!final && nowMs - list.last() < MkvIndex.FRAME) {
                var g = list.size - 1
                while (g > 0 && list[g] - list[g - 1] < MkvIndex.FRAME) g--
                upTo = g
            }
            val fresh = MkvIndex.spoken(list.subList(0, upTo)).filter { sent.add(it) }
            if (fresh.isNotEmpty()) emit(fresh)
        }
    }

    /**
     * Reads [s], which starts at a Cluster, until [stop] says so, [maxMs] of video, [maxBytes] or [maxWallMs] have passed, or it ends.
     * [emit] gets the new line starts (ms, dialogue only, the typesetting runs left out as [MkvIndex.spoken] does) in batches, one per Cluster.
     */
    fun scan(s: InputStream, track: Long, scale: Long, emit: (List<Long>) -> Unit, stop: () -> Boolean = { false }, maxMs: Long = MAX_MS,
             maxBytes: Long = MAX_BYTES, maxWallMs: Long = MAX_WALL_MS, clock: () -> Long = System::currentTimeMillis): Result {
        val r = Reader(s)
        val lines = Lines(emit)
        val limits = longArrayOf(maxMs, maxBytes, maxWallMs, clock())
        val why = try {
            walk(r, track, scale, lines, stop, limits, clock)
        } catch (e: java.io.IOException) {
            "error: " + e.javaClass.simpleName + " " + e.message
        } catch (e: RuntimeException) {
            "error: " + e.javaClass.simpleName + " " + e.message
        }
        if (why != STOPPED) lines.flush(Long.MAX_VALUE, true)
        return Result(lines.sent.size, lines.sent.lastOrNull() ?: 0, r.bytes, why)
    }

    private fun walk(r: Reader, track: Long, scale: Long, lines: Lines, stop: () -> Boolean, limits: LongArray, clock: () -> Long): String {
        val (maxMs, maxBytes, maxWallMs, t0) = limits.toList()
        var clusterTs = 0L
        while (true) {
            if (stop()) return STOPPED
            if (r.bytes > maxBytes) return "${maxBytes / 1024 / 1024} MB"
            if (clock() - t0 > maxWallMs) return "${maxWallMs / 1000} s of time"
            val id = r.vint(true) ?: return EOF
            val size = r.vint(false) ?: return EOF
            when (id) {
                MkvIndex.CLUSTER, BLOCK_GROUP -> Unit
                TIMESTAMP -> {
                    if (size > 8) return LOST
                    clusterTs = r.number(size) ?: return EOF
                    val ms = clusterTs * scale / 1_000_000
                    lines.flush(ms, false)
                    if (ms > maxMs) return "${maxMs / 1000} s of video"
                }
                SIMPLE_BLOCK, BLOCK -> {
                    if (size == Long.MAX_VALUE) return "unknown size"
                    val from = r.taken
                    val number = r.vint(false) ?: return EOF
                    val hi = r.byte()
                    val lo = r.byte()
                    if (r.byte() < 0 || hi < 0 || lo < 0) return EOF
                    if (number == track) lines.all.add((clusterTs + ((hi shl 8) or lo).toShort()) * scale / 1_000_000)
                    val rest = size - (r.taken - from)
                    if (rest < 0 || rest > maxBytes - r.bytes) return LOST
                    if (!r.skip(rest)) return EOF
                }
                else -> {
                    if (size == Long.MAX_VALUE) return "unknown size"
                    if (size > maxBytes - r.bytes) return LOST
                    if (!r.skip(size)) return EOF
                }
            }
        }
    }

    /** [url] from [ahead]: the [scan], then the log line. Blocking: call off the main thread. */
    fun run(url: String, ahead: MkvIndex.Ahead, emit: (List<Long>) -> Unit, stop: () -> Boolean) {
        val t0 = System.currentTimeMillis()
        val res = runCatching {
            val at = if (ahead.exact) ahead.from else cluster(url, ahead.from, stop)
            if (at == null) Result(0, 0, 0, "no Cluster found")
            else MkvIndex.open(url, at, null)?.use { scan(it, ahead.track, ahead.scale, emit, stop) } ?: Result(0, 0, 0, "no Range")
        }.getOrElse { Result(0, 0, 0, "error: " + it.javaClass.simpleName + " " + it.message) }
        Log.i("kumapie", "read ahead: ${res.starts} line starts to ${res.lastMs / 1000} s, ${res.bytes / 1024 / 1024} MB in ${System.currentTimeMillis() - t0} ms, ${res.why}")
    }

    private fun cluster(url: String, from: Long, stop: () -> Boolean): Long? {
        var at = from
        repeat(HOPS) {
            if (stop()) return null
            val head = MkvIndex.open(url, at, HEADER)?.use { s -> ByteArray(HEADER).let { b -> b.copyOf(s.read(b).coerceAtLeast(0)) } } ?: return null
            val (id, j) = MkvIndex.vint(head, 0, true) ?: return null
            val (size, data) = MkvIndex.vint(head, j, false) ?: return null
            if (id == MkvIndex.CLUSTER) return at
            if (size == Long.MAX_VALUE) return null
            at += data + size
        }
        return null
    }
}
