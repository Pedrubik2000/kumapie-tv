package io.github.pedrubik2000.kumapie.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.tv.material3.Text
import io.github.pedrubik2000.kumapie.i18n.tr
import io.github.pedrubik2000.kumapie.player.SceneController

private fun settingLabel(english: String) = tr(english, "").trim().trimEnd(':').trim()

@Composable
internal fun PlayerOptions(ctl: SceneController, onClose: () -> Unit, onHelp: () -> Unit) {
    val first = remember { FocusRequester() }
    BackHandler(onBack = onClose)
    val tail: @Composable () -> Unit = {
        OptionRow(tr("Help: the buttons"), null, onHelp)
        OptionRow(tr("Close"), null, onClose)
    }
    Box(Modifier.fillMaxSize().background(Color(0xBD07090D)).onBackKey(onBack = onClose), contentAlignment = Alignment.TopCenter) {
        Column(Modifier.padding(top = 22.dp).width(500.dp).verticalScroll(rememberScrollState())) {
            OutlinedText(tr("Options").uppercase(), color = Colors.dim, fontSize = 11.sp, modifier = Modifier.padding(start = 14.dp, bottom = 8.dp),
                style = TextStyle(fontWeight = FontWeight.SemiBold, letterSpacing = 2.sp))
            OptionRow(settingLabel("After each line: %s"), if (ctl.pauseAtSceneEnd) tr("pause") else tr("play on"), ctl::togglePauseAtSceneEnd,
                { ctl.togglePauseAtSceneEnd() }, Modifier.focusRequester(first))
            OptionRow(settingLabel("i+0 lines (no new or due word): %s").replace("I+0", "i+0"),
                if (ctl.playThroughKnown) tr("play through") else tr("pause"), ctl::togglePlayThroughKnown, { ctl.togglePlayThroughKnown() })
            OptionRow(settingLabel("Word colours: %s"), if (ctl.plainWords) tr("off (lookup only)") else tr("on"), ctl::togglePlainWords, { ctl.togglePlainWords() })
            OptionRow(settingLabel("Speed: %s"), if (ctl.slow) "0.75x" else tr("normal"), ctl::toggleSlow, { ctl.toggleSlow() })
            OptionRow(settingLabel("Subtitles: %s"), ctl.subtitles.label(ctl.lang), { ctl.changeSubtitles(ctl.subtitles.next()) },
                { ctl.changeSubtitles(ctl.subtitles.next()) })
            if (ctl.episode.id.startsWith("alone:")) SyncNudge(ctl, tail) else {
                OptionsDivider()
                tail()
            }
        }
        BareHints(listOf(moveHint("Choose", "↑↓"), moveHint("Change", "←→"), backHint("Close")), Modifier.align(Alignment.BottomCenter))
    }
    LaunchedEffect(Unit) { first.requestFocus() }
}

@Composable
internal fun OptionsDivider() {
    Box(Modifier.padding(horizontal = 14.dp, vertical = 7.dp).fillMaxWidth().height(1.dp).background(Color.White.copy(alpha = 0.18f)))
}

@Composable
internal fun OptionRow(label: String, value: String?, onOk: () -> Unit, onStep: ((Int) -> Unit)? = null, modifier: Modifier = Modifier, note: String? = null) {
    var focused by remember { mutableStateOf(false) }
    val setting = value != null
    Row(modifier.fillMaxWidth().heightIn(min = if (setting) 33.dp else 30.dp)
        .onFocusChanged { focused = it.isFocused }
        .onKeyEvent { e ->
            val by = when (e.key) { Key.DirectionLeft -> -1; Key.DirectionRight -> 1; else -> 0 }
            if (by == 0 || onStep == null) false else {
                if (e.type == KeyEventType.KeyDown && e.nativeKeyEvent.repeatCount == 0) onStep(by)
                true
            }
        }
        .background(if (focused) Color.White else Color.Transparent, RowSlab)
        .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null, onClick = onOk)
        .padding(horizontal = 14.dp), verticalAlignment = Alignment.CenterVertically) {
        val size = if (setting) 16.sp else 15.sp
        Row(Modifier.weight(1f), verticalAlignment = Alignment.CenterVertically) {
            RowText(label, focused, if (setting) Colors.text else Colors.text.copy(alpha = 0.85f), size, FontWeight.Normal, Modifier.weight(1f, fill = false))
            note?.let { RowText("  $it", focused, Colors.dim, 11.sp, FontWeight.Normal) }
        }
        if (value != null) RowText(if (focused) "‹  $value  ›" else value, focused, Arcade.accent, size, if (focused) FontWeight.Bold else FontWeight.SemiBold)
    }
}

@Composable
private fun RowText(text: String, focused: Boolean, color: Color, size: androidx.compose.ui.unit.TextUnit, weight: FontWeight, modifier: Modifier = Modifier) {
    if (focused) Text(text, color = Color(0xFF07090D), fontSize = size, fontWeight = if (weight == FontWeight.SemiBold) FontWeight.Bold else weight, maxLines = 1, overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis, modifier = modifier)
    else OutlinedText(text, modifier, color = color, fontSize = size, style = TextStyle(fontWeight = weight), maxLines = 1, overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis)
}
