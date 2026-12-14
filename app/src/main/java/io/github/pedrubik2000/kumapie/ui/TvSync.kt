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
import io.github.pedrubik2000.kumapie.lang.LivePairing
import io.github.pedrubik2000.kumapie.lang.MainDeviceFlow
import io.github.pedrubik2000.kumapie.lang.SyncListener
import io.github.pedrubik2000.kumapie.lang.SyncService
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.delay
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

internal enum class SyncState { HUB, DEVICE, NONE }

internal fun syncState(settings: Settings): SyncState = when {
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
    SyncState.HUB -> tr("This TV is the main hub")
    SyncState.DEVICE -> tr("Syncing with %s", peerName)
    SyncState.NONE -> tr("Not syncing")
}

@Composable
internal fun SyncGroup(settings: Settings, first: FocusRequester) {
    var setup by remember { mutableStateOf(false) }
    var wasOpen by remember { mutableStateOf(false) }
    val setupRow = remember { FocusRequester() }
    LaunchedEffect(setup) {
        if (setup) wasOpen = true else if (wasOpen) { wasOpen = false; runCatching { setupRow.requestFocus() } }
    }
    if (setup) SyncSetup(settings, first) { setup = false }
    else SyncStatus(settings, first, setupRow) { setup = true }
}

@Composable
private fun SyncStatus(settings: Settings, first: FocusRequester, setupRow: FocusRequester, onSetup: () -> Unit) {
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
        SyncState.HUB -> tr("Other devices can sync with this TV")
        SyncState.DEVICE -> last
        SyncState.NONE -> tr("Everything stays on this TV")
    }
    if (line.isNotEmpty()) SetStatus(line)
    val taking by io.github.pedrubik2000.kumapie.lang.OnboardingDicts.state.collectAsState()
    taking?.let { SetStatus(tvDictLine(it)) }
    var needFirst = true
    fun entry(): Modifier = if (needFirst) { needFirst = false; Modifier.focusRequester(first) } else Modifier
    if (state == SyncState.HUB) asking.forEach { a ->
        ActionRow(a.device, tr("Code %s", a.code), tr("Allow"), entry()) { DeviceSync.allow(context, a); runCatching { setupRow.requestFocus() } }
    }
    if (state == SyncState.DEVICE || state == SyncState.HUB) peer?.let { p ->
        ActionRow(tr("Sync now"), message.ifEmpty { p.address }, tr("OK"), entry()) { message = tr("Syncing…"); scope.launch { message = DeviceSync.syncNow(context) } }
    }
    if (state == SyncState.HUB) {
        var paired by remember { mutableStateOf(emptyList<String>()) }
        LaunchedEffect(Unit) { while (true) { paired = withContext(kotlinx.coroutines.Dispatchers.IO) { DeviceSync.pairedDevices(context) }; delay(2_000) } }
        if (paired.isNotEmpty()) SetHeading(tr("Paired devices"))
        paired.forEach { d ->
            ConfirmRow(d, tr("Syncs with this device"), tr("Forget"), tr("Forget %s? It stops syncing until you pair it again.", d), tr("Yes, forget"), entry()) {
                paired = paired - d
                runCatching { setupRow.requestFocus() }
                scope.launch(kotlinx.coroutines.Dispatchers.IO) { DeviceSync.forgetPeer(context, d) }
            }
        }
    }
    val none = state == SyncState.NONE
    SetRow(if (none) tr("Set up sync") else tr("Set up sync again"), if (none) tr("Find your main hub on the Wi-Fi") else tr("Pick another hub, or stop syncing"),
        Modifier.focusRequester(setupRow).then(entry()), RowHint.OPEN, onOk = onSetup) { SetValue("›", it) }
}

