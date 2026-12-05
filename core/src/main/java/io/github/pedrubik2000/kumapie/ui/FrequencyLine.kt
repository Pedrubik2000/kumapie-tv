package io.github.pedrubik2000.kumapie.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.pedrubik2000.kumapie.i18n.tr

private val FREQ_NUMBER = Regex("""^#?(\d{1,3}(?:,\d{3})+|\d+)(?![\d.,])""")

fun frequencyRank(value: String, kanji: Boolean = false): Long? =
    value.split(", ").filter { !kanji || '㋕' !in it }
        .mapNotNull { FREQ_NUMBER.find(it.trim())?.groupValues?.get(1)?.replace(",", "")?.toLongOrNull() }.filter { it > 0 }.minOrNull()

fun frequencyBlocks(rank: Long): Int = when { rank <= 1000 -> 5; rank <= 5000 -> 4; rank <= 10000 -> 3; rank <= 20000 -> 2; else -> 1 }

@Composable
fun FrequencyLine(frequencies: List<Pair<String, String>>, style: String, kanji: Boolean, size: TextUnit = 11.sp) {
    if (frequencies.isEmpty()) return
    val text = TextStyle(fontFamily = LookFonts.mono, fontSize = size)
    if (style == "lists") {
        val line = buildAnnotatedString {
            frequencies.forEachIndexed { i, (name, value) ->
                if (i > 0) withStyle(SpanStyle(color = Colors.dim)) { append(" · ") }
                withStyle(SpanStyle(color = Colors.dim)) { append("$name ") }
                withStyle(SpanStyle(color = Colors.text)) { append(value) }
            }
        }
        BasicText(line, style = text, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(top = 4.dp))
        return
    }
    val best = frequencies.mapNotNull { frequencyRank(it.second, kanji) }.minOrNull() ?: return
    val n = frequencyBlocks(best)
    val label = when (n) { 5 -> tr("very common"); 4, 3 -> tr("common"); 2 -> tr("less common"); else -> tr("rare") }
    Row(Modifier.padding(top = 4.dp), horizontalArrangement = Arrangement.spacedBy(5.dp), verticalAlignment = Alignment.CenterVertically) {
        repeat(5) { Box(Modifier.size(14.dp).background(if (it < n) Colors.text else block(16))) }
        val line = buildAnnotatedString {
            withStyle(SpanStyle(color = Colors.dim)) { append("$label · ") }
            withStyle(SpanStyle(color = Colors.text)) { append("#" + "%,d".format(java.util.Locale.ROOT, best)) }
        }
        BasicText(line, style = text, maxLines = 1, modifier = Modifier.padding(start = 6.dp))
    }
}
