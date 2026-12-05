package io.github.pedrubik2000.kumapie.ui

import android.view.KeyEvent
import androidx.compose.foundation.background
import androidx.compose.foundation.focusGroup
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.tv.material3.ButtonDefaults
import androidx.tv.material3.Text
import io.github.pedrubik2000.kumapie.data.Episode
import io.github.pedrubik2000.kumapie.data.Show
import io.github.pedrubik2000.kumapie.data.shortTitle
import io.github.pedrubik2000.kumapie.data.shown
import io.github.pedrubik2000.kumapie.i18n.tr
import kotlinx.coroutines.delay

internal class ContinueMenu(val show: Show, val episode: Episode, val index: Int)

internal class Removed(val show: Show, val episode: Episode, val index: Int)

private val MENU_ROW_WIDTH = 760.dp
private const val REMOVED_TOAST_MS = 5_000L

private fun Modifier.edgeLine(): Modifier = drawBehind { drawRect(Colors.accent, size = Size(size.width, 1.dp.toPx())) }

@Composable
private fun menuRowColors() = ButtonDefaults.colors(containerColor = block(6), contentColor = Colors.text,
    focusedContainerColor = Arcade.accent, focusedContentColor = Color.Black, pressedContainerColor = Arcade.accent, pressedContentColor = Color.Black)

@Composable
private fun MenuRow(label: String, modifier: Modifier = Modifier, onClick: () -> Unit) =
    Button(onClick = onClick, modifier = modifier.width(MENU_ROW_WIDTH), scale = ButtonDefaults.scale(focusedScale = 1f), colors = menuRowColors(),
        padding = androidx.compose.foundation.layout.PaddingValues(horizontal = 16.dp, vertical = 14.dp)) {
        Text(label, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.fillMaxWidth())
    }

@OptIn(androidx.compose.ui.ExperimentalComposeUiApi::class)
@Composable
internal fun ContinueMenuView(m: ContinueMenu, onRemove: () -> Unit, onOpen: () -> Unit, onCancel: () -> Unit, onPicture: () -> Unit = {}) {
    val first = remember { FocusRequester() }
    LaunchedEffect(Unit) { runCatching { first.requestFocus() } }
    Box(Modifier.fillMaxSize().background(Color.Black.copy(alpha = 0.8f)).swallowHeldOk().onPreviewKeyEvent { e ->
        if (e.nativeKeyEvent.keyCode != KeyEvent.KEYCODE_BACK) false
        else { if (e.type == KeyEventType.KeyUp) onCancel(); true }
    }) {
        Column(Modifier.align(Alignment.BottomStart).fillMaxWidth().background(Arcade.band).edgeLine().padding(start = RAIL, end = 32.dp, top = 28.dp, bottom = 40.dp)
            .focusProperties { exit = { FocusRequester.Cancel } }.focusGroup(), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            val name = shortTitle(m.show.shown)
            Text(name + " · " + m.episode.title, color = Colors.text, fontFamily = lookFace(name), fontWeight = FontWeight.Bold, fontSize = 24.sp,
                maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(bottom = 14.dp))
            MenuRow(tr("Remove from Continue watching"), Modifier.focusRequester(first), onRemove)
            MenuRow(tr("Open title page"), onClick = onOpen)
            MenuRow(tr("Change picture"), onClick = onPicture)
            MenuRow(tr("Cancel"), onClick = onCancel)
        }
    }
}

@Composable
internal fun BoxScope.RemovedToast(r: Removed, onExpire: () -> Unit) {
    LaunchedEffect(r) { delay(REMOVED_TOAST_MS); onExpire() }
    Row(Modifier.align(Alignment.BottomStart).fillMaxWidth().background(Arcade.band).edgeLine().padding(start = RAIL, end = 32.dp, top = 18.dp, bottom = 22.dp),
        horizontalArrangement = Arrangement.spacedBy(14.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(tr("%s removed from Continue watching", shortTitle(r.show.shown)), color = Colors.text, fontSize = 16.sp, maxLines = 1, overflow = TextOverflow.Ellipsis,
            modifier = Modifier.width(420.dp))
        KeyCap("OK")
        Text(tr("Undo"), color = Colors.dim, fontSize = 16.sp)
    }
}

internal fun undoKey(e: androidx.compose.ui.input.key.KeyEvent): Boolean =
    e.nativeKeyEvent.keyCode == KeyEvent.KEYCODE_DPAD_CENTER || e.nativeKeyEvent.keyCode == KeyEvent.KEYCODE_ENTER

private fun KeyEvent.isEnter() = keyCode == KeyEvent.KEYCODE_DPAD_CENTER || keyCode == KeyEvent.KEYCODE_ENTER || keyCode == KeyEvent.KEYCODE_NUMPAD_ENTER

@OptIn(androidx.compose.ui.ExperimentalComposeUiApi::class)
@Composable
internal fun Modifier.swallowHeldOk(): Modifier {
    val fresh = remember { BooleanArray(1) }
    return onPreviewKeyEvent { e ->
        val k = e.nativeKeyEvent
        if (!k.isEnter()) false
        else {
            if (e.type == KeyEventType.KeyDown && k.repeatCount == 0) fresh[0] = true
            !fresh[0]
        }
    }
}

internal class OpenOnRelease(private val open: () -> Unit) {
    private var armed = false
    fun arm() { armed = true }

    @OptIn(androidx.compose.ui.ExperimentalComposeUiApi::class)
    val key: Modifier = Modifier.onPreviewKeyEvent { e ->
        val k = e.nativeKeyEvent
        if (k.isEnter()) {
            if (e.type == KeyEventType.KeyDown && k.repeatCount == 0) armed = false
            else if (e.type == KeyEventType.KeyUp && armed) { armed = false; open() }
        }
        false
    }
}

@Composable
internal fun rememberOpenOnRelease(open: () -> Unit): OpenOnRelease {
    val latest = androidx.compose.runtime.rememberUpdatedState(open)
    return remember { OpenOnRelease { latest.value() } }
}
