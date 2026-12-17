package io.github.pedrubik2000.kumapie.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.tv.material3.Text
import io.github.pedrubik2000.kumapie.data.Lang
import io.github.pedrubik2000.kumapie.data.Settings
import io.github.pedrubik2000.kumapie.i18n.tr
import io.github.pedrubik2000.kumapie.lang.ColourDevice
import io.github.pedrubik2000.kumapie.lang.ColourJiten
import io.github.pedrubik2000.kumapie.lang.ColourSources
import io.github.pedrubik2000.kumapie.lang.Jiten
import io.github.pedrubik2000.kumapie.lang.Language

private const val JITEN = "jiten"
private const val KUMAHON = "kumahon"
private const val ANKI = "anki"

@Composable
internal fun TvColourSources(settings: Settings, language: Language) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val sources = remember { ColourSources(context, settings, listOf(language), scope) }
    val jiten = remember { ColourJiten(language.known, scope).takeIf { language.lang == Lang.JAPANESE } }
    var open by remember { mutableStateOf<String?>(if (jiten != null) JITEN else null) }
    val importFocus = remember { FocusRequester() }
    var focusImport by remember { mutableIntStateOf(0) }
    val checkFocus = remember { FocusRequester() }
    var focusCheck by remember { mutableIntStateOf(0) }
    LifecycleResumeEffect(Unit) {
        sources.resumed()
        onPauseOrDispose {}
    }
    LaunchedEffect(focusImport) { if (focusImport > 0) runCatching { importFocus.requestFocus() } }
    LaunchedEffect(focusCheck) { if (focusCheck > 0) runCatching { checkFocus.requestFocus() } }
    fun expand(key: String) { open = if (open == key) null else key }
    Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(6.dp)) {
        if (jiten != null) {
            TvJitenRow(jiten, open == JITEN, importFocus, checkFocus, onConfirmed = { focusCheck++ }, onTick = {
                open = JITEN
                if (jiten.tick()) focusImport++
            }, onExpand = { expand(JITEN) })
        }
        if (ColourDevice.kumahonPaired(settings)) {
            TvSourceRow("kumahon", tr("Known words and marks come from the sync"), checked = true, expanded = open == KUMAHON,
                count = tr("via sync"), canTick = false, onTick = {}, onExpand = { expand(KUMAHON) }) {
                Text(tr("Words and marks arrive when kumahon syncs with this device."), color = Colors.dim, fontSize = 14.sp)
            }
        }
        val total = remember(sources.states.sumOf { it.collectAsState().value.count }) { language.known.elsewhereAnki.size }
        TvSourceRow(tr("Anki on your other devices"), tr("Known words from the Anki of your phone, tablet or PC, by sync"), checked = total > 0, expanded = open == ANKI,
            count = if (total > 0) tr("%s known", "%,d".format(total)) else tr("via sync"), canTick = false, onTick = {}, onExpand = { expand(ANKI) }) {
            Text(tr("Turn on Anki on a phone, tablet or PC: its known words arrive here when it syncs."), color = Colors.dim, fontSize = 14.sp)
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun TvJitenRow(jiten: ColourJiten, expanded: Boolean, importFocus: FocusRequester, checkFocus: FocusRequester, onConfirmed: () -> Unit, onTick: () -> Unit, onExpand: () -> Unit) {
    TvSourceRow(tr("Most common words (Jiten)"), jiten.subtitle, checked = jiten.on, expanded = expanded, checkModifier = Modifier.focusRequester(checkFocus),
        onTick = { onTick() }, onExpand = onExpand) {
        if (jiten.confirming) {
            Text(tr("Remove %d imported words on every synced device?", jiten.imported), color = Colors.text, fontSize = 14.sp)
            FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                TvChip(tr("Remove"), false) {
                    jiten.remove()
                    onConfirmed()
                }
                TvChip(tr("Keep"), false) {
                    jiten.keep()
                    onConfirmed()
                }
            }
        }
        Text(tr("Count the top N words as known"), color = Colors.dim, fontSize = 14.sp)
        FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            ColourJiten.TOPS.forEach { n -> TvChip("%,d".format(n), jiten.top == n) { jiten.top = n } }
        }
        Text(tr("Also:"), color = Colors.dim, fontSize = 14.sp)
        FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Jiten.SETS.forEach { (slug, name) -> TvChip(tr(name), jiten.sets[slug] == true) { jiten.sets[slug] = jiten.sets[slug] != true } }
            TvChip(tr("Import now"), false, Modifier.focusRequester(importFocus)) { jiten.importNow() }
        }
        if (jiten.fromSync) Text(tr("This replaces the %d words from your other device", jiten.imported), color = Colors.dim, fontSize = 14.sp)
    }
}

