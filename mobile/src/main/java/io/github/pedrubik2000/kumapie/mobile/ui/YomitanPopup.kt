package io.github.pedrubik2000.kumapie.mobile.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.VolumeUp
import androidx.compose.material3.Icon
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.graphics.Color
import io.github.pedrubik2000.kumapie.lang.JapaneseAudio
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.pedrubik2000.kumapie.ui.block
import io.github.pedrubik2000.kumapie.data.Lang
import io.github.pedrubik2000.kumapie.lang.Headword
import io.github.pedrubik2000.kumapie.lang.Tap
import io.github.pedrubik2000.kumapie.mobile.offline.Library
import io.github.pedrubik2000.kumapie.ui.Colors
import kotlinx.coroutines.launch
import io.github.pedrubik2000.kumapie.i18n.tr

@Composable
fun YomitanPopup(library: Library, lang: Lang, headwords: List<Headword>, onSpeak: (Headword) -> Unit,
                 fitFor: ((Headword) -> String?)? = null,
                 sentence: String? = null,
                 compact: Boolean = false,
                 fit: Boolean = false,
                 side: (@Composable () -> Unit)? = null,
                 status: (@Composable () -> Unit)? = null) {
    if (headwords.isEmpty()) {
        Text(tr("Not in your %s dictionaries.", lang.displayName), color = Colors.dim, fontSize = 14.sp)
        side?.invoke()
        return
    }
    var nested by remember(headwords) { mutableStateOf<List<List<Headword>>>(emptyList()) }
    val shown = nested.lastOrNull() ?: headwords
    var selected by remember(shown) { mutableStateOf(0) }
    val hw = shown[selected.coerceIn(0, shown.lastIndex)]
    var group by remember(hw) { mutableStateOf<String?>(null) }
    val scope = androidx.compose.runtime.rememberCoroutineScope()
    val language = library.languages.of(lang)

    val top = @Composable {
        if (shown.size > 1 || nested.isNotEmpty()) Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            if (nested.isNotEmpty()) GlassChip("←", false) { nested = nested.dropLast(1) }
            shown.forEachIndexed { i, h ->
                GlassChip(h.expression + if (h.reading.isNotBlank() && h.reading != h.expression) "  ${h.reading}" else "", i == selected) { selected = i }
            }
        }
        Column {
            Header(hw, onSpeak, library.languages.japanese.audio, library.settings.frequencyStyle)
            if (nested.isEmpty()) status?.invoke()
        }
        fitFor?.let { f -> remember(hw) { f(hw) } }?.let {
            Text(tr("In this line: %s", it), color = Colors.text, fontSize = 16.sp, fontWeight = androidx.compose.ui.text.font.FontWeight.SemiBold,
                maxLines = 2, overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis)
        }
        val dicts = remember(hw) { hw.terms.flatMap { it.glossaries }.map { it.dict }.distinct() }
        val groups = remember(hw) { dicts.map { library.yomitan.groupOf(lang, it) }.filter { it.isNotBlank() }.distinct() }
        if (groups.size > 1) Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            GlassChip(tr("All %d", dicts.size).uppercase(), group == null) { group = null }
            groups.forEach { g ->
                GlassChip("$g ${dicts.count { library.yomitan.groupOf(lang, it) == g }}".uppercase(), group == g) { group = g }
            }
        }
    }
    val cards = @Composable { modifier: Modifier, height: Int ->
        val tap = { text: String, offset: Int ->
            scope.launch {
                val found = runCatching { language.lookup(Tap(text, offset)) }.getOrDefault(emptyList())
                if (found.isNotEmpty() && found.first().expression != hw.expression) nested = nested + listOf(found)
            }
            Unit
        }
        NativeEntry(library, lang, hw, group, modifier, height,
            onOpen = { w -> shown.indexOfFirst { it.expression == w }.takeIf { it >= 0 }?.let { selected = it } ?: tap(w, 0) },
            onTapText = tap)
    }
    val tall = minOf(androidx.compose.ui.platform.LocalConfiguration.current.screenHeightDp, library.settings.popupHeight)
    if (side != null) Row(Modifier.height(androidx.compose.foundation.layout.IntrinsicSize.Max), horizontalArrangement = Arrangement.spacedBy(14.dp)) {
        Column(Modifier.weight(1f).fillMaxHeight().verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.SpaceBetween) { top(); side() }
        cards(Modifier.weight(1.2f), (tall - 76).coerceAtLeast(140))
    } else Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        top()
        cards(if (fit) Modifier.weight(1f, fill = false) else Modifier, if (compact) (tall - 270).coerceAtLeast(140) else 520)
    }
}

