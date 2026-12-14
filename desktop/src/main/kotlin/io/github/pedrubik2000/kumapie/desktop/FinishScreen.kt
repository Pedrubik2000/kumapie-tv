package io.github.pedrubik2000.kumapie.desktop

import io.github.pedrubik2000.kumapie.i18n.tr
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.pedrubik2000.kumapie.data.Found
import io.github.pedrubik2000.kumapie.data.Settings
import io.github.pedrubik2000.kumapie.data.rememberRelated

@Composable
fun FinishScreen(settings: Settings, titleId: String?, heading: String, onNext: (() -> Unit)?, onClose: () -> Unit, onOpen: (Found) -> Unit, modifier: Modifier = Modifier) {
    val related = rememberRelated(settings, titleId?.takeIf { it.startsWith("kitsu:") })
    Box(modifier.fillMaxSize().background(Color.Black.copy(alpha = 0.88f)), contentAlignment = Alignment.Center) {
        Column(Modifier.widthIn(max = 760.dp), verticalArrangement = Arrangement.spacedBy(22.dp)) {
            Line(heading, Look.mincho(34.sp))
            related.media?.takeIf { settings.anilistToken.isNotEmpty() }?.let { AniListEditor(settings, it, scoreOnly = true) }
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                onNext?.let { Button(tr("Watch next"), primary = true, icon = "▶", onClick = it) }
                Button(tr("Back"), onClick = onClose)
            }
            val like = related.like.take(3)
            if (like.isNotEmpty()) Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Caps(tr("You may also like"))
                Row(horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                    like.forEach { p ->
                        Column(Modifier.width(220.dp).clicks { onOpen(p.found) }, verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            UrlImage(p.found.poster, Modifier.width(220.dp).aspectRatio(2f / 3f))
                            Line(p.found.name, Look.body.copy(fontSize = 15.sp))
                            Line(p.meta, Look.mono)
                        }
                    }
                }
            }
        }
    }
}
