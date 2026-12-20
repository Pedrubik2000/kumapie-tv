package io.github.pedrubik2000.kumapie.ui

import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.focus.FocusRequester
import io.github.pedrubik2000.kumapie.data.Settings
import io.github.pedrubik2000.kumapie.i18n.tr
import io.github.pedrubik2000.kumapie.lang.ColourDevice

@Composable
internal fun TvMainRole(settings: Settings, caption: String, onContinue: () -> Unit) {
    val focus = remember { FocusRequester() }
    val peer = ColourDevice.peerName(settings)
    TvStepHeader(caption, tr("Which device is the main one?"), if (peer != null) tr("Paired with %s", peer) else tr("This is my first device"))
    TvDevicePick(settings)
    StepFoot(tr("Continue") + " ›", focus, onContinue)
}
