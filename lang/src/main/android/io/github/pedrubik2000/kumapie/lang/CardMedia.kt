package io.github.pedrubik2000.kumapie.lang

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import io.github.pedrubik2000.kumapie.data.Settings
import java.io.File

object CardMedia {
    const val USB = "card_media_usb"
    const val WIDTH = 480
    const val AUDIO_BITRATE = 16_000

    fun dir(context: Context): File {
        val usb = Settings(context).prefs.getBoolean(USB, false)
        val base = if (usb) usbDir(context) ?: context.filesDir else context.filesDir
        return File(base, "card-media").apply { mkdirs() }
    }

    fun setUsb(context: Context, on: Boolean) {
        wantUsb = on
        synchronized(usbLock) { move(context, wantUsb) }
    }

    @Volatile private var wantUsb = false

    private fun move(context: Context, on: Boolean) {
        val from = dir(context)
        Settings(context).prefs.edit().putBoolean(USB, on).apply()
        val to = dir(context)
        if (from == to) return
        from.listFiles()?.forEach { f -> runCatching { f.copyTo(File(to, f.name), overwrite = true); f.delete() } }
    }

    private val usbLock = Any()

    fun usbDir(context: Context): File? = context.getExternalFilesDirs(null).drop(1)
        .firstOrNull { it != null && android.os.Environment.isExternalStorageRemovable(it) && it.canWrite() }

    fun put(context: Context, file: File, name: String): String {
        val n = name.replace(Regex("[^\\w.-]+"), "_") + "." + file.extension
        file.copyTo(File(dir(context), n), overwrite = true)
        return n
    }

    fun file(context: Context, name: String): File? = File(dir(context), name).takeIf { name.isNotEmpty() && it.exists() }

    fun small(picture: File, out: File): File? = runCatching {
        val full = BitmapFactory.decodeFile(picture.path) ?: return null
        val scaled = if (full.width <= WIDTH) full else Bitmap.createScaledBitmap(full, WIDTH, full.height * WIDTH / full.width, true)
        @Suppress("DEPRECATION")
        val webp = if (android.os.Build.VERSION.SDK_INT >= 30) Bitmap.CompressFormat.WEBP_LOSSY else Bitmap.CompressFormat.WEBP
        out.outputStream().use { scaled.compress(webp, 60, it) }
        out
    }.getOrNull()

    fun names(fields: Collection<String>): Pair<String?, String?> {
        val all = fields.joinToString(" ")
        return AUDIO.find(all)?.groupValues?.get(1) to IMG.find(all)?.groupValues?.get(1)
    }

    fun sweep(context: Context, old: Set<String>, used: Set<String>) {
        for (n in old - used) File(dir(context), n).delete()
    }

    val AUDIO = Regex("""\[audio:([^\]]+)\]""")
    val IMG = Regex("""<img src="([^"]+)">""")
}
