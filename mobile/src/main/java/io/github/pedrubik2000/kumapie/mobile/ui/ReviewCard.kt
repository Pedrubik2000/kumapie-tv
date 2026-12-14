package io.github.pedrubik2000.kumapie.mobile.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.pedrubik2000.kumapie.data.SrsCard
import io.github.pedrubik2000.kumapie.i18n.tr
import io.github.pedrubik2000.kumapie.lang.JapaneseLookup
import io.github.pedrubik2000.kumapie.lang.wordRanges
import io.github.pedrubik2000.kumapie.ui.CardPicture
import io.github.pedrubik2000.kumapie.ui.Colors
import io.github.pedrubik2000.kumapie.ui.PitchMorae

@Composable
internal fun ReviewCard(card: SrsCard, shown: Boolean, onShow: () -> Unit, onListen: () -> Unit, onRate: ((Int) -> Unit)?, onDelete: (() -> Unit)? = null) {
    BoxWithConstraints(Modifier.fillMaxSize()) {
        val wide = maxWidth >= 700.dp
        val sentence = @Composable {
            CardPicture(card.image, Modifier.fillMaxWidth().padding(bottom = 20.dp))
            Text(marked(card.sentence, card.word), fontSize = 30.sp, lineHeight = 42.sp, color = Colors.text)
        }
        val panel = @Composable {
            WordPanel(card, shown)
            if (shown && onRate != null) Column(Modifier.fillMaxWidth().padding(top = 16.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                listOf("Again" to Colors.unknown, "Hard" to Colors.ratingHard, "Good" to Colors.due, "Easy" to Colors.mined).forEachIndexed { n, (label, color) ->
                    RateButton(tr(label), color, Modifier.fillMaxWidth()) { onRate(n + 1) }
                }
            }
            Column(Modifier.fillMaxWidth().padding(top = 12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                if (!shown) Pill(tr("Show"), onShow, Modifier.fillMaxWidth(), primary = true)
                if (card.audio.isNotEmpty()) Pill(tr("Listen"), onListen, Modifier.fillMaxWidth())
                if (onDelete != null) Pill(tr("Delete card"), onDelete, Modifier.fillMaxWidth())
            }
        }
        if (wide) Row(Modifier.fillMaxSize(), horizontalArrangement = Arrangement.spacedBy(28.dp)) {
            Column(Modifier.weight(1f).fillMaxHeight(), verticalArrangement = Arrangement.Center) { sentence() }
            androidx.compose.foundation.layout.Box(Modifier.fillMaxHeight().width(3.dp).background(Colors.accent))
            Column(Modifier.width(340.dp).fillMaxHeight().verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.SpaceBetween) { panel() }
        } else Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()), horizontalAlignment = Alignment.Start) { sentence(); panel() }
    }
}

@Composable
private fun WordPanel(card: SrsCard, shown: Boolean) {
    Column(Modifier.padding(top = 8.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Text(card.word, fontSize = 44.sp, lineHeight = 52.sp, color = Colors.text, fontWeight = FontWeight.Bold)
        if (!shown) return@Column
        if (card.reading.isNotEmpty() && (card.reading != card.word || card.pitches.isNotEmpty())) (card.pitches.ifEmpty { listOf(null) }).forEach { p ->
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                PitchMorae(JapaneseLookup.morae(card.reading), p, null, size = 26.sp)
                if (p != null) Text("[$p]", color = Colors.dim, fontSize = 13.sp)
            }
        }
        if (card.sense.isNotBlank()) Text(card.sense, fontSize = 22.sp, color = Colors.text, modifier = Modifier.padding(top = 4.dp))
        card.senses.ifEmpty { listOfNotNull(card.meaning.takeIf { it.isNotBlank() && card.sense.isBlank() }) }.forEach { s -> Text(s, fontSize = if (card.sense.isBlank()) 19.sp else 15.sp, color = if (card.sense.isBlank()) Colors.text else Colors.dim) }
    }
}

private fun marked(sentence: String, word: String) = buildAnnotatedString {
    var at = 0
    for (r in wordRanges(sentence, word)) {
        append(sentence.substring(at, r.first))
        withStyle(SpanStyle(color = Colors.accent, fontWeight = FontWeight.Bold)) { append(sentence.substring(r)) }
        at = r.last + 1
    }
    append(sentence.substring(at))
}
