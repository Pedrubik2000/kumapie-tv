package io.github.pedrubik2000.kumapie.ui

import android.content.Context
import android.widget.Toast
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.focusable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.tv.material3.Text
import io.github.pedrubik2000.kumapie.StreamActivity
import io.github.pedrubik2000.kumapie.i18n.tr
import io.github.pedrubik2000.kumapie.lang.LoggedWord
import io.github.pedrubik2000.kumapie.lang.WordSort
import io.github.pedrubik2000.kumapie.lang.sortedFor
import io.github.pedrubik2000.kumapie.lang.wordRanges

private val ROW = 46.dp
private val GAP = 4.dp
private const val SHOWN = 4

@Composable
@OptIn(androidx.compose.foundation.ExperimentalFoundationApi::class)
internal fun MyWordsSection(words: List<LoggedWord>, onReplay: (LoggedWord) -> Unit) {
    var sort by remember { mutableStateOf(WordSort.RECENT) }
    var at by remember { mutableIntStateOf(0) }
    val shown = remember(words, sort) { words.sortedFor(sort) }
    val firstRow = remember { FocusRequester() }
    val chips = remember { WordSort.entries.associateWith { FocusRequester() } }
    var inChips by remember { mutableStateOf(false) }
    Column(Modifier.fillMaxWidth()) {
        SectionCaps(tr("My words"))
        if (words.isEmpty()) {
            Text(tr("Look a word up while you watch and it shows here."), color = Colors.dim, fontSize = 16.sp, modifier = Modifier.padding(top = 10.dp).focusable())
            return@Column
        }
        Row(Modifier.padding(top = 10.dp).onFocusChanged { inChips = it.hasFocus }, horizontalArrangement = Arrangement.spacedBy(3.dp)) {
            WordSort.entries.forEach { s -> SortChip(s, s == sort, inChips, chips.getValue(s), firstRow) { sort = s; at = 0 } }
        }
        if (shown.isEmpty()) Text(tr("Look a word up while you watch and it shows here."), color = Colors.dim, fontSize = 16.sp,
            modifier = Modifier.padding(top = 14.dp).focusProperties { up = chips.getValue(sort) }.focusRequester(firstRow).focusable())
        else Row(Modifier.padding(top = 14.dp)) {
            androidx.compose.runtime.CompositionLocalProvider(androidx.compose.foundation.gestures.LocalBringIntoViewSpec provides PageScroll(0f)) { LazyColumn(Modifier.width(300.dp).height((ROW + GAP) * SHOWN), verticalArrangement = Arrangement.spacedBy(GAP)) {
                itemsIndexed(shown, key = { _, w -> sort.name + w.word }) { i, w -> WordRow(i, w, if (i == 0) Modifier.focusProperties { up = chips.getValue(sort) }.focusRequester(firstRow) else Modifier, onFocus = { at = i }, onReplay = { onReplay(w) }) }
            } }
            WordDetail(shown.getOrNull(at), Modifier.padding(start = 24.dp).weight(1f))
        }
    }
}

private fun sortLabel(s: WordSort) = when (s) {
    WordSort.RECENT -> tr("Recent")
    WordSort.MOST -> tr("Most looked up")
    WordSort.ADDED -> tr("Added")
    WordSort.NOT_ADDED -> tr("Not added")
}

@Composable
private fun SortChip(sort: WordSort, selected: Boolean, open: Boolean, me: FocusRequester, below: FocusRequester, onPick: () -> Unit) {
    var focused by remember { mutableStateOf(false) }
    Box(Modifier.focusProperties { down = below; canFocus = selected || open }.focusRequester(me).onFocusChanged { focused = it.isFocused }.hint(HintKind.CHOOSE).clickable(onClick = onPick)
        .background(if (focused) Arcade.accent else if (selected) Colors.text else block(10)).padding(horizontal = 14.dp, vertical = 7.dp)) {
        Caps(sortLabel(sort), color = if (focused || selected) Color.Black else Colors.text, fontSize = 15.sp)
    }
}

@Composable
private fun WordRow(i: Int, w: LoggedWord, mod: Modifier, onFocus: () -> Unit, onReplay: () -> Unit) {
    var focused by remember { mutableStateOf(false) }
    val ink = if (focused) Color.Black else Colors.text
    Row(mod.fillMaxWidth().height(ROW).onFocusChanged { focused = it.isFocused; if (it.isFocused) onFocus() }.hint(HintKind.WORDS).clickable(onClick = onReplay)
        .background(if (focused) Arcade.accent else block(6)).padding(horizontal = 12.dp), verticalAlignment = Alignment.CenterVertically) {
        Text("%02d".format(i + 1), color = if (focused) Color.Black else Arcade.accent, fontSize = 14.sp, fontFamily = LookFonts.mono, modifier = Modifier.width(34.dp))
        Text(w.word, color = if (focused) Color.Black else if (w.added) Colors.mined else ink, fontSize = 22.sp, fontFamily = lookFace(w.word), fontWeight = FontWeight.Bold,
            maxLines = 1, modifier = Modifier.weight(1f))
        if (w.looks > 0) Text("${w.looks}×", color = if (focused) Color.Black else Colors.dim, fontSize = 14.sp, fontFamily = LookFonts.mono)
    }
}

@Composable
private fun WordDetail(w: LoggedWord?, modifier: Modifier) {
    if (w == null) return
    val line = remember(w) {
        buildAnnotatedString {
            append(w.sentence)
            wordRanges(w.sentence, w.word).forEach { addStyle(SpanStyle(background = Colors.text, color = Color.Black), it.first, it.last + 1) }
        }
    }
    Column(modifier) {
        Text(line, color = Colors.text, fontSize = 26.sp, fontFamily = lookFace(w.sentence), maxLines = 4)
        Text(meta(w), color = Colors.dim, fontSize = 13.sp, fontFamily = LookFonts.mono, modifier = Modifier.padding(top = 10.dp))
        if (w.meaning.isNotBlank()) Text(w.meaning, color = Colors.text, fontSize = 18.sp, fontFamily = lookFace(w.meaning), maxLines = 3, modifier = Modifier.padding(top = 8.dp))
    }
}

internal fun meta(w: LoggedWord): String {
    val s = w.at.toInt()
    return listOf(w.show, w.title, "%d:%02d".format(s / 60, s % 60), (if (w.looks > 0) tr("looked up %d×", w.looks) else ""), if (w.added) tr("added") else "")
        .filter { it.isNotBlank() }.joinToString(" · ")
}

internal fun replayLine(context: Context, w: LoggedWord) {
    val query = playableQuery(context, w.episode) ?: io.github.pedrubik2000.kumapie.lang.WordLog.of(context).query(w.episode)
    if (query == null) {
        Toast.makeText(context, tr("This line's video isn't saved on this TV"), Toast.LENGTH_LONG).show()
        return
    }
    context.startActivity(StreamActivity.intent(context, query, (w.at - 3).coerceAtLeast(0.0)))
}

@OptIn(androidx.compose.foundation.ExperimentalFoundationApi::class)
@Composable
internal fun StatsScroll(content: @Composable () -> Unit) {
    val margin = with(androidx.compose.ui.platform.LocalDensity.current) { 16.dp.toPx() }
    val spec = remember(margin) { PageScroll(margin) }
    androidx.compose.runtime.CompositionLocalProvider(androidx.compose.foundation.gestures.LocalBringIntoViewSpec provides spec, content = content)
}
