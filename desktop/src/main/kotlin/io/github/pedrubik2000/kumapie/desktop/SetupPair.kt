package io.github.pedrubik2000.kumapie.desktop

import io.github.pedrubik2000.kumapie.i18n.tr
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.pedrubik2000.kumapie.data.Onboarding
import io.github.pedrubik2000.kumapie.data.Settings
import io.github.pedrubik2000.kumapie.ui.block
import kotlinx.coroutines.launch
import kumahub.srs.PeerSync

@Composable
internal fun DevicesStep(settings: Settings, stage: Int, setStage: (Int) -> Unit, from: String?, joined: (String) -> Unit, next: () -> Unit) {
    var before by remember { mutableStateOf<Map<String, String?>>(emptyMap()) }
    val back = { PcHub.restore(before); setStage(0) }
    when (stage) {
        0 -> Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(14.dp)) {
            currentSync()?.let { Line(it, Look.mono) }
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                Tile(tr("Yes, pair with it"), false, null, tr("Copy your settings, cards and dictionaries from kumapie on your tablet, phone or another PC.")) {
                    Button(tr("Find my device"), primary = true) { before = PcHub.snapshot(); if (PcHub.on) PcHub.turnOff(); setStage(1) }
                }
                Tile(tr("No, this is my first"), false, null, tr("This PC becomes the main device. Pair your other devices with it later.")) {
                    Button(tr("Continue")) { if (!PcHub.on && !PcSync.peer.paired()) PcHub.turnOn(); next() }
                }
            }
        }
        1 -> PairRows(back) { joined(PcSync.prefsForHub.get(PeerSync.NAME) ?: tr("your other device")); DictsCopy.start(); setStage(2) }
        else -> Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(14.dp)) {
            copiedLine(settings, from)?.let { Line(it, Look.body.copy(color = Look.muted, fontSize = 16.sp)) }
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                Tile(tr("Keep %s as the main device", from ?: tr("it")), true, tr("recommended"), tr("This PC syncs through it. Nothing changes on your other devices.")) {
                    Button(tr("Keep %s", from ?: tr("it")), primary = true) { next() }
                }
                Tile(tr("Make this PC the main device"), false, null, tr("This PC then has to stay on. Then pair your other devices with this PC (%s) in their sync settings.", PcHub.addresses.joinToString(tr(" or ")))) {
                    Button(tr("Make this PC main")) { PcHub.turnOn(lan = true); next() }
                }
            }
        }
    }
}

private fun currentSync(): String? = when {
    PcHub.on -> tr("Right now: this PC is the main device.")
    PcSync.peer.paired() -> tr("Right now: syncing through %s.", PcSync.prefsForHub.get(PeerSync.NAME) ?: tr("your other device"))
    else -> null
}

private fun copiedLine(settings: Settings, from: String?): String? {
    if (from == null) return null
    val names = Onboarding.list(emptySet(), Onboarding.copied(settings.prefs), true).filter { it.state == Onboarding.State.COPIED }.joinToString { it.label }
    return if (names.isEmpty()) tr("Paired with %s", from) else tr("Copied from %1\$s: %2\$s", from, names)
}

@Composable
private fun PairRows(back: () -> Unit, paired: () -> Unit) {
    val scope = rememberCoroutineScope()
    var address by remember { mutableStateOf("") }
    var finding by remember { mutableStateOf(false) }
    var started by remember { mutableStateOf(false) }
    var failed by remember { mutableStateOf<String?>(null) }
    Column(Modifier.widthIn(max = 760.dp).fillMaxWidth().background(block(6)).padding(26.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            BasicTextField(address, { address = it }, Modifier.widthIn(min = 300.dp, max = 400.dp).background(block(10)).padding(horizontal = 12.dp, vertical = 10.dp),
                textStyle = Look.mono.copy(color = Look.ink, fontSize = 15.sp), singleLine = true, cursorBrush = SolidColor(Look.accent),
                decorationBox = { inner -> Box { if (address.isEmpty()) Line(tr("Address, e.g. 192.168.0.154"), Look.mono.copy(fontSize = 15.sp)); inner() } })
            Button(if (finding) tr("Looking…") else tr("Find")) {
                if (!finding) { finding = true; scope.launch { PcSync.find()?.let { address = it }; finding = false } }
            }
            Button(if (started) tr("Pairing…") else tr("Pair"), primary = true) { if (!started && address.isNotBlank()) { failed = null; started = true; PcSync.pair(address, setup = true) { err -> if (err == null) paired() else { failed = err; started = false } } } }
        }
        if (started) Line(PcSync.status, Look.body.copy(fontSize = 16.sp), maxLines = 2)
        else if (failed != null) Line(tr("Couldn't pair: %s. Check the address and that kumapie is open on the other device.", failed), Look.body.copy(fontSize = 16.sp), maxLines = 2)
        else Line(tr("Press Find to look for kumapie on your network, or type its address."), Look.mono)
        if (!started) Line(tr("BACK"), Look.caps(14.sp, Look.ink, true), Modifier.clicks { back() }.padding(vertical = 6.dp))
    }
}
