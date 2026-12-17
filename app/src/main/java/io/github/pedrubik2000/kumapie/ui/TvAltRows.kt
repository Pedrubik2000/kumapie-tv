package io.github.pedrubik2000.kumapie.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.relocation.BringIntoViewRequester
import androidx.compose.foundation.relocation.bringIntoViewRequester
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.tv.material3.Text
import io.github.pedrubik2000.kumapie.i18n.tr
import io.github.pedrubik2000.kumapie.lang.Alts
import io.github.pedrubik2000.kumapie.lang.Headword
import io.github.pedrubik2000.kumapie.lang.folded

internal class AltStop(val group: Int, val hw: Headword?, val hidden: List<Headword> = emptyList())

internal fun altKey(h: Headword) = h.expression + "|" + h.reading

internal fun altStops(alts: Alts?, expanded: Set<Int>, more: Boolean): List<AltStop> {
    if (alts == null || alts.none) return emptyList()
    val stops = ArrayList<AltStop>()
    if (more) stops += AltStop(MEANINGS, null)
    listOf(LONGER to alts.longer, SHORTER to alts.shorter, OTHER_READINGS to alts.readings, OTHER_WORDS to alts.words).forEach { (g, rows) ->
        val (shown, hidden) = folded(rows, g in expanded)
        shown.forEach { stops += AltStop(g, it) }
        if (hidden > 0) stops += AltStop(g, null, rows.drop(shown.size))
    }
    return stops
}

internal const val MEANINGS = -1

internal const val SHORTER = 0

internal const val OTHER_READINGS = 1

internal const val OTHER_WORDS = 2

internal const val LONGER = 3

internal fun dictsLabel(n: Int) = if (n == 1) tr("1 dict") else tr("%d dicts", n)

private fun altTitle(group: Int) = when (group) { LONGER -> tr("Longer"); SHORTER -> tr("Shorter"); OTHER_READINGS -> tr("Other readings"); else -> tr("Other words") }

@Composable
internal fun AltRows(ui: TvCardState, font: FontFamily?) {
    val stops = ui.stops
    val shown = remember { BringIntoViewRequester() }
    LaunchedEffect(ui.focus, ui.unfolded) { if (ui.focus >= 0) runCatching { shown.bringIntoView() } }
    var last = MEANINGS
    stops.forEachIndexed { i, s ->
        if (s.group == MEANINGS) return@forEachIndexed
        if (s.group != last) Caps(altTitle(s.group), color = Colors.accent, fontSize = 10.sp, modifier = Modifier.padding(top = 10.dp))
        last = s.group
        val on = i == ui.focus
        val ink = if (on) Color.Black else Colors.text
        val dim = if (on) Color.Black else Colors.dim
        val bg = Modifier.padding(top = 3.dp).then(if (on) Modifier.bringIntoViewRequester(shown) else Modifier).background(if (on) Colors.accent else block(6))
        if (s.hw == null) MoreRow(s.hidden.map { if (s.group == OTHER_READINGS) it.reading else it.expression }, ink, dim, bg)
        else if (on && ui.unfolded == altKey(s.hw)) Unfolded(s.hw, ui.info[altKey(s.hw)].orEmpty(), font, bg)
        else AltRow(s.hw, ui.info[altKey(s.hw)].orEmpty(), font, ink, dim, bg, ui.isUsed(s.hw))
    }
}

private fun pitchOf(h: Headword) = h.pitches.flatMap { it.second }.firstOrNull()

@Composable
private fun AltRow(h: Headword, sections: List<DictSection>, font: FontFamily?, ink: Color, dim: Color, modifier: Modifier, used: Boolean) {
    Row(modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 5.dp), horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
        if (used) Text("✓", color = ink, fontSize = 13.sp, fontWeight = FontWeight.Bold)
        Text(h.expression, color = ink, fontSize = 17.sp, fontWeight = FontWeight.Bold, fontFamily = font, maxLines = 1)
        if (h.reading != h.expression) PitchReading(h.reading, pitchOf(h), font, Modifier, 11.sp, dim)
        Text(sections.firstOrNull()?.lines?.firstOrNull().orEmpty().replace('\n', ' '), color = ink, fontSize = 12.sp, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
        Text(dictsLabel(sections.size) + " ▸", color = dim, fontFamily = LookFonts.mono, fontSize = 9.sp, maxLines = 1)
    }
}

@Composable
private fun Unfolded(h: Headword, sections: List<DictSection>, font: FontFamily?, modifier: Modifier) {
    Column(modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 5.dp)) {
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
            Text(h.expression, color = Color.Black, fontSize = 20.sp, fontWeight = FontWeight.Bold, fontFamily = font, maxLines = 1)
            if (h.reading != h.expression) PitchReading(h.reading, pitchOf(h), font, Modifier, 12.sp, Color.Black)
            Text(sections.firstOrNull()?.head.orEmpty(), color = Color.Black, fontFamily = LookFonts.mono, fontSize = 9.sp, maxLines = 1, modifier = Modifier.weight(1f), textAlign = androidx.compose.ui.text.style.TextAlign.End)
        }
        sections.firstOrNull()?.lines?.take(UNFOLDED_LINES)?.forEachIndexed { i, line ->
            Row(Modifier.padding(top = 4.dp)) {
                Text("${i + 1}", color = Color.Black, fontFamily = LookFonts.mono, fontSize = 11.sp, modifier = Modifier.padding(end = 10.dp))
                Text(line, color = Color.Black, fontSize = 13.sp, lineHeight = 18.sp)
            }
        }
    }
}

private const val UNFOLDED_LINES = 3

@Composable
private fun MoreRow(hidden: List<String>, ink: Color, dim: Color, modifier: Modifier) {
    Row(modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 5.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(tr("+%d more", hidden.size) + " · " + hidden.joinToString(" · "), color = ink, fontFamily = LookFonts.mono, fontSize = 10.sp,
            maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
        Text("▾", color = dim, fontSize = 10.sp)
    }
}

@Composable
internal fun AddLine(name: String) {
    Row(Modifier.padding(top = 9.dp), horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(tr("hold"), color = Colors.dim, fontFamily = LookFonts.mono, fontSize = 10.sp)
        Text("↑", color = Colors.text, fontFamily = LookFonts.mono, fontSize = 9.sp, modifier = Modifier.background(block(12)).padding(horizontal = 5.dp, vertical = 1.dp))
        Caps(tr("+ ADD · %s", name), color = Colors.text, fontSize = 10.sp)
    }
}

@Composable
internal fun RemoveLine() {
    Row(Modifier.padding(top = 9.dp), horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(tr("hold"), color = Colors.dim, fontFamily = LookFonts.mono, fontSize = 10.sp)
        Text("↑", color = Colors.text, fontFamily = LookFonts.mono, fontSize = 9.sp, modifier = Modifier.background(block(12)).padding(horizontal = 5.dp, vertical = 1.dp))
        Caps("− " + tr("Remove card"), color = Colors.text, fontSize = 10.sp)
    }
}
