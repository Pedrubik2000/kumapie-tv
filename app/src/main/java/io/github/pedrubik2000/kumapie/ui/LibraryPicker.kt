package io.github.pedrubik2000.kumapie.ui

import androidx.compose.foundation.focusGroup
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusDirection
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.tv.material3.ProvideTextStyle
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.tv.material3.Border
import androidx.tv.material3.ButtonDefaults
import androidx.tv.material3.Text
import io.github.pedrubik2000.kumapie.data.Mine
import io.github.pedrubik2000.kumapie.i18n.tr

private const val TAGS_SHOWN = 40


internal fun picksOf(f: LibraryFilters, kind: PickerKind): ChipPicks = if (kind == PickerKind.GENRES) f.genres else f.tags

private fun withPicks(f: LibraryFilters, kind: PickerKind, p: ChipPicks): LibraryFilters = if (kind == PickerKind.GENRES) f.copy(genres = p) else f.copy(tags = p)

internal fun names(inList: List<Mine>, kind: PickerKind, picks: ChipPicks): List<Pair<String, Int>> {
    val counts = inList.flatMap { if (kind == PickerKind.GENRES) it.genres else it.tags }.groupingBy { it }.eachCount()
    val base = if (kind == PickerKind.GENRES) counts.toList().sortedBy { it.first }
        else counts.toList().sortedWith(compareBy({ -it.second }, { it.first })).take(TAGS_SHOWN)
    val missing = (picks.include + picks.exclude).filter { n -> base.none { it.first == n } }.map { it to (counts[it] ?: 0) }
    return base + missing
}

internal class PickerSource(val page: String, val title: String, val caption: (PickerKind) -> String, val chips: (PickerKind) -> List<Pair<String, Int>>,
                            val picks: (PickerKind) -> ChipPicks, val onPicks: (PickerKind, ChipPicks) -> Unit)

internal fun librarySource(list: LibraryList, inList: List<Mine>, filters: LibraryFilters, onFilters: (LibraryFilters) -> Unit) = PickerSource(
    tr("Library"), tr("Filter %s", list.label()),
    { k -> (if (k == PickerKind.GENRES) tr("Genres") else tr("Tags")).uppercase() + " · " + tr("counts from your %1\$d %2\$s titles", inList.size, list.label()) },
    { k -> names(inList, k, picksOf(filters, k)) }, { k -> picksOf(filters, k) }, { k, p -> onFilters(withPicks(filters, k, p)) })

