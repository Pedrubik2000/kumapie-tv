package io.github.pedrubik2000.kumapie.mobile.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.pedrubik2000.kumapie.i18n.tr
import io.github.pedrubik2000.kumapie.player.SceneController
import io.github.pedrubik2000.kumapie.ui.Colors
import io.github.pedrubik2000.kumapie.ui.LookFonts
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Replay
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalConfiguration

@Composable
internal fun tabletLandscape(): Boolean {
    val config = LocalConfiguration.current
    return config.smallestScreenWidthDp >= 600 && config.screenWidthDp > config.screenHeightDp
}

@Composable
internal fun TabletHeader(ctl: SceneController, panel: Boolean, onBack: () -> Unit, scenes: () -> Unit, subtitles: () -> Unit, settings: () -> Unit) {
    val episode = ctl.episode
    val title = if (episode.title.startsWith(episode.show, true)) episode.title else "${episode.show} · ${episode.title}"
    Row(Modifier.fillMaxWidth().background(Color.Black).padding(horizontal = 10.dp), verticalAlignment = Alignment.CenterVertically) {
        IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Filled.ArrowBack, tr("Back"), tint = Colors.text) }
        Text(title.uppercase(), color = Colors.text, fontFamily = LookFonts.mono, fontSize = 16.sp, fontWeight = FontWeight.Bold,
            maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f).padding(horizontal = 8.dp))
        if (panel) return@Row
        if (ctl.scenes.isNotEmpty()) {
            Box(Modifier.clickable(onClick = scenes).heightIn(min = 48.dp).padding(horizontal = 10.dp), contentAlignment = Alignment.Center) {
                Text(tr("Line %1\$d / %2\$d", ctl.index + 1, ctl.scenes.size), color = Colors.text, fontFamily = LookFonts.mono, fontSize = 14.sp)
            }
        }
        Box(Modifier.clickable(onClick = subtitles).heightIn(min = 48.dp).padding(horizontal = 10.dp), contentAlignment = Alignment.Center) {
            Text(tr("Subtitles").uppercase(), color = Colors.text, fontFamily = LookFonts.caps, fontWeight = FontWeight.Bold, fontSize = 16.sp)
        }
        IconButton(onClick = settings) { Icon(Icons.Default.Settings, tr("Player settings"), tint = Colors.text) }
    }
}

@Composable
internal fun BoxScope.TabletTransport(step: Int, play: () -> Unit, seek: (Double) -> Unit) {
    val shade = Color.Black.copy(alpha = 0.62f)
    Box(Modifier.align(Alignment.Center).size(88.dp).background(shade).clickable(onClick = play), contentAlignment = Alignment.Center) {
        Icon(Icons.Default.PlayArrow, tr("Play"), tint = Colors.text, modifier = Modifier.size(60.dp))
    }
    for (forward in listOf(false, true)) {
        val label = if (forward) tr("Forward %d s") else tr("Back %d s")
        Box(Modifier.align(if (forward) Alignment.CenterEnd else Alignment.CenterStart).padding(horizontal = 24.dp)
            .size(80.dp).background(shade).clickable(onClickLabel = label.format(step)) { seek(if (forward) step.toDouble() else -step.toDouble()) },
            contentAlignment = Alignment.Center) {
            Icon(Icons.Default.Replay, label.format(step), tint = Colors.text,
                modifier = Modifier.size(54.dp).graphicsLayer { scaleX = if (forward) -1f else 1f })
            Text(step.toString(), color = Colors.text, fontFamily = LookFonts.mono, fontWeight = FontWeight.Bold, fontSize = 13.sp,
                modifier = Modifier.padding(top = 8.dp))
        }
    }
}

@Composable
internal fun tabletPanelWidth() = (LocalConfiguration.current.screenWidthDp * 0.31f).dp.coerceIn(340.dp, 460.dp)
