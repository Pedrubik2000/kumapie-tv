package io.github.pedrubik2000.kumapie.mobile.ui

import io.github.pedrubik2000.kumapie.lang.CopiedList
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.sizeIn
import androidx.compose.foundation.clickable
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.pedrubik2000.kumapie.data.Onboarding
import io.github.pedrubik2000.kumapie.data.Settings
import io.github.pedrubik2000.kumapie.i18n.tr
import io.github.pedrubik2000.kumapie.lang.MainDeviceFlow
import io.github.pedrubik2000.kumapie.lang.OnboardingDicts
import io.github.pedrubik2000.kumapie.lang.MainDeviceFlow.Phase
import io.github.pedrubik2000.kumapie.lang.MainDeviceFlow.Hub
import io.github.pedrubik2000.kumapie.lang.SetupBundle
import io.github.pedrubik2000.kumapie.lang.SetupBundle.Got
import io.github.pedrubik2000.kumapie.ui.Colors
import io.github.pedrubik2000.kumapie.ui.LookFonts
import io.github.pedrubik2000.kumapie.ui.block
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

private fun available(row: String, got: Got?) = when (got) {
    is Got.Ok -> row == SetupBundle.SYNC || row in got.parts
    is Got.Old -> row == SetupBundle.SYNC
    else -> true
}

@Composable
internal fun MainDeviceStep(flow: MainDeviceFlow, settings: Settings, host: CoroutineScope, caption: String, canFresh: Boolean, onDone: () -> Unit) {
    val scope = rememberCoroutineScope()
    val context = androidx.compose.ui.platform.LocalContext.current.applicationContext
    var busy by remember { mutableStateOf(false) }
    val phase by flow.phase.collectAsState()
    var picked by rememberSaveable { mutableStateOf<String?>(null) }
    var typing by rememberSaveable { mutableStateOf(false) }
    var typed by rememberSaveable { mutableStateOf("") }
    val lanPermission = "android.permission.ACCESS_LOCAL_NETWORK"
    var lan by remember { mutableStateOf(android.os.Build.VERSION.SDK_INT < 37 || Onboarding.SYNC in Onboarding.done(settings.prefs) || context.checkSelfPermission(lanPermission) == android.content.pm.PackageManager.PERMISSION_GRANTED) }
    val askLan = androidx.activity.compose.rememberLauncherForActivityResult(androidx.activity.result.contract.ActivityResultContracts.RequestPermission()) { lan = it }
    LaunchedEffect(flow, lan) { if (lan) flow.start() }
    Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
            OnbCaption(caption)
            Text(tr("Sync"), color = Colors.text, fontSize = 26.sp, lineHeight = 30.sp, fontWeight = FontWeight.SemiBold)
        }
        Text(tr("A kumapie on the home Wi-Fi already has your AniList, keys and known words."), color = Glass.dim, fontSize = 13.sp, lineHeight = 18.sp)
        val shown = phase
        val hub = (shown as? Phase.Ready)?.hub
        val got = (shown as? Phase.Ready)?.got
        if (!lan) {
            Text(tr("To find your other devices, kumapie needs the local network permission."), color = Glass.dim, fontSize = 13.sp)
            Pill(tr("Allow local network"), { askLan.launch(lanPermission) }, primary = true)
        }
        when (shown) {
            is Phase.Looking -> if (lan) Text(tr("Looking for kumapie on this network…"), color = Glass.dim)
            is Phase.Pick -> PickHub(shown, picked ?: shown.auto, typing, typed, { picked = it; typing = false }, { typing = true; picked = null }, { typed = it }) {
                scope.launch { flow.look() }
            }
            is Phase.Waiting -> WaitingHub(shown)
            is Phase.Done -> { DoneCard(shown, settings.prefs); ColourDevicePick(settings, tr("Which device is the main one?"), alone = io.github.pedrubik2000.kumapie.lang.ColourDevice.peerName(settings) == null) }
            is Phase.Ready -> Unit
        }
        val target = if (typing) typed.trim().takeIf { it.isNotEmpty() }?.let { Hub("", it) } else (shown as? Phase.Pick)?.hubs?.firstOrNull { it.address == (picked ?: shown.auto) }
        val fresh = { if (!busy) { busy = true; host.launch { withContext(Dispatchers.IO) { flow.fresh() } } } }
        StepBar {
            val primary: String? = when {
                shown is Phase.Done -> tr("Continue")
                got != null && hub != null -> tr("Continue")
                shown is Phase.Pick && target != null -> tr("Copy from it")
                else -> null
            }
            if (primary != null) {
                Pill(primary, {
                    when {
                        shown is Phase.Done -> onDone()
                        got != null && hub != null -> if (!busy) {
                            busy = true
                            host.launch {
                                withContext(Dispatchers.IO) {
                                    val rows = MainDeviceFlow.ROWS.filter { available(it, got) }.toSet()
                                    flow.finish(hub, got, rows)
                                }
                                OnboardingDicts.start(context)
                            }
                        }
                        target != null -> scope.launch { flow.pair(target) }
                    }
                }, primary = true)
                if (canFresh && shown !is Phase.Done) {
                    Text(tr("or"), color = Glass.dim, fontSize = 14.sp)
                    TextCaps(tr("First device"), { fresh() })
                }
            } else if (canFresh && shown is Phase.Pick) Pill(tr("This is my first device"), { fresh() }, primary = true)
            else if (canFresh && shown !is Phase.Done) {
                TextCaps(tr("This is my first device"), { fresh() })
            }
        }
    }
}

