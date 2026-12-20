package io.github.pedrubik2000.kumapie.desktop

import io.github.pedrubik2000.kumapie.i18n.tr
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.PointerMatcher
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.onClick
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.pointer.PointerButton
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Popup
import androidx.compose.ui.window.PopupProperties
import io.github.pedrubik2000.kumapie.data.ContinueHidden
import io.github.pedrubik2000.kumapie.data.Discovery
import io.github.pedrubik2000.kumapie.data.Episode
import io.github.pedrubik2000.kumapie.data.Found
import io.github.pedrubik2000.kumapie.data.HomeSort
import io.github.pedrubik2000.kumapie.data.Mine
import io.github.pedrubik2000.kumapie.data.Settings
import io.github.pedrubik2000.kumapie.data.Show
import io.github.pedrubik2000.kumapie.data.continueRow
import io.github.pedrubik2000.kumapie.data.resumeLine
import io.github.pedrubik2000.kumapie.data.shown
import io.github.pedrubik2000.kumapie.ui.block
import io.github.pedrubik2000.kumapie.ui.planningOrder

private fun label(s: Show, e: Episode) = tr("Episode %d", e.number ?: (s.episodes.indexOfFirst { it.id == e.id } + 1))

@Composable
internal fun Home(addons: Discovery, streams: List<Pair<Show, Episode>>, mines: List<Mine>, hidden: Map<String, Long>,
                  onHidden: (Map<String, Long>) -> Unit, settings: Settings, openFound: (Found) -> Unit, play: (Show, Episode) -> Unit, playFound: (Found, Int) -> Unit) {
    val going = ContinueHidden.row(emptyList(), streams, hidden, mines)
    var menu by remember { mutableStateOf<String?>(null) }
    var picture by remember { mutableStateOf<Pair<Show, Episode>?>(null) }
    var removed by remember { mutableStateOf<Show?>(null) }
    LaunchedEffect(removed) { if (removed != null) { kotlinx.coroutines.delay(5_000); removed = null } }
    fun actions(s: Show, e: Episode) = listOfNotNull(tr("Open title page") to { openFound(s.found()) },
        tr("Change picture") to { picture = s to e },
        tr("Remove from Continue watching") to { removed = s; onHidden(ContinueHidden.hide(settings.prefs, "", s, e)) },
        (tr("Download series") to { PcShare.series(addons, s.found(), e.id) }).takeIf { s.kind == "stream" && e.number != null })
    val lists = remember(mines) {
        listOf(true to mines.filter { it.watching }, false to planningOrder(mines)).map { (watching, list) ->
            watching to list.filter { it.kitsuId.isNotEmpty() }
        }.filter { it.second.isNotEmpty() }
    }
    Box(Modifier.fillMaxSize()) {
    LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(bottom = 40.dp)) {
        going.firstOrNull()?.let { (s, e) -> item("hero") {
            Hero(addons, s, e, open = { openFound(s.found()) }, play = { play(s, e) }, menu = menu == "hero", onMenu = { menu = if (it) "hero" else null }, actions = actions(s, e)) } }
        if (going.isEmpty()) mines.firstNotNullOfOrNull { m -> nextAired(m)?.takeIf { m.watching && m.kitsuId.isNotEmpty() }?.let { m to it } }?.let { (m, next) ->
            item("ani-hero") { MineHero(m, tr("Continue watching"), next, openFound, playFound) }
        }
        if (going.size > 1) item("continue") {
            Section(tr("Continue watching"), tr("%d more", going.size - 1))
            DragRow {
                items(going.drop(1), key = { it.second.id }) { (s, e) ->
                    Box {
                        WideCard(addons, s, e, onMenu = { menu = e.id }) { play(s, e) }
                        if (menu == e.id) ContinueMenu(s, e, { menu = null }, actions(s, e))
                    }
                }
            }
        }
        lists.forEach { (watching, list) ->
            item(watching) { AniListRow(settings, watching, list, openFound) }
        }
        if (going.isEmpty() && lists.isEmpty()) item("new") { NewHome(settings, openFound, playFound) }
    }
    picture?.let { (show, episode) -> ChangePicture(show, episode, addons) { picture = null } }
    removed?.let { s ->
        Column(Modifier.align(Alignment.BottomCenter).fillMaxWidth().background(Color.Black)) {
            Box(Modifier.fillMaxWidth().height(2.dp).background(Look.accent))
            Row(Modifier.padding(start = 48.dp, end = 24.dp), verticalAlignment = Alignment.CenterVertically) {
                Line(tr("%s removed from Continue watching", s.shown), Look.body, Modifier.weight(1f))
                Caps(tr("Undo"), Modifier.clicks { removed = null; onHidden(ContinueHidden.unhide(settings.prefs, "", s.id)) }.padding(horizontal = 16.dp, vertical = 16.dp), Look.ink, 14.sp)
            }
        }
    }
    }
}