@Composable
internal fun SyncSetup(settings: Settings, first: FocusRequester, onClose: () -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val pairing = remember { LivePairing(context) }
    var rev by remember { mutableIntStateOf(0) }
    val peer = remember(rev) { DeviceSync.with(settings) }
    var round by remember { mutableIntStateOf(0) }
    var looking by remember { mutableStateOf(true) }
    var hubs by remember { mutableStateOf(emptyList<Pair<String, String>>()) }
    var waiting by remember { mutableStateOf<Pair<String, String>?>(null) }
    var code by remember { mutableStateOf("") }
    var note by remember { mutableStateOf("") }
    var typed by remember { mutableStateOf("") }
    var job by remember { mutableStateOf<Job?>(null) }
    var moved by remember { mutableStateOf(false) }
    val cancelRow = remember { FocusRequester() }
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
        if (before != null) DeviceSync.restore(context, before)
        rev++
    }
    suspend fun pairWith(name: String, address: String) {
        val before = DeviceSync.remembered(settings)
        waiting = name to address
        code = ""
        note = ""
        val err = try { askAndWait(context, pairing, name, address) { code = it } } catch (c: CancellationException) { keep(before); throw c }
        if (err.isEmpty()) { io.github.pedrubik2000.kumapie.lang.OnboardingDicts.start(context); onClose() } else { keep(before); waiting = null; note = err }
    }
    LaunchedEffect(round) {
        looking = true
        hubs = emptyList()
        hubs = DeviceSync.discover(context, MainDeviceFlow.DISCOVER_MS) { hubs = it }
        looking = false
    }
    val top = hubs.firstOrNull()?.second
    LaunchedEffect(waiting != null) { runCatching { (if (waiting != null) cancelRow else first).requestFocus() } }
    LaunchedEffect(top) { if (top != null && !moved && waiting == null) runCatching { first.requestFocus() } }
    val found = hubs.size
    Column(Modifier.onBackKey { stop(); onClose() }.onPreviewKeyEvent { if (it.type == KeyEventType.KeyDown) moved = true; false }, verticalArrangement = Arrangement.spacedBy(6.dp)) {
        var needFirst = true
        fun entry(): Modifier = if (needFirst) { needFirst = false; Modifier.focusRequester(first) } else Modifier
        val w = waiting
        if (w == null) {
            SetStatus(setupStatus(found, looking))
            if (note.isNotEmpty()) SetStatus(note)
            if (lookAgainShown(found)) SetRow(tr("Look again"), tr("Takes about 8 seconds"), entry(), onOk = { if (!looking) round++ }) { SetValue("›", it) }
            hubs.forEach { (name, address) ->
                if (address == peer?.address) SetRow(name, address, entry()) { SetPill(tr("Syncing"), it) }
                else SetRow(name, address, entry(), onOk = { run { pairWith(name, address) } }) { SetValue("›", it) }
            }
        } else {
            PairCode(code, w.first.ifEmpty { w.second })
            SetRow(tr("Cancel"), "", Modifier.focusRequester(cancelRow), onOk = { stop() }) { }
        }
        if (w == null) SetupTail(settings, peer, remember { pairing.me() }, typed, { typed = it }, { if (typed.isNotBlank()) run { pairWith("", typed.trim()) } }, ::entry, onClose)
    }
}

@Composable
private fun SetupTail(settings: Settings, peer: DeviceSync.Peer?, me: String, typed: String, onTyped: (String) -> Unit, onSubmit: () -> Unit,
                      entry: () -> Modifier, onClose: () -> Unit) {
    val context = LocalContext.current
    var hub by remember { mutableStateOf(settings.prefs.getBoolean(DeviceSync.ANSWERS, false)) }
    SetHeading(tr("Other options"))
    ToggleRow(tr("Make this TV the main hub"), tr("Other devices sync with %s", me), hub, entry()) {
        hub = !hub
        setHub(context, settings, hub)
    }
    TextRow(tr("Type its address"), tr("When it is not in the list"), typed, onTyped, tr("Connect"), entry(), placeholder = tr("Its address, like 192.168.1.20"), onDone = onSubmit)
    peer?.let {
        ConfirmRow(tr("Stop syncing"), tr("Your words stay on this TV"), tr("Forget this device"), tr("Stop syncing this device?"), tr("Yes, stop syncing")) {
            DeviceSync.forget(settings); onClose()
        }
    }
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
    if (on) { SyncListener.start(context); SyncService.start(context) } else { SyncListener.quiet(context); SyncService.stop(context) }
}

internal fun tvDictLine(s: io.github.pedrubik2000.kumapie.lang.OnboardingDicts.State) =
    if (s.failed) tr("Couldn't copy the dictionaries from %s. To try again, pair again in Settings › Sync.", s.device) else s.line
