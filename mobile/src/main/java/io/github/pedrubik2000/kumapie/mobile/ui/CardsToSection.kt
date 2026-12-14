package io.github.pedrubik2000.kumapie.mobile.ui

import android.content.SharedPreferences
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.pedrubik2000.kumapie.data.Lang
import io.github.pedrubik2000.kumapie.i18n.tr
import io.github.pedrubik2000.kumapie.lang.Cards
import io.github.pedrubik2000.kumapie.lang.CardsTo
import io.github.pedrubik2000.kumapie.lang.SrsCards
import io.github.pedrubik2000.kumapie.mobile.HachidoriMode
import io.github.pedrubik2000.kumapie.mobile.offline.Library
import io.github.pedrubik2000.kumapie.ui.Colors
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

internal val ankiPermissions = androidx.compose.runtime.mutableIntStateOf(0)

@Composable
internal fun rememberCardsTo(library: Library): Boolean {
    val wanted = rememberCardsToWanted(library.settings.prefs)
    val known = library.languages.of(Lang.JAPANESE).known
    val tick = ankiPermissions.intValue
    val real = remember(wanted, tick) { wanted && known.ankiApp()?.let { it != SrsCards.PKG } == true }
    return real
}

@Composable
internal fun rememberCardsToWanted(prefs: SharedPreferences): Boolean {
    var anki by remember { mutableStateOf(CardsTo.anki(prefs)) }
    DisposableEffect(prefs) {
        val follow = SharedPreferences.OnSharedPreferenceChangeListener { p, k -> if (k == CardsTo.KEY) anki = CardsTo.anki(p) }
        prefs.registerOnSharedPreferenceChangeListener(follow)
        onDispose { prefs.unregisterOnSharedPreferenceChangeListener(follow) }
    }
    return anki
}

@Composable
internal fun CardsToSection(library: Library) {
    val context = LocalContext.current
    val prefs = library.settings.prefs
    val anki = rememberCardsToWanted(prefs)
    val effective = rememberCardsTo(library)
    val known = remember { library.languages.of(Lang.JAPANESE).known }
    val scope = rememberCoroutineScope()
    var note by remember { mutableStateOf<String?>(null) }
    var mine by remember { mutableIntStateOf(0) }
    var copied by remember { mutableStateOf(CardsTo.copied(prefs)) }
    val ask = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { ankiPermissions.intValue++ }
    LaunchedEffect(anki, copied) { mine = if (anki && !copied) withContext(Dispatchers.IO) { runCatching { CardsTo.ownCount(context) }.getOrDefault(0) } else 0 }

    fun choose(toAnki: Boolean) {
        if (toAnki == anki) return
        val app = CardsTo.app(true, library.settings.ankiSource, Cards.get(context).installed(), false) { true }
        if (toAnki && app == null) { note = tr("No kuma3 Anki or AnkiDroid on this device."); return }
        note = null
        CardsTo.set(prefs, toAnki)
        if (toAnki && app != null && !known.hasPermission(app)) ask.launch(known.permission(app))
    }

    CapsLabel(tr("Cards go to"), androidx.compose.ui.Modifier, Colors.dim)
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        LookChip(!anki, { choose(false) }, { Text("kumapie") })
        LookChip(anki, { choose(true) }, { Text("Anki") })
    }
    Text(tr("Add to reviews and Hachidori's + send new cards here"), fontSize = 13.sp, color = Colors.dim)
    if (anki && !effective) {
        val installed = CardsTo.app(true, library.settings.ankiSource, Cards.get(context).installed(), false) { true } != null
        Text(if (installed) tr("Allow kumapie to use Anki to send cards there") else tr("No Anki app on this tablet: cards stay in kumapie"), fontSize = 13.sp, color = Colors.accent)
    }
    if (anki && HachidoriMode.presetFailed) Text(tr("Couldn't set Hachidori's Anki fields: open Hachidori settings › Anki."), fontSize = 13.sp, color = Colors.accent)
    if (effective && mine > 0) {
        LookButton(onClick = {
            val app = known.ankiApp() ?: return@LookButton
            note = tr("Copying…")
            scope.launch {
                note = withContext(Dispatchers.IO) { runCatching { CardsTo.copyAll(context, prefs, app) } }.fold({ r ->
                    copied = CardsTo.copied(prefs)
                    if (r.failed == 0) tr("Copied %1\$d cards to %2\$s", r.sent, Lang.JAPANESE.deck)
                    else tr("Copied %1\$d cards to %2\$s; %3\$d failed (%4\$s). Copy again to retry them.", r.sent, Lang.JAPANESE.deck, r.failed, r.first.orEmpty())
                }, { it.message })
            }
        }) { CapsText(tr("Copy my %d kumapie cards to Anki", mine)) }
        Text(tr("Once. They stay in kumapie, hidden while cards go to Anki"), fontSize = 13.sp, color = Colors.dim)
    }
    note?.let { Text(it, fontSize = 13.sp, color = Colors.dim) }
}
