package io.github.pedrubik2000.kumapie.ui

import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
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
import androidx.compose.ui.layout.layout
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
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
}

internal class TvCardWord(val expression: String, val reading: String, val readings: Int, val state: Pair<String, Color>, val font: String, val sense: String = "", val pitch: Int? = null)

internal fun cardState(word: Word, form: String): Pair<String, Color> {
    val (label, color) = formStatus(word, form)
    return (label + lookedUp(word).replace("  ·  ", " · ")) to color
}

private const val CLOSED_SHARE = 660f / 1920f
private const val OPEN_SHARE = 900f / 1920f
private val EDGE = 48.dp
private val TOP = 96.dp
private val GAP = 8.dp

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
        CardHead(word, wide || !ui.more)
        if (word.sense.isNotBlank()) Text(tr("In this line: %s", word.sense), color = Colors.text, fontSize = 13.sp, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(top = 6.dp))
        when {
            rating.open -> RateRow()
            message != null -> Text(message, color = Colors.dim, fontSize = 13.sp, modifier = Modifier.padding(top = 10.dp))
            wide -> OpenBody(sections)
            else -> {
                sections.firstOrNull()?.let { Tag(it.head) }
                ClosedBody(sections)
            }
        }
    }
}

@Composable
private fun CardHead(word: TvCardWord, pitch: Boolean) {
    val font = JapaneseFonts.family(word.font)
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(11.dp)) {
        Text(word.expression, color = Colors.text, fontSize = 36.sp, lineHeight = 40.sp, fontWeight = FontWeight.Bold, fontFamily = font, maxLines = 1,
            modifier = Modifier.alignByBaseline())
        if (word.reading.isNotBlank() && word.reading != word.expression) {
            if (pitch) PitchReading(word.reading, word.pitch, font, Modifier.alignByBaseline())
            else Text(word.reading, color = Colors.text, fontSize = 16.sp, fontWeight = FontWeight.Medium, fontFamily = font, maxLines = 1, modifier = Modifier.alignByBaseline())
        }
        if (word.readings > 1) Text(tr("· %d readings", word.readings), color = Colors.dim, fontFamily = LookFonts.mono, fontSize = 11.sp, modifier = Modifier.alignByBaseline())
    }
    Text(word.state.first, color = word.state.second, fontFamily = LookFonts.mono, fontSize = 11.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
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
private fun ClosedBody(sections: List<DictSection>) {
    sections.firstOrNull()?.lines?.take(CLOSED_LINES)?.forEachIndexed { i, line -> Meaning(i + 1, line) }
    if (moreMeanings(sections) > 0) MoreLine(sections)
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
    when (cardMove(action, shown, open, more)) {
        CardMove.LINE -> line()
        CardMove.OPEN -> open = true
        CardMove.SCROLL_DOWN -> if (!scrollTvDictionaries(+1)) line()
        CardMove.SCROLL_UP -> if (!scrollTvDictionaries(-1)) open = false
    }
}

@Composable
private fun PitchReading(kana: String, downstep: Int?, font: FontFamily?, modifier: Modifier) {
    Row(modifier) {
        JapaneseLookup.morae(kana).forEachIndexed { i, m ->
            val up = downstep != null && JapaneseLookup.high(i, downstep)
            val drop = downstep != null && downstep > 0 && i == downstep - 1
            Text(m, color = Colors.text, fontSize = 16.sp, fontWeight = FontWeight.Medium, fontFamily = font, modifier = Modifier.drawBehind {
                if (up) drawLine(Colors.text, Offset(0f, 0f), Offset(size.width, 0f), 3f)
                if (drop) drawLine(Colors.text, Offset(size.width, 0f), Offset(size.width, size.height * 0.45f), 3f)
            })
        }
    }
}
