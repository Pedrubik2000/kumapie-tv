package io.github.pedrubik2000.kumapie.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.tv.material3.Icon
import androidx.tv.material3.Text
import io.github.pedrubik2000.kumapie.data.Settings
import io.github.pedrubik2000.kumapie.i18n.tr

@Composable
internal fun AccentRow(settings: Settings, modifier: Modifier = Modifier) {
    var key by remember { mutableStateOf(accentPreset(settings.accent).key) }
    SetRow(tr("Accent colour"), tr("Focus, tabs, progress"), modifier, hint = RowHint.STEP, keepBlock = true, onStep = { by ->
        val at = AccentPresets.indexOfFirst { it.key == key }
        val next = AccentPresets[(at + by).mod(AccentPresets.size)]
        key = next.key
        settings.accent = next.key
        Colors.accent = next.color
    }) { AccentSwatches(key) }
}

@Composable
private fun AccentSwatches(chosen: String) {
    Row(Modifier.padding(start = 12.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        Text("‹  " + tr(accentPreset(chosen).name) + "  ›", color = Colors.text, fontSize = 12.sp, fontFamily = LookFonts.mono, maxLines = 1, softWrap = false)
        AccentPresets.forEach { p ->
            Box(Modifier.size(30.dp).background(if (p.key == chosen) p.color else p.color.copy(alpha = 0.5f)), contentAlignment = Alignment.Center) {
                if (p.key == chosen) Icon(Icons.Filled.Check, null, tint = Color.Black, modifier = Modifier.size(20.dp))
            }
        }
    }
}
