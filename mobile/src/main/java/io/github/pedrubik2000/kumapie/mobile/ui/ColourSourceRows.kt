package io.github.pedrubik2000.kumapie.mobile.ui

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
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
import io.github.pedrubik2000.kumapie.data.AnkiSource
import io.github.pedrubik2000.kumapie.data.Lang
import io.github.pedrubik2000.kumapie.i18n.tr
import io.github.pedrubik2000.kumapie.lang.ColourDevice
import io.github.pedrubik2000.kumapie.lang.ColourJiten
import io.github.pedrubik2000.kumapie.lang.ColourSources
import io.github.pedrubik2000.kumapie.lang.Language
import io.github.pedrubik2000.kumapie.mobile.offline.Library
import io.github.pedrubik2000.kumapie.ui.Colors

@Composable
internal fun ColourSourceList(library: Library, learning: List<Language>) {
    val settings = library.settings
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val sources = remember { ColourSources(context, settings, learning, scope) }
    val japanese = learning.firstOrNull { it.lang == Lang.JAPANESE }
    val jiten = remember { japanese?.let { ColourJiten(it.known, scope) } }
    var open by remember { mutableStateOf<String?>(if (jiten != null) JITEN else null) }
    val importFocus = remember { FocusRequester() }
    var focusImport by remember { mutableIntStateOf(0) }
    val activity = context.activity()
    val ask = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        sources.answered(granted) { activity?.shouldShowRequestPermissionRationale(it) }
    }
    fun tick() { sources.toggle()?.let(ask::launch) }
    LifecycleResumeEffect(Unit) {
        sources.resumed()
        onPauseOrDispose {}
    }
    LaunchedEffect(sources.loadKey) { sources.load() }
    fun allow() { sources.select(sources.choice)?.let(ask::launch) }
    LaunchedEffect(focusImport) { if (focusImport > 0) runCatching { importFocus.requestFocus() } }
    fun expand(key: String) { open = if (open == key) null else key }

    Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
        if (jiten != null) Box(Modifier.background(io.github.pedrubik2000.kumapie.ui.block(6))) {
            JitenRow(jiten, open == JITEN, importFocus, onTick = {
                open = JITEN
                if (jiten.tick()) focusImport++
            }, onExpand = { expand(JITEN) })
        }
        if (ColourDevice.kumahonPaired(settings)) Box(Modifier.background(io.github.pedrubik2000.kumapie.ui.block(6))) {
            ColourSourceRow("熊", Colors.accent, "kumahon", tr("Known words and marks come from the sync"), checked = true, expanded = open == KUMAHON,
                count = tr("via sync"), canTick = false, onTick = {}, onExpand = { expand(KUMAHON) }) {
                Text(tr("Words and marks arrive when kumahon syncs with this device."), color = Glass.dim, fontSize = 13.sp)
            }
        }
        Box(Modifier.background(io.github.pedrubik2000.kumapie.ui.block(6))) {
            AnkiRow(sources, settings, open == ANKI, { tick() }, { allow() }, { expand(ANKI) })
        }
    }
    if (sources.said.isNotEmpty()) Text(sources.said, color = Colors.text, fontSize = 14.sp)
    if (sources.blocked) LookButton(onClick = { context.startActivity(settingsIntent(context)) }) { CapsText(tr("Open kumapie's settings in Android")) }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun JitenRow(jiten: ColourJiten, expanded: Boolean, importFocus: FocusRequester, onTick: () -> Unit, onExpand: () -> Unit) {
    ColourSourceRow("辞", Glass.accent.copy(alpha = 0.35f), tr("Most common words (Jiten)"), jiten.subtitle, checked = jiten.on, expanded = expanded,
        onTick = { onTick() }, onExpand = onExpand) {
        if (jiten.confirming) {
            Text(tr("Remove %d imported words on every synced device?", jiten.imported), color = Colors.text, fontSize = 14.sp)
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                LookButton(onClick = jiten::remove) { CapsText(tr("Remove")) }
                LookButton(onClick = jiten::keep) { CapsText(tr("Keep")) }
            }
        }
        Text(tr("Count the top N words as known"), color = Glass.dim, fontSize = 13.sp)
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            ColourJiten.TOPS.forEach { n ->
                LookChip(selected = jiten.top == n, onClick = { jiten.top = n }, label = { Text("%,d".format(n)) })
            }
        }
        Text(tr("Also:"), color = Glass.dim, fontSize = 13.sp)
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            io.github.pedrubik2000.kumapie.lang.Jiten.SETS.forEach { (slug, name) ->
                LookChip(selected = jiten.sets[slug] == true, role = androidx.compose.ui.semantics.Role.Checkbox, onClick = { jiten.sets[slug] = jiten.sets[slug] != true }, label = { Text(tr(name)) })
            }
        }
        LookButton(enabled = !jiten.busy, onClick = jiten::importNow, modifier = Modifier.padding(top = 4.dp).focusRequester(importFocus)) { CapsText(tr("Import now")) }
        if (jiten.fromSync) Text(tr("This replaces the %d words from your other device", jiten.imported), color = Glass.dim, fontSize = 13.sp)
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun AnkiRow(sources: ColourSources, settings: io.github.pedrubik2000.kumapie.data.Settings, expanded: Boolean,
                    onTick: () -> Unit, onAllow: () -> Unit, onExpand: () -> Unit) {
    val pkg = sources.installed
    val active = sources.on
    val total = sources.states.sumOf { it.collectAsState().value.count }
    val first = sources.languages.first().lang
    val subtitle = when {
        pkg == null -> tr("No AnkiDroid or kuma3 on this device")
        active -> tr("%1\$s · deck %2\$s · field %3\$s", ankiName(pkg), settings.ankiDecks(first).joinToString(", "), settings.ankiWordField(first))
        else -> ankiName(pkg)
    }
    ColourSourceRow("A", Colors.due.copy(alpha = 0.55f), tr("Anki on this device"), subtitle, checked = active,
        expanded = expanded, count = if (pkg == null) null else if (active) tr("%s known", "%,d".format(total)) else tr("Not used"),
        dimCount = !active, onTick = { onTick() }, onExpand = onExpand) {
        when {
            pkg == null -> Text(tr("Install AnkiDroid on this device to use it."), color = Glass.dim, fontSize = 13.sp)
            !active -> Text(tr("Tick it to read its cards."), color = Glass.dim, fontSize = 13.sp)
            else -> {
                Text(tr("A word is known when its card's interval is at least:"), color = Glass.dim, fontSize = 13.sp)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    AnkiSource.DAY_CHOICES.forEach { d ->
                        LookChip(selected = sources.days == d, onClick = { sources.knownAfter(d) }, label = { Text(tr("%d days", d)) })
                    }
                }
                ColourAnkiSettings(sources, settings, onAllow = onAllow)
            }
        }
    }
}

internal fun ankiName(pkg: String) = if (pkg == "com.ichi2.anki") "AnkiDroid" else "kuma3"

private const val JITEN = "jiten"
private const val KUMAHON = "kumahon"
private const val ANKI = "anki"
