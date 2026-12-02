package io.github.pedrubik2000.kumapie.mobile.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.selection.toggleable
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.material3.SheetState
import androidx.compose.material3.Text
import androidx.compose.material3.TextField
import androidx.compose.material3.TextFieldDefaults
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.pedrubik2000.kumapie.i18n.tr
import io.github.pedrubik2000.kumapie.player.SceneController
import io.github.pedrubik2000.kumapie.ui.Colors
import io.github.pedrubik2000.kumapie.ui.LookFonts
import io.github.pedrubik2000.kumapie.ui.block

/** The player's look pieces (DESIGN.md): black band under one accent line for every sheet, square switch, block field. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun LookSheet(onDismiss: () -> Unit, sheetState: SheetState = rememberModalBottomSheetState(), content: @Composable androidx.compose.foundation.layout.ColumnScope.() -> Unit) =
    ModalBottomSheet(onDismissRequest = onDismiss, sheetState = sheetState, properties = DarkSheet, shape = RectangleShape, containerColor = Color.Black,
        sheetMaxWidth = androidx.compose.ui.unit.Dp.Unspecified, // full width in landscape too (Material caps it at 640 dp)
        dragHandle = {
            Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
                Box(Modifier.fillMaxWidth().height(1.dp).background(Colors.accent))
                Box(Modifier.padding(vertical = 10.dp).width(36.dp).height(3.dp).background(block(30)))
            }
        }, content = content)

@Composable
internal fun LookSwitch(on: Boolean, onChange: ((Boolean) -> Unit)?) =
    Row(Modifier.minimumInteractiveComponentSize().let { if (onChange == null) it else it.toggleable(on, role = Role.Switch, onValueChange = onChange) }, verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(if (on) "ON" else "OFF", color = Colors.dim, fontFamily = LookFonts.mono, fontSize = 10.sp)
        Box(Modifier.width(40.dp).height(22.dp).background(if (on) Colors.text else block(16)).padding(3.dp)) {
            Box(Modifier.align(if (on) Alignment.CenterEnd else Alignment.CenterStart).size(16.dp).background(if (on) Color.Black else Colors.dim))
        }
    }

/** A text field as a block: caps label, 8 % (14 % focused), accent caret and label, no line under it. */
@Composable
internal fun LookField(value: String, onChange: (String) -> Unit, label: String, modifier: Modifier = Modifier, singleLine: Boolean = false) =
    TextField(value, onChange, modifier, singleLine = singleLine, shape = RectangleShape,
        label = { Text(label.uppercase(), fontFamily = LookFonts.mono, fontSize = 11.sp, letterSpacing = 1.5.sp) },
        colors = TextFieldDefaults.colors(focusedContainerColor = block(14), unfocusedContainerColor = block(8),
            focusedIndicatorColor = Color.Transparent, unfocusedIndicatorColor = Color.Transparent, disabledIndicatorColor = Color.Transparent,
            cursorColor = Colors.accent, focusedLabelColor = Colors.accent, unfocusedLabelColor = Colors.dim))

/** Back, show and episode in caps, the modes and Line n / N (mono; tap = the list), its level, and the menu. */
@Composable
internal fun TopBar(ctl: SceneController, onBack: () -> Unit, onOptions: () -> Unit, onScenes: () -> Unit) {
    val scene = ctl.scene
    Row(
        Modifier.fillMaxWidth()
            .background(Brush.verticalGradient(listOf(Color(0xF0000000), Color(0x99000000), Color.Transparent)))
            .padding(horizontal = 8.dp, vertical = 6.dp).padding(bottom = 20.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Filled.ArrowBack, tr("Back"), tint = Colors.text) }
        Text(ctl.episode.title.let { if (it.startsWith(ctl.episode.show, ignoreCase = true)) it else "${ctl.episode.show} · $it" }.uppercase(),
            color = Colors.text, fontFamily = LookFonts.mono, fontWeight = FontWeight.Bold, fontSize = 13.sp, letterSpacing = 1.5.sp,
            maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
        val modes = listOfNotNull(
            if (ctl.pauseAtSceneStart) tr("primed") else null, if (ctl.pauseAtSceneEnd) null else tr("plays on"),
            if (ctl.slow) "0.75x" else null)
        if (modes.isNotEmpty()) Text(modes.joinToString(" · "), color = Colors.dim, fontFamily = LookFonts.mono, fontSize = 12.sp,
            modifier = Modifier.padding(horizontal = 8.dp))
        // One scene alone (feed): its place in the episode. Tap: the list of scenes, to jump to one.
        Text(if (ctl.scenes.size == 1) tr("line %d", scene.index + 1) else tr("Line %1\$d / %2\$d", scene.index + 1, ctl.scenes.size),
            color = Colors.text, fontFamily = LookFonts.mono, fontWeight = FontWeight.Bold, fontSize = 13.sp, modifier = if (ctl.scenes.size > 1)
                Modifier.clickable(onClick = onScenes).padding(horizontal = 6.dp, vertical = 8.dp) else Modifier)
        LevelBadge(ctl.levelOf(scene), Modifier.padding(start = 10.dp))
        IconButton(onClick = onOptions) { Icon(Icons.Default.MoreVert, tr("Options"), tint = Colors.text) }
    }
}

