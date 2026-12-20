package io.github.pedrubik2000.kumapie.ui

import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.focus.FocusRequester
import io.github.pedrubik2000.kumapie.data.Settings
import io.github.pedrubik2000.kumapie.i18n.tr
import io.github.pedrubik2000.kumapie.lang.ColourDevice

@Composable
internal fun TvMainRole(settings: Settings, caption: String, from: String, copied: List<String>, onContinue: () -> Unit) {
    val focus = remember { FocusRequester() }
    val peer = ColourDevice.peerName(settings)
    val said = when {
        copied.isNotEmpty() -> (if (from.isEmpty()) tr("Copied:") else tr("Copied from %s:", from)) + " " + copied.joinToString(" · ")
        peer != null -> tr("Paired with %s", peer)
        else -> tr("This is my first device")
    }
    TvStepHeader(caption, tr("Which device is the main one?"), said)
    TvDevicePick(settings, alone = peer == null)
    StepFoot(tr("Continue") + " ›", focus, onContinue)
}
