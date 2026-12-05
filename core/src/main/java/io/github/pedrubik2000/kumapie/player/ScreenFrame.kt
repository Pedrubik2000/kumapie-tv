package io.github.pedrubik2000.kumapie.player

import android.graphics.Bitmap
import android.os.Build
import android.util.Log
import android.view.PixelCopy
import android.view.SurfaceView
import androidx.media3.ui.PlayerView
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import java.io.File
import kotlin.coroutines.resume

suspend fun screenFrame(view: PlayerView?, dir: File, name: String = "tv-shot.webp"): File? {
    val surface = view?.videoSurfaceView as? SurfaceView ?: return null
    val main = surface.handler ?: return null
    if (surface.width == 0 || surface.height == 0) return null
    val bitmap = Bitmap.createBitmap(surface.width, surface.height, Bitmap.Config.ARGB_8888)
    var copied = false
    for (attempt in 0 until 3) {
        if (attempt > 0) kotlinx.coroutines.delay(300)
        copied = suspendCancellableCoroutine { cont ->
            PixelCopy.request(surface, bitmap, { cont.resume(it == PixelCopy.SUCCESS) }, main)
        } && !flat(bitmap)
        if (copied) break
    }
    if (!copied) return null.also { Log.w("kumapie", "screen frame: nothing on the video surface") }
    return withContext(Dispatchers.IO) {
        val out = File(File(dir, "mining").apply { mkdirs() }, name)
        @Suppress("DEPRECATION")
        val webp = if (Build.VERSION.SDK_INT >= 30) Bitmap.CompressFormat.WEBP_LOSSY else Bitmap.CompressFormat.WEBP
        out.outputStream().use { Bitmap.createScaledBitmap(bitmap, 480 * bitmap.width / bitmap.height, 480, true).compress(webp, 80, it) }
        out
    }
}

fun flat(b: Bitmap): Boolean {
    val px = (0 until 64).map { i -> b.getPixel((i % 8 * 2 + 1) * b.width / 16, (i / 8 * 2 + 1) * b.height / 16) }
    fun spread(shift: Int) = px.maxOf { it shr shift and 0xff } - px.minOf { it shr shift and 0xff }
    return spread(16) < 6 && spread(8) < 6 && spread(0) < 6
}
