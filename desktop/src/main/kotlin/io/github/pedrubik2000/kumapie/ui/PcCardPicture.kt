package io.github.pedrubik2000.kumapie.ui

import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.toComposeImageBitmap
import androidx.compose.ui.layout.ContentScale
import java.io.File

@Composable
fun CardPicture(uri: String, modifier: Modifier = Modifier) {
    if (uri.isEmpty()) return
    val bitmap = remember(uri) {
        runCatching { org.jetbrains.skia.Image.makeFromEncoded(File(java.net.URI(uri).path ?: uri).readBytes()).toComposeImageBitmap() }.getOrNull()
    } ?: return
    Image(bitmap, null, modifier.aspectRatio(bitmap.width.toFloat() / bitmap.height), contentScale = ContentScale.Fit)
}
