package io.github.pedrubik2000.kumapie.ui

import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import io.github.pedrubik2000.kumapie.data.Lang
import io.github.pedrubik2000.kumapie.data.Settings
import io.github.pedrubik2000.kumapie.i18n.tr
import io.github.pedrubik2000.kumapie.lang.AnkiConnect
import io.github.pedrubik2000.kumapie.lang.CardMedia
import io.github.pedrubik2000.kumapie.lang.Cards
import io.github.pedrubik2000.kumapie.lang.DeviceSync
import io.github.pedrubik2000.kumapie.lang.CardsTo
import io.github.pedrubik2000.kumapie.lang.HubAnki
import io.github.pedrubik2000.kumapie.lang.Progress
import io.github.pedrubik2000.kumapie.lang.cardCount
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File

@Composable
internal fun rememberCardsToAnki(settings: Settings): Boolean {
    var anki by remember { mutableStateOf(CardsTo.anki(settings.prefs)) }
    DisposableEffect(settings.prefs) {
        val listener = android.content.SharedPreferences.OnSharedPreferenceChangeListener { p, k -> if (k == CardsTo.KEY) anki = CardsTo.anki(p) }
        settings.prefs.registerOnSharedPreferenceChangeListener(listener)
        onDispose { settings.prefs.unregisterOnSharedPreferenceChangeListener(listener) }
    }
    return anki
}

@Composable
internal fun CardsToRows(settings: Settings, modifier: androidx.compose.ui.Modifier = androidx.compose.ui.Modifier) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val anki = rememberCardsToAnki(settings)
    var copied by remember { mutableStateOf(settings.prefs.getBoolean(HubAnki.COPIED, false)) }
    var mine by remember { mutableStateOf<List<AnkiConnect.Note>>(emptyList()) }
    var status by remember { mutableStateOf("") }
    var busy by remember { mutableStateOf(false) }
    LaunchedEffect(anki, copied) {
        if (anki && !copied) mine = withContext(Dispatchers.IO) {
            runCatching { AnkiConnect.Own({ Cards.get(context).srs.own(Lang.JAPANESE) }, CardMedia.dir(context), File(context.cacheDir, "tmp")).notes(null) }.getOrDefault(emptyList())
        }
    }
    StepperRow(tr("Cards go to"), tr("Where new cards from videos are kept"), if (anki) "Anki" else "kumapie", modifier) { CardsTo.set(settings.prefs, !anki) }
    if (!anki) return
    SetNote(tr("Sent to the Anki of the main device. Your kumapie cards stay here, hidden, and come back if you switch."))
    if (mine.isNotEmpty() && !copied) ActionRow(tr("Copy my %s to Anki", cardCount(mine.size)), tr("Once. Cards already in Anki are skipped."), if (busy) tr("Copying…") else tr("Copy")) {
        if (busy) return@ActionRow
        busy = true
        status = tr("Copying…")
        scope.launch(Dispatchers.IO) {
            val peer = DeviceSync.with(settings)
            val r = if (peer == null) null else HubAnki.copyAll(mine.map { it.fields to it.tags.joinToString(" ") }) { f, t ->
                HubAnki.send(DeviceSync.withPort(peer.address), Progress.of(context).device, peer.secret, f, t, CardMedia.dir(context))
            }
            status = when {
                r == null -> tr("No main device paired")
                r.failed == 0 -> tr("Copied %s to Anki", cardCount(r.sent)) + if (r.skipped > 0) tr(" (%d already there)", r.skipped) else ""
                else -> tr("%d of your cards weren't copied: %s", r.failed, r.first.orEmpty())
            }
            if (r != null && r.failed == 0) { settings.prefs.edit().putBoolean(HubAnki.COPIED, true).apply(); copied = true }
            busy = false
        }
    }
    if (status.isNotEmpty()) SetStatus(status)
}
