package io.github.pedrubik2000.kumapie.ui

import io.github.pedrubik2000.kumapie.i18n.tr
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.ui.Alignment
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.withStyle
import io.github.pedrubik2000.kumapie.data.LineDef
import io.github.pedrubik2000.kumapie.data.Word
import io.github.pedrubik2000.kumapie.player.SceneController
import io.github.pedrubik2000.kumapie.player.WordPicker
import kotlin.math.roundToInt

@Composable
fun MeaningCard(
    ctl: SceneController,
    picker: WordPicker,
    anchor: Rect,
    maxWidth: androidx.compose.ui.unit.Dp = 720.dp,
    onTapDef: ((Int) -> Unit)? = null,
    footer: (@Composable androidx.compose.foundation.layout.ColumnScope.() -> Unit)? = null,
    ownMeaning: Boolean = true,
    onClose: (() -> Unit)? = null,
    container: Modifier? = null,
    heading: androidx.compose.ui.text.TextStyle? = null,
) {
    val segment = picker.selected ?: return
    val key = segment.word ?: return
    val word = ctl.words[key] ?: Word("u", "")
    val def = picker.definition
    AboveAnchor(anchor) { Box(Modifier.widthIn(max = maxWidth).then(container ?: Modifier.background(Colors.surface, RoundedCornerShape(12.dp)))
        .pointerInput(Unit) { detectTapGestures { } }) {
        Column(
            (if (ownMeaning) Modifier.verticalScroll(androidx.compose.foundation.rememberScrollState()) else Modifier)
                .padding(horizontal = 20.dp, vertical = 14.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            if (ownMeaning) {
                if (def != null) DefinitionParts(ctl, picker, segment.text, def, onTapDef, heading) else ShortMeaning(ctl, key, segment.text, word, heading)
                WordStatus(word, segment.text)
            }
            picker.selectedInDef?.word?.let { inner ->
                val w = ctl.words[inner] ?: Word("u", "")
                val (s, c) = statusLine(w)
                Text("${picker.selectedInDef?.text}: " + (noEquals(w.meaning.substringAfter(" = ")).ifBlank { tr("no meaning yet") }) + "  ·  $s",
                    color = c, fontSize = 16.sp, modifier = Modifier.padding(top = 6.dp))
            }
            footer?.invoke(this)
        }
        onClose?.let {
            Text("✕", color = Colors.dim, fontSize = 18.sp, modifier = Modifier.align(Alignment.TopEnd)
                .clickable(onClick = it).padding(horizontal = 12.dp, vertical = 6.dp))
        }
    } }
}

@Composable
private fun DefinitionParts(ctl: SceneController, picker: WordPicker, written: String, def: LineDef, onTapDef: ((Int) -> Unit)?, style: androidx.compose.ui.text.TextStyle?) {
    val heading = def.lemma.ifBlank { written }
    Text(heading, color = Colors.text, fontSize = if (style != null) 34.sp else 26.sp, style = style ?: androidx.compose.ui.text.TextStyle(fontFamily = uiFont))
    if (!heading.equals(written, ignoreCase = true)) Text(written, color = Colors.dim, fontSize = 18.sp)
    val meaningKnown = def.target.all { s -> s.word == null || (ctl.words[s.word]?.status ?: "u") == "k" }
    val meaning = coloredDefinition(def, ctl.words, if (picker.inDef) picker.defSeg else -1, ctl.plainWords)
    var layout by remember { mutableStateOf<TextLayoutResult?>(null) }
    val tappable = if (onTapDef == null) Modifier else Modifier.pointerInput(def) {
        detectTapGestures { p -> layout?.let { segmentAt(it, p, def) }?.let(onTapDef) }
    }
    if (meaningKnown) {
        Text(meaning, fontSize = 20.sp, onTextLayout = { layout = it }, modifier = Modifier.padding(top = 4.dp).then(tappable))
        Text(noEquals(def.english), color = Colors.dim, fontSize = 17.sp)
    } else {
        Text(noEquals(def.english), color = Colors.text, fontSize = 20.sp, modifier = Modifier.padding(top = 4.dp))
        Text(meaning, fontSize = 17.sp, onTextLayout = { layout = it }, modifier = tappable)
    }
    if (def.grammar.isNotBlank()) Text(def.grammar, color = Colors.dim, fontSize = 15.sp, modifier = Modifier.padding(top = 2.dp))
}

@Composable
private fun ShortMeaning(ctl: SceneController, key: String, written: String, word: Word, style: androidx.compose.ui.text.TextStyle?) {
    val meaning = withoutSameWord(ctl.scene.meanings[key] ?: word.meaning, written)
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        val headed = style != null
        if (style != null) Text(word.lemma.ifBlank { written }, color = Colors.text, fontSize = 34.sp, style = style)
        if (word.reading.isNotBlank()) Text("${word.lemma.ifBlank { written }}  ·  ${word.reading}", color = Colors.dim, fontSize = 18.sp)
        if (meaning.isNotBlank()) {
            Text(meaning, color = Colors.text, fontSize = 22.sp)
        } else {
            if (!headed || word.lemma.isNotBlank() && !word.lemma.equals(written, ignoreCase = true)) Text(written, color = Colors.text, fontSize = 22.sp)
            Text(tr("no meaning yet"), color = Colors.dim, fontSize = 15.sp)
        }
        if (!headed && word.lemma.isNotBlank() && word.lemma != key && !word.lemma.equals(written, ignoreCase = true)) {
            Text(tr("dictionary form: %s", word.lemma), color = Colors.dim, fontSize = 15.sp)
        }
    }
}

