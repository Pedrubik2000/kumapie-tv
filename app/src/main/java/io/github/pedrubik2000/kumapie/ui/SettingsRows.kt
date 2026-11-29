package io.github.pedrubik2000.kumapie.ui

import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.relocation.BringIntoViewRequester
import androidx.compose.foundation.relocation.bringIntoViewRequester
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.focusable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEvent
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.tv.material3.Text
import io.github.pedrubik2000.kumapie.i18n.tr

internal enum class RowHint { GROUPS, STEP, DO, TYPE, OPEN }

internal val LocalToGroups = staticCompositionLocalOf<() -> Unit> { {} }

internal val LocalRowHint = staticCompositionLocalOf<(RowHint) -> Unit> { {} }

private val ROW_SHAPE = RoundedCornerShape(22.dp)
private val DARK = Color(0xFF07090D)

private fun isOk(k: Key) = k == Key.DirectionCenter || k == Key.Enter || k == Key.NumPadEnter

private fun rowKey(e: KeyEvent, onStep: ((Int) -> Unit)?, onOk: (() -> Unit)?, toGroups: () -> Unit): Boolean {
    val k = e.key
    val down = e.type == KeyEventType.KeyDown && e.nativeKeyEvent.repeatCount == 0
    return when {
        isOk(k) && onOk != null -> { if (e.type == KeyEventType.KeyUp) onOk(); true }
        isOk(k) && onStep != null -> { if (down) onStep(1); true }
        (k == Key.DirectionLeft || k == Key.DirectionRight) && onStep != null -> { if (down) onStep(if (k == Key.DirectionLeft) -1 else 1); true }
        k == Key.DirectionLeft -> { if (down) toGroups(); true }
        else -> false
    }
}

