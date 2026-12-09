package io.github.pedrubik2000.kumapie.ui

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import android.util.LruCache
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.size

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import coil3.SingletonImageLoader
import coil3.request.ImageRequest
import coil3.request.SuccessResult
import coil3.request.allowHardware
import coil3.size.Precision
import coil3.size.Scale
import coil3.toBitmap
import io.github.pedrubik2000.kumapie.data.Logos
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

internal class LogoPic(val image: ImageBitmap, val glow: ImageBitmap, val tint: Boolean)

private const val LOGO_W = 360
private const val LOGO_H = 70
private const val GLOW_STEP = 8
private const val GLOW_PAD = 9
private const val GLOW_BLUR = 3
private const val GLOW_GAIN = 1.6f
private const val GLOW_ALPHA = 0.8f
private const val OPAQUE = 200
private const val DARK_LUMA = 100
private const val MONO_SPREAD = 30
private const val FADE_RANGE = 120f
private const val CACHE_SIZE = 12
private const val ALPHA_SHIFT = 24

private val pics = LruCache<String, LogoPic>(CACHE_SIZE)
private val unusable = java.util.Collections.synchronizedSet(HashSet<String>())

private fun Int.channel(shift: Int) = this shr shift and 0xFF

internal fun isDarkMono(px: IntArray): Boolean {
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

internal fun asMask(px: IntArray): IntArray = IntArray(px.size) { i ->
    val p = px[i]
    val luma = (p.channel(16) + p.channel(8) + p.channel(0)) / 3f
    val a = (p.channel(ALPHA_SHIFT) * ((OPAQUE - luma) / FADE_RANGE).coerceIn(0f, 1f)).roundToInt()
    (a shl ALPHA_SHIFT) or 0xFFFFFF
}

private fun crop(px: IntArray, w: Int, h: Int): Triple<IntArray, Int, Int>? {
    var x0 = w; var y0 = h; var x1 = -1; var y1 = -1
    for (y in 0 until h) for (x in 0 until w) if (px[y * w + x] ushr ALPHA_SHIFT > 8) {
        x0 = min(x0, x); x1 = max(x1, x); y0 = min(y0, y); y1 = max(y1, y)
    }
    if (x1 < 0) return null
    val cw = x1 - x0 + 1
    val ch = y1 - y0 + 1
    return Triple(IntArray(cw * ch) { px[(y0 + it / cw) * w + x0 + it % cw] }, cw, ch)
}

private fun blur(a: FloatArray, w: Int, h: Int, horizontal: Boolean) {
    val out = FloatArray(a.size)
    val len = if (horizontal) w else h
    val lines = if (horizontal) h else w
    for (l in 0 until lines) for (i in 0 until len) {
        var s = 0f
        for (k in -GLOW_BLUR..GLOW_BLUR) {
            val j = (i + k).coerceIn(0, len - 1)
            s += a[if (horizontal) l * w + j else j * w + l]
        }
        out[if (horizontal) l * w + i else i * w + l] = s / (2 * GLOW_BLUR + 1)
    }
    out.copyInto(a)
}

private fun glowOf(logo: Bitmap): Bitmap {
    val w = logo.width / GLOW_STEP + 2 * GLOW_PAD
    val h = logo.height / GLOW_STEP + 2 * GLOW_PAD
    val small = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
    Canvas(small).drawBitmap(Bitmap.createScaledBitmap(logo, max(1, logo.width / GLOW_STEP), max(1, logo.height / GLOW_STEP), true),
        GLOW_PAD.toFloat(), GLOW_PAD.toFloat(), Paint(Paint.FILTER_BITMAP_FLAG))
    val px = IntArray(w * h).also { small.getPixels(it, 0, w, 0, 0, w, h) }
    val a = FloatArray(w * h) { px[it].channel(ALPHA_SHIFT) / 255f }
    repeat(2) { blur(a, w, h, true); blur(a, w, h, false) }
    return Bitmap.createBitmap(IntArray(w * h) { (min(1f, a[it] * GLOW_GAIN) * GLOW_ALPHA * 255).roundToInt() shl ALPHA_SHIFT }, w, h, Bitmap.Config.ARGB_8888)
}

private fun build(source: Bitmap, boxW: Int, boxH: Int): LogoPic? {
    val w = source.width
    val h = source.height
    val px = IntArray(w * h).also { source.getPixels(it, 0, w, 0, 0, w, h) }
    val dark = isDarkMono(px)
    val (cropped, cw, ch) = crop(if (dark) asMask(px) else px, w, h) ?: return null
    val scale = min(boxW / cw.toFloat(), boxH / ch.toFloat())
    val fitted = Bitmap.createScaledBitmap(Bitmap.createBitmap(cropped, cw, ch, Bitmap.Config.ARGB_8888), (cw * scale).roundToInt().coerceAtLeast(1), (ch * scale).roundToInt().coerceAtLeast(1), true)
    return LogoPic(fitted.asImageBitmap(), glowOf(fitted).asImageBitmap(), dark)
}

internal fun cachedLogo(url: String): LogoPic? = pics.get(url)

internal suspend fun logoPic(context: Context, url: String): LogoPic? {
    pics.get(url)?.let { return it }
    val d = context.resources.displayMetrics.density
    val boxW = (LOGO_W * d).roundToInt()
    val boxH = (LOGO_H * d).roundToInt()
    val request = ImageRequest.Builder(context).data(url).size(boxW, boxH).scale(Scale.FIT).precision(Precision.INEXACT).allowHardware(false).build()
    val done = SingletonImageLoader.get(context).execute(request) as? SuccessResult ?: return null
    return withContext(Dispatchers.Default) { build(done.image.toBitmap(), boxW, boxH) }?.also { pics.put(url, it) }
}

@Composable
internal fun LogoTitle(url: String?, grow: Float = 1f, fallback: @Composable () -> Unit) {
    if (url?.isEmpty() == true) return fallback()
    val context = LocalContext.current
    var pic by remember(url) { mutableStateOf(url?.let(::cachedLogo)) }
    var failed by remember(url) { mutableStateOf(url in unusable) }
    LaunchedEffect(url) { if (url != null && pic == null && !failed) logoPic(context, url)?.let { pic = it } ?: run { unusable.add(url); failed = true } }
    Box(Modifier.fillMaxWidth()) {
        Box(if (failed) Modifier else Modifier.drawWithContent {}.clearAndSetSemantics {}) { fallback() }
        pic?.takeUnless { failed }?.let { p ->
            BoxWithConstraints(Modifier.matchParentSize(), contentAlignment = Alignment.BottomStart) { LogoImage(p, maxWidth, maxHeight, grow) }
        }
    }
}

@Composable
private fun LogoImage(pic: LogoPic, maxW: Dp, maxH: Dp, grow: Float) {
    val density = LocalDensity.current.density
    val w = pic.image.width / density
    val h = pic.image.height / density
    val s = min(grow, min(min(maxW.value, LOGO_W.toFloat()) / w, maxH.value / h))
    val glowSize = IntSize((pic.glow.width * GLOW_STEP * s).roundToInt(), (pic.glow.height * GLOW_STEP * s).roundToInt())
    val pad = (GLOW_PAD * GLOW_STEP * s).roundToInt()
    Image(pic.image, null, Modifier.size((w * s).dp, (h * s).dp).drawBehind { drawImage(pic.glow, dstOffset = IntOffset(-pad, -pad), dstSize = glowSize) },
        contentScale = ContentScale.FillBounds, colorFilter = if (pic.tint) ColorFilter.tint(Colors.text, BlendMode.SrcIn) else null)
}
