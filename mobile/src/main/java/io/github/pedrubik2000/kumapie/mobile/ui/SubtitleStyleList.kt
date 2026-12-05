package io.github.pedrubik2000.kumapie.mobile.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.pedrubik2000.kumapie.data.Settings
import io.github.pedrubik2000.kumapie.i18n.tr
import io.github.pedrubik2000.kumapie.player.SceneController
import io.github.pedrubik2000.kumapie.ui.Colors
import io.github.pedrubik2000.kumapie.ui.JapaneseFonts
import io.github.pedrubik2000.kumapie.ui.LookFonts
import io.github.pedrubik2000.kumapie.ui.block
import io.github.pedrubik2000.kumapie.ui.subtitleStyleRows
import kotlinx.coroutines.delay

@Composable
internal fun SubtitleStyleLink(ctl: SceneController) {
    Row(Modifier.fillMaxWidth().padding(top = 3.dp).background(block(6)).clickable { ctl.settings.subtitleStyleOpen = true }.padding(horizontal = 12.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically) {
        Text(tr("Subtitle style"), color = Colors.text, fontSize = 14.sp, modifier = Modifier.weight(1f))
        Text(ctl.settings.subtitleStyle.summary(JapaneseFonts.label(ctl.settings.japaneseFont)) + "  ›", color = Colors.dim,
            fontSize = 12.sp, fontFamily = LookFonts.mono)
    }
}

@Composable
internal fun SubtitleStyleList(ctl: SceneController) {
    val settings = ctl.settings
    DisposableEffect(Unit) { onDispose { settings.subtitleStyleOpen = false } }
    LaunchedEffect(ctl.playing) { if (ctl.playing) ctl.pause() }
    Column(Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(horizontal = 18.dp).navigationBarsPadding().padding(bottom = 16.dp),
        verticalArrangement = Arrangement.spacedBy(3.dp)) {
        Text("‹ " + tr("Options") + " › " + tr("Subtitle style"), color = Colors.dim, fontFamily = LookFonts.mono, fontSize = 12.sp,
            modifier = Modifier.clickable { settings.subtitleStyleOpen = false }.padding(vertical = 8.dp))
        StyleRows(settings, ctl.showEnglish)
    }
}

@Composable
internal fun SubtitleStyleInline(settings: Settings) {
    SwitchRow(tr("Song lyrics: openings and endings show their lyrics when the subtitles have them"), { settings.songLyrics }) { settings.songLyrics = it }
    CapsLabel(tr("Subtitle style"), Modifier, Colors.dim)
    io.github.pedrubik2000.kumapie.ui.SubtitleSample(settings, tv = false)
    Column(verticalArrangement = Arrangement.spacedBy(3.dp)) { StyleRows(settings, true) }
}

@Composable
private fun StyleRows(settings: Settings, english: Boolean) {
    var note by remember { mutableStateOf<String?>(null) }
    LaunchedEffect(note) {
        if (note != null) {
            delay(3000)
            note = null
        }
    }
    subtitleStyleRows(settings, tv = false, english = english).forEach { r ->
        r.group?.let { CapsLabel(it, Modifier.padding(top = 10.dp, bottom = 2.dp)) }
        Row(Modifier.fillMaxWidth().alpha(if (r.note == null) 1f else 0.5f).background(block(6)).clickable { r.step(1, true) }.padding(horizontal = 12.dp),
            verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text(r.label, color = Colors.text, fontSize = 14.sp)
                r.note?.let { Text(it, color = Colors.dim, fontSize = 11.sp) }
            }
            Text("‹", color = Colors.dim, fontSize = 20.sp, modifier = Modifier.clickable { r.step(-1, false) }.padding(horizontal = 12.dp, vertical = 10.dp))
            Text(r.value, color = Colors.text, fontSize = 13.sp, fontFamily = LookFonts.mono)
            Text("›", color = Colors.dim, fontSize = 20.sp, modifier = Modifier.clickable { r.step(1, false) }.padding(horizontal = 12.dp, vertical = 10.dp))
        }
    }
    Row(Modifier.fillMaxWidth().padding(top = 10.dp).background(block(6)).clickable { settings.resetSubtitleStyle(); note = tr("Back to default") }.padding(12.dp)) {
        Text(tr("Reset subtitle style"), color = Colors.text, fontSize = 14.sp, modifier = Modifier.weight(1f))
        note?.let { Text(it, color = Colors.dim, fontSize = 12.sp) }
    }
}

@OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class)
@Composable
internal fun StyleAwareSheet(settings: Settings, onClose: () -> Unit, content: @Composable androidx.compose.foundation.layout.ColumnScope.() -> Unit) {
    var sheetKey by remember { androidx.compose.runtime.mutableIntStateOf(0) }
    androidx.compose.runtime.key(sheetKey) {
        LookSheet({ if (settings.subtitleStyleOpen) { settings.subtitleStyleOpen = false; sheetKey++ } else onClose() },
            scrim = if (settings.subtitleStyleOpen) androidx.compose.ui.graphics.Color.Transparent else androidx.compose.material3.BottomSheetDefaults.ScrimColor, content = content)
    }
}