@Composable
private fun ContinueMenu(s: Show, e: Episode, onDismiss: () -> Unit, actions: List<Pair<String, () -> Unit>>, below: Boolean = false) {
    val drop = with(androidx.compose.ui.platform.LocalDensity.current) { 44.dp.roundToPx() }
    Popup(alignment = if (below) Alignment.TopStart else Alignment.BottomStart, offset = androidx.compose.ui.unit.IntOffset(0, if (below) drop else 0), onDismissRequest = onDismiss, properties = PopupProperties(focusable = true)) {
        Column(Modifier.width(320.dp).background(Color.Black).drawBehind { drawRect(Look.accent, size = Size(3.dp.toPx(), size.height)) }.padding(vertical = 6.dp)) {
            Row(Modifier.padding(horizontal = 16.dp, vertical = 9.dp), horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.Bottom) {
                Line(s.shown, Look.body.copy(fontWeight = androidx.compose.ui.text.font.FontWeight.Bold), Modifier.weight(1f, fill = false))
                Line(label(s, e), Look.mono)
            }
            actions.forEach { (name, run) -> Line(name, Look.body, Modifier.fillMaxWidth().background(block(6)).clicks { onDismiss(); run() }.padding(horizontal = 16.dp, vertical = 11.dp)) }
        }
    }
}

@Composable
private fun AniListRow(settings: Settings, watching: Boolean, list: List<Mine>, openFound: (Found) -> Unit) {
    val prefs = settings.prefs
    val words = if (watching) HomeSort.WATCHING else HomeSort.PLANNING
    var sort by remember(prefs, watching, PcSync.busy) {
        mutableStateOf(if (watching) HomeSort.watching(prefs) else HomeSort.planning(prefs))
    }
    val found = remember(list, sort) {
        HomeSort.sort(list, sort).mapNotNull { m -> m.found()?.let { m to it } }.distinctBy { it.second.id }
    }
    Section(if (watching) tr("Watching on AniList") else tr("Planning on AniList"), "${found.size}")
    DragRow {
        items(words) { word ->
            Caps(word.label(), Modifier.clicks {
                HomeSort.choose(prefs, watching, word)
                sort = word
            }.padding(end = 8.dp, bottom = 12.dp), if (word == sort) Look.ink else Look.muted, 12.sp)
        }
    }
    androidx.compose.runtime.key(sort) {
        DragRow {
            items(found, key = { it.second.id }) { (m, f) ->
                Tile(f.shownName, m.cover, HomeSort.line(m, sort) ?: mineLine(m), Modifier.width(140.dp), caption = false) { openFound(f) }
            }
        }
    }
}

@Composable
private fun Section(title: String, count: String, extra: @Composable () -> Unit = {}) = Row(Modifier.padding(start = 48.dp, top = 28.dp, bottom = 12.dp),
    horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.Bottom) {
    Caps(title, color = Look.ink, size = 13.sp)
    Line(count, Look.mono.copy(color = Look.accent))
    Spacer(Modifier.width(8.dp))
    extra()
}

