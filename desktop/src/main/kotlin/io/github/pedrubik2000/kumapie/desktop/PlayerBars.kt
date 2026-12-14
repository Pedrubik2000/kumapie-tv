package io.github.pedrubik2000.kumapie.desktop

import io.github.pedrubik2000.kumapie.i18n.tr
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.pedrubik2000.kumapie.data.Word
import io.github.pedrubik2000.kumapie.player.SceneController
import io.github.pedrubik2000.kumapie.player.WordPicker


@Composable
internal fun TopBar(ctl: SceneController, label: String, onClose: () -> Unit) {
    Row(Modifier.fillMaxWidth().background(Brush.verticalGradient(listOf(Color.Black.copy(alpha = 0.85f), Color.Transparent)))
        .padding(start = 24.dp, end = 32.dp, top = 18.dp, bottom = 36.dp), verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(14.dp)) {
        Box(Modifier.clicks(onClose).padding(horizontal = 8.dp, vertical = 4.dp)) { Line("←", Look.body.copy(fontSize = 18.sp)) }
        Line(ctl.episode.show, Look.mincho(18.sp))
        Line(label, Look.mono)
        Spacer(Modifier.weight(1f))
        Line(tr("Line %1\$d / %2\$d", ctl.index + 1, ctl.scenes.size), Look.mono.copy(color = Look.ink))
    }
}

@Composable
internal fun BottomBar(ctl: SceneController, player: VlcPlayer, volume: Int, setVolume: (Int) -> Unit, menu: Boolean, toggleMenu: () -> Unit, modifier: Modifier) {
    val total = player.duration / 1000.0
    val at = ctl.position
    Row(modifier.fillMaxWidth().background(Brush.verticalGradient(listOf(Color.Transparent, Color.Black.copy(alpha = 0.85f))))
        .padding(start = 24.dp, end = 24.dp, top = 40.dp, bottom = 16.dp), verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(16.dp)) {
        Line(if (ctl.playing) "❚❚" else "▶", Look.body.copy(fontSize = 15.sp), Modifier.clicks { ctl.togglePlay() })
        Line("${clock(at)} / ${clock(total)}", Look.mono.copy(color = Look.ink))
        Box(Modifier.weight(1f).height(16.dp).pointerInput(total) {
            detectTapGestures { p -> if (total > 0) ctl.seekTo(total * p.x / size.width) }
        }, contentAlignment = Alignment.Center) {
            Progress(if (total > 0) (at / total).toFloat() else 0f, Modifier.fillMaxWidth())
        }
        Line(tr("← → line"), Look.mono)
        Line("🔈", Look.body, Modifier.clicks { setVolume(if (volume > 0) 0 else 100) })
        Box(Modifier.width(70.dp).height(16.dp).pointerInput(Unit) {
            detectTapGestures { p -> setVolume((150 * p.x / size.width).toInt()) }
        }, contentAlignment = Alignment.Center) { Progress(volume / 150f, Modifier.fillMaxWidth()) }
        Line("⛶", Look.body.copy(fontSize = 16.sp), Modifier.clicks { toggleFullscreen() })
        Line("⚙", Look.body.copy(fontSize = 16.sp, color = if (menu) Color.Black else Look.ink),
            Modifier.background(if (menu) Look.accent else Color.Transparent).clicks(toggleMenu).padding(horizontal = 8.dp, vertical = 4.dp))
    }
}

@Composable
internal fun ColumnScope.CardFooter(ctl: SceneController, picker: WordPicker, key: String, status: String?, onMine: () -> Unit, onMeaning: () -> Unit) {
    val w = ctl.words[key] ?: Word("u", "")
    Row(Modifier.padding(top = 12.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        Button(if (w.marked) tr("Not known") else tr("Known")) { picker.toggleKnown() }
        Button(tr("My meaning"), onClick = onMeaning)
        Button(if (CardsTo.anki) tr("Add to Anki") else tr("Add to reviews"), primary = true, onClick = onMine)
        Spacer(Modifier.width(10.dp))
        Line(tr("M add · Esc close"), Look.mono)
    }
    status?.let { Line(it, Look.body.copy(color = Look.muted, fontSize = 13.sp), Modifier.padding(top = 8.dp)) }
}

