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
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.filled.Close
import androidx.compose.ui.input.pointer.pointerInput
import androidx.media3.common.Player
import io.github.pedrubik2000.kumapie.player.DiscussionButton
import io.github.pedrubik2000.kumapie.player.EpisodeDiscussion
import io.github.pedrubik2000.kumapie.player.JimakuFix
import io.github.pedrubik2000.kumapie.player.SKIP_MODES
import io.github.pedrubik2000.kumapie.player.STEP_SECONDS
import io.github.pedrubik2000.kumapie.player.skipLabel
import io.github.pedrubik2000.kumapie.ui.block
import io.github.pedrubik2000.kumapie.data.Subtitles

@Composable
private fun Heading(text: String) {
    Text(text.uppercase(), color = Colors.accent, fontFamily = LookFonts.caps, fontSize = 16.sp, fontWeight = FontWeight.Bold,
        modifier = Modifier.padding(top = 14.dp, bottom = 6.dp))
}

@Composable
private fun PanelRow(label: String, value: String = "", selected: Boolean = false, enabled: Boolean = true,
                     shade: Int = 8, action: (() -> Unit)? = null) {
    val color = when {
        !enabled -> Colors.dim
        selected -> Colors.accent
        else -> Colors.text
    }
    Row(Modifier.fillMaxWidth().background(if (selected) Colors.accent.copy(alpha = 0.2f) else block(shade))
        .then(if (action == null) Modifier else Modifier.clickable(enabled = enabled, onClick = action))
        .heightIn(min = 48.dp).padding(horizontal = 12.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(label, color = color, fontFamily = LookFonts.ui, fontSize = 16.sp, modifier = Modifier.weight(1f).padding(end = 8.dp))
        if (value.isNotEmpty()) Text(value, color = color, fontFamily = LookFonts.mono, fontSize = 13.sp,
            modifier = Modifier.widthIn(max = 152.dp), maxLines = 2, overflow = TextOverflow.Ellipsis)
    }
}

@Composable
internal fun PanelChoices(label: String, options: List<String>, current: Int, select: (Int) -> Unit) {
    var open by remember { mutableStateOf(false) }
    val value = options.getOrNull(current) ?: "—"
    val arrow = if (open) "  ⌄" else if (options.size > 1) "  ›" else ""
    PanelRow(label, value + arrow, shade = if (label == tr("Jump by") || label == tr("Audio")) 13 else 8,
        action = if (options.size > 1) ({ open = !open }) else null)
    if (open) Column(Modifier.padding(start = 16.dp)) {
        options.forEachIndexed { i, option ->
            PanelRow(option, if (i == current) "✓" else "", i == current, shade = 4) { select(i); open = false }
        }
    }
}

@Composable
private fun SwitchRow(label: String, on: Boolean, shade: Int, enabled: Boolean = true, action: () -> Unit) {
    val value = when {
        !enabled -> tr("Requires auto-pause")
        on -> tr("On")
        else -> tr("Off")
    }
    PanelRow(label, value, enabled = enabled, shade = shade, action = action)
}

@Composable
private fun Playback(ctl: SceneController, player: Player, step: Int, changeStep: (Int) -> Unit, upright: (() -> Unit)?) {
    Heading(tr("Playback"))
    PanelChoices(tr("Speed"), listOf("1×", "0.75×"), if (ctl.slow) 1 else 0) { if ((it == 1) != ctl.slow) ctl.toggleSlow() }
    PanelChoices(tr("Jump by"), STEP_SECONDS.map { "$it s" }, STEP_SECONDS.indexOf(step)) { changeStep(STEP_SECONDS[it]) }
    var skip by remember { mutableStateOf(ctl.settings.skipSongs) }
    PanelChoices(tr("Skip songs"), SKIP_MODES.map(::skipLabel), SKIP_MODES.indexOf(skip)) {
        skip = SKIP_MODES[it]
        ctl.settings.skipSongs = skip
    }
    AudioTracks(player, wide = true)
    if (upright != null) PanelRow(tr("Upright: line by line, swipe left"), "›", action = upright)
}

@Composable
private fun Listening(ctl: SceneController) {
    Heading(tr("Listening"))
    val active = ctl.pauseAtSceneStart || ctl.pauseAtSceneEnd
    val level = ctl.scenes.getOrNull(ctl.index)?.let { ctl.levelOf(it) }
    val mode = if (active) tr("Auto-pause") else tr("plays on")
    val line = if (level != null) "  ·  " + tr("Current line") + "  i+$level" else ""
    Text(mode.replaceFirstChar { it.uppercase() } + line, color = Colors.text, fontFamily = LookFonts.mono,
        fontSize = 13.sp, modifier = Modifier.padding(bottom = 10.dp))
    SwitchRow(tr("Pause before each line"), ctl.pauseAtSceneStart, 8, action = ctl::togglePauseAtSceneStart)
    SwitchRow(tr("Pause after each line"), ctl.pauseAtSceneEnd, 13, action = ctl::togglePauseAtSceneEnd)
    SwitchRow(tr("New or due words only"), ctl.playThroughKnown, 8, active, ctl::togglePlayThroughKnown)
    SwitchRow(tr("Word colors"), !ctl.plainWords, 13, action = ctl::togglePlainWords)
}

@Composable
internal fun TabletPanel(ctl: SceneController, player: Player, modifier: Modifier, subs: Boolean, openSubs: () -> Unit,
                         close: () -> Unit, step: Int, changeStep: (Int) -> Unit, upright: (() -> Unit)?,
                         discussion: EpisodeDiscussion?, fix: JimakuFix?, offset: Double?, adjust: (Double) -> Unit,
                         reset: () -> Unit, report: () -> Unit) {
    BackHandler(onBack = close)
    DisposableEffect(ctl) { onDispose { ctl.preview.stop() } }
    Column(modifier.fillMaxHeight().background(Color.Black).pointerInput(Unit) { awaitPointerEventScope { while (true) awaitPointerEvent() } }
        .padding(horizontal = 16.dp)) {
        Row(Modifier.fillMaxWidth().padding(top = 6.dp), verticalAlignment = Alignment.CenterVertically) {
            Text(if (subs) tr("Subtitles") else tr("Player settings"), fontSize = 23.sp, fontFamily = LookFonts.ui,
                fontWeight = FontWeight.Bold, color = Colors.text, modifier = Modifier.weight(1f))
            IconButton(onClick = close) { Icon(Icons.Default.Close, tr("Close"), tint = Colors.text) }
        }
        if (ctl.settings.subtitleStyleOpen) SubtitleStyleList(ctl)
        else key(subs) {
            Column(Modifier.verticalScroll(rememberScrollState()).padding(bottom = 16.dp)) {
                if (subs) {
                    SubtitleModes(ctl)
                    Timing(ctl, offset, adjust, reset)
                    Heading(tr("More"))
                    if (fix != null && ctl.preview.origin == null) SubtitleFileList(fix)
                    PanelRow(tr("Subtitle style"), "›", shade = 13) { ctl.preview.stop(); ctl.settings.subtitleStyleOpen = true }
                    if (offset != null) PanelRow(tr("Report timing"), "›") { close(); report() }
                } else {
                    Playback(ctl, player, step, changeStep, upright)
                    Listening(ctl)
                    Heading(tr("Episode"))
                    PanelRow(tr("Subtitles"), ctl.subtitles.label(ctl.lang) + "  ›", action = openSubs)
                    DiscussionButton(discussion, ctl::pause) { label, open -> PanelRow(label, "↗", shade = 13, action = open) }
                }
            }
        }
    }
}

@Composable
private fun SubtitleModes(ctl: SceneController) {
    Heading(tr("Subtitle mode"))
    val modes = listOf(Subtitles.TARGET, Subtitles.BOTH, Subtitles.BLURRED, Subtitles.BOTH_BLURRED, Subtitles.HIDDEN)
    modes.forEachIndexed { i, mode ->
        val selected = mode == ctl.subtitles
        PanelRow(mode.label(ctl.lang), if (selected) "✓" else "", selected, shade = if (i % 2 == 0) 8 else 13) {
            ctl.changeSubtitles(mode)
        }
    }
}

@Composable
private fun Timing(ctl: SceneController, offset: Double?, adjust: (Double) -> Unit, reset: () -> Unit) {
    Heading(tr("Timing"))
    if (offset != null) {
        PanelRow(tr("Offset"), "%+.1f s".format(java.util.Locale.ROOT, offset))
        Row(Modifier.fillMaxWidth().padding(top = 6.dp), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
            listOf(-1.0, -0.5, -0.1, 0.1, 0.5, 1.0).forEach { delta ->
                Box(Modifier.weight(1f).background(block(16)).clickable { ctl.preview.stop(); adjust(delta) }.heightIn(min = 48.dp),
                    contentAlignment = Alignment.Center) {
                    Text((if (delta > 0) "+" else "") + delta.toString().removeSuffix(".0"), color = Colors.text,
                        fontFamily = LookFonts.mono, fontSize = 14.sp)
                }
            }
        }
        Row(Modifier.fillMaxWidth().padding(vertical = 6.dp), horizontalArrangement = Arrangement.SpaceAround) {
            Text(tr("− Earlier"), color = Colors.dim, fontSize = 13.sp)
            Text(tr("+ Later"), color = Colors.dim, fontSize = 13.sp)
        }
    }
    val line = remember(ctl) {
        ctl.scenes.getOrNull(ctl.index)?.let { scene ->
            val cue = ctl.currentCue() ?: scene.cues.firstOrNull()
            ctl.index to (cue?.let { scene.cues.indexOf(it) } ?: -1)
        }
    }
    val cue = line?.let { (i, j) -> ctl.scenes.getOrNull(i)?.cues?.getOrNull(j) }
    val previewing = ctl.preview.origin != null
    val enabled = previewing || (cue != null && ctl.preview.canPlay(cue.start, cue.end))
    Row(Modifier.fillMaxWidth().background(if (enabled) Colors.accent else Colors.dim).clickable(enabled = enabled) {
        if (previewing) ctl.preview.stop() else if (cue != null) ctl.preview.start(cue.start, cue.end)
    }.heightIn(min = 52.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.Center) {
        if (!previewing) Icon(Icons.Default.PlayArrow, null, tint = Color.Black)
        Text(if (previewing) tr("Stop preview") else tr("Preview current line"), fontSize = 16.sp, fontWeight = FontWeight.Bold,
            color = Color.Black, modifier = Modifier.padding(8.dp))
    }
    Spacer(Modifier.height(6.dp))
    if (offset != null) PanelRow(tr("Reset timing"), "↺") { ctl.preview.stop(); reset() }
}
