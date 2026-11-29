package io.github.pedrubik2000.kumapie.ui

import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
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
import io.github.pedrubik2000.kumapie.i18n.tr
import io.github.pedrubik2000.kumapie.lang.DeviceSync
import io.github.pedrubik2000.kumapie.lang.SyncListener
import io.github.pedrubik2000.kumapie.lang.SyncService
import kotlinx.coroutines.launch

@Composable
internal fun TvSync(settings: Settings) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var peer by remember { mutableStateOf(DeviceSync.with(settings)) }
    var message by remember { mutableStateOf("") }
    var address by remember { mutableStateOf("") }
    val find = remember { FocusRequester() }
    val last by DeviceSync.last.collectAsState()
    fun pair(a: String) {
        message = tr("Pairing…")
        scope.launch {
            message = runCatching { DeviceSync.pair(context, a) }.getOrElse { tr("Couldn't pair: %s", it.message ?: it.toString()) }
            peer = DeviceSync.with(settings)
        }
    }
    SetHeading(tr("Sync with another device"))
    SetNote(tr("Words known, marks, reviews, places and stats, over the home Wi-Fi. Each device keeps its own cards."))
    peer?.let { p ->
        SetStatus(tr("Syncs with %1\$s (%2\$s)", p.name, p.address))
        ActionRow(p.name, message.ifEmpty { p.address }, tr("Sync now")) { message = tr("Syncing…"); scope.launch { message = DeviceSync.syncNow(context) } }
        ConfirmRow(tr("Forget this device"), tr("Stops syncing with it"), tr("Stop syncing"), tr("Stop syncing this device?"), tr("Yes, stop syncing")) {
            DeviceSync.forget(settings); peer = null
            runCatching { find.requestFocus() }
        }
    }
    if (last.isNotEmpty() && last != message) SetStatus(last)
    SyncFind(::pair, peer?.address, Modifier.focusRequester(find))
    TextRow(tr("Pair by address"), tr("Or its address (192.168.1.20:%d)", DeviceSync.PORT), address, { address = it }, tr("Pair"),
        placeholder = tr("Or its address (192.168.1.20:%d)", DeviceSync.PORT)) { if (address.isNotBlank()) pair(address.trim()) }
    if (message.isNotEmpty() && peer == null) SetStatus(message)
    SyncAnswers(settings)
}

@Composable
private fun SyncFind(pair: (String) -> Unit, paired: String?, modifier: Modifier) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var looking by remember { mutableStateOf(false) }
    val found by DeviceSync.found.collectAsState()
    ActionRow(tr("Other devices"), tr("Looks on the home Wi-Fi"), if (looking) tr("Looking on the Wi-Fi…") else tr("Find devices"), modifier) {
        if (!looking) { looking = true; scope.launch { DeviceSync.discover(context, 8_000); looking = false } }
    }
    found.filter { it.second != paired }.forEach { (name, a) -> ActionRow(name, a, tr("Pair")) { pair(a) } }
}

@Composable
private fun SyncAnswers(settings: Settings) {
    val context = LocalContext.current
    var answers by remember { mutableStateOf(settings.prefs.getBoolean(DeviceSync.ANSWERS, false)) }
    var background by remember { mutableStateOf(settings.prefs.getBoolean(DeviceSync.BACKGROUND, false)) }
    val raw = DeviceSync.asking.collectAsState().value
    val asking = DeviceSync.live(raw, rememberNow(raw.isNotEmpty()))
    val top = remember { FocusRequester() }
    ToggleRow(tr("This device answers the others"), tr("Other devices can sync with this TV"), answers, Modifier.focusRequester(top)) { answers = !answers }
    Debounced(answers) {
        settings.prefs.edit().putBoolean(DeviceSync.ANSWERS, it).apply()
        if (it) SyncListener.start(context) else { SyncListener.stop(context); SyncService.stop(context) }
    }
    if (answers) {
        ToggleRow(tr("Also while kumapie is closed"), tr("A notification; Wi-Fi only"), background) { background = !background }
        Debounced(background) {
            settings.prefs.edit().putBoolean(DeviceSync.BACKGROUND, it).apply()
            if (it) SyncService.start(context) else SyncService.stop(context)
        }
        asking.forEach { a -> ActionRow(a.device, tr("Code %s", a.code), tr("Allow")) { DeviceSync.allow(context, a); runCatching { top.requestFocus() } } }
    }
}
