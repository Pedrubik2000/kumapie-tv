package io.github.pedrubik2000.kumapie.ui

import android.content.Context
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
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
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import androidx.tv.material3.Text
import io.github.pedrubik2000.kumapie.data.Settings
import io.github.pedrubik2000.kumapie.i18n.tr
import io.github.pedrubik2000.kumapie.lang.DeviceSync
import io.github.pedrubik2000.kumapie.lang.Found
import io.github.pedrubik2000.kumapie.lang.LivePairing
import io.github.pedrubik2000.kumapie.lang.MainDeviceFlow
import io.github.pedrubik2000.kumapie.lang.NsdScan
import io.github.pedrubik2000.kumapie.lang.PcProbe
import io.github.pedrubik2000.kumapie.lang.SyncListener
import io.github.pedrubik2000.kumapie.lang.SyncService
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

private const val SYNC_WITH = "sync_with"

internal enum class SyncState { SERVER, HUB, DEVICE, NONE }

internal fun syncState(settings: Settings): SyncState = when {
    settings.server.isNotEmpty() -> SyncState.SERVER
    settings.prefs.getBoolean(DeviceSync.ANSWERS, false) -> SyncState.HUB
    DeviceSync.with(settings) != null -> SyncState.DEVICE
    else -> SyncState.NONE
}

internal fun setupStatus(found: Int, looking: Boolean): String = when {
    looking && found == 0 -> tr("Looking on the Wi-Fi…")
    looking -> tr("Found %d on this Wi-Fi · still looking", found)
    found == 0 -> tr("No other kumapie found on this Wi-Fi")
    else -> tr("Found %d on this Wi-Fi", found)
}

