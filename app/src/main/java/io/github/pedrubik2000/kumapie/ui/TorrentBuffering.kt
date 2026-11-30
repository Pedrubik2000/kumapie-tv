package io.github.pedrubik2000.kumapie.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.tv.material3.Text
import io.github.pedrubik2000.kumapie.i18n.tr
import io.github.pedrubik2000.kumapie.torrent.TorrentPhase
import io.github.pedrubik2000.kumapie.torrent.TorrentStatus
import io.github.pedrubik2000.kumapie.torrent.bufferText
import io.github.pedrubik2000.kumapie.torrent.waitText

@Composable
internal fun BufferingOverlay(status: TorrentStatus, release: String) {
    val failed = status.phase == TorrentPhase.FAILED
    val (buffering, stats) = bufferText(status)
    val title = if (failed) waitText(status).headline else buffering
    Box(Modifier.fillMaxSize().background(Brush.verticalGradient(listOf(Color.Black.copy(alpha = 0.7f), Color.Black.copy(alpha = 0.75f), Color.Black)))) {
        Column(Modifier.align(Alignment.Center).width(360.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(14.dp)) {
            Text(title, color = Colors.text, fontFamily = LookFonts.mono, fontSize = 18.sp, maxLines = 1)
            if (!failed) ProgressBar(status.bufferPercent / 100f, Modifier.width(360.dp))
            Text(stats, color = Colors.dim, fontFamily = LookFonts.mono, fontSize = 14.sp, maxLines = 1)
            if (release.isNotEmpty()) Text(release, color = Colors.dim, fontFamily = LookFonts.mono, fontSize = 12.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Row(Modifier.padding(top = 6.dp), horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.CenterVertically) {
                KeyCap("BACK")
                Text(tr("Cancel"), color = Colors.dim, fontSize = 16.sp)
            }
        }
    }
}
