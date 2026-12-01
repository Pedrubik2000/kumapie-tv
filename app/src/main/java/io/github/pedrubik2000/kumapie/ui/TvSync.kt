package io.github.pedrubik2000.kumapie.ui

import android.content.Context
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.tv.material3.Text
import io.github.pedrubik2000.kumapie.data.Settings
import io.github.pedrubik2000.kumapie.i18n.tr
import io.github.pedrubik2000.kumapie.lang.DeviceSync
import io.github.pedrubik2000.kumapie.lang.SyncListener
import io.github.pedrubik2000.kumapie.lang.SyncService
import kotlinx.coroutines.launch

internal enum class SyncState { SERVER, HUB, DEVICE, NONE }

internal fun syncState(settings: Settings): SyncState = when {
    settings.server.isNotEmpty() -> SyncState.SERVER
    settings.prefs.getBoolean(DeviceSync.ANSWERS, false) -> SyncState.HUB
    DeviceSync.with(settings) != null -> SyncState.DEVICE
    else -> SyncState.NONE
}

internal fun syncTitle(state: SyncState, peerName: String): String = when (state) {
    SyncState.SERVER -> tr("Syncing with the main kumapie")
    SyncState.HUB -> tr("This TV is the main hub")
    SyncState.DEVICE -> tr("Syncing with %s", peerName)
    SyncState.NONE -> tr("Not syncing")
}

@Composable
internal fun SyncGroup(settings: Settings, first: FocusRequester, onSaved: () -> Unit) {
    var setup by remember { mutableStateOf(false) }
    var wasOpen by remember { mutableStateOf(false) }
    var serverStatus by remember { mutableStateOf("") }
    val setupRow = remember { FocusRequester() }
    LaunchedEffect(setup) {
        if (setup) wasOpen = true else if (wasOpen) { wasOpen = false; runCatching { setupRow.requestFocus() } }
    }
    if (setup) SyncSetup(settings, first, serverStatus, { serverStatus = it }, onSaved) { setup = false }
    else SyncStatus(settings, first, setupRow, serverStatus) { setup = true }
}

@Composable
private fun SyncStatus(settings: Settings, first: FocusRequester, setupRow: FocusRequester, serverStatus: String, onSetup: () -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val state = syncState(settings)
    val peer = DeviceSync.with(settings)
    val last by DeviceSync.last.collectAsState()
    var message by remember { mutableStateOf("") }
    val raw = DeviceSync.asking.collectAsState().value
    val asking = DeviceSync.live(raw, rememberNow(raw.isNotEmpty()))
    Text(syncTitle(state, peer?.name.orEmpty()), color = Colors.text, fontSize = 20.sp, fontWeight = FontWeight.SemiBold, fontFamily = LookFonts.ui,
        modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp))
    val line = when (state) {
        SyncState.SERVER -> serverStatus.ifEmpty { settings.server }
        SyncState.HUB -> tr("Other devices can sync with this TV")
        SyncState.DEVICE -> last
        SyncState.NONE -> tr("Everything stays on this TV")
    }
    if (line.isNotEmpty()) SetStatus(line)
    var needFirst = true
    fun entry(): Modifier = if (needFirst) { needFirst = false; Modifier.focusRequester(first) } else Modifier
    if (state == SyncState.HUB) asking.forEach { a ->
        ActionRow(a.device, tr("Code %s", a.code), tr("Allow"), entry()) { DeviceSync.allow(context, a); runCatching { setupRow.requestFocus() } }
    }
    if (state == SyncState.DEVICE || state == SyncState.HUB) peer?.let { p ->
        ActionRow(tr("Sync now"), message.ifEmpty { p.address }, tr("OK"), entry()) { message = tr("Syncing…"); scope.launch { message = DeviceSync.syncNow(context) } }
    }
    val none = state == SyncState.NONE
    SetRow(if (none) tr("Set up sync") else tr("Set up sync again"), if (none) tr("Find your main hub on the Wi-Fi") else tr("Pick another hub, or stop syncing"),
        Modifier.focusRequester(setupRow).then(entry()), RowHint.OPEN, onOk = onSetup) { SetValue("›", it) }
}

@Composable
private fun SyncSetup(settings: Settings, first: FocusRequester, serverStatus: String, onStatus: (String) -> Unit, onSaved: () -> Unit, onClose: () -> Unit) {
    val context = LocalContext.current
    val alone = settings.server.isEmpty()
    var rev by remember { mutableIntStateOf(0) }
    val peer = remember(rev) { DeviceSync.with(settings) }
    var hub by remember { mutableStateOf(settings.prefs.getBoolean(DeviceSync.ANSWERS, false)) }
    Column(Modifier.onBackKey { onClose() }, verticalArrangement = Arrangement.spacedBy(6.dp)) {
        if (alone) TvSync(settings, Modifier.focusRequester(first)) { rev++ }
        ServerRows(settings, serverStatus, onStatus, onSaved, if (alone) Modifier else Modifier.focusRequester(first))
        if (alone) ToggleRow(tr("Make this TV the main hub"), tr("Other devices can sync with this TV"), hub) {
            hub = !hub
            setHub(context, settings, hub)
        }
        if (!alone) LeaveServerRow(settings, onStatus) { onSaved(); onClose() }
        else peer?.let {
            ConfirmRow(tr("Stop syncing"), tr("Stops syncing with it"), tr("Forget this device"), tr("Stop syncing this device?"), tr("Yes, stop syncing")) {
                DeviceSync.forget(settings); onClose()
            }
        }
    }
    LaunchedEffect(Unit) { runCatching { first.requestFocus() } }
}

private fun setHub(context: Context, settings: Settings, on: Boolean) {
    settings.prefs.edit().putBoolean(DeviceSync.ANSWERS, on).putBoolean(DeviceSync.BACKGROUND, on).apply()
    if (on) { SyncListener.start(context); SyncService.start(context) } else { SyncListener.stop(context); SyncService.stop(context) }
}

@Composable
internal fun TvSync(settings: Settings, modifier: Modifier = Modifier, onPaired: () -> Unit = {}) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var peer by remember { mutableStateOf(DeviceSync.with(settings)) }
    var message by remember { mutableStateOf("") }
    var address by remember { mutableStateOf("") }
    val last by DeviceSync.last.collectAsState()
    fun pair(a: String) {
        message = tr("Pairing…")
        scope.launch {
            message = runCatching { DeviceSync.pair(context, a) }.getOrElse { tr("Couldn't pair: %s", it.message ?: it.toString()) }
            peer = DeviceSync.with(settings)
            onPaired()
        }
    }
    SetHeading(tr("Sync with a main hub"))
    SetNote(tr("Words known, marks, reviews, places and stats, over the home Wi-Fi. Each device keeps its own cards."))
    peer?.let { p -> SetStatus(tr("Syncs with %1\$s (%2\$s)", p.name, p.address)) }
    if (last.isNotEmpty() && last != message) SetStatus(last)
    SyncFind(::pair, peer?.address, modifier)
    TextRow(tr("Pair by address"), tr("Or its address (192.168.1.20:%d)", DeviceSync.PORT), address, { address = it }, tr("Pair"),
        placeholder = tr("Or its address (192.168.1.20:%d)", DeviceSync.PORT)) { if (address.isNotBlank()) pair(address.trim()) }
    if (message.isNotEmpty()) SetStatus(message)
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
