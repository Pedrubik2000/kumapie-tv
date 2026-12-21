package io.github.pedrubik2000.kumapie.mobile.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.State
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import coil3.compose.AsyncImage
import io.github.pedrubik2000.kumapie.data.AniListLists
import io.github.pedrubik2000.kumapie.data.Found
import io.github.pedrubik2000.kumapie.data.Mine
import io.github.pedrubik2000.kumapie.data.Settings
import io.github.pedrubik2000.kumapie.i18n.tr
import io.github.pedrubik2000.kumapie.lang.TitleDifficulty
import io.github.pedrubik2000.kumapie.ui.AiringBand
import io.github.pedrubik2000.kumapie.ui.Colors
import io.github.pedrubik2000.kumapie.ui.FormatBand
import io.github.pedrubik2000.kumapie.ui.LIMIT_MAX
import io.github.pedrubik2000.kumapie.ui.LibraryFilters
import io.github.pedrubik2000.kumapie.ui.LibraryList
import io.github.pedrubik2000.kumapie.ui.LibraryMemory
import io.github.pedrubik2000.kumapie.ui.LibrarySort
import io.github.pedrubik2000.kumapie.ui.LookFonts
import io.github.pedrubik2000.kumapie.ui.NeutralPoster
import io.github.pedrubik2000.kumapie.ui.YearBand
import io.github.pedrubik2000.kumapie.ui.bandColour
import io.github.pedrubik2000.kumapie.ui.block
import io.github.pedrubik2000.kumapie.ui.found
import io.github.pedrubik2000.kumapie.ui.library
import io.github.pedrubik2000.kumapie.ui.libraryView
import io.github.pedrubik2000.kumapie.ui.limitLabel
import io.github.pedrubik2000.kumapie.ui.shown
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

private const val REFRESH_EVERY_MS = 10 * 60_000L
private val SORTS = listOf(LibrarySort.MINE, LibrarySort.EASIEST, LibrarySort.SCORE)

@Composable
internal fun rememberLists(settings: Settings): State<List<Mine>?> {
    val wrote = io.github.pedrubik2000.kumapie.data.AniList.wroteAt
    return produceState<List<Mine>?>(null, settings.anilist, settings.anilistToken, wrote) {
        val user = settings.anilist
        if (settings.anilistToken.isEmpty() || user.isEmpty()) return@produceState run { value = emptyList() }
        val cached = withContext(Dispatchers.IO) { AniListLists.cached(settings.prefs, user) }
        if (value == null) value = cached
        if (LibraryMemory.account == user && System.currentTimeMillis() - LibraryMemory.at < REFRESH_EVERY_MS && wrote < LibraryMemory.at) return@produceState
        runCatching { AniListLists.refresh(settings.prefs, user, settings.anilistToken) }.onSuccess {
            LibraryMemory.account = user
            LibraryMemory.at = System.currentTimeMillis()
            value = it
        }
    }
}

@Composable
fun LibraryScreen(library: io.github.pedrubik2000.kumapie.mobile.offline.Library, onOpen: (Found) -> Unit, onWatch: (Map<String, String>) -> Unit,
                  onLogin: () -> Unit, onBack: () -> Unit) {
    val settings = library.settings
    BackHandler(onBack = onBack)
    val lists by rememberLists(settings)
    val all = lists
    var list by remember { mutableStateOf(LibraryMemory.list ?: LibraryList.WATCHING) }
    var filters by remember { mutableStateOf(LibraryMemory.filters ?: settings.library) }
    val wide = wide()
    val edge = if (wide) 24.dp else 18.dp
    Column(Modifier.fillMaxSize().background(Colors.background).statusBarsPadding()) {
        Row(Modifier.fillMaxWidth().padding(start = edge, end = edge, top = 16.dp, bottom = 4.dp), verticalAlignment = Alignment.CenterVertically) {
            Text(tr("Library").uppercase(), color = Colors.text, fontFamily = LookFonts.caps, fontWeight = FontWeight.Medium, fontSize = 22.sp, letterSpacing = 0.14.em, modifier = Modifier.weight(1f))
            if (!all.isNullOrEmpty()) Text(updated(LibraryMemory.at), color = Colors.dim, fontFamily = LookFonts.mono, fontSize = 12.sp)
        }
        if (library.videos.tree != null) {
            var folder by remember { mutableStateOf(library.videos.showFolder ?: settings.anilistToken.isEmpty()) }
            FolderTabs(folder, edge) { folder = it; library.videos.showFolder = it }
            if (folder) {
                FolderTitles(library.videos, edge, onOpen, onWatch)
                return@Column
            }
        }
        when {
            all == null -> Text(tr("Loading…"), color = Colors.dim, modifier = Modifier.padding(edge))
            settings.anilistToken.isEmpty() -> NothingToPick(tr("Log in with AniList to see your lists here"), "", onLogin, tr("Log in"))
            else -> {
                val pick = { l: LibraryList, f: LibraryFilters ->
                    list = l
                    LibraryMemory.list = l
                    filters = f
                    LibraryMemory.filters = f
                    settings.library = f
                }
                LibraryBody(all, list, filters, edge, wide, { pick(it, filters.on(it)) }, { pick(list.with(it), it) }, onOpen)
            }
        }
    }
}

