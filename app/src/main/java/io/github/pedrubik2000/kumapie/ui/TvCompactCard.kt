package io.github.pedrubik2000.kumapie.ui

import androidx.compose.foundation.Image
import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.unit.TextUnit
import io.github.pedrubik2000.kumapie.lang.Alts
import io.github.pedrubik2000.kumapie.lang.Headword
import androidx.compose.ui.layout.AlignmentLine
import androidx.compose.ui.layout.FirstBaseline
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.layout.Placeable
import androidx.compose.ui.layout.layout
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.Constraints
import io.github.pedrubik2000.kumapie.lang.JapaneseLookup
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.tv.material3.Text
import io.github.pedrubik2000.kumapie.data.Word
import io.github.pedrubik2000.kumapie.i18n.tr
import io.github.pedrubik2000.kumapie.player.CardMove
import io.github.pedrubik2000.kumapie.player.cardMove
import io.github.pedrubik2000.kumapie.player.Action
import kotlinx.coroutines.launch
import kotlin.math.roundToInt

internal class TvCardState {
    var open by mutableStateOf(false)
    var more by mutableStateOf(false)
    var alts by mutableStateOf<Alts?>(null)
    var info by mutableStateOf(emptyMap<String, List<DictSection>>())
    var expanded by mutableStateOf(emptySet<Int>())
    var focus by mutableIntStateOf(-1)
    var unfolded by mutableStateOf<String?>(null)
    val stops get() = altStops(alts, expanded, more)

    fun reset() {
        alts = null
        info = emptyMap()
        expanded = emptySet()
        focus = -1
        unfolded = null
    }

    fun focusedHead(): Headword? = stops.getOrNull(focus)?.hw

    fun activate() {
        val stop = stops.getOrNull(focus) ?: return
        when {
            stop.group == MEANINGS -> { open = true; focus = -1 }
            stop.hw == null -> expanded += stop.group
            else -> unfolded = altKey(stop.hw).takeIf { it != unfolded }
        }
    }
}

internal class TvCardWord(val expression: String, val reading: String, val mark: Boolean, val state: Pair<String, Color>, val font: String, val sense: String = "", val pitch: Int? = null,
    val frequencies: List<Pair<String, String>> = emptyList(), val frequencyStyle: String = "bar", val face: ImageBitmap? = null)

internal fun cardState(word: Word, form: String): Pair<String, Color> {
    val (label, color) = formStatus(word, form)
    return (label + lookedUp(word).replace("  ·  ", " · ")) to color
}

private const val CLOSED_SHARE = 660f / 1920f
private const val OPEN_SHARE = 900f / 1920f
private val EDGE = 48.dp
private val TOP = 96.dp
private val GAP = 8.dp
private val FACE = 75.dp

private fun Modifier.aboveWord(anchor: Rect, wide: Boolean) = layout { measurable, c ->
    val edge = EDGE.roundToPx()
    val w = minOf((c.maxWidth * (if (wide) OPEN_SHARE else CLOSED_SHARE)).roundToInt(), c.maxWidth - 2 * edge)
    val bottom = anchor.top - GAP.toPx()
    val placeable = measurable.measure(Constraints(minWidth = w, maxWidth = w, maxHeight = (bottom - TOP.toPx()).toInt().coerceAtLeast(0)))
    val x = (anchor.center.x - w / 2f).roundToInt().coerceIn(edge, c.maxWidth - edge - w)
    layout(c.maxWidth, c.maxHeight) { placeable.place(x, (bottom - placeable.height).roundToInt()) }
}

private fun Modifier.bottomEdge(): Modifier = drawBehind { drawRect(Colors.accent, Offset(0f, size.height - 1.dp.toPx()), Size(size.width, 1.dp.toPx())) }

@Composable
internal fun CompactCard(anchor: Rect, ui: TvCardState, rating: TvRating, word: TvCardWord, message: String?, sections: List<DictSection>) {
    val wide = ui.open && !rating.open && message == null && sections.isNotEmpty()
    Column(Modifier.aboveWord(anchor, wide).background(Color.Black).bottomEdge().padding(start = 17.dp, end = 17.dp, top = 14.dp, bottom = 14.dp)) {
        if (word.face == null) CardHead(word)
        else Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            Image(word.face, null, Modifier.size(FACE), contentScale = ContentScale.Crop)
            Column(Modifier.weight(1f)) { CardHead(word) }
        }
        if (!rating.open) FrequencyLine(word.frequencies, word.frequencyStyle, word.expression.any { it in '一'..'鿿' || it == '々' })
        if (word.sense.isNotBlank()) Text(tr("In this line: %s", word.sense), color = Colors.text, fontSize = 13.sp, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(top = 6.dp))
        when {
            rating.open -> RateRow()
            message != null -> Text(message, color = Colors.dim, fontSize = 13.sp, modifier = Modifier.padding(top = 10.dp))
            wide -> OpenBody(sections)
            else -> {
                if (ui.alts?.shorter?.isNotEmpty() == true) Text(tr("not this word? shorter matches below ↓"), color = Colors.dim, fontFamily = LookFonts.mono, fontSize = 11.sp, modifier = Modifier.padding(top = 5.dp))
                if (ui.unfolded != null) Text(sections.firstOrNull()?.lines?.firstOrNull().orEmpty() + " · " + tr("%d dicts", sections.size), color = Colors.dim, fontFamily = LookFonts.mono, fontSize = 12.sp,
                    maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(top = 6.dp))
                else {
                    sections.firstOrNull()?.let { Tag(it.head) }
                    ClosedBody(sections, ui.stops.isNotEmpty(), ui.focus >= 0 && ui.stops.getOrNull(ui.focus)?.group == MEANINGS)
                }
                AltRows(ui, JapaneseFonts.family(word.font))
            }
        }
        if (message == null && !rating.open) AddLine(ui.focusedHead()?.expression ?: word.expression)
    }
}

