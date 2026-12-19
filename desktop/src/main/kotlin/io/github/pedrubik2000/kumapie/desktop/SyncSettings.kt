package io.github.pedrubik2000.kumapie.desktop

import io.github.pedrubik2000.kumapie.i18n.tr
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.pedrubik2000.kumapie.ui.block
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

@Composable
internal fun FirewallRows() {
    val scope = androidx.compose.runtime.rememberCoroutineScope()
    var open by remember { mutableStateOf<Boolean?>(null) }
    LaunchedEffect(PcHub.on) { open = withContext(Dispatchers.IO) { Firewall.allowed() } }
    if (!PcHub.on || open != false) return
    Part(tr("This PC"))
    Choice(tr("Windows firewall"), tr("Other devices can't reach this PC yet. Windows asks for permission once; the Wi-Fi must be a Private network."), tr("Allow")) {
        Firewall.allow()
        scope.launch { repeat(40) { kotlinx.coroutines.delay(1_500); if (withContext(Dispatchers.IO) { Firewall.allowed() }) { open = true; PcHub.openLan(); return@launch } } }
    }
}

@Composable
internal fun HubRows() {
    var asked by remember { mutableStateOf(PcHub.asked()) }
    var paired by remember { mutableStateOf(PcHub.paired()) }
    var forgetting by remember { mutableStateOf<String?>(null) }
    LaunchedEffect(PcHub.on) {
        while (PcHub.on) { asked = PcHub.asked(); paired = PcHub.paired(); kotlinx.coroutines.delay(2_000) }
    }
    Choice(tr("This PC is the main hub"), if (PcHub.on) tr("Other devices sync through this PC: pair them with %s", PcHub.addresses.joinToString(tr(" or ")))
        else tr("Off: this PC syncs through the tablet"), if (PcHub.on) tr("On") else tr("Off")) { if (PcHub.on) PcHub.turnOff() else PcHub.turnOn(lan = true) }
    if (PcHub.on) {
        asked.forEach { a ->
            Row(Modifier.fillMaxWidth().background(block(6)).padding(horizontal = 20.dp, vertical = 12.dp), verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Line(tr("%1\$s wants to sync (code %2\$s)", a.device, a.code), Look.body.copy(fontSize = 15.sp), Modifier.weight(1f))
                Button(tr("Allow"), primary = true) { PcHub.allow(a.device); asked = PcHub.asked() }
                Button(tr("Refuse")) { PcHub.deny(a.device); asked = PcHub.asked() }
            }
        }
        if (paired.isNotEmpty()) Line(tr("Paired devices"), Look.body.copy(color = Look.muted, fontSize = 12.sp), Modifier.padding(start = 20.dp, top = 6.dp))
        paired.forEach { d ->
            Row(Modifier.fillMaxWidth().background(block(6)).padding(horizontal = 20.dp, vertical = 12.dp), verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Line(if (forgetting == d) tr("Forget %s? It stops syncing until you pair it again.", d) else d, Look.body.copy(fontSize = 15.sp), Modifier.weight(1f))
                if (forgetting == d) {
                    Button(tr("Yes, forget"), primary = true) { PcHub.forget(d); forgetting = null; paired = PcHub.paired() }
                    Button(tr("Cancel")) { forgetting = null }
                } else Button(tr("Forget")) { forgetting = d }
            }
        }
    }
}

@Composable
internal fun SyncRows() {
    val scope = androidx.compose.runtime.rememberCoroutineScope()
    var address by remember { mutableStateOf(PcSync.peer.hub().takeUnless { it == kumahub.srs.PeerSync.DEFAULT_HUB }.orEmpty()) }
    var finding by remember { mutableStateOf(false) }
    Column(Modifier.fillMaxWidth().background(block(6)).padding(horizontal = 20.dp, vertical = 14.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Line(PcSync.status, Look.body.copy(fontSize = 15.sp))
        Line(tr("Your cards stay on each device; reviews, known words and progress sync. The tablet must have kumapie open or its sync switch on."),
            Look.body.copy(color = Look.muted, fontSize = 12.sp), maxLines = 2)
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            BasicTextField(address, { address = it }, Modifier.widthIn(min = 260.dp, max = 360.dp).background(block(10)).padding(horizontal = 10.dp, vertical = 8.dp),
                textStyle = Look.mono.copy(color = Look.ink, fontSize = 13.sp), singleLine = true, cursorBrush = SolidColor(Look.accent),
                decorationBox = { inner -> androidx.compose.foundation.layout.Box { if (address.isEmpty()) Line(tr("Tablet address, e.g. 192.168.0.154"), Look.mono.copy(fontSize = 13.sp)); inner() } })
            Button(if (finding) tr("Looking…") else tr("Find")) {
                if (!finding) { finding = true; scope.launch { PcSync.find()?.let { address = it }; finding = false } }
            }
            val same = PcSync.peer.paired() && address.trim().let { if (':' in it) it else "$it:${kumahub.srs.HubScan.PORT}" } == PcSync.peer.hub()
            if (!same) Button(if (PcSync.peer.paired()) tr("Pair with this address") else tr("Pair"), primary = !PcSync.peer.paired()) { if (address.isNotBlank()) PcSync.pair(address) }
            if (PcSync.peer.paired()) Button(if (PcSync.busy) tr("Syncing…") else tr("Sync now"), primary = true) { if (!PcSync.busy) PcSync.syncNow() }
        }
    }
}