private fun updated(at: Long): String {
    val min = if (at == 0L) -1 else ((System.currentTimeMillis() - at) / 60_000).toInt()
    return when {
        min < 0 -> "AniList"
        min < 1 -> tr("AniList · updated just now")
        min < 60 -> tr("AniList · updated %d min ago", min)
        else -> tr("AniList · updated %d h ago", min / 60)
    }
}

@Composable
private fun LibraryBody(all: List<Mine>, list: LibraryList, f: LibraryFilters, edge: androidx.compose.ui.unit.Dp, wide: Boolean, onList: (LibraryList) -> Unit,
                        onFilters: (LibraryFilters) -> Unit, onOpen: (Found) -> Unit) {
    val inList = list.of(all)
    val levelOf = rememberLevelOf(all, inList.map { it.kitsuId }.filter { it.isNotEmpty() })
    val view = libraryView(all, list, f, levelOf)
    Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(horizontal = edge), horizontalArrangement = Arrangement.spacedBy(24.dp)) {
        LibraryList.entries.forEach { l ->
            val on = l == list
            Column(Modifier.clickable { onList(l) }.padding(top = 10.dp)) {
                Text(l.label().uppercase() + " · " + l.of(all).size, color = if (on) Colors.accent else Colors.dim, fontFamily = LookFonts.caps, fontWeight = FontWeight.Medium,
                    fontSize = 15.sp, letterSpacing = 0.08.em, maxLines = 1, modifier = Modifier.padding(bottom = 8.dp))
                Box(Modifier.fillMaxWidth().height(2.dp).background(if (on) Colors.accent else Color.Transparent))
            }
        }
    }
    val chips = @Composable { Filters(inList, f, onFilters) }
    val sort = @Composable { Sorts(f.sort) { onFilters(f.copy(sort = it)) } }
    if (androidx.compose.ui.platform.LocalConfiguration.current.screenWidthDp >= 1100) Row(Modifier.fillMaxWidth().padding(horizontal = edge, vertical = 12.dp), verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.weight(1f).horizontalScroll(rememberScrollState())) { chips() }
        sort()
    } else Column(Modifier.padding(horizontal = edge, vertical = 12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Box(Modifier.horizontalScroll(rememberScrollState())) { chips() }
        sort()
    }
    if (view.items.isEmpty()) Text(if (view.total == 0) tr("Nothing in this list yet") else tr("Nothing here with these filters"), color = Colors.dim, modifier = Modifier.padding(horizontal = edge, vertical = 12.dp))
    LazyVerticalGrid(GridCells.Adaptive(if (wide) 220.dp else 140.dp), Modifier.fillMaxSize(), contentPadding = PaddingValues(start = edge, end = edge, bottom = 24.dp),
        horizontalArrangement = Arrangement.spacedBy(14.dp), verticalArrangement = Arrangement.spacedBy(16.dp)) {
        items(view.items, key = { it.anilistId }) { m -> Cover(m, list, levelOf(m.kitsuId)) { onOpen(m.found()) } }
        item(span = { androidx.compose.foundation.lazy.grid.GridItemSpan(maxLineSpan) }) { Box(Modifier.navigationBarsPadding()) }
    }
}

