package io.github.pedrubik2000.kumapie.ui

import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.unit.sp
import androidx.tv.material3.Text
import io.github.pedrubik2000.kumapie.data.Settings
import io.github.pedrubik2000.kumapie.i18n.tr
import io.github.pedrubik2000.kumapie.lang.ColourDevice

@Composable
internal fun TvMainRole(settings: Settings, caption: String, from: String, copied: List<String>, onContinue: () -> Unit) {
    val focus = remember { FocusRequester() }
    val peer = ColourDevice.peerName(settings)
    TvStepHeader(caption, tr("Which device is the main one?"), if (peer != null) tr("Paired with %s", peer) else tr("This is my first device"))
    if (copied.isNotEmpty()) {
        Text(if (from.isEmpty()) tr("Copied:") else tr("Copied from %s:", from), color = Colors.text, fontSize = 18.sp)
        copied.forEach { Text("✓ $it", color = Colors.text, fontSize = 18.sp) }
    }
    TvDevicePick(settings)
    StepFoot(tr("Continue") + " ›", focus, onContinue)
}
