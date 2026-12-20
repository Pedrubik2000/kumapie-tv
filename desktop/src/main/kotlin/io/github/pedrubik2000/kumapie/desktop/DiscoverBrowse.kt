package io.github.pedrubik2000.kumapie.desktop

import io.github.pedrubik2000.kumapie.ui.browseLimit
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.pedrubik2000.kumapie.data.AniListBrowse
import io.github.pedrubik2000.kumapie.data.Found
import io.github.pedrubik2000.kumapie.data.Mine
import io.github.pedrubik2000.kumapie.data.Settings
import io.github.pedrubik2000.kumapie.i18n.tr
import io.github.pedrubik2000.kumapie.ui.factLine
import io.github.pedrubik2000.kumapie.ui.shown
import kotlinx.coroutines.CancellationException

private val SORTS = listOf("Most popular" to "POPULARITY_DESC", "Trending" to "TRENDING_DESC", "AniList score" to "SCORE_DESC", "Newest" to "START_DATE_DESC")

private val GENRES = listOf("Action", "Adventure", "Comedy", "Drama", "Ecchi", "Fantasy", "Horror", "Mahou Shoujo", "Mecha", "Music", "Mystery",
    "Psychological", "Romance", "Sci-Fi", "Slice of Life", "Sports", "Supernatural", "Thriller")

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun DiscoverBrowse(settings: Settings, openFound: (Found) -> Unit) {
    var genre by remember { mutableStateOf<String?>(null) }
    var limit by remember { mutableStateOf(settings.browseLimit) }
    var sort by remember { mutableStateOf(SORTS.first()) }
    var items by remember { mutableStateOf<List<Mine>>(emptyList()) }
    var page by remember { mutableStateOf(1) }
    var more by remember { mutableStateOf(false) }
    var failed by remember { mutableStateOf<String?>(null) }
    var loaded by remember { mutableStateOf(false) }
    var attempt by remember { mutableStateOf(0) }
    LaunchedEffect(genre, sort, page, attempt) {
        failed = null
        runCatching { AniListBrowse.page(AniListBrowse.Query(sort = listOf(sort.second), genreIn = setOfNotNull(genre)), page, settings.anilistToken, settings.prefs) }
            .onSuccess { items = if (page == 1) it.items else (items + it.items).distinctBy { m -> m.anilistId }; more = it.hasNext; loaded = true }
            .onFailure { if (it is CancellationException) throw it; failed = it.message ?: tr("Nothing found on AniList.") }
    }
    val reset = { g: String?, s: Pair<String, String> -> if (g != genre || s != sort || page != 1) { genre = g; sort = s; page = 1; items = emptyList(); loaded = false } }
    Column(Modifier.fillMaxSize(), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        FlowRow(horizontalArrangement = Arrangement.spacedBy(3.dp), verticalArrangement = Arrangement.spacedBy(3.dp)) {
            Caps(tr("Sort"), Modifier.padding(end = 12.dp))
            SORTS.forEach { s -> Chip(tr(s.first), s == sort) { reset(genre, s) } }
            Difficulty(limit) { limit = it; settings.browseLimit = it }
        }
        FlowRow(horizontalArrangement = Arrangement.spacedBy(3.dp), verticalArrangement = Arrangement.spacedBy(3.dp)) {
            Chip(tr("Any"), genre == null) { reset(null, sort) }
            GENRES.forEach { g -> Chip(g, g == genre) { reset(if (g == genre) null else g, sort) } }
        }
        val ids = remember(items) { items.map { it.kitsuId }.filter(String::isNotEmpty) }
        val level = titleLevels(items, ids, limit > 0)
        val shown = items.filter { it.kitsuId.isNotEmpty() && withinLimit(level(it.kitsuId), limit) }
        if (failed != null && items.isEmpty()) Row(Modifier.padding(top = 30.dp), horizontalArrangement = Arrangement.spacedBy(16.dp), verticalAlignment = Alignment.CenterVertically) {
            Line(tr("Couldn't load more: %s", failed ?: ""), Look.body.copy(color = Look.muted))
            Button(tr("Try again")) { attempt++ }
        } else if (!loaded) Caps(tr("Loading…"), Modifier.padding(top = 30.dp))
        else if (shown.isEmpty()) Caps(tr("Nothing found on AniList."), Modifier.padding(top = 30.dp))
        LazyVerticalGrid(GridCells.Adaptive(150.dp), Modifier.fillMaxSize().padding(top = 14.dp), horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalArrangement = Arrangement.spacedBy(20.dp), contentPadding = PaddingValues(bottom = 40.dp)) {
            items(shown, key = { it.anilistId }) { m -> BrowseTile(m) { m.found()?.let(openFound) } }
            if (more || (failed != null && items.isNotEmpty())) item(span = { GridItemSpan(maxLineSpan) }) {
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(16.dp), verticalAlignment = Alignment.CenterVertically) {
                    failed?.let { Line(tr("Couldn't load more: %s", it), Look.body.copy(color = Look.muted)) }
                    Button(if (failed != null) tr("Try again") else tr("More")) { if (failed != null) attempt++ else page++ }
                }
            }
        }
    }
}

@Composable
private fun BrowseTile(m: Mine, onClick: () -> Unit) =
    Tile(m.shown(), m.cover, factLine(m.year.takeIf { it > 0 }?.toString(), m.average.takeIf { it > 0 }?.let { tr("AniList %d", it) }), Modifier, true, onClick)
