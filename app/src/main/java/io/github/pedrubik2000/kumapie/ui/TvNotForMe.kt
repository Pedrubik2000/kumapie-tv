package io.github.pedrubik2000.kumapie.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusDirection
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.text
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.tv.material3.Border
import androidx.tv.material3.ButtonDefaults
import androidx.tv.material3.ProvideTextStyle
import androidx.tv.material3.Text
import io.github.pedrubik2000.kumapie.data.Settings
import io.github.pedrubik2000.kumapie.i18n.tr

@Composable
internal fun TvNotForMe(settings: Settings) {
    val store = remember { PickStore(settings.prefs) }
    var list by remember { mutableStateOf(store.neverList()) }
    var open by remember { mutableStateOf(false) }
    val focusManager = LocalFocusManager.current
    val requesters = remember { mutableMapOf<Int, FocusRequester>() }
    if (list.isEmpty()) return
    Button(onClick = { open = !open }) { Caps(tr("Not for me: %d titles", list.size)) }
    if (open) {
        Text(tr("OK on a title puts it back in your picks."), color = Colors.dim, fontSize = 14.sp)
        Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            list.forEachIndexed { i, (id, name) ->
                key(id) {
                    NeverRow(i, name.ifEmpty { "#$id" }, onClick = {
                        val neighbour = (list.getOrNull(i + 1) ?: list.getOrNull(i - 1))?.first
                        if (neighbour == null) repeat(2) { focusManager.moveFocus(FocusDirection.Up) } else requesters[neighbour]?.requestFocus()
                        store.undoNotForMe(id)
                        list = store.neverList()
                    }, modifier = Modifier.focusRequester(requesters.getOrPut(id) { FocusRequester() }))
                }
            }
        }
    }
}

private val ROW_TEXT = TextStyle(fontFamily = LookFonts.ui, fontSize = 16.sp)

@Composable
private fun NeverRow(index: Int, name: String, modifier: Modifier, onClick: () -> Unit) {
    var on by remember { mutableStateOf(false) }
    androidx.tv.material3.Button(onClick = onClick, modifier = modifier.fillMaxWidth().onFocusChanged { on = it.isFocused }, scale = ButtonDefaults.scale(focusedScale = 1f),
        colors = ButtonDefaults.colors(containerColor = if (index % 2 == 0) block(6) else Color.Transparent, contentColor = Colors.text,
            focusedContainerColor = Arcade.accent, focusedContentColor = Color.Black, pressedContainerColor = Arcade.accent, pressedContentColor = Color.Black),
        shape = ButtonDefaults.shape(Slab), contentPadding = PaddingValues(horizontal = 14.dp, vertical = 10.dp), border = ButtonDefaults.border(border = Border.None, focusedBorder = Border.None)) {
        ProvideTextStyle(ROW_TEXT) {
            Row(Modifier.clearAndSetSemantics { text = AnnotatedString(name) }, horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                Text("%02d".format(index + 1), color = if (on) Color.Black else Arcade.accent, fontFamily = LookFonts.mono, fontWeight = FontWeight.Bold, fontSize = 14.sp)
                Text(name, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
        }
    }
}
