package io.github.pedrubik2000.kumapie.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.focusable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEvent
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.text
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import androidx.tv.material3.Text

internal val BALANCED = androidx.compose.ui.text.TextStyle(lineBreak = androidx.compose.ui.text.style.LineBreak.Heading)

@Composable
internal fun LookCaption(caption: String, modifier: Modifier = Modifier, right: String? = null) =
    Row(modifier.fillMaxWidth().padding(end = 32.dp, top = PAGE_TOP), verticalAlignment = Alignment.CenterVertically) {
        Text(caption.uppercase(), color = Arcade.accent, fontFamily = LookFonts.mono, fontWeight = FontWeight.Bold, fontSize = 14.sp, letterSpacing = 0.2.em,
            maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
        right?.let { Text(it, color = Colors.dim, fontFamily = LookFonts.mono, fontSize = 13.sp, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.widthIn(max = 520.dp)) }
    }

@Composable
internal fun Caps(text: String, modifier: Modifier = Modifier, color: Color = Color.Unspecified, fontSize: TextUnit = TextUnit.Unspecified, mono: Boolean = false) =
    Text(text.uppercase(), color = color, fontSize = fontSize, maxLines = 1, overflow = TextOverflow.Ellipsis,
        style = if (mono) CAPS_MONO else Arcade.label, modifier = modifier.clearAndSetSemantics { this.text = AnnotatedString(text) })

private val CAPS_MONO = androidx.compose.ui.text.TextStyle(fontFamily = LookFonts.mono, fontWeight = FontWeight.Medium, letterSpacing = 0.2.em)

@Composable
internal fun LookEmpty(icon: ImageVector?, title: String, line: String? = null, button: String? = null, onButton: () -> Unit = {}, buttonModifier: Modifier = Modifier,
                       modifier: Modifier = Modifier) =
    Box(modifier.fillMaxSize(), contentAlignment = Alignment.CenterStart) {
        Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
            icon?.let { Box(Modifier.size(64.dp).background(block(8)), contentAlignment = Alignment.Center) { androidx.tv.material3.Icon(it, null, Modifier.size(28.dp), tint = Colors.dim) } }
            Text(title, color = Colors.text, fontSize = 26.sp, fontWeight = FontWeight.SemiBold, fontFamily = LookFonts.ui)
            line?.let { Text(it, color = Colors.dim, fontSize = 15.sp, fontFamily = LookFonts.ui) }
            if (button != null) Button(onClick = onButton, modifier = Modifier.padding(top = 4.dp).then(buttonModifier)) { Caps(button) }
        }
    }

private fun filterKey(e: KeyEvent, onOpen: (() -> Unit)?, onStep: (Int) -> Unit): Boolean {
    val ok = e.key == Key.DirectionCenter || e.key == Key.Enter || e.key == Key.NumPadEnter
    if (onOpen != null) {
        if (!ok) return false
        if (e.type == KeyEventType.KeyUp) onOpen()
        return true
    }
    val by = when (e.key) { Key.DirectionLeft -> -1; Key.DirectionRight -> 1; else -> return false }
    if (e.type == KeyEventType.KeyDown && e.nativeKeyEvent.repeatCount == 0) onStep(by)
    return true
}

@Composable
internal fun FilterRow(label: String, value: String, modifier: Modifier, onStep: (Int) -> Unit, onOpen: (() -> Unit)? = null) {
    var focused by remember { mutableStateOf(false) }
    val ink = if (focused) Color.Black else Colors.text
    Row(modifier.hint(if (onOpen == null) HintKind.VALUE else HintKind.ROW)
        .onFocusChanged { focused = it.isFocused }
        .onKeyEvent { filterKey(it, onOpen, onStep) }
        .semantics(mergeDescendants = true) {}
        .focusable()
        .fillMaxWidth().heightIn(min = 40.dp)
        .background(if (focused) Arcade.accent else Color.Transparent)
        .padding(horizontal = 12.dp, vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(label, color = if (focused) Color.Black else Colors.dim, fontSize = 15.sp, fontFamily = LookFonts.ui, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.widthIn(max = 104.dp))
        Text(if (onOpen != null) "$value  ›" else "‹  $value  ›", color = ink, fontSize = 15.sp, lineHeight = 19.sp, fontWeight = FontWeight.SemiBold, fontFamily = LookFonts.ui,
            textAlign = TextAlign.End, modifier = Modifier.weight(1f).padding(start = 8.dp))
    }
}
