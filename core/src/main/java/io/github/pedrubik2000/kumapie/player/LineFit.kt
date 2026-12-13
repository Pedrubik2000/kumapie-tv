package io.github.pedrubik2000.kumapie.player

object LineFit {
    class First(val offset: Double?, val pieces: List<Pair<Double, Double?>>?)

    fun first(refs: List<Double>, starts: List<Double>, whole: Boolean): First {
        val p = if (whole) pieces(refs, starts) else null
        return First(p?.firstOrNull()?.second ?: fit(refs, starts), p)
    }

    fun pieceShift(pieces: List<Pair<Double, Double?>>, fitted: Double?, at: Double): Double =
        if (fitted == null) 0.0 else (pieces.lastOrNull { it.first <= at && it.second != null }?.second ?: fitted) - fitted

    const val MIN_REFS = 8
    const val LEAD_IN = 0.2
    private const val CHUNK = 180.0

    fun place(japanese: List<Double>, other: List<Double>): List<Double>? {
        if (other.isEmpty()) return null
        val chunks = (0..(other.max() / CHUNK).toInt()).mapNotNull { c ->
            val t0 = c * CHUNK
            val part = other.filter { it >= t0 && it < t0 + CHUNK }.takeIf { it.isNotEmpty() } ?: return@mapNotNull null
            c to fit(part, japanese.filter { it >= t0 - 60 && it < t0 + CHUNK + 60 })
        }
        val fitted = chunks.mapNotNull { (c, o) -> o?.let { c to it } }
        if (fitted.size * 2 < chunks.size) return null
        val near = { c: Int -> fitted.minBy { kotlin.math.abs(it.first - c) }.second }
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
    private const val PIECES = 4
    private const val SPAN = 300.0
}
