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
import androidx.compose.material3.IconButton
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

/**
 * The word popup for many Yomitan dictionaries, laid out like Hachidori's (bee-san/hachidori, docs/assets): headword
 * tabs when the lookup found several words; a header with the reading and its pitch drawn over the word, a one-line
 * summary of the first meanings and 🔊; badges for frequency ranks and pitch patterns; chips per dictionary group
 * (only groups with a result); then one collapsible native card per dictionary in the user's order ([NativeEntry]).
 * The first [OPEN_FIRST] cards are open the first time; after that each dictionary stays open or closed the way it
 * was left.
 */
@Composable
fun YomitanPopup(library: Library, lang: Lang, headwords: List<Headword>, onSpeak: (Headword) -> Unit,
                 /** The word card: the meaning that fits the line, shown under the header ("In this line: to eat"). */
                 fitFor: ((Headword) -> String?)? = null,
                 /** The line the word is in (Japanese, the player): an AI box tops the cards with the Daijirin sense there. */
                 sentence: String? = null,
                 /** In the player's word card: a lower card list. */
                 compact: Boolean = false,
                 /** In a column of bounded height: the cards shrink to the height left (the buttons below stay visible). */
                 fit: Boolean = false,
                 /**
                  * The word card in landscape: two columns, the chips, header, then [side] (ratings, buttons) on the left
                  * and the cards on the right at the card's full height (user, 2026-10-13: meanings on a short screen).
                  */
                 side: (@Composable () -> Unit)? = null,
                 status: (@Composable () -> Unit)? = null) {
    if (headwords.isEmpty()) {
        Text(tr("Not in your %s dictionaries.", lang.displayName), color = Colors.dim, fontSize = 14.sp)
        side?.invoke()
        return
    }
    // Words looked up from inside a definition (Japanese): a stack, ← goes back.
    var nested by remember(headwords) { mutableStateOf<List<List<Headword>>>(emptyList()) }
    val shown = nested.lastOrNull() ?: headwords
    var selected by remember(shown) { mutableStateOf(0) }
    val hw = shown[selected.coerceIn(0, shown.lastIndex)]
    var group by remember(hw) { mutableStateOf<String?>(null) }
    val scope = androidx.compose.runtime.rememberCoroutineScope()
    val language = library.languages.of(lang)
    // The AI ✓ (user, 2026-11-14): a Daijirin entry with many or long senses gets a box over the cards, "loading" while
    // three cloud models vote on the PC (dojo-feed /api/sense), then the sense they agree on. The cards show meanwhile.
    var ai by remember(hw, sentence) { mutableStateOf<Ai?>(null) }
    if (sentence != null) androidx.compose.runtime.LaunchedEffect(hw, sentence) {
        val api = runCatching { library.api }.getOrNull() ?: return@LaunchedEffect
        val wanted = runCatching { api.sense(hw.expression, hw.reading, sentence, true).optBoolean("pick") }.getOrDefault(false)
        if (!wanted) return@LaunchedEffect
        ai = Ai(loading = true)
        val r = runCatching { api.sense(hw.expression, hw.reading, sentence, false) }.getOrNull()
        ai = Ai(r?.optJSONObject("sense"), failed = r == null)
    }

    val top = @Composable {
        if (shown.size > 1 || nested.isNotEmpty()) Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            if (nested.isNotEmpty()) GlassChip("←", false) { nested = nested.dropLast(1) }
            shown.forEachIndexed { i, h ->
                GlassChip(h.expression + if (h.reading.isNotBlank() && h.reading != h.expression) "  ${h.reading}" else "", i == selected) { selected = i }
            }
        }
        Column { Header(hw, onSpeak); if (nested.isEmpty()) status?.invoke() }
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
            // A tap in a definition (Japanese scans from there; spaced languages find nothing without a picked word).
            scope.launch {
                val found = runCatching { language.lookup(Tap(text, offset)) }.getOrDefault(emptyList())
                if (found.isNotEmpty() && found.first().expression != hw.expression) nested = nested + listOf(found)
            }
            Unit
        }
        // An entry link: its tab when the lookup found it, else look the word up.
        NativeEntry(library, lang, hw, group, ai, modifier, height,
            onOpen = { w -> shown.indexOfFirst { it.expression == w }.takeIf { it >= 0 }?.let { selected = it } ?: tap(w, 0) },
            onTapText = tap)
    }
    // In the word card: the popup's max height (Settings) and the screen's.
    val tall = minOf(androidx.compose.ui.platform.LocalConfiguration.current.screenHeightDp, library.settings.popupHeight)
    // The left column spreads over the cards' height (no empty space under the buttons).
    if (side != null) Row(Modifier.height(androidx.compose.foundation.layout.IntrinsicSize.Max), horizontalArrangement = Arrangement.spacedBy(14.dp)) {
        // Scrolls when it doesn't fit (a phone in landscape cut off the second rating row and Mine, 2026-10-14).
        Column(Modifier.weight(1f).fillMaxHeight().verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.SpaceBetween) { top(); side() }
        // Less the screen margins and the card's padding; the card's height clamps it further.
        cards(Modifier.weight(1.2f), (tall - 76).coerceAtLeast(140))
    } else Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        top()
        // Less the chips, header and buttons above and below.
        cards(if (fit) Modifier.weight(1f, fill = false) else Modifier, if (compact) (tall - 270).coerceAtLeast(140) else 520)
    }
}