/** Position, the episode's timeline (a thin accent line on a light track, small light thumb), its length. Dragging shows where it will land. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun Timeline(position: Double, total: Double, onSeek: (Double) -> Unit, modifier: Modifier) {
    var drag by remember { mutableStateOf<Float?>(null) }
    val at = drag?.let { it * total } ?: position
    Row(modifier.fillMaxWidth().padding(horizontal = 24.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(clock(at), color = Colors.text, fontFamily = LookFonts.mono, fontSize = 12.sp)
        val colors = androidx.compose.material3.SliderDefaults.colors(thumbColor = Colors.text, activeTrackColor = Colors.accent,
            inactiveTrackColor = Colors.text.copy(alpha = 0.25f))
        androidx.compose.material3.Slider(
            value = drag ?: (position / total).toFloat().coerceIn(0f, 1f),
            onValueChange = { drag = it },
            onValueChangeFinished = { drag?.let { onSeek(it * total) }; drag = null },
            colors = colors,
            thumb = { Box(Modifier.size(width = 8.dp, height = 18.dp).background(Colors.text)) },
            track = { androidx.compose.material3.SliderDefaults.Track(it, Modifier.height(3.dp), colors = colors,
                drawStopIndicator = null, thumbTrackGapSize = 0.dp) },
            modifier = Modifier.weight(1f).height(36.dp).padding(horizontal = 16.dp),
        )
        Text(clock(total), color = Colors.text, fontFamily = LookFonts.mono, fontSize = 12.sp)
    }
}

private fun clock(seconds: Double) = seconds.toInt().let { s ->
    if (s >= 3600) "%d:%02d:%02d".format(s / 3600, s / 60 % 60, s % 60) else "%d:%02d".format(s / 60, s % 60)
}

/** i+0 green, i+1 yellow, i+2 and more red: a square tag, black mono text. */
@Composable
internal fun LevelBadge(level: Int?, modifier: Modifier = Modifier) {
    val (text, color) = when {
        level == null -> "♪" to Colors.dim
        level == 0 -> "i+0" to Colors.levelZero
        level == 1 -> "i+1" to Colors.levelOne
        else -> "i+$level" to Colors.unknown
    }
    Text(text, color = Color.Black, fontFamily = LookFonts.mono, fontWeight = FontWeight.Bold, fontSize = 13.sp,
        modifier = modifier.background(color).padding(horizontal = 8.dp, vertical = 2.dp))
}

/** Every scene: number, start time, first line, level, a check when seen; the one playing on a lighter block. Tap = play it. */
@Composable
internal fun SceneList(ctl: SceneController, onPick: (Int) -> Unit) {
    val list = rememberLazyListState(initialFirstVisibleItemIndex = (ctl.index - 3).coerceAtLeast(0))
    Column(Modifier.navigationBarsPadding()) {
        CapsLabel(tr("Line %1\$d / %2\$d", ctl.index + 1, ctl.scenes.size), Modifier.padding(start = 18.dp, bottom = 8.dp), Colors.dim)
        LazyColumn(state = list, modifier = Modifier.fillMaxWidth()) {
            items(ctl.scenes.size) { i ->
                val sc = ctl.scenes[i]
                val start = sc.start.toInt()
                Row(Modifier.fillMaxWidth().background(if (i == ctl.index) block(14) else if (i % 2 == 0) block(6) else Color.Transparent)
                    .clickable { onPick(i) }.padding(end = 14.dp), verticalAlignment = Alignment.CenterVertically) {
                    Box(Modifier.width(3.dp).height(42.dp).background(if (i == ctl.index) Colors.accent else Color.Transparent))
                    Text("${i + 1}", color = Colors.accent, fontFamily = LookFonts.mono, fontWeight = FontWeight.Bold, fontSize = 13.sp, modifier = Modifier.width(48.dp).padding(start = 12.dp))
                    Text("%d:%02d".format(start / 60, start % 60), color = Colors.dim, fontFamily = LookFonts.mono, fontSize = 12.sp, modifier = Modifier.width(52.dp))
                    Text(sc.cues.firstOrNull()?.text ?: "", color = Colors.text, fontSize = 15.sp, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
                    if (sc.seen) Icon(Icons.Default.Check, tr("Seen"), tint = Colors.text, modifier = Modifier.padding(horizontal = 8.dp).size(16.dp))
                    LevelBadge(ctl.levelOf(sc))
                }
            }
        }
    }
}

/** A novel's lines read so far, newest at the bottom (like the game's backlog); a tap goes back to that line. */
@Composable
internal fun Backlog(ctl: SceneController, onPick: (Int) -> Unit) {
    val list = rememberLazyListState(initialFirstVisibleItemIndex = ctl.index)
    LazyColumn(state = list, modifier = Modifier.fillMaxWidth().navigationBarsPadding()) {
        items(ctl.index + 1) { i ->
            val sc = ctl.scenes[i]
            Column(Modifier.fillMaxWidth().background(if (i == ctl.index) block(14) else if (i % 2 == 0) block(6) else Color.Transparent)
                .clickable { onPick(i) }.padding(horizontal = 20.dp, vertical = 8.dp)) {
                Text(sc.cues.joinToString("") { it.text }, color = Colors.text, fontSize = 17.sp)
                sc.english.firstOrNull()?.let { Text(sc.english.joinToString(" ") { e -> e.text }, color = Colors.dim, fontSize = 13.sp) }
            }
        }
    }
}
