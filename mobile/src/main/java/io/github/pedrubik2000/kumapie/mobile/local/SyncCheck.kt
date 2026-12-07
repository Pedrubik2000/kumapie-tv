package io.github.pedrubik2000.kumapie.mobile.local

import kotlin.math.abs
import kotlin.math.roundToInt

object SyncCheck {
    class Result(val shift: Double, val off: List<Pair<Double, Double>>, val details: String = "") {
        val ok get() = abs(shift) <= LIMIT && off.isEmpty()
    }

    const val LIMIT = 0.5
    private const val WINDOW = 180.0
    private const val MIN_GAIN = 0.02
    private const val MIN_ON = 0.30

    fun check(lines: List<Pair<Double, Double>>, reference: List<Pair<Double, Double>>, speech: Boolean): Result {
        val ref = merged(reference)
        val sorted = lines.sortedBy { it.first }
        if (sorted.isEmpty() || ref.isEmpty()) return Result(0.0, emptyList())
        val end = sorted.maxOf { it.second }
        val windows = generateSequence(0.0) { it + WINDOW }.takeWhile { it < end }.toList()
        val details = StringBuilder()
        val off = windows.filterIndexed { i, t -> !(speech && i == windows.lastIndex) }.mapNotNull { t ->
            val w = sorted.filter { it.first >= t && it.first < t + WINDOW }
            if (w.size < 8) return@mapNotNull null
            val (s, gain) = best(w, ref)
            val on = score(w, ref, s)
            details.append("${clock(t)} n=${w.size} %+.1f s +%.1f%% on %.0f%%\n".format(java.util.Locale.ROOT, s, gain * 100, on * 100))
            (t to t + WINDOW).takeIf { abs(s) > LIMIT && gain >= MIN_GAIN && on >= MIN_ON }
        }
        return Result(best(sorted, ref).first, off, details.toString())
    }

    internal fun merged(spans: List<Pair<Double, Double>>): List<Pair<Double, Double>> {
        val out = ArrayList<Pair<Double, Double>>()
        for ((a, b) in spans.sortedBy { it.first }) {
            if (out.isNotEmpty() && a <= out.last().second) out[out.lastIndex] = out.last().first to maxOf(out.last().second, b)
            else out += a to b
        }
        return out
    }

    internal fun score(lines: List<Pair<Double, Double>>, ref: List<Pair<Double, Double>>, shift: Double = 0.0): Double {
        var total = 0.0
        var on = 0.0
        var j = 0
        for ((a0, b0) in lines) {
            val a = a0 + shift
            val b = b0 + shift
            total += b - a
            while (j < ref.size && ref[j].second <= a) j++
            var k = j
            while (k < ref.size && ref[k].first < b) { on += minOf(b, ref[k].second) - maxOf(a, ref[k].first); k++ }
        }
        return if (total > 0) on / total else 0.0
    }

    private fun best(lines: List<Pair<Double, Double>>, ref: List<Pair<Double, Double>>): Pair<Double, Double> {
        val zero = score(lines, ref)
        return (-30..30).map { it / 10.0 }.map { it to score(lines, ref, it) - zero }
            .maxWith(compareBy<Pair<Double, Double>> { it.second }.thenBy { -abs(it.first) })
    }

    fun parts(off: List<Pair<Double, Double>>): String = merged(off).joinToString(", ") { (a, b) -> "${clock(a)}-${clock(b)}" }

    private fun clock(t: Double) = "${(t / 60).roundToInt()}:00"
}
