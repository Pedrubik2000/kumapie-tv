package io.github.pedrubik2000.kumapie.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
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
import io.github.pedrubik2000.kumapie.i18n.tr
import io.github.pedrubik2000.kumapie.player.SceneController

@Composable
internal fun BareTopBar(ctl: SceneController, title: String) {
    val scene = ctl.scene
    Box(Modifier.fillMaxWidth().height(110.dp).background(Brush.verticalGradient(listOf(Color(0x9E000000), Color.Transparent)))) {
        Row(Modifier.fillMaxWidth().padding(start = 32.dp, end = 32.dp, top = 22.dp), verticalAlignment = Alignment.Top) {
            Column(Modifier.weight(1f).padding(end = 24.dp), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                OutlinedText(ctl.episode.title.let { if (it.startsWith(title, ignoreCase = true)) it else "$title · $it" }, fontSize = 16.sp,
                    style = androidx.compose.ui.text.TextStyle(fontWeight = FontWeight.Medium), maxLines = 1, overflow = TextOverflow.Ellipsis)
                val modes = listOfNotNull(
                    if (ctl.pauseAtSceneEnd) tr("pauses after each line") else tr("no pause after each line"),
                    if (ctl.pauseAtSceneEnd && ctl.playThroughKnown) tr("i+0 plays through") else null,
                    if (ctl.slow) "0.75x" else null,
                ).joinToString(" · ")
                OutlinedText(modes, color = Colors.text.copy(alpha = 0.8f), fontSize = 12.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
            OutlinedText(tr("Line %1\$d / %2\$d", scene.index + 1, ctl.scenes.size), fontSize = 16.sp,
                style = androidx.compose.ui.text.TextStyle(fontWeight = FontWeight.Medium))
            val coloured = remember(ctl.episode) { ctl.episode.words.values.any { it.status != "k" } }
            if (coloured) LevelBadge(ctl.levelOf(scene), Modifier.padding(start = 8.dp))
        }
    }
}

@Composable
internal fun BareHints(hints: List<Hint>, modifier: Modifier = Modifier) {
    Row(modifier.fillMaxWidth().padding(bottom = 20.dp), horizontalArrangement = Arrangement.spacedBy(20.dp, Alignment.CenterHorizontally),
        verticalAlignment = Alignment.CenterVertically) {
        hints.forEach { h ->
            Row(horizontalArrangement = Arrangement.spacedBy(5.dp), verticalAlignment = Alignment.CenterVertically) {
                h.key?.invoke()
                OutlinedText(h.label, color = if (h.on) Arcade.accent else Colors.text.copy(alpha = 0.85f), fontSize = 13.sp, maxLines = 1)
            }
        }
    }
}

internal fun moveHint(label: String, arrows: String) = Hint(tr(label)) { if (Pad.on) Glyph(DPAD) else KeyCap(arrows) }

internal fun backHint(label: String) = Hint(tr(label)) { if (Pad.on) Glyph(android.view.KeyEvent.KEYCODE_BUTTON_B) else KeyCap(tr("Back")) }

@Composable
internal fun BoxScope.TopSheet(content: @Composable ColumnScope.() -> Unit) {
    Column(Modifier.align(Alignment.TopCenter).fillMaxWidth().background(Color(0xF207090D), RoundedCornerShape(bottomStart = 16.dp, bottomEnd = 16.dp))
        .padding(horizontal = 36.dp, vertical = 24.dp), content = content)
}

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
        top?.takeIf { !buffering }?.let { OutlinedText(it, fontSize = 16.sp, modifier = Modifier.align(Alignment.TopCenter).padding(24.dp)) }
    }
}
