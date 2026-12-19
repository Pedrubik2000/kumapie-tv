package io.github.pedrubik2000.kumapie.ui

import androidx.compose.foundation.relocation.bringIntoViewRequester
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.platform.LocalContext
import io.github.pedrubik2000.kumapie.data.Settings
import io.github.pedrubik2000.kumapie.data.SetupCheck
import io.github.pedrubik2000.kumapie.i18n.tr
import io.github.pedrubik2000.kumapie.lang.CardMedia
import kotlinx.coroutines.launch

@Composable
internal fun CheckSetupRow(settings: Settings, modifier: Modifier = Modifier) {
    val scope = rememberCoroutineScope()
    var lines by remember { mutableStateOf<List<SetupCheck.Line>?>(null) }
    var checking by remember { mutableStateOf(false) }
    ActionRow(tr("Setup"), tr("Checks that this TV is set up"), if (checking) tr("Checking…") else tr("Check setup"), modifier) {
        if (!checking) { checking = true; scope.launch { lines = SetupCheck.run(settings); checking = false } }
    }
    lines?.forEachIndexed { i, l -> SetupLine(l, i % 2 == 0) }
}

@Composable
internal fun PhoneRow(settings: Settings) {
    var phone by remember { mutableStateOf(false) }
    ActionRow(tr("Set up from your phone"), tr("Scan a QR code: keys and addresses"), if (phone) tr("Hide the QR code") else tr("Show QR code")) { phone = !phone }
    if (phone) PhonePage(settings, SetupPart.KEYS)
}

@Composable
internal fun ExportRows() {
    val scope = rememberCoroutineScope()
    val context = LocalContext.current
    var status by remember { mutableStateOf("") }
    SetHeading(tr("Your data"))
    ActionRow(tr("Everything kumapie keeps here"), tr("One file, for another device to import"), tr("Export everything")) {
        status = tr("Exporting…")
        scope.launch {
            status = runCatching {
                kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
                    io.github.pedrubik2000.kumapie.lang.DeviceFiles(context, tvLanguages(context, Settings(context)).all).export()
                }
            }.fold({ it.line().replace(context.getExternalFilesDir(null)?.path.orEmpty() + "/", "") }, { tr("Couldn't export: %s", it.message) })
        }
    }
    val shown = remember { androidx.compose.foundation.relocation.BringIntoViewRequester() }
    if (status.isNotEmpty()) SetStatus(status, Modifier.bringIntoViewRequester(shown))
    androidx.compose.runtime.LaunchedEffect(status) { if (status.isNotEmpty()) runCatching { shown.bringIntoView() } }
}

@Composable
internal fun StorageRows(settings: Settings) {
    val context = LocalContext.current
    val usbHere = remember { CardMedia.usbDir(context) != null }
    var onUsb by remember { mutableStateOf(settings.prefs.getBoolean(CardMedia.USB, false)) }
    if (!usbHere) SetStatus(tr("Card pictures and audio: kept on this TV (no USB drive plugged in)"))
    else StepperRow(tr("Card pictures and audio"), tr("Kept on"), if (onUsb) tr("USB drive") else tr("This TV")) { onUsb = !onUsb }
    if (usbHere) Debounced(onUsb) { on -> kotlin.concurrent.thread { CardMedia.setUsb(context, on) } }
    if (!rememberCardsToAnki(settings)) CardStorageRows(settings)
}
