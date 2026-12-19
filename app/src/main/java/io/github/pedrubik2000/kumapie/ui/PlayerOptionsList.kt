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
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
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
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.tv.material3.Text
import io.github.pedrubik2000.kumapie.i18n.tr
import io.github.pedrubik2000.kumapie.player.SceneController

private fun settingLabel(english: String) = tr(english, "").trim().trimEnd(':').trim()

@Composable
internal fun PlayerOptions(ctl: SceneController, player: androidx.media3.common.Player, onClose: () -> Unit, onHelp: () -> Unit, fix: io.github.pedrubik2000.kumapie.player.JimakuFix? = null) {
    val first = remember { FocusRequester() }
    val styleRow = remember { FocusRequester() }
    val last = remember { FocusRequester() }
    var page by remember { mutableStateOf(false) }
    var search by remember { mutableStateOf(false) }
    var fromStyle by remember { mutableStateOf(false) }
    BackHandler(enabled = !page && !search, onBack = onClose)
    LaunchedEffect(page, search) { if (!page && !search) (if (fromStyle) styleRow else first).requestFocus() }
    LaunchedEffect(page, search, ctl.playing) { if ((page || search) && ctl.playing) ctl.pause() }
    if (page) {
        SubtitleStylePage(ctl.settings, onBack = { page = false })
        return
    }
    if (search && fix != null) {
        JimakuSearch(fix, onBack = { search = false })
        return
    }
    val tail: @Composable () -> Unit = {
        OptionRow(tr("Help: the buttons"), null, onHelp)
        OptionRow(tr("Close"), null, onClose, modifier = Modifier.focusRequester(last).focusProperties { down = first })
    }
    Box(Modifier.fillMaxSize().onBackKey(onBack = onClose)) {
        Row(Modifier.align(Alignment.CenterEnd).fillMaxHeight().fillMaxWidth(PANEL_SHARE).background(Color.Black)) {
            Box(Modifier.fillMaxHeight().width(1.dp).background(Arcade.accent))
            Column(Modifier.weight(1f).padding(horizontal = 12.dp).verticalScroll(rememberScrollState())) {
                Caps(tr("Options"), color = Colors.dim, fontSize = 11.sp, mono = true, modifier = Modifier.padding(start = 16.dp, top = 22.dp, bottom = 8.dp))
                OptionRow(settingLabel("After each line: %s"), if (ctl.pauseAtSceneEnd) tr("pause") else tr("play on"), ctl::togglePauseAtSceneEnd,
                    { ctl.togglePauseAtSceneEnd() }, Modifier.focusRequester(first).focusProperties { up = last })
                OptionRow(tr("Pause before line"), if (ctl.pauseAtSceneStart) tr("On") else tr("Off"),
                    ctl::togglePauseAtSceneStart, { ctl.togglePauseAtSceneStart() })
                OptionRow(settingLabel("i+0 lines (no new or due word): %s").replace("I+0", "i+0"),
                    if (ctl.playThroughKnown) tr("play through") else tr("pause"), ctl::togglePlayThroughKnown, { ctl.togglePlayThroughKnown() })
                OptionRow(settingLabel("Word colours: %s"), if (ctl.plainWords) tr("off (lookup only)") else tr("on"), ctl::togglePlainWords, { ctl.togglePlainWords() })
                OptionRow(settingLabel("Speed: %s"), if (ctl.slow) "0.75x" else tr("normal"), ctl::toggleSlow, { ctl.toggleSlow() })
                AudioTrackRow(player)
                OptionRow(settingLabel("Subtitles: %s"), ctl.subtitles.label(ctl.lang), { ctl.changeSubtitles(ctl.subtitles.next()) },
                    { ctl.changeSubtitles(ctl.subtitles.next()) })
                fix?.let { SubtitleFileRows(it) { search = true } }
                OptionRow(tr("Subtitle size"), "${ctl.settings.subtitleStyle.size}%", {}, { step ->
                    val st = ctl.settings.subtitleStyle
                    val sizes = io.github.pedrubik2000.kumapie.data.SubtitleStyle.SIZES
                    ctl.settings.subtitleStyle = st.copy(size = sizes[(sizes.indexOf(st.size).coerceAtLeast(0) + step).coerceIn(sizes.indices)])
                })
                OptionRow(tr("Subtitle style"), ctl.settings.subtitleStyle.summary(JapaneseFonts.label(ctl.settings.japaneseFont)), { fromStyle = true; page = true }, null,
                    Modifier.focusRequester(styleRow), pushes = true)
                if (io.github.pedrubik2000.kumapie.data.StreamedEpisode.isOne(ctl.episode.id)) SyncNudge(ctl, tail) else {
                    OptionsDivider()
                    tail()
                }
            }
        }
        BareHints(listOf(moveHint("Choose", "↑↓"), moveHint("Change", "←→"), backHint("Close")), Modifier.align(Alignment.BottomStart).fillMaxWidth(1f - PANEL_SHARE))
    }
}

private const val PANEL_SHARE = 0.45f

@Composable
internal fun OptionsDivider() {
    Spacer(Modifier.height(8.dp))
}

@Composable
internal fun OptionRow(label: String, value: String?, onOk: () -> Unit, onStep: ((Int) -> Unit)? = null, modifier: Modifier = Modifier, note: String? = null,
                      pushes: Boolean = false) {
    var focused by remember { mutableStateOf(false) }
    val ink = if (focused) Color.Black else Colors.text
    Row(modifier.padding(bottom = 4.dp).fillMaxWidth().heightIn(min = 44.dp)
        .onFocusChanged { focused = it.isFocused }
        .onKeyEvent { e ->
            val by = when (e.key) { Key.DirectionLeft -> -1; Key.DirectionRight -> 1; else -> 0 }
            if (by == 0) false else {
                if (onStep != null && e.type == KeyEventType.KeyDown && e.nativeKeyEvent.repeatCount == 0) onStep(by)
                true
            }
        }
        .background(if (focused) Arcade.accent else block(6))
        .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null, onClick = onOk)
        .padding(horizontal = 16.dp), verticalAlignment = Alignment.CenterVertically) {
        Row(Modifier.weight(1f), verticalAlignment = Alignment.CenterVertically) {
            Text(label, color = ink, fontSize = 15.sp, fontFamily = LookFonts.ui, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f, fill = false))
            note?.let { Text("  $it", color = if (focused) Color.Black else Colors.dim, fontSize = 11.sp, fontFamily = LookFonts.mono) }
        }
        if (value != null) Text(if (pushes) "$value  ›" else if (focused) "‹ $value ›" else value, color = ink, fontSize = 13.sp, fontFamily = LookFonts.mono, maxLines = 1,
            modifier = Modifier.padding(start = 12.dp))
    }
}