/** Reading with pitch over the word, then frequency, pitch and IPA badges on the same line, 🔊. */
@Composable
internal fun Header(hw: Headword, onSpeak: (Headword) -> Unit) {
    val downsteps = hw.pitches.flatMap { it.second }.distinct()
    val badges = buildList {
        hw.terms.flatMap { it.ipa }.distinct().take(2).forEach { add(it) }
        val kana = hw.reading.ifBlank { hw.expression }
        downsteps.take(3).forEach { add("$kana [$it] ${pattern(morae(kana).size, it)}") }
        if (hw.frequencies.isNotEmpty()) add(tr("Freq ") + hw.frequencies.take(3).joinToString(" · ") { Regex("""\d+""").find(it.second)?.value ?: it.second } +
            if (hw.frequencies.size > 3) "  +${hw.frequencies.size - 3}" else "")
    }
    // No meaning summary here: the cards below have the meanings (user, 2026-10-13).
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        Column {
            // Kana words too when there is a pitch (もう: the line over it is the point).
            val kana = hw.reading.ifBlank { hw.expression }
            if (kana != hw.expression || downsteps.isNotEmpty()) PitchReading(kana, downsteps.firstOrNull())
            Text(hw.expression, fontSize = 40.sp, lineHeight = 46.sp, fontWeight = androidx.compose.ui.text.font.FontWeight.Bold, color = Colors.text)
        }
        Row(Modifier.weight(1f).horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            badges.forEach { b ->
                Text(b, fontSize = 12.sp, color = Colors.text, modifier = Modifier.background(block(12))
                    .padding(horizontal = 6.dp, vertical = 1.dp))
            }
        }
        IconButton(onClick = { onSpeak(hw) }) { Icon(Icons.AutoMirrored.Filled.VolumeUp, tr("Say it")) }
    }
}

/** "LHH" for [n] morae with the downstep after mora [down] (0 = heiban). */
private fun pattern(n: Int, down: Int) = (0 until n).joinToString("") { if (high(it, down)) "H" else "L" }

/** The reading in kana with the pitch drawn over it: a line over high morae and a drop after the accented one. */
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

// Pitch: shared with the TV's word card (lang JapaneseLookup).
private fun high(i: Int, n: Int) = io.github.pedrubik2000.kumapie.lang.JapaneseLookup.high(i, n)
private fun morae(kana: String) = io.github.pedrubik2000.kumapie.lang.JapaneseLookup.morae(kana)

/**
 * A dictionary as a reader names it: "sankoku8-gpt-5.6-luna en-jp" -> "Sankoku", "Jitendex.org [2026-10-03]" ->
 * "Jitendex", "JMdict" stays (the import's name is a file name). A name not in Latin letters stays as it is.
 */
internal fun shortDictName(dict: String): String = io.github.pedrubik2000.kumapie.lang.WordCard.shortDictName(dict)