@Composable
@OptIn(ExperimentalComposeUiApi::class)
internal fun LibraryPicker(kind: PickerKind, onKind: (PickerKind) -> Unit, source: PickerSource, line: LibraryLine?, shown: String, onClose: () -> Unit) {
    val picks = source.picks(kind)
    val chips = source.chips(kind)
    val first = remember(kind) { FocusRequester() }
    val clear = remember { FocusRequester() }
    val tail = remember(chips.size) { FocusRequester() }
    var inside by remember { mutableStateOf(false) }
    var seen by remember { mutableIntStateOf(chips.size) }
    LaunchedEffect(chips.size) {
        if (chips.size < seen) {
            repeat(2) { withFrameNanos { } }
            if (!inside) (if (chips.isEmpty()) clear else tail).focusSoon()
        }
        seen = chips.size
    }
    LaunchedEffect(kind, chips.isEmpty()) { (if (chips.isEmpty()) clear else first).focusSoon() }
    val panel = Modifier.fillMaxSize().padding(start = RAIL, end = 28.dp, bottom = maxOf(28.dp, rememberHintRoom()))
    Column(panel.onBackKey { onClose() }.focusProperties { exit = { if (it == FocusDirection.Left) FocusRequester.Cancel else FocusRequester.Default } }
        .onFocusChanged { inside = it.hasFocus }.focusGroup().arcadePanel()) {
        LookCaption(source.page + " · " + tr("Filters"), right = source.caption(kind))
        Title(source.title, fontSize = 30.sp, modifier = Modifier.padding(top = 8.dp))
        Row(Modifier.padding(top = 8.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            PickerKind.entries.forEach { k ->
                FlatButton({ onKind(k) }, Modifier.hint(HintKind.CHOOSE), current = k == kind, underline = true) {
                    Caps(if (k == PickerKind.GENRES) tr("Genres") else tr("Tags"), fontSize = 14.sp)
                }
            }
        }
        if (chips.isEmpty()) Text(if (kind == PickerKind.TAGS) tr("No tags yet: they arrive with the next AniList refresh") else tr("Nothing to pick yet"), color = Colors.dim, modifier = Modifier.padding(top = 8.dp))
        FlowRow(Modifier.weight(1f).fillMaxWidth().verticalScroll(rememberScrollState()).padding(top = 12.dp), horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)) {
            chips.forEachIndexed { i, (name, count) ->
                PickChip(name, count, picks, { source.onPicks(kind, picks.cycle(name)) },
                    (if (i == 0) Modifier.focusRequester(first) else Modifier).then(if (i == chips.lastIndex) Modifier.focusRequester(tail) else Modifier))
            }
        }
        Text(tr("OK on a chip: off → ✓ include → ✕ exclude"), color = Colors.dim, fontSize = 14.sp, modifier = Modifier.padding(vertical = 10.dp))
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            Text(line?.toString().orEmpty(), color = Colors.text, fontFamily = LookFonts.mono, fontSize = 14.sp, modifier = Modifier.weight(1f))
            Button(onClick = { source.onPicks(kind, ChipPicks()) }, modifier = Modifier.hint(HintKind.CHOOSE).focusRequester(clear)) { Caps(tr("Clear")) }
            Button(onClick = onClose, modifier = Modifier.hint(HintKind.CHOOSE)) { Caps(tr("Show %s titles", shown)) }
        }
    }
}

private val CHIP_TEXT = TextStyle(fontFamily = LookFonts.ui, fontSize = 14.sp, fontWeight = FontWeight.Medium)

@Composable
private fun PickChip(name: String, count: Int, picks: ChipPicks, onClick: () -> Unit, modifier: Modifier) {
    val on = name in picks.include
    val off = name in picks.exclude
    var focused by remember { mutableStateOf(false) }
    val ink = if (focused) Color.Black else Colors.text
    androidx.tv.material3.Button(onClick = onClick, modifier = modifier.hint(HintKind.CHOOSE).onFocusChanged { focused = it.isFocused }.drawWithContent {
        drawContent()
        if (focused) drawRect(Color.Black, Offset(0f, size.height - 3.dp.toPx()), Size(size.width, 3.dp.toPx()))
    }, scale = ButtonDefaults.scale(focusedScale = 1f),
        colors = ButtonDefaults.colors(containerColor = block(if (on) 22 else if (off) 5 else 10), contentColor = Colors.text,
            focusedContainerColor = Arcade.accent, focusedContentColor = Color.Black, pressedContainerColor = Arcade.accent, pressedContentColor = Color.Black),
        shape = ButtonDefaults.shape(Slab), contentPadding = PaddingValues(horizontal = 14.dp, vertical = 7.dp),
        border = ButtonDefaults.border(border = Border.None, focusedBorder = Border.None)) {
        ProvideTextStyle(CHIP_TEXT) {
            Text(buildAnnotatedString {
                if (on) withStyle(SpanStyle(color = if (focused) Color.Black else Arcade.accent)) { append("✓ ") }
                if (off) withStyle(SpanStyle(color = if (focused) Color.Black else Colors.dim)) { append("✕ ") }
                withStyle(SpanStyle(color = if (off && !focused) Colors.dim else ink, textDecoration = if (off) TextDecoration.LineThrough else null)) { append(name) }
            })
            if (count >= 0) Text("  $count", color = (if (focused) Color.Black else Colors.dim).copy(alpha = 0.6f), fontFamily = LookFonts.mono, fontSize = 12.sp)
        }
    }
}