@Composable
private fun PickHub(pick: Phase.Pick, selected: String?, typing: Boolean, typed: String, onPick: (String) -> Unit, onType: () -> Unit, onTyped: (String) -> Unit, onAgain: () -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        if (pick.notice.isNotEmpty()) Text(pick.notice, color = Colors.unknown, fontSize = 15.sp)
        pick.hubs.forEach { h ->
            ColourRadioCard(!typing && h.address == selected, tr("kumapie on %s", h.name), tr("%1\$s · main server · found on this network", h.address)) { onPick(h.address) }
        }
        if (typing) LookTextField(typed, onTyped, Modifier.fillMaxWidth(), label = tr("Address of the main device (ip:port)"), singleLine = true)
        Row(horizontalArrangement = Arrangement.spacedBy(18.dp)) {
            if (!typing) LinkText(tr("Type the address"), onType)
            LinkText(tr("Search again"), onAgain)
        }
    }
}

@Composable
private fun LinkText(text: String, onClick: () -> Unit) =
    Text(text.uppercase(), color = Colors.text, fontSize = 14.sp, fontWeight = FontWeight.SemiBold, letterSpacing = 1.sp, modifier = Modifier.sizeIn(minHeight = 48.dp).clickable(onClick = onClick).padding(vertical = 14.dp))

@Composable
private fun WaitingHub(w: Phase.Waiting) {
    val name = w.hub.name.ifEmpty { w.hub.address }
    Row(Modifier.fillMaxWidth().background(block(6)).padding(16.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        Column(Modifier.weight(1f)) {
            Text(tr("kumapie on %s", name), color = Colors.text, fontSize = 17.sp, fontWeight = FontWeight.SemiBold, maxLines = 2, overflow = TextOverflow.Ellipsis)
            Text(tr("%1\$s · main server · found on this network", w.hub.address), color = Glass.dim, fontSize = 11.sp, fontFamily = LookFonts.mono)
        }
        w.code.forEach { d -> Box(Modifier.size(34.dp, 44.dp).background(block(12)), contentAlignment = Alignment.Center) { Text("$d", color = Colors.text, fontFamily = LookFonts.mono, fontSize = 22.sp, fontWeight = FontWeight.Bold) } }
    }
    if (w.code.isNotEmpty()) Text(tr("Pair code: tap Allow on %1\$s when it shows %2\$s.", name, w.code), color = Glass.dim, fontSize = 15.sp)
    Text(tr("Waiting for you to tap Allow on %s…", name), color = Colors.text, fontSize = 15.sp)
    if (w.old) Text(tr("Allow shows in Settings > Sync with another device on %s", name), color = Glass.dim, fontSize = 13.sp)
}

@Composable
private fun DoneCard(done: Phase.Done, prefs: android.content.SharedPreferences) {
    val copied = io.github.pedrubik2000.kumapie.data.Onboarding.list(emptySet(), done.copied, true).filter { it.state == io.github.pedrubik2000.kumapie.data.Onboarding.State.COPIED }.joinToString { it.label }
    val parts = CopiedList.lines(prefs)
    val line = when {
        SetupAgain.active.value -> if (done.hub.isEmpty()) tr("This device is set up") else tr("Paired with %s", done.hub)
        done.hub.isEmpty() -> tr("Set up fresh")
        parts.isNotEmpty() -> tr("Copied from %s:", done.hub)
        copied.isEmpty() -> tr("Paired with %s", done.hub)
        else -> tr("Copied from %1\$s: %2\$s", done.hub, copied)
    }
    Column(Modifier.fillMaxWidth().background(block(6)).padding(16.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Text(line, color = Colors.text, fontSize = 15.sp)
        parts.forEach { Text("✓ $it", color = Colors.text, fontSize = 14.sp) }
    }
}
