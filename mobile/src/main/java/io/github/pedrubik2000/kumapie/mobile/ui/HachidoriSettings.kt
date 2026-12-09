package io.github.pedrubik2000.kumapie.mobile.ui

import android.app.Activity
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.pedrubik2000.hachidori.AnkiTarget
import io.github.pedrubik2000.hachidori.Hachidori
import io.github.pedrubik2000.kumapie.i18n.tr
import io.github.pedrubik2000.kumapie.mobile.HachidoriMode
import io.github.pedrubik2000.kumapie.ui.Colors
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch

private class HachidoriSwitch(private val activity: Activity?, private val context: android.content.Context, private val scope: CoroutineScope) {
    var on by mutableStateOf(Hachidori.get(context).enabled)
    var status by mutableStateOf<String?>(null)
    var toApp by mutableStateOf(Hachidori.get(context).ankiTarget == AnkiTarget.APP)
    var targetNote by mutableStateOf<String?>(null)

    fun mineTo(app: Boolean) {
        val a = activity ?: return
        if (app == toApp) return
        val ok = HachidoriMode.mineTo(a, app)
        if (ok) toApp = app
        targetNote = if (ok) null else tr("Couldn't set Hachidori's Anki fields: open Hachidori settings › Anki.")
    }

    fun turn(want: Boolean) {
        on = want
        Hachidori.get(context).enabled = want
        if (!want) { Hachidori.get(context).run { hidePopup(); activity?.let(::detach) }; status = null; return }
        status = tr("Downloading Hachidori…")
        scope.launch {
            HachidoriMode.install(context).fold(
                { status = null; activity?.let(HachidoriMode::attach) },
                { on = false; Hachidori.get(context).enabled = false; status = tr("Couldn't download Hachidori: %s", it.message ?: it.toString()) })
        }
    }

    @Composable
    fun Details() {
        status?.let { Text(it, fontSize = 13.sp, color = Colors.dim) }
        if (on && status == null && activity != null) {
            LookButton({ HachidoriMode.of(activity).openSettings(activity) }) { Text(tr("Open Hachidori settings")) }
        }
    }
}

@Composable
private fun rememberHachidoriSwitch(): HachidoriSwitch {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    return remember { HachidoriSwitch(context as? Activity, context, scope) }
}

@Composable
internal fun HachidoriSection(library: io.github.pedrubik2000.kumapie.mobile.offline.Library) {
    val h = rememberHachidoriSwitch()
    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        SwitchRow(tr("Hachidori popup when I tap a word"), { h.on }, h::turn)
        h.Details()
        if (h.on && h.status == null) {
            Text(tr("Cards you mine in Hachidori go to"), fontSize = 13.sp, color = Colors.dim)
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                LookChip(h.toApp, { h.mineTo(true) }, { Text("kumapie") })
                LookChip(!h.toApp, { h.mineTo(false) }, { Text(tr("kuma3 or AnkiDroid")) })
            }
            Text(h.targetNote ?: tr("With a computer linked in Hachidori settings, they go to Anki on the PC."), fontSize = 13.sp, color = Colors.dim)
        }
        LinelessCards(library)
    }
}

@Composable
internal fun PopupPage(caption: String, onContinue: () -> Unit) {
    val h = rememberHachidoriSwitch()
    PageHead(caption, tr("Popup"), tr("What opens when you tap a word. Hachidori is Yomitan's popup and can link to Anki on your computer. You can change it later in Settings › Hachidori."))
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        LookChip(!h.on, { h.turn(false) }, { Text(tr("kumapie's popup")) })
        LookChip(h.on, { h.turn(true) }, { Text("Hachidori") })
    }
    h.Details()
    StepBar {
        TextCaps(tr("Later"), onContinue)
        Pill(tr("Continue"), onContinue, primary = true)
    }
}