@Composable
internal fun SetRow(label: String, line: String, modifier: Modifier = Modifier, hint: RowHint = RowHint.DO, onStep: ((Int) -> Unit)? = null,
                    onOk: (() -> Unit)? = null, control: @Composable (Boolean) -> Unit) {
    var focused by remember { mutableStateOf(false) }
    val toGroups = LocalToGroups.current
    val setHint = LocalRowHint.current
    Row(modifier.fillMaxWidth().heightIn(min = 56.dp)
        .onFocusChanged { focused = it.isFocused; if (it.isFocused) setHint(hint) }
        .onKeyEvent { rowKey(it, onStep, onOk, toGroups) }
        .semantics(mergeDescendants = true) {}
        .focusable()
        .background(if (focused) Color.White else Arcade.slab, ROW_SHAPE)
        .border(1.dp, if (focused) Color.White else Arcade.line, ROW_SHAPE)
        .padding(horizontal = 16.dp, vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) {
            Text(label, color = if (focused) DARK else Color.White, fontSize = 16.sp, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(line, color = if (focused) DARK.copy(alpha = 0.7f) else Colors.dim, fontSize = 13.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
        control(focused)
    }
}

@Composable
internal fun SetPill(text: String, focused: Boolean) =
    Text(text, color = Color.White, fontSize = 14.sp, fontWeight = FontWeight.Bold, maxLines = 1,
        modifier = Modifier.padding(start = 12.dp)
            .background(if (focused) DARK else Color.Transparent, CircleShape)
            .border(1.dp, if (focused) DARK else Color.White.copy(alpha = 0.7f), CircleShape)
            .padding(horizontal = 16.dp, vertical = 6.dp))

@Composable
internal fun SetValue(value: String, focused: Boolean) =
    Text(value, color = if (focused) DARK else Arcade.accent, fontSize = 16.sp, fontWeight = FontWeight.Bold, maxLines = 1, softWrap = false,
        overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(start = 12.dp))

@Composable
internal fun SetSwitch(on: Boolean, focused: Boolean) {
    Box(Modifier.padding(start = 12.dp).size(width = 52.dp, height = 28.dp)
        .background(if (on) Arcade.accent else (if (focused) DARK else Color.White).copy(alpha = 0.25f), CircleShape).padding(3.dp),
        contentAlignment = if (on) Alignment.CenterEnd else Alignment.CenterStart) {
        Box(Modifier.size(22.dp).background(if (on || focused) DARK else Color.White, CircleShape))
    }
}

@Composable
internal fun SetHeading(text: String, modifier: Modifier = Modifier) =
    Text(text.uppercase(), color = Colors.dim, fontSize = 13.sp, letterSpacing = 2.sp, fontWeight = FontWeight.Medium,
        modifier = modifier.padding(start = 4.dp, top = 12.dp))

@Composable
internal fun SetPlain(left: String, right: String) =
    Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 5.dp), horizontalArrangement = Arrangement.SpaceBetween) {
        Text(left, color = Color.White.copy(alpha = 0.9f), fontSize = 15.sp, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
        Text(right, color = Colors.dim, fontSize = 14.sp, maxLines = 1, modifier = Modifier.padding(start = 12.dp))
    }

@Composable
internal fun SetStatus(text: String, modifier: Modifier = Modifier) =
    Row(modifier.padding(horizontal = 16.dp, vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.size(8.dp).background(Colors.due, CircleShape))
        Text(text, color = Color.White.copy(alpha = 0.9f), fontSize = 14.sp, modifier = Modifier.padding(start = 10.dp))
    }

@Composable
internal fun ToggleRow(label: String, line: String, on: Boolean, modifier: Modifier = Modifier, onToggle: () -> Unit) =
    SetRow(label, line, modifier, RowHint.STEP, onStep = { onToggle() }) { SetSwitch(on, it) }

@Composable
internal fun StepperRow(label: String, line: String, value: String, modifier: Modifier = Modifier, onStep: (Int) -> Unit) =
    SetRow(label, line, modifier, RowHint.STEP, onStep) { SetValue("‹  $value  ›", it) }

@Composable
internal fun ActionRow(label: String, line: String, pill: String, modifier: Modifier = Modifier, onOk: () -> Unit) =
    SetRow(label, line, modifier, RowHint.DO, onOk = onOk) { SetPill(pill, it) }

@Composable
internal fun ConfirmRow(label: String, line: String, pill: String, ask: String, yes: String, modifier: Modifier = Modifier, onOk: () -> Unit) {
    var sure by remember { mutableStateOf(false) }
    ActionRow(label, if (sure) ask else line, if (sure) yes else pill, modifier.onFocusChanged { if (!it.hasFocus) sure = false }) {
        if (sure) { sure = false; onOk() } else sure = true
    }
}

private val KEYBOARD_ROOM = 300.dp

@Composable
internal fun TextRow(label: String, line: String, value: String, onValue: (String) -> Unit, action: String, modifier: Modifier = Modifier,
                     placeholder: String = "", onDone: () -> Unit) {
    var open by remember { mutableStateOf(false) }
    var wasOpen by remember { mutableStateOf(false) }
    var held by remember { mutableStateOf(false) }
    val field = remember { FocusRequester() }
    val row = remember { FocusRequester() }
    val above = remember { BringIntoViewRequester() }
    fun done() { onDone(); open = false; held = false }
    if (!open) SetRow(label, line, modifier.focusRequester(row), RowHint.TYPE, onOk = { open = true; wasOpen = true }) { SetPill(tr("Type"), it) }
    else Column(Modifier.bringIntoViewRequester(above).onFocusChanged { if (it.hasFocus) held = true else if (held) { held = false; wasOpen = false; open = false } }) {
        Text(label, color = Color.White, fontSize = 16.sp, fontWeight = FontWeight.Bold, modifier = Modifier.padding(start = 16.dp, bottom = 4.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
            TvTextField(value, onValue, onDone = ::done, modifier = Modifier.weight(1f).focusRequester(field), placeholder = placeholder, autoEdit = true)
            Button(onClick = ::done) { Text(action) }
        }
        Spacer(Modifier.height(KEYBOARD_ROOM))
    }
    LaunchedEffect(open) {
        if (open) { runCatching { field.requestFocus() }; kotlinx.coroutines.delay(100); runCatching { above.bringIntoView() } } else if (wasOpen) { wasOpen = false; runCatching { row.requestFocus() } }
    }
}

@Composable
internal fun SetNote(text: String) =
    Text(text, color = Colors.dim, fontSize = 13.sp, modifier = Modifier.padding(horizontal = 16.dp))
