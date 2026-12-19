package io.github.pedrubik2000.kumapie.mobile.ui

import android.app.Activity
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.sp
import io.github.pedrubik2000.hachidori.Hachidori
import io.github.pedrubik2000.kumapie.i18n.tr
import io.github.pedrubik2000.kumapie.mobile.HachidoriMode
import io.github.pedrubik2000.kumapie.ui.Colors
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch

private class HachidoriReady(private val activity: Activity?, private val context: android.content.Context, private val scope: CoroutineScope) {
    var status by mutableStateOf<String?>(null)
    fun ensure() {
        Hachidori.get(context).enabled = true
        if (HachidoriMode.on(context)) return
        status = tr("Downloading Hachidori…")
        scope.launch {
            HachidoriMode.install(context).fold(
                { status = null; activity?.let { HachidoriMode.attach(it); HachidoriMode.route(it) } },
                { status = tr("Couldn't download Hachidori: %s", it.message ?: it.toString()) })
        }
    }
}

@Composable
private fun rememberHachidoriReady(): HachidoriReady {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val h = remember { HachidoriReady(context.activity(), context, scope) }
    LaunchedEffect(Unit) { h.ensure() }
    return h
}

@Composable
internal fun HachidoriRow(library: io.github.pedrubik2000.kumapie.mobile.offline.Library) {
    val h = rememberHachidoriReady()
    val activity = LocalContext.current.activity()
    OpenRow(tr("Open Hachidori settings"), h.status ?: "Hachidori", enabled = h.status == null && activity != null) {
        activity?.let { HachidoriMode.of(it).openSettings(it) }
    }
    if (!rememberCardsTo(library)) LinelessCards(library)
}

@Composable
internal fun PopupPage(caption: String, onContinue: () -> Unit) {
    val h = rememberHachidoriReady()
    PageHead(caption, tr("Popup"), tr("What opens when you tap a word: Hachidori, Yomitan's popup. It can link to Anki on your computer."))
    h.status?.let { Text(it, fontSize = 13.sp, color = Colors.dim) }
    StepBar {
        Pill(tr("Continue"), onContinue, primary = true)
    }
}
