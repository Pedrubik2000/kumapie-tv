package io.github.pedrubik2000.kumapie.mobile.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import io.github.pedrubik2000.kumapie.i18n.tr
import io.github.pedrubik2000.kumapie.player.SceneController
import io.github.pedrubik2000.kumapie.ui.Colors
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.geometry.Offset
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.coroutineScope
import io.github.pedrubik2000.kumapie.player.WordPicker

@Composable
internal fun VideoGestures(ctl: SceneController, picker: WordPicker, wide: Boolean, videoTap: () -> Unit, flash: (String) -> Unit) {
    val lifecycle = androidx.lifecycle.compose.LocalLifecycleOwner.current.lifecycle
    val tap by rememberUpdatedState(videoTap)
    val replay = { picker.close(); ctl.replayLine(); flash(tr("↺ line")) }
    Box(Modifier.fillMaxSize()
        .pointerInput(wide) {
            if (!wide) detectTapGestures(onTap = { tap() }, onDoubleTap = { replay() })
            else coroutineScope {
                var pending: Job? = null
                var last = 0L
                var point = Offset.Zero
                detectTapGestures { p ->
                    val now = android.os.SystemClock.uptimeMillis()
                    if (now - last in viewConfiguration.doubleTapMinTimeMillis..viewConfiguration.doubleTapTimeoutMillis &&
                        (p - point).getDistance() <= 64.dp.toPx()) {
                        pending?.cancel()
                        last = 0L
                        replay()
                    } else {
                        point = p
                        last = now
                        pending?.cancel()
                        if (ctl.playing || picker.isOpen) tap()
                        else {
                            val pausedAt = ctl.position
                            pending = launch {
                                delay(viewConfiguration.doubleTapTimeoutMillis)
                                if (lifecycle.currentState.isAtLeast(androidx.lifecycle.Lifecycle.State.RESUMED) &&
                                    !ctl.playing && !picker.isOpen && ctl.position == pausedAt) tap()
                            }
                        }
                    }
                }
            }
        }
        .pointerInput(Unit) {
            var d = 0f
            val end = {
                val min = 60.dp.toPx()
                if (d < -min) { picker.close(); ctl.nextScene() }
                if (d > min) { picker.close(); ctl.previousScene() }
            }
            detectHorizontalDragGestures(onDragStart = { d = 0f }, onDragEnd = end) { _, amount -> d += amount }
        },
)
}

private val OverVideo = Modifier.background(Color(0xB3000000))

@Composable
internal fun BoxScope.CompactTransport(ctl: SceneController, seekStep: Int) {
    Row(Modifier.align(Alignment.Center), verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(40.dp)) {
        val (back, forward) = when (seekStep) {
            5 -> Icons.Default.Replay5 to Icons.Default.Forward5
            30 -> Icons.Default.Replay30 to Icons.Default.Forward30
            else -> Icons.Default.Replay10 to Icons.Default.Forward10
        }
        IconButton(onClick = { ctl.step(false) }, Modifier.size(64.dp).then(OverVideo)) {
            Icon(back, tr("Back %d s").format(seekStep), tint = Colors.text, modifier = Modifier.size(32.dp))
        }
        Box(Modifier.size(80.dp).then(if (ctl.playing) Modifier else OverVideo), contentAlignment = Alignment.Center) {
            if (!ctl.playing) Icon(Icons.Default.PlayArrow, null, tint = Colors.text, modifier = Modifier.size(48.dp))
        }
        IconButton(onClick = { ctl.step(true) }, Modifier.size(64.dp).then(OverVideo)) {
            Icon(forward, tr("Forward %d s").format(seekStep), tint = Colors.text, modifier = Modifier.size(32.dp))
        }
    }
}
