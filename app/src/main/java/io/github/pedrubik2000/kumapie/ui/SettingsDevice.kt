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
import io.github.pedrubik2000.kumapie.data.Api
import io.github.pedrubik2000.kumapie.data.Settings
import io.github.pedrubik2000.kumapie.data.SetupCheck
import io.github.pedrubik2000.kumapie.i18n.tr
import io.github.pedrubik2000.kumapie.lang.CardMedia
import io.github.pedrubik2000.kumapie.profile
import kotlinx.coroutines.launch

@Composable
internal fun DeviceGroup(settings: Settings, first: FocusRequester, onSaved: () -> Unit) {
    ServerRows(settings, first, onSaved)
    CheckSetupRow(settings)
    if (settings.server.isEmpty()) {
        PhoneRow(settings)
        TvSync(settings)
    }
    DataRows(settings)
}

@Composable
private fun ServerRows(settings: Settings, first: FocusRequester, onSaved: () -> Unit) {
    val scope = rememberCoroutineScope()
    val context = LocalContext.current
    var server by remember { mutableStateOf(settings.server) }
    var status by remember { mutableStateOf("") }
    fun save() {
        val url = Settings.normalizeServer(server)
        status = tr("Connecting…")
        scope.launch {
            runCatching { Api(url).info() }
                .onSuccess {
                    settings.server = url
                    status = tr("Connected: %d episodes", it.episodes)
                    onSaved()
                }
                .onFailure { status = tr("Can't reach %1\$s (%2\$s)", url, it.message) }
        }
    }
    TextRow(tr("Server address"), status.ifEmpty { settings.server.ifEmpty { tr("Not set: this TV works alone") } }, server, { server = it }, tr("Save"),
        Modifier.focusRequester(first)) { save() }
    if (settings.server.isNotEmpty()) {
        ConfirmRow(tr("Use without the main kumapie"), tr("Keeps your words, cards and progress"), tr("Disconnect"), tr("Disconnect this TV from the main kumapie?"), tr("Yes, disconnect")) {
            status = tr("Copying your words, cards and progress…")
            scope.launch {
                runCatching {
                    val pc = Api(settings.server, settings.profile)
                    io.github.pedrubik2000.kumapie.lang.LeavePc.run(context, pc, settings.server, settings.profile,
                        tvLanguages(context, settings).all,
                        io.github.pedrubik2000.kumapie.data.Addons(settings.addons, settings.prefs))
                }.onSuccess { settings.server = ""; onSaved() }
                    .onFailure { status = tr("Can't reach %1\$s (%2\$s)", settings.server, it.message) }
            }
        }
    }
}

@Composable
private fun CheckSetupRow(settings: Settings) {
    val scope = rememberCoroutineScope()
    var lines by remember { mutableStateOf<List<SetupCheck.Line>?>(null) }
    var checking by remember { mutableStateOf(false) }
    ActionRow(tr("Setup"), tr("Checks that this TV is set up"), if (checking) tr("Checking…") else tr("Check setup")) {
        if (!checking) { checking = true; scope.launch { lines = SetupCheck.run(settings); checking = false } }
    }
    lines?.forEachIndexed { i, l -> SetupLine(l, i % 2 == 0) }
}

@Composable
private fun PhoneRow(settings: Settings) {
    var phone by remember { mutableStateOf(false) }
    ActionRow(tr("Set up from your phone"), tr("Scan a QR code: keys and addresses"), if (phone) tr("Hide the QR code") else tr("Show QR code")) { phone = !phone }
    if (phone) PhonePage(settings, SetupPart.KEYS)
}

@Composable
private fun DataRows(settings: Settings) {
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
    val usbHere = remember { CardMedia.usbDir(context) != null }
    var onUsb by remember { mutableStateOf(settings.prefs.getBoolean(CardMedia.USB, false)) }
    if (!usbHere) SetStatus(tr("Card pictures and audio: kept on this TV (no USB drive plugged in)"))
    else StepperRow(tr("Card pictures and audio"), tr("Kept on"), if (onUsb) tr("USB drive") else tr("This TV")) { onUsb = !onUsb }
    if (usbHere) Debounced(onUsb) { on -> kotlin.concurrent.thread { CardMedia.setUsb(context, on) } }
}
