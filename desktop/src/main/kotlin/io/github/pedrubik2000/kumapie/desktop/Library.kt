package io.github.pedrubik2000.kumapie.desktop

import io.github.pedrubik2000.kumapie.i18n.tr
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.onClick
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.input.key.key
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Popup
import androidx.compose.ui.window.PopupProperties
import io.github.pedrubik2000.kumapie.data.Found
import io.github.pedrubik2000.kumapie.data.Mine
import io.github.pedrubik2000.kumapie.data.shown
import io.github.pedrubik2000.kumapie.ui.block

private enum class Filter(private val text: () -> String) {
    ALL({ tr("All") }), WATCHING({ tr("Watching") }), PLANNING({ tr("Planning") }), COMPLETED({ tr("Completed") }), SAVED({ tr("Saved") });
    val label get() = text()
}

private enum class Sort(private val text: () -> String) {
    RECENT({ tr("Recently watched") }), TITLE({ tr("Title") }), SCORE({ tr("Score") });
    val label get() = text()
}

private class Entry(val key: String, val name: String, val other: String, val poster: String, val line: String, val filters: Set<Filter>, val watchedAt: Long = 0,
                    val score: Int = 0, val format: String = "", val genres: List<String> = emptyList(), val open: () -> Unit)

@Composable
private fun DropPick(name: String, value: String?, options: List<Pair<String, () -> Unit>>) {
    var open by remember { mutableStateOf(false) }
    Box {
        Row(Modifier.clicks { open = !open }.background(if (value != null && name != tr("Sort")) Look.accent else block(10)).padding(horizontal = 12.dp, vertical = 7.dp)) {
            Line((if (value == null) name else "$name · $value").uppercase() + " ▾", Look.caps(11.sp, if (value != null && name != tr("Sort")) Color.Black else Look.ink, true))
        }
        if (open) Popup(alignment = Alignment.TopStart, offset = androidx.compose.ui.unit.IntOffset(0, with(androidx.compose.ui.platform.LocalDensity.current) { 34.dp.roundToPx() }),
            onDismissRequest = { open = false }, properties = PopupProperties(focusable = true)) {
            Column(Modifier.width(220.dp).heightIn(max = 420.dp).verticalScroll(rememberScrollState()).background(Color.Black)
                .drawBehind { drawRect(Look.accent, size = Size(3.dp.toPx(), size.height)) }.padding(vertical = 6.dp)) {
                options.forEach { (label, pick) -> Line(label, Look.body, Modifier.fillMaxWidth().clicks { open = false; pick() }.padding(horizontal = 16.dp, vertical = 9.dp)) }
            }
        }
    }
}

@Composable
internal fun Library(mines: List<Mine>, saved: List<Found>, playedAt: Map<String, Long>, openFound: (Found) -> Unit) {
    val entries = remember(mines, saved, playedAt) {
        val kept = saved.map { it.id }.toSet()
        mines.mapNotNull { m ->
            val f = m.found() ?: return@mapNotNull null
            val list = when { m.watching -> Filter.WATCHING; m.status == "PLANNING" -> Filter.PLANNING; m.status == "COMPLETED" -> Filter.COMPLETED; else -> null }
            Entry(f.id, f.shownName, m.romaji, m.cover, mineLine(m), setOfNotNull(Filter.ALL, list, Filter.SAVED.takeIf { f.id in kept }), playedAt[f.id] ?: 0, m.average, m.format, m.genres) { openFound(f) }
        } + saved.map { f -> Entry(f.id, f.shownName, f.name, f.poster, f.year, setOf(Filter.ALL, Filter.SAVED), playedAt[f.id] ?: 0) { openFound(f) } }
    }.sortedBy { e -> listOf(Filter.WATCHING, Filter.SAVED, Filter.PLANNING, Filter.COMPLETED).indexOfFirst { it in e.filters }.let { if (it < 0) 9 else it } }.distinctBy { it.key }
    var filter by remember { mutableStateOf(Filter.ALL) }
    var query by remember { mutableStateOf("") }
    var sort by remember { mutableStateOf(Sort.RECENT) }
    var format by remember { mutableStateOf<String?>(null) }
    var genre by remember { mutableStateOf<String?>(null) }
    val active = filter != Filter.ALL || query.isNotBlank() || format != null || genre != null
    val shown = entries.filter { filter in it.filters && (query.isBlank() || it.name.contains(query, true) || it.other.contains(query, true)) &&
        (format == null || it.format == format) && (genre == null || genre in it.genres) }.let { list ->
        when (sort) {
            Sort.RECENT -> list.sortedByDescending { it.watchedAt }
            Sort.TITLE -> list.sortedBy { it.name.lowercase() }
            Sort.SCORE -> list.sortedByDescending { it.score }
        }
    }
    Column(Modifier.fillMaxSize().padding(start = 48.dp, end = 48.dp, top = 36.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Caps(tr("Library"), color = Look.ink, size = 20.sp)
            Spacer(Modifier.width(28.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(3.dp)) {
                Filter.entries.forEach { f ->
                    val on = f == filter
                    Row(Modifier.clicks { filter = f }.background(if (on) Look.accent else block(10)).padding(horizontal = 12.dp, vertical = 7.dp),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        Line(f.label.uppercase(), Look.caps(11.sp, if (on) Color.Black else Look.ink, true))
                        Line("${entries.count { f in it.filters }}", Look.mono.copy(color = if (on) Color.Black else Look.muted, fontSize = 11.sp))
                    }
                }
            }
            Spacer(Modifier.weight(1f))
            BasicTextField(query, { query = it }, singleLine = true, textStyle = Look.body, cursorBrush = SolidColor(Look.accent),
                modifier = Modifier.width(260.dp).background(block(8)).padding(horizontal = 12.dp, vertical = 9.dp),
                decorationBox = { inner -> Box { if (query.isEmpty()) Line(tr("Search your shows"), Look.body.copy(color = Look.muted)); inner() } })
            Spacer(Modifier.width(8.dp))
            DropPick(tr("Sort"), sort.label, Sort.entries.map { it.label to { sort = it } })
        }
        val formats = remember(entries) { entries.map { it.format }.filter { it.isNotEmpty() }.distinct().sorted() }
        val genres = remember(entries) { entries.flatMap { it.genres }.distinct().sorted() }
        if (formats.isNotEmpty()) Row(Modifier.padding(top = 12.dp), horizontalArrangement = Arrangement.spacedBy(3.dp)) {
            DropPick(tr("Format"), format, listOf(tr("Any") to { format = null }) + formats.map { it to { format = it } })
            DropPick(tr("Genre"), genre, listOf(tr("Any") to { genre = null }) + genres.map { it to { genre = it } })
        }
        if (shown.isEmpty()) Column(Modifier.padding(top = 40.dp)) {
            Caps(when { !active -> tr("Nothing here yet"); query.isNotBlank() -> tr("No show matches \"%s\"", query); else -> tr("Nothing here with these filters") })
            if (active) Button(tr("Clear filters"), Modifier.padding(top = 14.dp), primary = true) { filter = Filter.ALL; query = ""; format = null; genre = null }
        }
        LazyVerticalGrid(GridCells.Adaptive(150.dp), Modifier.fillMaxSize().padding(top = 24.dp), horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalArrangement = Arrangement.spacedBy(20.dp), contentPadding = PaddingValues(bottom = 40.dp)) {
            items(shown, key = { it.key }) { e -> Tile(e.name, e.poster, e.line, Modifier, caption = true, onClick = e.open) }
        }
    }
}
