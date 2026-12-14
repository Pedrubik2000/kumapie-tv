package io.github.pedrubik2000.kumapie.desktop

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
import io.github.pedrubik2000.kumapie.ui.block
import kotlinx.coroutines.launch
import kumahub.srs.PeerSync

@Composable
internal fun DevicesStep(stage: Int, setStage: (Int) -> Unit, from: String?, joined: (String) -> Unit, next: () -> Unit) {
    var before by remember { mutableStateOf<Map<String, String?>>(emptyMap()) }
    val back = { PcHub.restore(before); setStage(0) }
    when (stage) {
        0 -> Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            Tile("Yes, pair with it", false, null, "Copy your settings, cards and dictionaries from kumapie on your tablet, phone or another PC.") {
                Button("Find my device", primary = true) { before = PcHub.snapshot(); if (PcHub.on) PcHub.turnOff(); setStage(1) }
            }
            Tile("No, this is my first", false, null, "This PC becomes the main device. Pair your other devices with it later.") {
                Button("Continue") { if (!PcHub.on && !PcSync.peer.paired()) PcHub.turnOn(); next() }
            }
        }
        1 -> PairRows(back) { joined(PcSync.prefsForHub.get(PeerSync.NAME) ?: "your other device"); DictsCopy.start(); setStage(2) }
        else -> Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            Tile("Keep ${from ?: "it"} as the main device", true, "recommended", "This PC syncs through it. Nothing changes on your other devices.") {
                Button("Keep ${from ?: "it"}", primary = true) { next() }
            }
            Tile("Make this PC the main device", false, null, "This PC then has to stay on. Then pair your other devices with this PC (${PcHub.addresses.joinToString(" or ")}) in their sync settings.") {
                Button("Make this PC main") { PcHub.turnOn(); next() }
            }
        }
    }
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
                decorationBox = { inner -> Box { if (address.isEmpty()) Line("Address, e.g. 192.168.0.154", Look.mono.copy(fontSize = 15.sp)); inner() } })
            Button(if (finding) "Looking…" else "Find") {
                if (!finding) { finding = true; scope.launch { PcSync.find()?.let { address = it }; finding = false } }
            }
            Button(if (started) "Pairing…" else "Pair", primary = true) { if (!started && address.isNotBlank()) { failed = null; started = true; PcSync.pair(address) { err -> if (err == null) paired() else { failed = err; started = false } } } }
        }
        if (started) Line(PcSync.status, Look.body.copy(fontSize = 16.sp), maxLines = 2)
        else if (failed != null) Line("Couldn't pair: $failed. Check the address and that kumapie is open on the other device.", Look.body.copy(fontSize = 16.sp), maxLines = 2)
        else Line("Press Find to look for kumapie on your network, or type its address.", Look.mono)
        if (!started) Line("BACK", Look.caps(14.sp, Look.ink, true), Modifier.clicks { back() }.padding(vertical = 6.dp))
    }
}
