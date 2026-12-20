package io.github.pedrubik2000.kumapie.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.tv.material3.Text
import io.github.pedrubik2000.kumapie.i18n.tr
import io.github.pedrubik2000.kumapie.player.SceneController

internal fun barTitle(show: String, episode: String): String {
    if (!episode.startsWith(show, ignoreCase = true)) return "$show · $episode"
    val n = episode.drop(show.length).trim().toIntOrNull() ?: return episode
    return "$show · " + tr("Ep %d", n)
}

@Composable
internal fun BareTopBar(ctl: SceneController, title: String) {
    val scene = ctl.scene
    Box(Modifier.fillMaxWidth().height(170.dp).background(Brush.verticalGradient(listOf(Color(0xD9000000), Color(0x8C000000), Color.Transparent)))) {
        Row(Modifier.fillMaxWidth().padding(start = 32.dp, end = 32.dp, top = 22.dp), verticalAlignment = Alignment.Top) {
            Column(Modifier.weight(1f).padding(end = 24.dp), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                Caps(barTitle(title, ctl.episode.title), color = Colors.text, fontSize = 16.sp)
                val modes = listOfNotNull(
                    if (ctl.pauseAtSceneStart) tr("pauses before each line") else null,
                    if (ctl.pauseAtSceneEnd) tr("pauses after each line") else tr("no pause after each line"),
                    if ((ctl.pauseAtSceneEnd || ctl.pauseAtSceneStart) && ctl.playThroughKnown) tr("i+0 plays through") else null,
                    if (ctl.slow) "0.75x" else null,
                ).joinToString(" · ")
                Text(modes, color = Colors.text, fontFamily = LookFonts.mono, fontSize = 12.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
            Text(tr("Line %1\$d / %2\$d", scene.index + 1, ctl.scenes.size), color = Colors.text, fontFamily = LookFonts.mono, fontSize = 16.sp, fontWeight = FontWeight.Medium)
            val coloured = remember(ctl.episode) { ctl.episode.words.values.any { it.status != "k" } }
            if (coloured) LevelBadge(ctl.levelOf(scene), Modifier.padding(start = 8.dp))
        }
    }
}

@Composable
fun LevelBadge(level: Int?, modifier: Modifier = Modifier) {
    val (text, color) = when {
        level == null -> "♪" to Colors.dim
        level == 0 -> "i+0" to Colors.levelZero
        level == 1 -> "i+1" to Colors.levelOne
        else -> "i+$level" to Colors.unknown
    }
    Text(text, color = Color.Black, fontSize = 13.sp, fontWeight = FontWeight.Bold, fontFamily = LookFonts.mono,
        modifier = modifier.background(color).padding(horizontal = 7.dp, vertical = 1.dp))
}

@Composable
internal fun BareHints(hints: List<Hint>, modifier: Modifier = Modifier) {
    val (holds, presses) = hints.partition { it.hold }
    Column(modifier.fillMaxWidth().padding(bottom = 20.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(8.dp)) {
        HintRow(presses, 13.sp)
        if (holds.isNotEmpty()) HintRow(holds, 11.sp) { Caps(tr("hold"), color = Colors.accent, fontSize = 10.sp) }
    }
}

@Composable
private fun HintRow(hints: List<Hint>, size: androidx.compose.ui.unit.TextUnit, lead: (@Composable () -> Unit)? = null) =
    Row(horizontalArrangement = Arrangement.spacedBy(if (lead == null) 20.dp else 14.dp), verticalAlignment = Alignment.CenterVertically) {
        lead?.invoke()
        hints.forEach { h ->
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                h.key?.invoke()
                Text(h.label, color = Colors.text, fontSize = size, fontWeight = if (h.on) FontWeight.Bold else FontWeight.Normal, fontFamily = LookFonts.ui, maxLines = 1)
            }
        }
    }

internal fun moveHint(label: String, arrows: String) = Hint(tr(label)) { if (Pad.on) Glyph(DPAD) else KeyCap(arrows) }

internal fun backHint(label: String) = Hint(tr(label)) { if (Pad.on) Glyph(android.view.KeyEvent.KEYCODE_BUTTON_B) else KeyCap(tr("Back")) }

@Composable
fun AlonePlain(line: String?, top: String?, buffering: Boolean, gap: androidx.compose.ui.unit.Dp, font: String) {
    Box(Modifier.fillMaxSize()) {
        line?.let {
            BottomShade()
            OutlinedText(it, color = Color.White, fontSize = 34.sp,
                style = androidx.compose.ui.text.TextStyle(fontWeight = FontWeight.Bold, lineHeight = 41.5.sp,
                    textAlign = androidx.compose.ui.text.style.TextAlign.Center, fontFamily = JapaneseFonts.family(font)),
                modifier = Modifier.align(Alignment.BottomCenter).padding(bottom = gap).widthIn(max = 900.dp).padding(28.dp, 14.dp))
        }
        TopNote(top?.takeIf { !buffering }, error = false)
    }
}
