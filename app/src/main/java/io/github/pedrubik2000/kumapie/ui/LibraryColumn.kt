package io.github.pedrubik2000.kumapie.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.tv.material3.Border
import androidx.tv.material3.ButtonDefaults
import androidx.tv.material3.ProvideTextStyle
import androidx.tv.material3.Text
import io.github.pedrubik2000.kumapie.data.Mine
import io.github.pedrubik2000.kumapie.i18n.tr

internal val PANEL_WIDTH = 232.dp
internal val CONTENT_START = RAIL + PANEL_WIDTH + 16.dp
private val ROW_PADDING = PaddingValues(horizontal = 12.dp, vertical = 6.dp)

internal enum class PickerKind { GENRES, TAGS }

internal class PickerLinks(val genres: FocusRequester, val tags: FocusRequester, val open: (PickerKind) -> Unit)

internal fun picksLabel(p: ChipPicks): String = if (!p.any) tr("Any") else listOfNotNull(
    p.include.size.takeIf { it > 0 }?.let { "$it ✓" }, p.exclude.size.takeIf { it > 0 }?.let { "$it ✕" }).joinToString(" ")

@Composable
internal fun LibraryColumn(all: List<Mine>, list: LibraryList, filters: LibraryFilters, entry: FocusRequester, toGrid: FocusRequester?,
                           toRail: () -> FocusRequester, onList: (LibraryList) -> Unit, onFilters: (LibraryFilters) -> Unit, picker: PickerLinks, modifier: Modifier,
                           onLogin: (() -> Unit)? = null, onFolder: (() -> Unit)? = null) {
    val counts = remember(all) { LibraryList.entries.associateWith { it.of(all).size } }
    val sides = Modifier.fillMaxWidth().focusProperties { toGrid?.let { right = it }; left = toRail() }
    var text by remember { mutableStateOf(filters.query) }
    Column(modifier.width(PANEL_WIDTH).onBackKey { runCatching { toRail().requestFocus() } }.sideColumn().verticalScroll(rememberScrollState()).padding(vertical = 12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
        TvTextField(text, { text = it }, onDone = { onFilters(filters.copy(query = text.trim())) },
            sides.onFocusChanged { if (!it.isFocused && text.trim() != filters.query) onFilters(filters.copy(query = text.trim())) }, placeholder = tr("Search my %d titles", all.size))
        if (onLogin != null) Section(tr("In kumapie"))
        val folderFirst = onFolder != null && all.isEmpty()
        if (onFolder != null) ListRow(tr("My folder"), null, false, onFolder, if (folderFirst) sides.focusRequester(entry) else sides, false)
        (if (onLogin == null) LibraryList.entries else LOCAL_LISTS).forEach { l ->
            ListRow(l.label(), counts.getValue(l), l == list, { onList(l) }, if (l == list && !folderFirst) sides.focusRequester(entry) else sides, toGrid != null)
        }
        Section(tr("Filters").uppercase())
        FilterRow(tr("Sort"), filters.sort.label(), sides, { by -> onFilters(filters.copy(sort = filters.sort.step(by))) })
        FilterRow(tr("Difficulty"), limitLabel(filters.limit), sides,
            { by -> onFilters(filters.copy(limit = (filters.limit + by).coerceIn(0, LIMIT_MAX))) })
        if (onLogin != null) {
            Section("AniList")
            ListRow(tr("Log in for your AniList lists"), null, false, onLogin, sides, false)
            return@Column
        }
        FilterRow(tr("Genres"), picksLabel(filters.genres), sides.then(Modifier.focusRequester(picker.genres)), {}, onOpen = { picker.open(PickerKind.GENRES) })
        FilterRow(tr("Tags"), picksLabel(filters.tags), sides.then(Modifier.focusRequester(picker.tags)), {}, onOpen = { picker.open(PickerKind.TAGS) })
        FilterRow(tr("Format"), filters.format.label(), sides, { by -> onFilters(filters.copy(format = filters.format.step(by))) })
        FilterRow(tr("Episodes"), filters.episodes.label(), sides, { by -> onFilters(filters.copy(episodes = filters.episodes.step(by))) })
        FilterRow(tr("Year"), filters.year.label(), sides, { by -> onFilters(filters.copy(year = filters.year.step(by))) })
        FilterRow(tr("Airing"), filters.airing.label(), sides, { by -> onFilters(filters.copy(airing = filters.airing.step(by))) })
        FilterRow(tr("Show only"), if (filters.inProgress) tr("In progress") else tr("All"), sides, { onFilters(filters.copy(inProgress = !filters.inProgress)) })
    }
}

@Composable
internal fun Section(text: String) =
    Text(text.uppercase(), color = Colors.dim, fontSize = 12.sp, letterSpacing = 0.14.em, fontFamily = LookFonts.caps,
        modifier = Modifier.padding(top = 12.dp, start = 12.dp, bottom = 2.dp))

@Composable
internal fun FlatButton(onClick: () -> Unit, modifier: Modifier, current: Boolean = false, underline: Boolean = false, content: @Composable RowScope.(Boolean) -> Unit) {
    var focused by remember { mutableStateOf(false) }
    androidx.tv.material3.Button(onClick = onClick, modifier = modifier.onFocusChanged { focused = it.isFocused }.drawBehind {
        if (current && !focused) {
            if (underline) drawRect(Colors.accent, Offset(0f, size.height - UNDERLINE.toPx()), Size(size.width, UNDERLINE.toPx()))
            else drawRect(Colors.accent, size = Size(BAR.toPx(), size.height))
        }
    }, scale = ButtonDefaults.scale(focusedScale = 1f),
        colors = ButtonDefaults.colors(containerColor = Color.Transparent, contentColor = if (current) Colors.text else Colors.dim,
            focusedContainerColor = Arcade.accent, focusedContentColor = Color.Black, pressedContainerColor = Arcade.accent, pressedContentColor = Color.Black),
        shape = ButtonDefaults.shape(Slab), contentPadding = ROW_PADDING,
        border = ButtonDefaults.border(border = Border.None, focusedBorder = Border.None)) {
        ProvideTextStyle(LIST_TEXT) { content(focused) }
    }
}

private val LIST_TEXT = TextStyle(fontFamily = LookFonts.ui, fontSize = 16.sp)
private val BAR = 5.dp
private val UNDERLINE = 3.dp

@Composable
internal fun ListRow(label: String, count: Int?, selected: Boolean, onSelect: () -> Unit, modifier: Modifier, canEnter: Boolean = true) =
    FlatButton(onSelect, modifier.hint(if (canEnter) HintKind.ROW else HintKind.SELECT), selected) { focused ->
        Text(label, modifier = Modifier.weight(1f))
        count?.let { Text("$it", color = if (focused) Color.Black else if (selected) Arcade.accent else Colors.dim, fontFamily = LookFonts.mono, fontSize = 13.sp) }
    }