@Composable
private fun Cover(m: Mine, list: LibraryList, level: TitleDifficulty?, onClick: () -> Unit) = Column(Modifier.clickable(onClick = onClick)) {
    Box(Modifier.fillMaxWidth().aspectRatio(4f / 5f)) {
        NeutralPoster(m.shown(), Modifier.matchParentSize(), showTitle = false)
        AsyncImage(m.cover, m.shown(), contentScale = ContentScale.Crop, alignment = Alignment.TopCenter, modifier = Modifier.matchParentSize())
        val done = m.episodes?.takeIf { it > 0 && m.progress > 0 && list != LibraryList.COMPLETED }?.let { m.progress.toFloat() / it }
        if (done != null) ProgressBar(done, Modifier.align(Alignment.BottomCenter).fillMaxWidth().height(2.dp))
    }
    val name = m.shown()
    Text(name, color = Colors.text, fontFamily = jaFace(name), fontWeight = FontWeight.Bold, fontSize = 14.sp, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(top = 8.dp))
    Row(Modifier.padding(top = 2.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(m.episodes?.let { tr("Ep %1\$d / %2\$d", m.progress, it) } ?: tr("Ep %d", m.progress), color = Colors.dim, fontFamily = LookFonts.mono, fontSize = 12.sp, maxLines = 1)
        if (level != null) {
            Box(Modifier.size(9.dp).background(bandColour(level.band)))
            Text("${level.percent}%", color = Colors.dim, fontFamily = LookFonts.mono, fontSize = 12.sp, maxLines = 1)
        }
    }
}

@Composable
private fun Sorts(sort: LibrarySort, onSort: (LibrarySort) -> Unit) = Row(Modifier.padding(start = 12.dp), horizontalArrangement = Arrangement.spacedBy(3.dp)) {
    SORTS.forEach { s ->
        val on = s == sort
        Text(s.label().uppercase(), color = if (on) Color.Black else Colors.text, fontFamily = LookFonts.caps, fontWeight = FontWeight.Medium, fontSize = 13.sp, letterSpacing = 0.08.em, maxLines = 1,
            modifier = Modifier.background(if (on) Colors.accent else block(10)).clickable { onSort(s) }.padding(horizontal = 14.dp, vertical = 12.dp))
    }
}

@Composable
private fun Filters(inList: List<Mine>, f: LibraryFilters, onFilters: (LibraryFilters) -> Unit) = Row(horizontalArrangement = Arrangement.spacedBy(3.dp), verticalAlignment = Alignment.CenterVertically) {
    Chip(tr("Format"), f.format.takeIf { it != FormatBand.ANY }?.label(), FormatBand.entries.map { it.label() to { onFilters(f.copy(format = it)) } })
    val genres = remember(inList) { inList.flatMap { it.genres }.distinct().sorted() }
    Chip(tr("Genres"), (f.genres.include.size + f.genres.exclude.size).takeIf { it > 0 }?.toString(), genres.map {
        (if (it in f.genres.include) "✓ " else if (it in f.genres.exclude) "– " else "") + it to { onFilters(f.copy(genres = f.genres.cycle(it))) }
    }, keepOpen = true)
    Chip(tr("Year"), f.year.takeIf { it != YearBand.ANY }?.label(), YearBand.entries.map { it.label() to { onFilters(f.copy(year = it)) } })
    Chip(tr("Airing"), f.airing.takeIf { it != AiringBand.ANY }?.label(), AiringBand.entries.map { it.label() to { onFilters(f.copy(airing = it)) } })
    DifficultyChip(f.limit) { onFilters(f.copy(limit = it)) }
    Chip(tr("Show only"), tr("In progress").takeIf { f.inProgress }, listOf(
        tr("All") to { onFilters(f.copy(inProgress = false)) },
        tr("In progress") to { onFilters(f.copy(inProgress = true)) },
    ))
    if (f.active) Text(tr("Clear").uppercase(), color = Colors.text, fontFamily = LookFonts.caps, fontWeight = FontWeight.Medium, fontSize = 13.sp, letterSpacing = 0.08.em,
        modifier = Modifier.clickable { onFilters(LibraryFilters(sort = f.sort)) }.padding(horizontal = 14.dp, vertical = 12.dp))
}

@Composable
internal fun DifficultyChip(limit: Int, onLimit: (Int) -> Unit) =
    Chip(tr("Difficulty"), limit.takeIf { it > 0 }?.let(::limitLabel), (0..LIMIT_MAX).map { limitLabel(it) to { onLimit(it) } })

@Composable
private fun Chip(name: String, value: String?, options: List<Pair<String, () -> Unit>>, keepOpen: Boolean = false) {
    var open by remember { mutableStateOf(false) }
    Box {
        Text(if (value == null) "$name ▾" else "$name · $value ▾", color = if (value == null) Colors.text else Color.Black, fontSize = 14.sp, maxLines = 1,
            modifier = Modifier.background(if (value == null) block(10) else Colors.accent).clickable { open = true }.padding(horizontal = 14.dp, vertical = 12.dp))
        DropdownMenu(open, { open = false }, containerColor = Color.Black) {
            options.forEach { (label, pick) -> DropdownMenuItem(text = { Text(label, color = Colors.text) }, onClick = { if (!keepOpen) open = false; pick() }) }
        }
    }
}