private fun segmentAt(l: TextLayoutResult, p: Offset, def: LineDef): Int? {
    var at = 0
    def.target.forEachIndexed { i, seg ->
        val range = at until at + seg.text.length
        at += seg.text.length
        if (seg.word != null && range.any { c -> l.getBoundingBox(c).inflate(6f).contains(p) }) return i
    }
    return null
}

private fun coloredDefinition(def: LineDef, words: Map<String, Word>, selected: Int, plain: Boolean = false): AnnotatedString = buildAnnotatedString {
    def.target.forEachIndexed { i, seg ->
        val color = wordColor(if (plain) "k" else seg.word?.let { words[it]?.shown ?: "u" })
        withStyle(if (i == selected) pickedStyle(color) else SpanStyle(color = color)) {
            append(seg.text)
        }
    }
}

private fun withoutSameWord(meaning: String, selected: String): String {
    val head = meaning.substringBefore(" = ", missingDelimiterValue = "")
    return if (head.isNotEmpty() && head.equals(selected, ignoreCase = true)) noEquals(meaning.substringAfter(" = ")) else noEquals(meaning)
}

private fun noEquals(text: String) = text.replace(" = ", ": ")

fun statusLine(w: Word) = when {
    w.marked -> tr("marked known") to Colors.dim
    w.card == "d" -> tr("due in Anki") to Colors.due
    w.card == "k" -> tr("studied in Anki, not due") to Colors.dim
    w.card == "b" -> tr("new in Anki") to Colors.mined
    w.card == "u" -> tr("no card of its own") to Colors.unknown
    w.status == "k" -> (w.stability?.let { tr("known · %s", days(it)) } ?: tr("known")) to Colors.dim
    w.status == "l" -> tr("new in Anki") to Colors.unknown
    else -> tr("never studied") to Colors.unknown
}

fun formStatus(w: Word, form: String) = statusLine(w.formCard(form)?.let { w.copy(card = it) } ?: w)

fun lookedUp(w: Word) = if (w.lookups > 0) tr("  ·  looked up %d×", w.lookups) else ""

@Composable
fun WordStatus(w: Word, form: String) {
    val (state, color) = formStatus(w, form)
    Text(state + lookedUp(w), color = color, fontSize = 15.sp)
}

private fun days(d: Double) = if (d < 1) tr("under a day") else if (d.roundToInt() == 1) tr("1 day") else tr("%d days", d.roundToInt())

@Composable
fun AboveAnchor(anchor: Rect, content: @Composable () -> Unit) {
    val gap = with(LocalDensity.current) { 10.dp.roundToPx() }
    val margin = with(LocalDensity.current) { 24.dp.roundToPx() }
    Layout(content = content, modifier = Modifier.fillMaxSize()) { measurables, constraints ->
        val card = measurables.first().measure(Constraints(maxWidth = constraints.maxWidth - 2 * margin,
            maxHeight = (constraints.maxHeight - 2 * margin).coerceAtLeast(0)))
        layout(constraints.maxWidth, constraints.maxHeight) {
            val x = (anchor.center.x - card.width / 2f).roundToInt()
                .coerceIn(margin, (constraints.maxWidth - margin - card.width).coerceAtLeast(margin))
            val y = (anchor.top - gap - card.height).roundToInt().coerceAtLeast(margin)
            card.place(x, y)
        }
    }
}
