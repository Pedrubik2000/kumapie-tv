package io.github.pedrubik2000.kumapie.mobile.ui

import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.sp
import io.github.pedrubik2000.kumapie.i18n.tr
import io.github.pedrubik2000.kumapie.lang.DeviceSync
import io.github.pedrubik2000.kumapie.ui.Colors
import io.github.pedrubik2000.kumapie.ui.rememberNow
import kotlinx.coroutines.delay

@Composable
internal fun AllowPrompt(hold: Boolean, onSettings: () -> Unit, paceMs: Long = 10_000, clock: () -> Long = System::currentTimeMillis) {
    val context = LocalContext.current
    val raw = DeviceSync.asking.collectAsState().value
    val now = rememberNow(raw.isNotEmpty(), clock = clock)
    val asking = DeviceSync.live(raw, now)
    val conflicts by DeviceSync.conflicts.collectAsState()
    val later = rememberSaveable { mutableStateListOf<String>() }
    val pending = asking.filter { "${it.device}/${it.code}" !in later }
    val flood = pending.size > MANY
    val cand = pending.firstOrNull().takeIf { !flood }
    var open by remember { mutableStateOf<DeviceSync.Asking?>(null) }
    var cool by remember { mutableStateOf(false) }
    LaunchedEffect(cand, hold, cool) {
        open = when {
            hold || cand == null -> null
            cand === open -> cand
            cool -> null
            else -> cand.also { cool = true }
        }
    }
    LaunchedEffect(cool) { if (cool) { delay(paceMs); cool = false } }
    val name = conflicts.firstOrNull().takeIf { !hold }
    val a = open
    // key: a new sheet state per prompt, else a swiped-away (Hidden) state is reused and the next prompt never shows.
    if (name != null) androidx.compose.runtime.key(name) { LookDialog(null, { DeviceSync.dismissConflict(name) }, body = { Prompt(DeviceSync.conflictLine(name)) },
        buttons = { Pill(tr("OK"), { DeviceSync.dismissConflict(name) }, primary = true) }) }
    else if (flood && !hold) LookDialog(null, { later += pending.map { "${it.device}/${it.code}" } },
        body = { Prompt(tr("Several devices are asking to pair. Check the codes in Settings › Sync.")) },
        buttons = {
            Pill(tr("OK"), { later += pending.map { "${it.device}/${it.code}" } })
            Pill(tr("Open Settings"), { later += pending.map { "${it.device}/${it.code}" }; onSettings() }, primary = true)
        })
    else if (a != null) androidx.compose.runtime.key("${a.device}/${a.code}") { LookDialog(null, { later += "${a.device}/${a.code}" },
        body = { Prompt(tr("%1\$s wants to pair. Code %2\$s.", a.device, a.code)) },
        buttons = {
            Pill(tr("Not now"), { later += "${a.device}/${a.code}" })
            Pill(tr("Allow"), { DeviceSync.allow(context, a) }, primary = true)
        }) }
}

@Composable
private fun Prompt(text: String) = Text(text, color = Colors.text, fontSize = 17.sp)

private const val MANY = 3