internal fun lookAgainShown(found: Int): Boolean = found == 0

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
internal fun SyncSetup(settings: Settings, first: FocusRequester, serverStatus: String, onStatus: (String) -> Unit, onSaved: () -> Unit, onClose: () -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val pairing = remember { LivePairing(context) }
    val alone = settings.server.isEmpty()
    var rev by remember { mutableIntStateOf(0) }
    val peer = remember(rev) { DeviceSync.with(settings) }
    var round by remember { mutableIntStateOf(0) }
    var looking by remember { mutableStateOf(alone) }
    var hubs by remember { mutableStateOf(emptyList<Pair<String, String>>()) }
    var pcs by remember { mutableStateOf(emptyList<Found>()) }
    var waiting by remember { mutableStateOf<Pair<String, String>?>(null) }
    var code by remember { mutableStateOf("") }
    var note by remember { mutableStateOf("") }
    var typed by remember { mutableStateOf(settings.server) }
    var job by remember { mutableStateOf<Job?>(null) }
    var moved by remember { mutableStateOf(false) }
    val cancelRow = remember { FocusRequester() }
    fun say(line: String) { note = line; onStatus(line) }
    fun run(block: suspend () -> Unit) {
        val earlier = job
        if (earlier?.isCompleted == false) note = tr("Connecting…")
        job = scope.launch {
            withContext(NonCancellable) { earlier?.cancelAndJoin() }
            ensureActive()
            block()
        }
    }
    fun stop() { job?.cancel(); waiting = null }
    fun keep(before: String?) {
        pairing.forget()
        if (before != null) { settings.prefs.edit().putString(SYNC_WITH, before).apply(); DeviceSync.start(context) }
        rev++
    }
    suspend fun pairWith(name: String, address: String) {
        val before = settings.prefs.getString(SYNC_WITH, null)
        waiting = name to address
        code = ""
        note = ""
        val err = try { askAndWait(context, pairing, name, address) { code = it } } catch (c: CancellationException) { keep(before); throw c }
        if (err.isEmpty()) onClose() else { keep(before); waiting = null; note = err }
    }
    suspend fun typedAddress(address: String) {
        note = tr("Connecting…")
        val urls = listOf(MainDeviceFlow.pcUrl(address), Settings.normalizeServer(address)).distinct()
        var err = ""
        val url = urls.firstOrNull { u -> PcProbe.check(u).also { err = it }.isEmpty() }
        when {
            url != null -> if (connectPc(settings, url, ::say, onSaved)) onClose()
            address.startsWith("http", ignoreCase = true) -> note = tr("No answer from %1\$s: %2\$s", urls.first(), err)
            else -> pairWith("", address)
        }
    }
    LaunchedEffect(round) {
        if (!alone) return@LaunchedEffect
        looking = true
        hubs = emptyList()
        pcs = emptyList()
        scanAll(context, { hubs = it }) { pcs = it }
        looking = false
    }
    val top = hubs.firstOrNull()?.second ?: pcs.firstOrNull()?.address
    LaunchedEffect(waiting != null) { runCatching { (if (waiting != null) cancelRow else first).requestFocus() } }
    LaunchedEffect(top) { if (top != null && !moved && waiting == null) runCatching { first.requestFocus() } }
    val found = hubs.size + pcs.size
    Column(Modifier.onBackKey { stop(); onClose() }.onPreviewKeyEvent { if (it.type == KeyEventType.KeyDown) moved = true; false }, verticalArrangement = Arrangement.spacedBy(6.dp)) {
        var needFirst = true
        fun entry(): Modifier = if (needFirst) { needFirst = false; Modifier.focusRequester(first) } else Modifier
        val w = waiting
        if (w == null) {
            SetStatus(if (alone) setupStatus(found, looking) else serverStatus.ifEmpty { settings.server })
            if (note.isNotEmpty()) SetStatus(note)
            if (alone && lookAgainShown(found)) SetRow(tr("Look again"), tr("Takes about 8 seconds"), entry(), onOk = { if (!looking) round++ }) { SetValue("›", it) }
            hubs.forEach { (name, address) ->
                if (address == peer?.address) SetRow(name, address, entry()) { SetPill(tr("Syncing"), it) }
                else SetRow(name, address, entry(), onOk = { run { pairWith(name, address) } }) { SetValue("›", it) }
            }
        } else {
            PairCode(code, w.first.ifEmpty { w.second })
            SetRow(tr("Cancel"), "", Modifier.focusRequester(cancelRow), onOk = { stop() }) { }
        }
        pcs.forEach { pc ->
            SetRow(tr("kumapie PC"), tr("%s · no code needed", pc.address), if (w == null) entry() else Modifier,
                onOk = { stop(); run { if (connectPc(settings, MainDeviceFlow.pcUrl(pc.address), ::say, onSaved)) onClose() } }) { SetValue("›", it) }
        }
        if (w == null) SetupTail(settings, alone, peer, remember { pairing.me() }, typed, { typed = it }, { if (typed.isNotBlank()) run { typedAddress(typed.trim()) } }, ::entry, ::say, onSaved, onClose)
    }
}

@Composable
private fun SetupTail(settings: Settings, alone: Boolean, peer: DeviceSync.Peer?, me: String, typed: String, onTyped: (String) -> Unit, onSubmit: () -> Unit,
                      entry: () -> Modifier, say: (String) -> Unit, onSaved: () -> Unit, onClose: () -> Unit) {
    val context = LocalContext.current
    var hub by remember { mutableStateOf(settings.prefs.getBoolean(DeviceSync.ANSWERS, false)) }
    if (alone) {
        SetHeading(tr("Or"))
        ToggleRow(tr("Make this TV the main hub"), tr("Other devices sync with %s", me), hub, entry()) {
            hub = !hub
            setHub(context, settings, hub)
        }
    }
    TextRow(tr("Type its address"), tr("When it is not in the list"), typed, onTyped, tr("Connect"), entry(), placeholder = tr("Its address, like 192.168.1.20"), onDone = onSubmit)
    if (!alone) LeaveServerRow(settings, say) { onSaved(); onClose() }
    else peer?.let {
        ConfirmRow(tr("Stop syncing"), tr("Your words stay on this TV"), tr("Forget this device"), tr("Stop syncing this device?"), tr("Yes, stop syncing")) {
            DeviceSync.forget(settings); onClose()
        }
    }
}

