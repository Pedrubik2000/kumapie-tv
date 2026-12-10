package io.github.pedrubik2000.kumapie.ui

import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

internal const val OPAQUE = 200
internal const val DARK_LUMA = 100
internal const val MONO_SPREAD = 30
internal const val FADE_RANGE = 120f
internal const val ALPHA_SHIFT = 24

internal fun Int.channel(shift: Int) = this shr shift and 0xFF

fun isDarkMono(px: IntArray): Boolean {
    var n = 0
    var luma = 0L
    var spread = 0L
    for (p in px) {
        if (p.channel(ALPHA_SHIFT) <= OPAQUE) continue
        val r = p.channel(16)
        val g = p.channel(8)
        val b = p.channel(0)
        n++
        luma += (r + g + b) / 3
        spread += max(r, max(g, b)) - min(r, min(g, b))
    }
    return n > 0 && luma / n < DARK_LUMA && spread / n < MONO_SPREAD
}

fun asMask(px: IntArray): IntArray = IntArray(px.size) { i ->
    val p = px[i]
    val luma = (p.channel(16) + p.channel(8) + p.channel(0)) / 3f
    val a = (p.channel(ALPHA_SHIFT) * ((OPAQUE - luma) / FADE_RANGE).coerceIn(0f, 1f)).roundToInt()
    (a shl ALPHA_SHIFT) or 0xFFFFFF
}

internal fun crop(px: IntArray, w: Int, h: Int): Triple<IntArray, Int, Int>? {
    var x0 = w; var y0 = h; var x1 = -1; var y1 = -1
    for (y in 0 until h) for (x in 0 until w) if (px[y * w + x] ushr ALPHA_SHIFT > 8) {
        x0 = min(x0, x); x1 = max(x1, x); y0 = min(y0, y); y1 = max(y1, y)
    }
    if (x1 < 0) return null
    val cw = x1 - x0 + 1
    val ch = y1 - y0 + 1
    return Triple(IntArray(cw * ch) { px[(y0 + it / cw) * w + x0 + it % cw] }, cw, ch)
}
