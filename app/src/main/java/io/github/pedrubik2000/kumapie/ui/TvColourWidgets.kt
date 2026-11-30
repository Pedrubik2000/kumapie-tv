package io.github.pedrubik2000.kumapie.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.relocation.BringIntoViewRequester
import androidx.compose.foundation.relocation.bringIntoViewRequester
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.ExpandLess
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.drawOutline
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import androidx.tv.material3.Icon
import androidx.tv.material3.Text
import io.github.pedrubik2000.kumapie.i18n.tr

private val BAR = 5.dp

private fun Modifier.bottomBar(): Modifier = drawBehind { drawRect(Color.Black, Offset(0f, size.height - 3.dp.toPx()), Size(size.width, 3.dp.toPx())) }
private val BLACK_BLOCK = Color.Black.copy(alpha = 0.16f)
private val INK_LINE = Color.Black.copy(alpha = 0.6f)

@Composable
internal fun Modifier.tvFocus(onFocus: (Boolean) -> Unit): Modifier {
    var focused by remember { mutableStateOf(false) }
    val requester = remember { BringIntoViewRequester() }
    LaunchedEffect(focused) { if (focused) requester.bringIntoView() }
    return onFocusChanged { focused = it.isFocused; onFocus(it.isFocused) }.bringIntoViewRequester(requester)
}

@Composable
internal fun Modifier.tvRing(shape: Shape, source: MutableInteractionSource): Modifier {
    var focused by remember { mutableStateOf(false) }
    return tvFocus { focused = it }.drawWithContent {
        drawContent()
        if (focused) drawOutline(shape.createOutline(size, layoutDirection, this), Colors.accent, style = Stroke(3.dp.toPx()))
    }
}

@Composable
internal fun TvCaption(text: String, modifier: Modifier = Modifier) =
    Text(text.uppercase(), color = Colors.dim, fontSize = 13.sp, fontWeight = FontWeight.Medium, fontFamily = LookFonts.ui, letterSpacing = 0.2.em, modifier = modifier)

@Composable
internal fun TvCheck(checked: Boolean, description: String, enabled: Boolean = true, modifier: Modifier = Modifier, onAccent: Boolean = false, onChange: (Boolean) -> Unit) {
    val source = remember { MutableInteractionSource() }
    var focused by remember { mutableStateOf(false) }
    val fill = when {
        focused -> if (onAccent) Color.Black else Arcade.accent
        checked -> Colors.text.copy(alpha = if (enabled) 1f else 0.6f)
        else -> block(16)
    }
    Box(modifier.size(24.dp).hint(HintKind.TICK).tvFocus { focused = it }.semantics { contentDescription = description }
        .toggleable(value = checked, interactionSource = source, indication = null, enabled = enabled, role = Role.Checkbox, onValueChange = onChange)
        .background(fill).then(if (focused && !onAccent) Modifier.bottomBar() else Modifier), contentAlignment = Alignment.Center) {
        if (checked) Icon(Icons.Filled.Check, null, tint = if (focused && onAccent) Colors.text else Color.Black, modifier = Modifier.size(16.dp))
    }
}

@Composable
internal fun TvSwitch(on: Boolean, description: String, modifier: Modifier = Modifier, onAccent: Boolean = false, onChange: (Boolean) -> Unit) {
    val source = remember { MutableInteractionSource() }
    var focused by remember { mutableStateOf(false) }
    val track = when {
        focused && onAccent -> if (on) Color.Black else BLACK_BLOCK
        focused -> Arcade.accent
        on -> Colors.text
        else -> block(16)
    }
    val knob = when {
        focused && onAccent -> if (on) Colors.text else Color.Black.copy(alpha = 0.5f)
        focused -> Color.Black
        on -> Color.Black
        else -> Colors.dim
    }
    Row(modifier.hint(HintKind.CHECK).tvFocus { focused = it }.semantics { contentDescription = description }
        .toggleable(value = on, interactionSource = source, indication = null, role = Role.Switch, onValueChange = onChange),
        verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.size(width = 40.dp, height = 22.dp).background(track).then(if (focused && !onAccent) Modifier.bottomBar() else Modifier).padding(3.dp), contentAlignment = if (on) Alignment.CenterEnd else Alignment.CenterStart) {
            Box(Modifier.size(16.dp).background(knob))
        }
        Text(if (on) tr("On") else tr("Off"), color = if (focused && onAccent) Color.Black else Colors.dim, fontSize = 12.sp, fontFamily = LookFonts.mono, maxLines = 1, softWrap = false,
            modifier = Modifier.width(44.dp).padding(start = 8.dp).clearAndSetSemantics {})
    }
}