private suspend fun scanAll(context: Context, onHubs: (List<Pair<String, String>>) -> Unit, onPcs: (List<Found>) -> Unit) = coroutineScope {
    DeviceSync.found.value = emptyList()
    val feed = launch { DeviceSync.found.collect { onHubs(it) } }
    launch { NsdScan.scan(context, MainDeviceFlow.DISCOVER_MS, DeviceSync.PC_SERVICE) { onPcs(it) } }
    onHubs(DeviceSync.discover(context, MainDeviceFlow.DISCOVER_MS))
    feed.cancel()
}

@Composable
private fun PairCode(code: String, who: String) {
    Column(Modifier.fillMaxWidth().background(block(6)).padding(16.dp)) {
        Text(tr("Pair code").uppercase(), color = Colors.dim, fontSize = 12.sp, letterSpacing = 0.2.em, fontFamily = LookFonts.caps)
        Text(code.ifEmpty { "····" }, color = Colors.text, fontSize = 64.sp, fontWeight = FontWeight.Bold, letterSpacing = 0.1.em, fontFamily = LookFonts.mono)
        Text(tr("Tap Allow on %s when it shows this code", who), color = Colors.text, fontSize = 16.sp, fontWeight = FontWeight.SemiBold, fontFamily = LookFonts.ui)
        Text(tr("Waiting for %s…", who), color = Colors.dim, fontSize = 13.sp, fontFamily = LookFonts.mono)
    }
}

private suspend fun askAndWait(context: Context, pairing: LivePairing, name: String, address: String, onCode: (String) -> Unit): String {
    val asked = try {
        pairing.ask(name, address)
    } catch (c: CancellationException) {
        throw c
    } catch (c: DeviceSync.Conflict) {
        return c.message.orEmpty()
    } catch (e: IllegalStateException) {
        return e.message.orEmpty()
    } catch (e: Exception) {
        return if (name.isEmpty()) tr("Nothing answered at %s: not a kumapie PC, not a kumapie device.", address) else tr("Couldn't reach %s", name)
    }
    DeviceSync.start(context)
    onCode(asked.code)
    val who = name.ifEmpty { pairing.peer()?.name.orEmpty().ifEmpty { address } }
    var heard = System.currentTimeMillis()
    val end = heard + MainDeviceFlow.DEADLINE_MS
    while (System.currentTimeMillis() < end) {
        when (pairing.allowed()) {
            DeviceSync.Poll.ALLOWED -> return ""
            DeviceSync.Poll.CONFLICT -> return lost(pairing, DeviceSync.conflictLine(pairing.me()))
            DeviceSync.Poll.GONE -> return lost(pairing, tr("Pairing was lost: pair again."))
            DeviceSync.Poll.WAITING -> { heard = System.currentTimeMillis(); delay(MainDeviceFlow.POLL_MS) }
            DeviceSync.Poll.UNREACHABLE -> {
                if (System.currentTimeMillis() - heard > MainDeviceFlow.UNREACHABLE_MS) return lost(pairing, tr("Couldn't reach %s: pair again.", who))
                delay(MainDeviceFlow.POLL_MS)
            }
        }
    }
    return lost(pairing, tr("%s didn't allow it in time: pair again.", who))
}

private fun lost(pairing: LivePairing, line: String): String {
    pairing.forget()
    return line
}

private fun setHub(context: Context, settings: Settings, on: Boolean) {
    settings.prefs.edit().putBoolean(DeviceSync.ANSWERS, on).putBoolean(DeviceSync.BACKGROUND, on).apply()
    if (on) { SyncListener.start(context); SyncService.start(context) } else { SyncListener.stop(context); SyncService.stop(context) }
}
