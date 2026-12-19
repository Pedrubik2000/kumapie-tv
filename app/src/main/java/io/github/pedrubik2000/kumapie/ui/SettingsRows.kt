package io.github.pedrubik2000.kumapie.ui

import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.relocation.BringIntoViewRequester
import androidx.compose.foundation.relocation.bringIntoViewRequester
import androidx.compose.foundation.background
import androidx.compose.foundation.focusable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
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
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.em
import androidx.compose.foundation.layout.width
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEvent
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.text
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.tv.material3.Text
import io.github.pedrubik2000.kumapie.i18n.tr

internal enum class RowHint { GROUPS, STEP, DO, TYPE, OPEN }

internal val LocalToGroups = staticCompositionLocalOf<() -> Unit> { {} }

internal val LocalRowHint = staticCompositionLocalOf<(RowHint) -> Unit> { {} }

private val BLACK_BLOCK = Color.Black.copy(alpha = 0.16f)
private val BLACK_LINE = Color.Black.copy(alpha = 0.6f)
private val BAR = 5.dp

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

private fun Modifier.leftBar(on: Boolean): Modifier = if (!on) this else drawBehind { drawRect(Colors.accent, size = Size(BAR.toPx(), size.height)) }

@Composable
internal fun SetRow(label: String, line: String, modifier: Modifier = Modifier, hint: RowHint = RowHint.DO, onStep: ((Int) -> Unit)? = null,
                    onOk: (() -> Unit)? = null, keepBlock: Boolean = false, control: @Composable (Boolean) -> Unit) {
    var focused by remember { mutableStateOf(false) }
    val toGroups = LocalToGroups.current
    val setHint = LocalRowHint.current
    val fill = focused && !keepBlock
    Row(modifier.fillMaxWidth().heightIn(min = 56.dp)
        .onFocusChanged { focused = it.isFocused; if (it.isFocused) setHint(hint) }
        .onKeyEvent { rowKey(it, onStep, onOk, toGroups) }
        .semantics(mergeDescendants = true) {}
        .focusable()
        .background(if (fill) Arcade.accent else block(6))
        .leftBar(focused && keepBlock)
        .padding(horizontal = 16.dp, vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) {
            Text(label, color = if (fill) Color.Black else Colors.text, fontSize = 16.sp, fontWeight = FontWeight.SemiBold, fontFamily = LookFonts.ui,
                maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(line, color = if (fill) BLACK_LINE else Colors.dim, fontSize = 13.sp, fontFamily = LookFonts.ui, maxLines = 2, overflow = TextOverflow.Ellipsis)
        }
        control(fill)
    }
}

@Composable
internal fun SetPill(text: String, focused: Boolean) =
    Box(Modifier.padding(start = 12.dp).clearAndSetSemantics { this.text = AnnotatedString(text) }.background(if (focused) BLACK_BLOCK else block(14)).padding(horizontal = 14.dp, vertical = 7.dp)) {
        Text(text.uppercase(), color = if (focused) Color.Black else Colors.text, fontSize = 12.sp, style = Arcade.caps, maxLines = 1)
    }

@Composable
internal fun SetValue(value: String, focused: Boolean) =
    Text(value, color = if (focused) Color.Black else Colors.text, fontSize = 15.sp, fontWeight = FontWeight.SemiBold, fontFamily = LookFonts.ui, maxLines = 1, softWrap = false,
        overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(start = 12.dp))

@Composable
internal fun SetSwitch(on: Boolean, focused: Boolean) {
    val track = when { focused -> if (on) Color.Black else BLACK_BLOCK; on -> Colors.text; else -> block(16) }
    val knob = when { focused -> if (on) Colors.text else Color.Black.copy(alpha = 0.5f); on -> Color.Black; else -> Colors.dim }
    Row(Modifier.padding(start = 12.dp), verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.size(width = 40.dp, height = 22.dp).background(track).padding(3.dp), contentAlignment = if (on) Alignment.CenterEnd else Alignment.CenterStart) {
            Box(Modifier.size(16.dp).background(knob))
        }
        Text(if (on) tr("On") else tr("Off"), color = if (focused) Color.Black else Colors.dim, fontSize = 12.sp, fontFamily = LookFonts.mono, maxLines = 1, softWrap = false,
            modifier = Modifier.width(44.dp).padding(start = 8.dp).clearAndSetSemantics {})
    }
}

@Composable
internal fun SetHeading(text: String, modifier: Modifier = Modifier) =
    Text(text.uppercase(), color = Colors.dim, fontSize = 12.sp, letterSpacing = 0.14.em, fontFamily = LookFonts.caps,
        modifier = modifier.padding(start = 16.dp, top = 14.dp, bottom = 2.dp))

@Composable
internal fun SetPart(text: String) =
    Text(text.uppercase(), color = Colors.accent, fontSize = 12.sp, letterSpacing = 0.14.em, fontFamily = LookFonts.caps,
        modifier = Modifier.padding(top = 18.dp, bottom = 2.dp))

@Composable
internal fun SetPlain(left: String, right: String) =
    Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 5.dp), horizontalArrangement = Arrangement.SpaceBetween) {
        Text(left, color = Colors.text, fontSize = 15.sp, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
        Text(right, color = Colors.dim, fontSize = 14.sp, maxLines = 1, modifier = Modifier.padding(start = 12.dp))
    }

@Composable
internal fun SetStatus(text: String, modifier: Modifier = Modifier) =
    Text(text, color = Colors.dim, fontSize = 13.sp, fontFamily = LookFonts.mono, modifier = modifier.padding(horizontal = 16.dp, vertical = 4.dp))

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
        Text(label, color = Colors.text, fontSize = 16.sp, fontWeight = FontWeight.SemiBold, modifier = Modifier.padding(start = 16.dp, bottom = 4.dp))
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