@Composable
internal fun TvChip(label: String, selected: Boolean, modifier: Modifier = Modifier, onClick: () -> Unit) {
    val source = remember { MutableInteractionSource() }
    var focused by remember { mutableStateOf(false) }
    val ink = if (selected || focused) Color.Black else Colors.text
    Row(modifier.hint(HintKind.CHOOSE).tvFocus { focused = it }
        .background(if (focused) Arcade.accent else if (selected) Colors.text else block(10))
        .then(if (focused) Modifier.bottomBar() else Modifier)
        .selectable(selected, interactionSource = source, indication = null, role = Role.Button, onClick = onClick).padding(horizontal = 14.dp, vertical = 7.dp),
        verticalAlignment = Alignment.CenterVertically) {
        if (focused && selected) Text("✓ ", color = ink, fontSize = 14.sp, maxLines = 1, modifier = Modifier.clearAndSetSemantics {})
        Text(label, color = ink, fontSize = 14.sp, fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal, maxLines = 1)
    }
}

@Composable
internal fun TvRadioCard(selected: Boolean, title: String, subtitle: String, modifier: Modifier = Modifier, onSelect: () -> Unit) {
    val source = remember { MutableInteractionSource() }
    var focused by remember { mutableStateOf(false) }
    val ink = if (focused) Color.Black else Colors.text
    Row(modifier.fillMaxWidth().hint(HintKind.CHOOSE).tvFocus { focused = it }
        .background(if (focused) Arcade.accent else block(if (selected) 14 else 6))
        .then(if (selected && !focused) Modifier.drawBehind { drawRect(Colors.accent, size = Size(BAR.toPx(), size.height)) } else Modifier)
        .selectable(selected, interactionSource = source, indication = null, role = Role.RadioButton, onClick = onSelect).padding(horizontal = 16.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        Box(Modifier.size(18.dp).background(if (selected) ink else if (focused) INK_LINE else block(16), CircleShape), contentAlignment = Alignment.Center) {
            if (selected) Box(Modifier.size(8.dp).background(if (focused) Arcade.accent else Color.Black, CircleShape))
        }
        Column {
            Text(title, color = ink, fontSize = 16.sp, fontWeight = FontWeight.SemiBold, fontFamily = LookFonts.ui)
            Text(subtitle, color = if (focused) INK_LINE else Colors.dim, fontSize = 14.sp, lineHeight = 18.sp, fontFamily = LookFonts.ui)
        }
    }
}

@Composable
internal fun TvSourceRow(title: String, subtitle: String, checked: Boolean, expanded: Boolean, count: String? = null,
                         dimCount: Boolean = false, canTick: Boolean = true, checkModifier: Modifier = Modifier, onTick: (Boolean) -> Unit, onExpand: () -> Unit, content: @Composable () -> Unit) {
    var rowFocus by remember { mutableStateOf(false) }
    val ink = if (rowFocus) Color.Black else Colors.text
    Column(Modifier.fillMaxWidth()) {
        Row(Modifier.fillMaxWidth().onFocusChanged { rowFocus = it.hasFocus }.background(if (rowFocus) Arcade.accent else block(6)).padding(horizontal = 12.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            TvCheck(checked, tr("Count %s as known words", title), canTick, checkModifier, onAccent = true, onChange = onTick)
            val source = remember { MutableInteractionSource() }
            Row(Modifier.weight(1f).hint(HintKind.CHOOSE).tvFocus { }
                .clickable(interactionSource = source, indication = null, role = Role.Button, onClickLabel = if (expanded) tr("Collapse") else tr("Expand"), onClick = onExpand).padding(4.dp),
                verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Column(Modifier.weight(1f)) {
                    Text(title, color = ink, fontSize = 16.sp, fontWeight = FontWeight.SemiBold, fontFamily = LookFonts.ui, maxLines = 1)
                    Text(subtitle, color = if (rowFocus) INK_LINE else Colors.dim, fontSize = 14.sp, lineHeight = 18.sp, maxLines = 2)
                }
                count?.let { Text(it, color = if (rowFocus) INK_LINE else if (dimCount) Colors.dim else Colors.text, fontSize = 14.sp, maxLines = 1) }
                Icon(if (expanded) Icons.Filled.ExpandLess else Icons.Filled.ExpandMore, if (expanded) tr("Collapse") else tr("Expand"), tint = if (rowFocus) Color.Black else Colors.dim, modifier = Modifier.size(18.dp))
            }
        }
        if (expanded) Column(Modifier.fillMaxWidth().background(block(6)).padding(start = 48.dp, end = 12.dp, top = 4.dp, bottom = 10.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) { content() }
    }
}
