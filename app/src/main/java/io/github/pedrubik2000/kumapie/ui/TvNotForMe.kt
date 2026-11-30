package io.github.pedrubik2000.kumapie.ui

import androidx.compose.foundation.layout.Column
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
import androidx.compose.ui.unit.sp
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
        Column(Modifier.fillMaxWidth()) {
            list.forEachIndexed { i, (id, name) ->
                key(id) {
                    LookRow(i, name.ifEmpty { "#$id" }, "", null, modifier = Modifier.focusRequester(requesters.getOrPut(id) { FocusRequester() })) {
                        val neighbour = (list.getOrNull(i + 1) ?: list.getOrNull(i - 1))?.first
                        if (neighbour == null) repeat(2) { focusManager.moveFocus(FocusDirection.Up) } else requesters[neighbour]?.requestFocus()
                        store.undoNotForMe(id)
                        list = store.neverList()
                    }
                }
            }
        }
    }
}
