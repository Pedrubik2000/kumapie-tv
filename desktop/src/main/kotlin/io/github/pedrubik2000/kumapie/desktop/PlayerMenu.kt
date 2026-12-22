package io.github.pedrubik2000.kumapie.desktop

import io.github.pedrubik2000.kumapie.i18n.tr
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.pedrubik2000.kumapie.data.JimakuRelease
import io.github.pedrubik2000.kumapie.data.Subtitles
import io.github.pedrubik2000.kumapie.player.JimakuFix
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.SolidColor
import kotlinx.coroutines.launch
import io.github.pedrubik2000.kumapie.player.SceneController
import io.github.pedrubik2000.kumapie.player.Song
import io.github.pedrubik2000.kumapie.ui.block

internal val MENU_MODES = listOf(Subtitles.TARGET to "Japanese", Subtitles.BOTH to "Japanese + English", Subtitles.HIDDEN to "Hidden")

internal fun nextMode(now: Subtitles): Subtitles = MENU_MODES.map { it.first }.let { m -> m[(m.indexOf(now) + 1) % m.size] }

internal fun nextSong(songs: List<Song>, at: Double): Song? = songs.firstOrNull { at >= it.start - SONG_AHEAD_S && at < it.end - 0.5 }

private const val SONG_AHEAD_S = 10.0



internal class MenuActions(val togglePause: () -> Unit, val togglePrimed: () -> Unit, val nudge: (Double) -> Unit, val reset: () -> Unit, val slow: () -> Unit,
    val mode: (Subtitles) -> Unit, val audio: (Int) -> Unit, val replay: () -> Unit, val report: () -> Unit, val skip: (Song) -> Unit)

@Composable
internal fun PlayerMenu(ctl: SceneController, player: VlcPlayer, timing: Double, act: MenuActions, modifier: Modifier, fix: JimakuFix? = null,
                        onFile: (Pair<String, String>) -> Unit = {}, show: String, onTyping: (Boolean) -> Unit = {}) {
    Column(modifier.width(500.dp).background(Color.Black).pointerInput(Unit) { detectTapGestures { } }.verticalScroll(rememberScrollState())) {
        Row(Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 14.dp), verticalAlignment = Alignment.CenterVertically) {
            Caps(tr("Player"), color = Look.accent, size = 12.sp)
            Spacer(Modifier.weight(1f))
            Line(tr("M opens and closes"), Look.mono)
        }
        val discussion = remember(show, ctl.episode.id) { io.github.pedrubik2000.kumapie.player.EpisodeDiscussion.of(show, ctl.episode.id) }
        io.github.pedrubik2000.kumapie.player.DiscussionButton(discussion, ctl::pause) { label, open ->
            MenuRow(label, null, Modifier.clicks(open)) {}
        }
        MenuRow(tr("Pause after each line"), "P") {
            MenuChip(if (ctl.pauseAtSceneEnd) tr("On") else tr("Off"), ctl.pauseAtSceneEnd, act.togglePause)
        }
        MenuRow(tr("Pause before line"), null) {
            MenuChip(if (ctl.pauseAtSceneStart) tr("On") else tr("Off"), ctl.pauseAtSceneStart, act.togglePrimed)
        }
        MenuRow(tr("Wait only on lines with a new or due word"), null) {
            MenuChip(if (ctl.playThroughKnown) tr("On") else tr("Off"), ctl.playThroughKnown, ctl::togglePlayThroughKnown)
        }
        Column(Modifier.fillMaxWidth().background(block(8)).padding(horizontal = 20.dp, vertical = 12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                Line(tr("Subtitle timing"), Look.body)
                Line(offsetText(timing), Look.mono.copy(color = Look.ink, fontSize = 13.sp))
                Spacer(Modifier.weight(1f))
                if (kotlin.math.abs(timing) >= 0.05) Caps(tr("Reset"), Modifier.clicks(act.reset), color = Look.ink)
                Key("Z"); Key("X")
            }
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                listOf(-1.0 to "−1 s", -0.5 to "−0.5", -0.1 to "−0.1", 0.1 to "+0.1", 0.5 to "+0.5", 1.0 to "+1 s").forEach { (by, t) -> MenuChip(t, false) { act.nudge(by) } }
                Spacer(Modifier.weight(1f))
                Key("⇧Z"); Key("⇧X")
            }
        }
        MenuRow(tr("Speed"), "S") {
            MenuChip("0.75×", ctl.slow) { if (!ctl.slow) act.slow() }
            MenuChip("1×", !ctl.slow) { if (ctl.slow) act.slow() }
        }
        MenuRow(tr("Subtitles"), "V") { MENU_MODES.forEach { (m, t) -> MenuChip(tr(t), ctl.subtitles == m) { act.mode(m) } } }
        fix?.let { SubtitleFileMenu(it, onFile, onTyping) }
        if (player.audioTracks.size > 1) MenuRow(tr("Audio"), null) {
            player.audioTracks.forEach { (id, t) -> MenuChip(t.take(28), player.audioTrack == id) { act.audio(id) } }
        }
        MenuRow(tr("Replay line"), "R", Modifier.clicks(act.replay)) {}
        MenuRow(tr("Report subtitle timing"), null, Modifier.clicks(act.report)) {}
        nextSong(ctl.songs, ctl.position)?.let { s ->
            MenuRow(if (s.ending) tr("Skip ending") else tr("Skip intro"), "I", Modifier.clicks { act.skip(s) }) {
                Line("${clock(s.start)} – ${clock(s.end)}", Look.mono)
            }
        }
        Box(Modifier.fillMaxWidth().height(3.dp).background(Look.accent))
    }
}

