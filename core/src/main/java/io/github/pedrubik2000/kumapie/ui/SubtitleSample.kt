package io.github.pedrubik2000.kumapie.ui

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.pedrubik2000.kumapie.data.Settings
import io.github.pedrubik2000.kumapie.data.SubtitleStyle

internal const val SAMPLE_JAPANESE = "今日はいい天気ですね"
internal const val SAMPLE_ENGLISH = "The weather's nice today"

@Composable
fun SubtitleSample(settings: Settings, tv: Boolean, modifier: Modifier = Modifier) {
    val st = settings.subtitleStyle
    val size = 30 * st.size / 100f
    val spacing = 1.22f * SubtitleStyle.SPACING[st.spacing]
    val ja = TextStyle(fontSize = size.sp, lineHeight = (size * spacing).sp, textAlign = TextAlign.Center, fontFamily = JapaneseFonts.family(settings.japaneseFont),
        localeList = JapaneseFonts.LOCALE, fontWeight = if (st.boldOn(tv)) FontWeight.Bold else null)
    val stroke = with(LocalDensity.current) { st.borderDp(tv).dp.toPx() }
    Column(modifier.then(styleBox(st.boxIndex(tv))).padding(horizontal = 28.dp, vertical = 14.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        Box {
            if (stroke > 0f) BasicText(SAMPLE_JAPANESE, style = ja.copy(color = Color.Black, drawStyle = Stroke(stroke, join = StrokeJoin.Round)),
                modifier = Modifier.clearAndSetSemantics { })
            BasicText(SAMPLE_JAPANESE, style = ja.copy(color = plainColor(st.color), shadow = textShadow(st.shadow)))
        }
        BasicText(SAMPLE_ENGLISH, modifier = Modifier.padding(top = 8.dp), style = TextStyle(fontSize = (size * st.english / 100f).sp,
            lineHeight = (size * st.english / 100f * spacing).sp, textAlign = TextAlign.Center, color = Colors.dim, shadow = textShadow(st.shadow)))
    }
}