@Composable
internal fun Header(hw: Headword, onSpeak: (Headword) -> Unit, audio: JapaneseAudio, frequencyStyle: String) {
    val byList = frequencyStyle == "lists"
    val frequency = @Composable {
        io.github.pedrubik2000.kumapie.ui.FrequencyLine(hw.frequencies, frequencyStyle, hw.expression.any { it in '一'..'鿿' || it == '々' }, 12.sp)
    }
    val downsteps = hw.pitches.flatMap { it.second }.distinct()
    val badges = buildList {
        hw.terms.flatMap { it.ipa }.distinct().take(2).forEach { add(it) }
        val kana = hw.reading.ifBlank { hw.expression }
        downsteps.take(3).forEach { add("$kana [$it] ${pattern(morae(kana).size, it)}") }
    }
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        Column {
            val kana = hw.reading.ifBlank { hw.expression }
            if (kana != hw.expression || downsteps.isNotEmpty()) PitchReading(kana, downsteps.firstOrNull())
            Text(hw.expression, fontSize = 40.sp, lineHeight = 46.sp, fontWeight = androidx.compose.ui.text.font.FontWeight.Bold, color = Colors.text)
            if (!byList) frequency()
        }
        Row(Modifier.weight(1f).horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            badges.forEach { b ->
                Text(b, fontSize = 12.sp, color = Colors.text, modifier = Modifier.background(block(12))
                    .padding(horizontal = 6.dp, vertical = 1.dp))
            }
        }
        SpeakButton(hw, onSpeak, audio)
    }
    if (byList) Row(Modifier.horizontalScroll(rememberScrollState())) { frequency() }
}

@Composable
private fun SpeakButton(hw: Headword, onSpeak: (Headword) -> Unit, audio: JapaneseAudio) {
    val scope = rememberCoroutineScope()
    var list by remember(hw) { mutableStateOf<List<io.github.pedrubik2000.kumapie.lang.AudioSources.Candidate>?>(null) }
    var open by remember { mutableStateOf(false) }
    Box {
        Box(Modifier.size(48.dp).combinedClickable(onLongClick = {
            open = true
            if (list == null) scope.launch { list = audio.recordings(hw.expression, hw.reading) }
        }) { onSpeak(hw) }, contentAlignment = Alignment.Center) { Icon(Icons.AutoMirrored.Filled.VolumeUp, tr("Say it")) }
        DropdownMenu(open, { open = false }, containerColor = Color.Black) {
            val got = list
            when {
                got == null -> DropdownMenuItem(text = { Text(tr("Looking it up…"), color = Colors.dim) }, onClick = {}, enabled = false)
                got.isEmpty() -> DropdownMenuItem(text = { Text(tr("No recording found"), color = Colors.dim) }, onClick = {}, enabled = false)
                else -> got.forEach { c -> DropdownMenuItem(text = { Text(c.name, color = Colors.text) }, onClick = { scope.launch { audio.play(c) } }) }
            }
        }
    }
}

private fun pattern(n: Int, down: Int) = (0 until n).joinToString("") { if (high(it, down)) "H" else "L" }

@Composable
private fun PitchReading(reading: String, downstep: Int?) {
    val morae = morae(reading)
    Row {
        morae.forEachIndexed { i, m ->
            val high = downstep != null && high(i, downstep)
            val drop = downstep != null && downstep > 0 && i == downstep - 1
            Text(m, fontSize = 20.sp, color = Colors.dim, modifier = Modifier.padding(top = 4.dp).drawBehind {
                if (high) drawLine(Colors.accent, Offset(0f, 0f), Offset(size.width, 0f), 3f)
                if (drop) drawLine(Colors.accent, Offset(size.width, 0f), Offset(size.width, size.height * 0.45f), 3f)
            })
        }
    }
}

private fun high(i: Int, n: Int) = io.github.pedrubik2000.kumapie.lang.JapaneseLookup.high(i, n)
private fun morae(kana: String) = io.github.pedrubik2000.kumapie.lang.JapaneseLookup.morae(kana)

internal fun shortDictName(dict: String): String = io.github.pedrubik2000.kumapie.lang.WordChoices.shortDictName(dict)