@Composable
private fun Hero(addons: Discovery, s: Show, e: Episode, open: () -> Unit, play: () -> Unit, menu: Boolean, onMenu: (Boolean) -> Unit, actions: List<Pair<String, () -> Unit>>) {
    val look = showArt(s, addons, s.poster)
    BoxWithConstraints(Modifier.fillMaxWidth().height(470.dp)) {
        UrlImage(look.banner.replace("/t/p/w780/", "/t/p/original/"), Modifier.align(Alignment.TopEnd).fillMaxWidth(0.78f).fillMaxSize().fadeLeftAndDown(), Alignment.TopCenter)
        Column(Modifier.align(Alignment.BottomStart).padding(start = 48.dp, bottom = 26.dp).widthIn(max = 720.dp)) {
            Caps(tr("Continue watching"), color = Look.accent)
            Box(Modifier.padding(top = 8.dp).clicks(open)) {
                LogoOr(look.logo, Modifier.width(420.dp).height(150.dp)) { Line(s.shown, Look.mincho(46.sp)) }
            }
            Line(listOfNotNull(label(s, e), resumeLine(e)).joinToString(" · "), Look.mono.copy(color = Look.ink), Modifier.padding(top = 8.dp))
            e.resume?.takeIf { e.duration > 0 }?.let { Progress((it / e.duration).toFloat(), Modifier.padding(top = 10.dp).width(260.dp)) }
            Row(Modifier.padding(top = 18.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Button(tr("Resume"), primary = true, icon = "▶", onClick = play)
                Button(tr("Episodes"), onClick = open)
                Box {
                    Button("⋯") { onMenu(true) }
                    if (menu) ContinueMenu(s, e, { onMenu(false) }, actions, below = true)
                }
            }
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun WideCard(addons: Discovery, s: Show, e: Episode, onMenu: () -> Unit, onClick: () -> Unit) {
    val look = showArt(s, addons, s.poster)
    Column(Modifier.width(280.dp).clicks(onClick).onClick(matcher = PointerMatcher.mouse(PointerButton.Secondary), onClick = onMenu)) {
        Box(Modifier.fillMaxWidth().aspectRatio(16f / 9f)) {
            UrlImage(look.banner, Modifier.fillMaxSize(), Alignment.TopCenter)
            Box(Modifier.fillMaxSize().background(androidx.compose.ui.graphics.Brush.verticalGradient(0.5f to Color.Transparent, 1f to Color.Black.copy(alpha = 0.8f))))
            Box(Modifier.align(Alignment.BottomStart).padding(10.dp)) {
                LogoOr(look.logo, Modifier.width(176.dp).height(52.dp)) { Line(s.shown, Look.mincho(19.sp)) }
            }
            e.resume?.takeIf { e.duration > 0 }?.let { Progress((it / e.duration).toFloat(), Modifier.align(Alignment.BottomCenter).fillMaxWidth()) }
        }
        Line("${label(s, e)} · ${resumeLine(e)}", Look.mono, Modifier.padding(top = 8.dp))
    }
}


internal fun mineLine(m: Mine) = if (m.episodes != null) tr("Ep %1\$d / %2\$d", m.progress, m.episodes) else tr("Ep %d", m.progress)
@Composable
internal fun Tile(name: String, poster: String, line: String, modifier: Modifier, caption: Boolean, onClick: () -> Unit) {
    Column(modifier.clicks(onClick)) {
        UrlImage(poster, Modifier.fillMaxWidth().aspectRatio(2f / 3f)) {
            Line(name, Look.mincho(16.sp), Modifier.align(Alignment.Center).padding(10.dp), maxLines = 3)
        }
        if (caption) Line(name, Look.body.copy(fontSize = 13.sp, fontWeight = androidx.compose.ui.text.font.FontWeight.SemiBold, lineHeight = 18.sp, lineHeightStyle = androidx.compose.ui.text.style.LineHeightStyle(androidx.compose.ui.text.style.LineHeightStyle.Alignment.Center, androidx.compose.ui.text.style.LineHeightStyle.Trim.None)), Modifier.padding(top = 8.dp))
        Line(line, Look.mono, Modifier.padding(top = if (caption) 2.dp else 8.dp))
    }
}
