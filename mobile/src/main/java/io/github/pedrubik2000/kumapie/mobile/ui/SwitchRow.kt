package io.github.pedrubik2000.kumapie.mobile.ui

import androidx.compose.foundation.layout.Row
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.sp

/** A setting that is on or off: its sentence, then the switch. [read] gives the stored value, [write] stores a new one. */
@Composable
internal fun SwitchRow(text: String, read: () -> Boolean, write: (Boolean) -> Unit) {
    var on by remember { mutableStateOf(read()) }
    Row(verticalAlignment = Alignment.CenterVertically) {
        Text(text, fontSize = 15.sp, modifier = Modifier.weight(1f))
        LookSwitch(on) { on = it; write(it) }
    }
}
