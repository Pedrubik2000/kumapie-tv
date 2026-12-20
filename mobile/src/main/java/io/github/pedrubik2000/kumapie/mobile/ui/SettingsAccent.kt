package io.github.pedrubik2000.kumapie.mobile.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.pedrubik2000.kumapie.data.Settings
import io.github.pedrubik2000.kumapie.i18n.tr
import io.github.pedrubik2000.kumapie.ui.AccentPresets
import io.github.pedrubik2000.kumapie.ui.Colors
import io.github.pedrubik2000.kumapie.ui.block

@Composable
internal fun AccentPicker(settings: Settings) {
    CapsLabel(tr("Accent colour"), Modifier, Colors.dim)
    Row(Modifier.fillMaxWidth().background(block(6)).selectableGroup(), horizontalArrangement = Arrangement.spacedBy(3.dp)) {
        AccentPresets.forEach { preset ->
            val selected = Colors.accent == preset.color
            Column(Modifier.weight(1f).selectable(selected, role = Role.RadioButton) {
                settings.accent = preset.key
                Colors.accent = preset.color
            }.padding(vertical = 12.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                Box(Modifier.size(48.dp).background(preset.color), contentAlignment = Alignment.Center) {
                    if (selected) Text("✓", color = Color.Black, fontSize = 24.sp)
                }
                Text(tr(preset.name), Modifier.padding(top = 6.dp), color = Colors.text, fontSize = 13.sp,
                    textAlign = TextAlign.Center, textDecoration = if (selected) TextDecoration.Underline else TextDecoration.None)
            }
        }
    }
}
