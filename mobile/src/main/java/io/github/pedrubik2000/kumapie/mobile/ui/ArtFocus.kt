package io.github.pedrubik2000.kumapie.mobile.ui

import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

object ArtFocus {
    const val SIDE = 128
    private const val NONE = 0.001f
    private const val TOP_PICK = 0.97f
    private val WIDE = floatArrayOf(1f, 1f, 1f, 1f, 0.35f, 0.35f)
    private val EVEN = floatArrayOf(1f)
    private val TALL = floatArrayOf(1f, 1f, 1f, 1f, 1f, 0.6f)

    class Bias(val x: Float, val y: Float)

    fun bias(pixels: IntArray, w: Int, h: Int, aspect: Float, panel: Boolean): Bias {
        val faces = faces(pixels, w, h)
        if (faces.average() < NONE) return Bias(0.5f, 0.3f)
        val ratio = w.toFloat() / h
        return if (ratio > aspect) {
            val cols = FloatArray(w) { x -> (0 until h).sumOf { faces[it * w + x].toDouble() }.toFloat() }
            Bias(best(cols, aspect / ratio, if (panel) WIDE else EVEN), 0.5f)
        } else {
            val rows = FloatArray(h) { y -> (0 until w).sumOf { faces[y * w + it].toDouble() }.toFloat() }
            Bias(0.5f, best(rows, ratio / aspect, TALL))
        }
    }

    fun faces(pixels: IntArray, w: Int, h: Int): FloatArray {
        val skin = FloatArray(w * h)
        val lum = FloatArray(w * h)
        for (i in pixels.indices) {
            val c = pixels[i]
            val r = (c shr 16 and 0xFF) / 255f
            val g = (c shr 8 and 0xFF) / 255f
            val b = (c and 0xFF) / 255f
            lum[i] = 0.3f * r + 0.59f * g + 0.11f * b
            val hi = max(r, max(g, b))
            val d = hi - min(r, min(g, b))
            if (d <= 0f || hi < 0.72f || !(r > g && g > b)) continue
            val s = d / hi
            val hue = 60f * ((g - b) / d)
            if (hue in 5f..40f && s in 0.08f..0.5f) skin[i] = 1f
        }
        val edge = FloatArray(w * h)
        for (y in 0 until h) for (x in 0 until w) {
            val i = y * w + x
            val gx = if (x + 1 < w) abs(lum[i + 1] - lum[i]) else 0f
            val gy = if (y + 1 < h) abs(lum[i + w] - lum[i]) else 0f
            if (gx + gy > 0.18f) edge[i] = 1f
        }
        val wide = blur(skin, w, h, 3)
        val near = blur(skin, w, h, 1)
        val detail = blur(edge, w, h, 2)
        return FloatArray(w * h) { if (near[it] > 0.3f) wide[it] * detail[it] else 0f }
    }

    private fun blur(m: FloatArray, w: Int, h: Int, k: Int): FloatArray {
        val across = FloatArray(w * h)
        for (y in 0 until h) for (x in 0 until w) {
            var sum = 0f
            for (d in -k..k) sum += m[y * w + (x + d).coerceIn(0, w - 1)]
            across[y * w + x] = sum / (2 * k + 1)
        }
        val out = FloatArray(w * h)
        for (y in 0 until h) for (x in 0 until w) {
            var sum = 0f
            for (d in -k..k) sum += across[(y + d).coerceIn(0, h - 1) * w + x]
            out[y * w + x] = sum / (2 * k + 1)
        }
        return out
    }

    private fun best(profile: FloatArray, frac: Float, weights: FloatArray): Float {
        val n = profile.size
        val k = max(1, (n * frac).roundToInt())
        if (k >= n) return 0.5f
        val wts = FloatArray(k) { i -> weights[(i * weights.size / k).coerceAtMost(weights.size - 1)] }
        val scores = FloatArray(n - k + 1) { start -> (0 until k).fold(0f) { acc, i -> acc + profile[start + i] * wts[i] } }
        val top = scores.max()
        val picks = scores.indices.filter { scores[it] >= top * TOP_PICK }
        return picks[picks.size / 2].toFloat() / (n - k)
    }
}
