package io.github.pedrubik2000.kumapie.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.layout.layout
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.pedrubik2000.kumapie.data.Segment
import io.github.pedrubik2000.kumapie.data.Word
import kotlin.math.roundToInt

internal val BARE_PICKED_TEXT = Color(0xFF07090D)

internal class Underline(val range: IntRange, val color: Color, val dotted: Boolean)

internal fun bareState(seg: Segment, words: Map<String, Word>): String? = seg.word?.let { words[it]?.shownFor(seg.text) ?: "u" }

internal fun underlineOf(seg: Segment, words: Map<String, Word>, range: IntRange, dim: Boolean): Underline? {
    val fade = if (dim) 0.7f else 1f
    return when (bareState(seg, words)) {
        "u", "l" -> Underline(range, Colors.unknown.copy(alpha = fade), false)
        "d" -> Underline(range, Colors.due.copy(alpha = fade), true)
        else -> null
    }
}

internal fun tagOf(state: String?): Pair<String, Color>? = when (state) {
    "u", "l" -> io.github.pedrubik2000.kumapie.i18n.tr("new word") to Colors.unknown
    "d" -> io.github.pedrubik2000.kumapie.i18n.tr("due") to Colors.due
    else -> null
}

internal fun bareOutline(text: AnnotatedString): AnnotatedString = buildAnnotatedString {
    append(text.text)
    text.getStringAnnotations(0, text.length).forEach { addStringAnnotation(it.tag, it.item, it.start, it.end) }
}

internal fun Modifier.underlined(marks: () -> List<Underline>, layout: () -> TextLayoutResult?): Modifier = drawBehind {
    val l = layout() ?: return@drawBehind
    val width = 3.dp.toPx()
    val ring = 1.dp.toPx()
    val dot = floatArrayOf(0.01f, width * 2.4f)
    for (m in marks()) {
        if (m.range.last >= l.layoutInput.text.length) continue
        m.range.groupBy { l.getLineForOffset(it) }.forEach { (line, chars) ->
            val y = l.getLineBottom(line) - 1.dp.toPx()
            val left = l.getBoundingBox(chars.first()).left
            val right = l.getBoundingBox(chars.last()).right
            val from = Offset(left + width / 2, y)
            val to = Offset(right - width / 2, y)
            val effect = if (m.dotted) PathEffect.dashPathEffect(dot) else null
            drawLine(Color.Black.copy(alpha = m.color.alpha), from, to, width + ring * 2, StrokeCap.Round, effect)
            drawLine(m.color, from, to, width, StrokeCap.Round, effect)
        }
    }
}

@Composable
internal fun PickTag(label: String, color: Color, laid: TextLayoutResult?, range: IntRange?, modifier: Modifier) {
    if (laid == null || range == null || range.last >= laid.layoutInput.text.length) return
    val first = laid.getBoundingBox(range.first)
    val centre = (first.left + laid.getBoundingBox(range.last).right) / 2
    BasicText(label, style = TextStyle(color = Color.Black, fontSize = 11.sp, fontWeight = FontWeight.Bold),
        modifier = modifier.layout { m, _ ->
            val p = m.measure(Constraints())
            layout(0, 0) { p.place((centre - p.width / 2f).roundToInt(), (first.top - p.height).roundToInt()) }
        }.background(color, RoundedCornerShape(4.dp)).padding(horizontal = 6.dp, vertical = 1.dp))
}

@Composable
fun BoxScope.BottomShade() {
    Box(Modifier.align(Alignment.BottomCenter).fillMaxWidth().height(210.dp)
        .background(Brush.verticalGradient(listOf(Color.Transparent, Color(0x73000000), Color(0xB8000000)))))
}

@Composable
fun OutlinedText(text: String, modifier: Modifier = Modifier, color: Color = Colors.text, fontSize: TextUnit = TextUnit.Unspecified,
                 style: TextStyle = TextStyle(), maxLines: Int = Int.MAX_VALUE, overflow: TextOverflow = TextOverflow.Clip) {
    val stroke = with(LocalDensity.current) { 3.dp.toPx() }
    Box(modifier) {
        BasicText(text, style = style.merge(TextStyle(color = Color.Black, fontSize = fontSize, drawStyle = Stroke(stroke, join = StrokeJoin.Round))),
            maxLines = maxLines, overflow = overflow, modifier = Modifier.clearAndSetSemantics { })
        BasicText(text, style = style.merge(TextStyle(color = color, fontSize = fontSize)), maxLines = maxLines, overflow = overflow)
    }
}
