package io.github.pedrubik2000.kumapie.ui

fun modeForFrameRate(fps: Float, current: Int, modes: List<Pair<Int, Float>>): Int? {
    fun fits(hz: Float) = Math.round(hz / fps).let { k -> k >= 1 && kotlin.math.abs(hz - k * fps) < 0.01f * k }
    if (modes.firstOrNull { it.first == current }?.let { fits(it.second) } == true) return null
    return modes.filter { fits(it.second) }.maxByOrNull { it.second }?.first
}

fun frameRateOf(times: List<Long>): Float? {
    val gaps = times.zipWithNext { a, b -> b - a }.filter { it > 0 }
    if (gaps.size < 10) return null
    val med = gaps.sorted()[gaps.size / 2]
    val kept = gaps.filter { it <= med * 3 / 2 }
    return (1e6 * kept.size / kept.sum()).toFloat()
}