@Composable
private fun SubtitleFileMenu(fix: JimakuFix, onFile: (Pair<String, String>) -> Unit, onTyping: (Boolean) -> Unit) {
    val scope = rememberCoroutineScope()
    var open by remember { mutableStateOf(false) }
    var search by remember { mutableStateOf<String?>(null) }
    var note by remember { mutableStateOf<String?>(null) }
    DisposableEffect(search != null) { onTyping(search != null); onDispose { onTyping(false) } }
    MenuRow(tr("Subtitle file"), null, Modifier.clicks { open = !open; if (open && fix.files == null) scope.launch { note = fix.open() } }) {
        Line(fix.current() + if (open) " ▴" else " ▾", Look.mono)
    }
    if (!open) return
    Column(Modifier.fillMaxWidth().heightIn(max = 360.dp).verticalScroll(rememberScrollState()).padding(start = 20.dp)) {
        (note ?: tr("Asking Jimaku…").takeIf { fix.busy })?.let { Line(it, Look.mono, Modifier.padding(horizontal = 20.dp, vertical = 4.dp), maxLines = 2) }
        val q = search
        if (q != null) {
            Row(Modifier.padding(horizontal = 20.dp, vertical = 6.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                BasicTextField(q, { search = it }, Modifier.weight(1f).background(block(10)).padding(horizontal = 10.dp, vertical = 6.dp), singleLine = true,
                    textStyle = Look.body, cursorBrush = SolidColor(Look.accent))
                MenuChip(tr("Search"), true) { scope.launch { note = fix.search(q) } }
                MenuChip(tr("Cancel"), false) { search = null }
            }
            fix.entries?.forEach { e ->
                MenuRow(e.second, null, Modifier.clicks { scope.launch { note = fix.useEntry(e.first); if (note == null) search = null } }) { Line(e.third.take(30), Look.mono) }
            }
            return@Column
        }
        fix.files?.forEachIndexed { i, f ->
            MenuRow("%02d  ".format(i + 1) + JimakuFix.fileName(f.first), null, Modifier.clicks { onFile(f) }) {
                Line(JimakuRelease.format(f.first) + "  " + JimakuFix.fitLabel(fix.fits(f)) + if (f.first == fix.inUse) "  · " + tr("in use") else "", Look.mono)
            }
        }
        MenuRow(tr("Always use this release for %s", fix.show), null) {
            fix.covered()?.let { Line(it, Look.mono) }
            MenuChip(if (fix.always.isNotEmpty()) tr("On") else tr("Off"), fix.always.isNotEmpty()) { fix.setAlways(fix.always.isEmpty()) }
        }
        MenuRow(tr("Search Jimaku…"), null, Modifier.clicks { search = fix.show; scope.launch { note = fix.search(fix.show) } }) {}
    }
}

@Composable
private fun MenuRow(label: String, key: String?, modifier: Modifier = Modifier, content: @Composable RowScope.() -> Unit) {
    Row(modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 12.dp), verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        Line(label, Look.body, Modifier.weight(1f), maxLines = 2)
        content()
        Spacer(Modifier.width(10.dp))
        Box(Modifier.width(28.dp)) { key?.let { Key(it) } }
    }
}

@Composable
private fun MenuChip(text: String, on: Boolean, onClick: () -> Unit) {
    Line(text, Look.body.copy(fontSize = 13.sp, color = if (on) Color.Black else Look.ink),
        Modifier.background(if (on) Look.accent else block(16)).clicks(onClick).padding(horizontal = 10.dp, vertical = 6.dp))
}

@Composable
private fun Key(k: String) = Line(k, Look.mono.copy(color = Look.ink), Modifier.background(block(18)).padding(horizontal = 6.dp, vertical = 3.dp))

internal fun clock(s: Double): String { val t = s.toInt().coerceAtLeast(0); return "%d:%02d".format(t / 60, t % 60) }