@Composable
private fun CardHead(word: TvCardWord) {
    val font = JapaneseFonts.family(word.font)
    HeadLine {
        Text(word.expression, color = Colors.text, fontSize = 36.sp, lineHeight = 40.sp, fontWeight = FontWeight.Bold, fontFamily = font, maxLines = 1,
            overflow = TextOverflow.Ellipsis)
        if (word.reading.isNotBlank() && word.reading != word.expression) {
            PitchReading(word.reading, word.pitch, font, Modifier)
        }
        if (word.mark) Text(tr("this line"), color = Colors.dim, fontFamily = LookFonts.mono, fontSize = 9.sp)
    }
    Text(word.state.first, color = word.state.second, fontFamily = LookFonts.mono, fontSize = 11.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
}

private fun Placeable.baseline(): Int = this[FirstBaseline].takeIf { it != AlignmentLine.Unspecified } ?: height

@Composable
private fun HeadLine(content: @Composable () -> Unit) {
    Layout(content, Modifier.fillMaxWidth()) { measurables, c ->
        val gap = 11.dp.roundToPx()
        val head = measurables[0].measure(c.copy(minWidth = 0))
        val tails = measurables.drop(1).map { it.measure(Constraints(maxWidth = c.maxWidth)) }
        val rows = lineRows(listOf(head) + tails, c.maxWidth, gap)
        val tops = rows.runningFold(0) { y, row -> y + rowHeight(row) }
        layout(c.maxWidth, tops.last()) {
            rows.forEachIndexed { r, row ->
                val base = row.maxOf { it.baseline() }
                var x = 0
                row.forEach { p -> p.place(x, tops[r] + base - p.baseline()); x += p.width + gap }
            }
        }
    }
}

private fun lineRows(items: List<Placeable>, width: Int, gap: Int): List<List<Placeable>> =
    items.fold(mutableListOf<MutableList<Placeable>>()) { rows, p ->
        val last = rows.lastOrNull()
        if (last != null && last.sumOf { it.width + gap } + p.width <= width) last.add(p) else rows.add(mutableListOf(p))
        rows
    }

private fun rowHeight(row: List<Placeable>): Int {
    val base = row.maxOf { it.baseline() }
    return row.maxOf { base - it.baseline() + it.height }
}

@Composable
private fun Tag(text: String) =
    Text(text, color = Colors.dim, fontFamily = LookFonts.mono, fontSize = 10.sp, maxLines = 1,
        modifier = Modifier.padding(top = 8.dp, bottom = 8.dp).background(block(10)).padding(horizontal = 6.dp, vertical = 1.dp))

@Composable
private fun Meaning(n: Int, text: String) =
    Row(Modifier.padding(bottom = 5.dp)) {
        Text("$n", color = Colors.dim, fontFamily = LookFonts.mono, fontSize = 11.sp, modifier = Modifier.width(20.dp))
        Text(text, color = Colors.text, fontSize = 13.sp, lineHeight = 18.sp, modifier = Modifier.weight(1f))
    }

@Composable
private fun ClosedBody(sections: List<DictSection>, walks: Boolean, focused: Boolean) {
    sections.firstOrNull()?.lines?.take(CLOSED_LINES)?.forEachIndexed { i, line -> Meaning(i + 1, line) }
    if (moreMeanings(sections) > 0) MoreLine(sections, walks, focused)
}

@Composable
private fun ColumnScope.OpenBody(sections: List<DictSection>) {
    val scroll = remember(sections) { ScrollState(0) }
    val scope = rememberCoroutineScope()
    DisposableEffect(sections) {
        val step: (Int) -> Boolean = step@{ d ->
            if (!(if (d > 0) scroll.canScrollForward else scroll.canScrollBackward)) return@step false
            val to = (scroll.value + d * scroll.viewportSize * 0.85f).toInt().coerceAtLeast(0)
            scope.launch { scroll.animateScrollTo(to) }
            true
        }
        setDictionaryStep(step)
        onDispose { clearDictionaryStep(step) }
    }
    Column(Modifier.weight(1f, fill = false).verticalScroll(scroll)) {
        sections.forEach { s ->
            Tag(s.head)
            s.lines.forEachIndexed { i, line -> Meaning(i + 1, line) }
        }
    }
}

@Composable
internal fun RateRow() {
    Column(Modifier.padding(top = 10.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Text(tr("Did you know it before looking?"), color = Colors.text, fontSize = 12.sp)
        Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
            val arrows = listOf("←", "↓", "→", "↑")
            listOf(Colors.unknown, Colors.ratingHard, Colors.due, Colors.mined).forEachIndexed { i, color ->
                Row(Modifier.weight(1f).background(color).padding(vertical = 8.dp), horizontalArrangement = Arrangement.spacedBy(7.dp, Alignment.CenterHorizontally),
                    verticalAlignment = Alignment.CenterVertically) {
                    Text(arrows[i], color = Color.Black, fontSize = 11.sp, fontWeight = FontWeight.Bold, modifier = Modifier.background(Color.Black.copy(alpha = 0.15f)).padding(horizontal = 5.dp))
                    Caps(tr(RATINGS[i]), color = Color.Black, fontSize = 11.sp, mono = true)
                }
            }
        }
    }
}

internal fun TvCardState.press(action: Action, shown: Boolean, line: () -> Unit) {
    when (cardMove(action, shown, open, more, stops.size, focus)) {
        CardMove.LINE -> line()
        CardMove.OPEN -> open = true
        CardMove.SCROLL_DOWN -> if (!scrollTvDictionaries(+1)) line()
        CardMove.SCROLL_UP -> if (!scrollTvDictionaries(-1)) open = false
        CardMove.WALK_DOWN -> { focus = minOf(focus + 1, stops.size - 1); unfolded = null }
        CardMove.WALK_UP -> { focus -= 1; unfolded = null }
    }
}

@Composable
internal fun PitchReading(kana: String, downstep: Int?, font: FontFamily?, modifier: Modifier, size: TextUnit = 16.sp, ink: Color = Colors.text) {
    Row(modifier) {
        JapaneseLookup.morae(kana).forEachIndexed { i, m ->
            val up = downstep != null && JapaneseLookup.high(i, downstep)
            val drop = downstep != null && downstep > 0 && i == downstep - 1
            Text(m, color = ink, fontSize = size, fontWeight = FontWeight.Medium, fontFamily = font, modifier = Modifier.drawBehind {
                if (up) drawLine(ink, Offset(0f, 0f), Offset(this.size.width, 0f), 3f)
                if (drop) drawLine(ink, Offset(this.size.width, 0f), Offset(this.size.width, this.size.height * 0.45f), 3f)
            })
        }
    }
}

private val FREQ_NUMBER = Regex("""^#?(\d{1,3}(?:,\d{3})+|\d+)(?![\d.,])""")

internal fun frequencyRank(value: String, kanji: Boolean = false): Long? =
    value.split(", ").filter { !kanji || '㋕' !in it }
        .mapNotNull { FREQ_NUMBER.find(it.trim())?.groupValues?.get(1)?.replace(",", "")?.toLongOrNull() }.filter { it > 0 }.minOrNull()

internal fun frequencyBlocks(rank: Long): Int = when { rank <= 1000 -> 5; rank <= 5000 -> 4; rank <= 10000 -> 3; rank <= 20000 -> 2; else -> 1 }

@Composable
private fun FrequencyLine(frequencies: List<Pair<String, String>>, style: String, kanji: Boolean) {
    if (frequencies.isEmpty()) return
    if (style == "lists") {
        val line = buildAnnotatedString {
            frequencies.forEachIndexed { i, (name, value) ->
                if (i > 0) withStyle(SpanStyle(color = Colors.dim)) { append(" · ") }
                withStyle(SpanStyle(color = Colors.dim)) { append("$name ") }
                withStyle(SpanStyle(color = Colors.text)) { append(value) }
            }
        }
        Text(line, fontFamily = LookFonts.mono, fontSize = 11.sp, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(top = 4.dp))
        return
    }
    val best = frequencies.mapNotNull { frequencyRank(it.second, kanji) }.minOrNull() ?: return
    val n = frequencyBlocks(best)
    val label = when (n) { 5 -> tr("very common"); 4, 3 -> tr("common"); 2 -> tr("less common"); else -> tr("rare") }
    Row(Modifier.padding(top = 4.dp), horizontalArrangement = Arrangement.spacedBy(5.dp), verticalAlignment = Alignment.CenterVertically) {
        repeat(5) { Box(Modifier.size(14.dp).background(if (it < n) Colors.text else block(16))) }
        val text = buildAnnotatedString {
            withStyle(SpanStyle(color = Colors.dim)) { append("$label · ") }
            withStyle(SpanStyle(color = Colors.text)) { append("#" + "%,d".format(java.util.Locale.ROOT, best)) }
        }
        Text(text, fontFamily = LookFonts.mono, fontSize = 11.sp, maxLines = 1, modifier = Modifier.padding(start = 6.dp))
    }
}
