package io.github.pedrubik2000.kumapie.ui

import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.sp
import androidx.tv.material3.Text

private const val FIT_STEP = 2
private const val FIT_FLOOR_PERCENT = 60

private fun Char.latin() = this.code < 128 && isLetterOrDigit()

internal fun splitsAWord(text: String, lineEnds: List<Int>): Boolean = lineEnds.any { end ->
    end in 1 until text.length && text[end - 1].latin() && text[end].latin()
}

@Composable
internal fun FitTitle(text: String, size: Int, maxLines: Int, modifier: Modifier = Modifier, color: Color = Color.White, look: Boolean = false, tight: Boolean = false,
                      wrapSize: Int? = null) {
    val measurer = rememberTextMeasurer()
    BoxWithConstraints(modifier) {
        val width = constraints.maxWidth
        val (px, lines) = remember(text, width, size, maxLines, look, tight, wrapSize) {
            fun fits(s: Int, n: Int): Boolean {
                val r = measurer.measure(text, titleStyle(s, text, look, tight), overflow = TextOverflow.Ellipsis, softWrap = n > 1, maxLines = n, constraints = Constraints(maxWidth = width))
                return !r.hasVisualOverflow && !splitsAWord(text, (0 until r.lineCount - 1).map { r.getLineEnd(it, visibleEnd = true) })
            }
            val floor = size * FIT_FLOOR_PERCENT / 100
            if (wrapSize == null) ((size downTo floor step FIT_STEP).firstOrNull { fits(it, maxLines) } ?: floor) to maxLines
            else (size downTo floor step FIT_STEP).firstOrNull { fits(it, 1) }?.let { it to 1 }
                ?: ((wrapSize downTo wrapSize * FIT_FLOOR_PERCENT / 100 step FIT_STEP).firstOrNull { fits(it, maxLines) } ?: (wrapSize * FIT_FLOOR_PERCENT / 100)) to maxLines
        }
        Text(text, color = color, style = titleStyle(px, text, look, tight), maxLines = lines, softWrap = lines > 1, overflow = TextOverflow.Ellipsis)
    }
}

private fun titleStyle(px: Int, text: String, look: Boolean, tight: Boolean): TextStyle {
    val base = Arcade.label.copy(fontSize = px.sp, lineHeight = (px * 9 / 8).sp)
    return if (look) base.copy(fontFamily = lookFace(text), fontWeight = FontWeight.Bold, letterSpacing = if (tight) 0.sp else base.letterSpacing) else base
}
