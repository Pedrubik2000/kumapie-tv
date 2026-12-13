package io.github.pedrubik2000.kumapie.lang

import kumahub.chardict.ImageResizer
import kumahub.chardict.ImageSizes
import kumahub.chardict.ResizedImage

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Color
import java.io.ByteArrayOutputStream

object AndroidImages {
    val resizer = ImageResizer { bytes ->
        val fail = ResizedImage(bytes, ImageSizes.detectExtension(bytes), 0, 0)
        runCatching {
            val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            BitmapFactory.decodeByteArray(bytes, 0, bytes.size, bounds)
            if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return@runCatching fail
            val (w, h) = ImageSizes.fit(bounds.outWidth, bounds.outHeight)
            var sample = 1
            while (bounds.outWidth / (sample * 2) >= w && bounds.outHeight / (sample * 2) >= h) sample *= 2
            val src = BitmapFactory.decodeByteArray(bytes, 0, bytes.size, BitmapFactory.Options().apply { inSampleSize = sample })
                ?: return@runCatching fail
            val scaled = Bitmap.createScaledBitmap(src, w, h, true)
            val flat = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
            Canvas(flat).apply { drawColor(Color.WHITE); drawBitmap(scaled, 0f, 0f, null) }
            val out = ByteArrayOutputStream()
            flat.compress(Bitmap.CompressFormat.JPEG, 85, out)
            if (scaled !== src) scaled.recycle()
            src.recycle()
            flat.recycle()
            ResizedImage(out.toByteArray(), "jpg", w, h)
        }.getOrDefault(fail)
    }
}
