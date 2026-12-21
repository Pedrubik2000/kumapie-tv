package io.github.pedrubik2000.kumapie.mobile.ui

import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.windowInsetsTopHeight
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.widthIn
import dev.chrisbanes.haze.hazeSource
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Surface
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import io.github.pedrubik2000.kumapie.data.shown
import io.github.pedrubik2000.kumapie.data.resumeLine
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.BarChart
import androidx.compose.material.icons.filled.Explore
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Style
import androidx.compose.material.icons.filled.VideoLibrary
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import coil3.compose.AsyncImage
import io.github.pedrubik2000.kumapie.data.Episode
import io.github.pedrubik2000.kumapie.data.Show
import io.github.pedrubik2000.kumapie.i18n.tr
import io.github.pedrubik2000.kumapie.mobile.offline.Library
import io.github.pedrubik2000.kumapie.data.ContinueHidden
import io.github.pedrubik2000.kumapie.data.Mine
import io.github.pedrubik2000.kumapie.ui.Colors
import io.github.pedrubik2000.kumapie.ui.found
import io.github.pedrubik2000.kumapie.ui.planningOrder
import io.github.pedrubik2000.kumapie.ui.shown
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.ui.input.pointer.pointerInput
import io.github.pedrubik2000.kumapie.ui.NeutralPoster
fun io.github.pedrubik2000.kumapie.data.Settings.learning(): Set<String> =
    io.github.pedrubik2000.kumapie.data.Lang.SHOWN.map { it.code }.toSet()

internal class Dest(val icon: ImageVector, val label: String, val go: () -> Unit, val badge: Int = 0, val short: String = label)

@Composable
internal fun wide(): Boolean = androidx.compose.ui.platform.LocalConfiguration.current.let { it.screenWidthDp >= 600 && it.screenHeightDp >= 560 }

@Composable
internal fun destinations(homeLang: String, onDiscover: () -> Unit, onLibrary: () -> Unit,
                          onStats: () -> Unit, onReview: (() -> Unit)? = null,
                          refresh: Any? = null,
                          onSettings: () -> Unit): Pair<List<Dest>, List<Dest>> {
    val context = androidx.compose.ui.platform.LocalContext.current
    val synced by io.github.pedrubik2000.kumapie.lang.DeviceSync.last.collectAsState()
    val due by androidx.compose.runtime.produceState(0, homeLang, onReview != null, refresh, synced) {
        value = if (onReview == null) 0 else runCatching { io.github.pedrubik2000.kumapie.lang.ownDueCount(context, homeLang) }.getOrDefault(0)
    }
    val main = listOfNotNull(
        Dest(Icons.Default.Explore, tr("Discover"), onDiscover).takeIf { homeLang == "ja" },
        Dest(Icons.Default.VideoLibrary, tr("Library"), onLibrary).takeIf { homeLang == "ja" },
        onReview?.let { Dest(Icons.Default.Style, tr("Review"), it, badge = due) },
    )
    val extra = listOfNotNull(
        Dest(Icons.Default.BarChart, tr("Stats"), onStats),
        Dest(Icons.Default.Settings, tr("Settings"), onSettings),
    )
    return main to extra
}


@Composable
internal fun MoreSheet(items: List<Dest>, onClose: () -> Unit) = PhoneMoreSheet(items, onClose)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun HomeScreen(
    library: Library,
    onShows: (List<Show>) -> Unit,
    onShow: (Show) -> Unit,
    onStats: () -> Unit,
    onSettings: (section: String?) -> Unit,
    onReview: (() -> Unit)? = null,
    onDiscover: () -> Unit = {},
    onLibrary: () -> Unit = {},
    onDiscovered: (io.github.pedrubik2000.kumapie.data.Found) -> Unit = {},
    onPlay: (Show, Episode) -> Unit = { s, _ -> onShow(s) },
    homeLang: String = "ja",
    onHomeLang: (String) -> Unit = {},
) {
    var shows by remember { mutableStateOf<List<Show>?>(null) }
    var attempt by remember { mutableIntStateOf(0) }
    var more by remember { mutableStateOf(false) }
    var menu by remember { mutableStateOf<ContinuePick?>(null) }
    var removed by remember { mutableStateOf<ContinuePick?>(null) }; var picking by remember { mutableStateOf<ContinuePick?>(null) }
    var hidden by remember { mutableStateOf(ContinueHidden.read(library.settings.prefs)) }
    androidx.compose.runtime.DisposableEffect(Unit) {
        val follow = android.content.SharedPreferences.OnSharedPreferenceChangeListener { p, k -> if (k?.startsWith(ContinueHidden.PREFIX) == true) hidden = ContinueHidden.read(p) }
        library.settings.prefs.registerOnSharedPreferenceChangeListener(follow)
        onDispose { library.settings.prefs.unregisterOnSharedPreferenceChangeListener(follow) }
    }
    val mines by rememberLists(library.settings)

    val context = androidx.compose.ui.platform.LocalContext.current

    LaunchedEffect(attempt) {
        if (shows == null) runCatching { library.shows(saved = true) }.onSuccess { (s, _) -> shows = s; onShows(s) }
        runCatching { library.shows() }
            .onSuccess { (s, _) ->
                shows = s; onShows(s)
                if (s.isNotEmpty()) library.settings.prefs.edit().putStringSet("learning", s.map { it.lang }.toSet()).apply()
            }
            .onFailure { if (shows == null) shows = emptyList() }
    }

    val wide = wide()
    val (main, extra) = destinations(homeLang, onDiscover, onLibrary, onStats, onReview) { onSettings(null) }

    val all = shows.orEmpty()
    val langs = io.github.pedrubik2000.kumapie.data.Lang.SHOWN
    val lang = if (shows == null || all.any { it.lang == homeLang }) homeLang else langs.firstOrNull()?.code ?: homeLang
    LaunchedEffect(lang) { if (lang != homeLang) onHomeLang(lang) }
    val streams by androidx.compose.runtime.produceState(emptyList<Pair<Show, Episode>>(), lang) { if (lang == "ja") io.github.pedrubik2000.kumapie.data.goingThatExist(library.discovery, context, library.settings) { value = it } else value = emptyList() }

    val top = @Composable {
        Box(Modifier.fillMaxWidth().statusBarsPadding()) {
            androidx.compose.foundation.Image(androidx.compose.ui.res.painterResource(io.github.pedrubik2000.kumapie.mobile.R.drawable.ic_launcher_foreground),
                "kumapie", Modifier.align(Alignment.TopStart).padding(start = 4.dp).size(92.dp))
            if (langs.size > 1) Box(Modifier.align(Alignment.TopEnd).padding(top = 12.dp, end = 24.dp)) {
                var open by remember { mutableStateOf(false) }
                Pill(tr(langs.firstOrNull { it.code == lang }?.name ?: lang) + "  ▾", { open = true })
                androidx.compose.material3.DropdownMenu(open, { open = false }) {
                    langs.forEach { l -> androidx.compose.material3.DropdownMenuItem(text = { Text(tr(l.name)) }, onClick = { open = false; onHomeLang(l.code) }) }
                }
            }
        }
    }

    val rowsShown = shows != null
    val heroUp = rowsShown && !(langs.size > 1) &&
        androidx.compose.ui.platform.LocalConfiguration.current.screenWidthDp < 840 &&
        ContinueHidden.row(all.filter { it.lang == lang }, streams, hidden, mines.orEmpty()).isNotEmpty()

    val content = @Composable { padding: PaddingValues ->
        Column(Modifier.fillMaxSize().padding(padding)) {
            if (langs.size > 1 && !wide) Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(horizontal = 16.dp, vertical = 4.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                langs.forEach { l -> FilterChip(selected = lang == l.code, onClick = { onHomeLang(l.code) }, label = { Text(tr(l.name)) },
                    colors = FilterChipDefaults.filterChipColors(selectedContainerColor = Colors.accent, selectedLabelColor = Color.Black)) }
            }
            Box(Modifier.fillMaxSize()) {
                val edge = if (wide) Modifier.statusBarsPadding().padding(start = GUTTER) else Modifier
                when {
                    shows == null -> CircularProgressIndicator(Modifier.align(Alignment.Center).then(edge))
                    all.isEmpty() && streams.isEmpty() && library.settings.anilistToken.isEmpty() -> Column(Modifier.fillMaxSize().then(edge)) {
                        Column(Modifier.fillMaxWidth().weight(1f), verticalArrangement = Arrangement.Bottom) {
                            PhoneAniListCard(onLogIn = { onSettings("shows") }, onDiscover = onDiscover, modifier = Modifier.padding(bottom = 24.dp))
                        }
                    }
                    else -> Rows(library, all.filter { it.lang == lang }, streams, wide, onShow, onPlay, hidden, { menu = it },
                        mines = mines.orEmpty(), onMine = onDiscovered, top = top,
                        phoneTop = { if (heroUp) PhoneHeader { attempt++ } }) { LangCard(library, lang, all, onStats) }
                }
            }
        }
    }

    if (wide) androidx.compose.material3.Surface(Modifier.fillMaxSize(), color = Color.Transparent, contentColor = Colors.text) { Box(Modifier.fillMaxSize()) {
        val haze = dev.chrisbanes.haze.rememberHazeState()
        Box(Modifier.fillMaxSize().hazeSource(haze)) { content(PaddingValues(0.dp)) }
        Box(Modifier.fillMaxWidth().windowInsetsTopHeight(WindowInsets.statusBars).background(Brush.verticalGradient(listOf(Color.Black.copy(alpha = 0.85f), Color.Black.copy(alpha = 0.4f)))))
        RailFade()
        androidx.compose.runtime.CompositionLocalProvider(LocalHaze provides haze) {
            TabletRail(main + extra, "", {}, Modifier.align(Alignment.CenterStart))
        }
    } } else Scaffold(
        topBar = { if (!heroUp) PhoneHeader { attempt++ } },
        bottomBar = { PhoneTabBar(main) { more = true } },
        contentWindowInsets = WindowInsets.safeDrawing.only(WindowInsetsSides.Horizontal),
    ) { content(it) }

    menu?.let { m ->
        ContinueMenu(m, wide, onOpen = { menu = null; onShow(m.show) }, onRemove = { menu = null; removed = m; hidden = ContinueHidden.hide(library.settings.prefs, m.show, m.episode) },
            onClose = { menu = null }, onPicture = { menu = null; picking = m },
            onSeries = { menu = null; io.github.pedrubik2000.kumapie.mobile.local.Share.series(context.applicationContext, library.discovery, io.github.pedrubik2000.kumapie.data.streamFound(m.show, m.episode), m.episode.id) }
                .takeIf { m.show.kind == "stream" && m.episode.number != null })
    }
    picking?.let { PictureBand(it, library) { picking = null } }
    removed?.let { m ->
        Box(Modifier.fillMaxSize()) {
            RemovedBand(m, onUndo = { removed = null; hidden = ContinueHidden.unhide(library.settings.prefs, m.show.id) }, onExpire = { removed = null },
                modifier = Modifier.align(Alignment.BottomCenter).padding(bottom = if (wide) 0.dp else 72.dp).navigationBarsPadding())
        }
    }

    if (more) MoreSheet(extra) { more = false }
}

private val shownProgress = mutableMapOf<String, io.github.pedrubik2000.kumapie.data.LangTotal>()

@Composable
private fun LangCard(library: Library, lang: String, shows: List<Show>, onStats: () -> Unit) {
    var p by remember(lang) { mutableStateOf(shownProgress[lang]) }
    LaunchedEffect(lang, shows) { p = runCatching { library.langProgress(lang, shows) }.getOrNull()?.also { shownProgress[lang] = it } }
    val s = p ?: return
    PhoneStatsLine(minutes(s.today), minutes(s.week), String.format(java.util.Locale.ROOT, "%.1f h", s.total / 3600), "%,d".format(s.known), onStats)
}

@Composable
private fun Rows(library: Library, shows: List<Show>, streams: List<Pair<Show, Episode>>, wide: Boolean,
                 onShow: (Show) -> Unit, onPlay: (Show, Episode) -> Unit,
                 hidden: Map<String, Long>, onHold: (ContinuePick) -> Unit,
                 mines: List<Mine>, onMine: (io.github.pedrubik2000.kumapie.data.Found) -> Unit, top: @Composable () -> Unit = {}, phoneTop: @Composable () -> Unit = {}, header: @Composable () -> Unit) {
    val going = ContinueHidden.row(shows, streams, hidden, mines)
    val split = androidx.compose.ui.platform.LocalConfiguration.current.screenWidthDp >= 840
    val shelves = @Composable { inset: Dp, width: Dp -> AniListRows(library.settings.prefs, mines, inset, width, onMine) }
    val resume = @Composable {
        val (s, e) = going[0]
        ResumeCard(phonePicture(s, s.poster), s, e, { onHold(ContinuePick(s, e)) }) { onPlay(s, e) }
    }

    if (wide) LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(bottom = 32.dp + WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding())) {
        if (going.isNotEmpty()) item(key = "hero") { going[0].let { (s, e) -> HoldMenu({ onHold(ContinuePick(s, e, it)) }) { hold -> Hero(library, s, e, { onShow(s) }, { onPlay(s, e) }, hold, top, header) } } }
        else item(key = "card") { Column { top(); Box(Modifier.padding(start = GUTTER, top = 8.dp)) { header() } } }
        if (going.size > 1) item(key = "going") {
            Column {
                Section(tr("Continue watching"))
                LazyRow(contentPadding = PaddingValues(start = GUTTER, end = 24.dp), horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                    items(going.drop(1), key = { it.first.id }) { (s, e) ->
                        HoldMenu({ onHold(ContinuePick(s, e, it)) }) { hold ->
                            WideTile(heroArt(library, s, e), s.shown, listOf(e.title, resumeLine(e)).filter { it.isNotBlank() }.joinToString(" · "), ((e.resume ?: 0.0) / e.duration).toFloat(), onLongClick = hold,
                                inside = s.shown, logo = showLogo(library, s)) { onPlay(s, e) }
                        }
                    }
                }
            }
        }
        item(key = "shelves") { shelves(GUTTER, 150.dp) }
    } else if (split && going.isNotEmpty()) Column { Box(Modifier.padding(horizontal = 16.dp, vertical = 8.dp)) { header() }; Row(Modifier.fillMaxSize()) {
        BoxWithConstraints(Modifier.weight(0.42f).fillMaxHeight()) {
        val cardWidth = minOf(maxWidth, (maxHeight - 126.dp) * 16f / 9f + 32.dp)
        Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Box(Modifier.width(cardWidth)) { resume() }
            going.drop(1).forEach { (s, e) -> Tile(phonePicture(s, s.poster), s, e, Modifier.fillMaxWidth().padding(horizontal = 16.dp), { onHold(ContinuePick(s, e)) }) { onPlay(s, e) } }
        }
        }
        Column(Modifier.weight(0.58f).fillMaxHeight().verticalScroll(rememberScrollState())) { shelves(16.dp, posterWidth(true)) }
    } } else LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(bottom = 24.dp)) {
        if (going.isNotEmpty()) item(key = "resume") {
            val (s, e) = going.first()
            val automatic = art(library, s, e)
            PhoneHero(phonePicture(s, automatic), s, e, { onShow(s) }, { onPlay(s, e) },
                { onHold(ContinuePick(s, e, automatic = automatic)) }, phoneTop, header)
        }
        else item(key = "card") { Box(Modifier.padding(start = 18.dp, top = 12.dp)) { header() } }
        if (going.size > 1) item(key = "going") {
            PhoneGoing(going.drop(1).map { (s, e) -> Triple(phonePicture(s, s.poster), s, e) }, going.size, onPlay) { s, e -> onHold(ContinuePick(s, e)) }
        }
        item(key = "shelves") { shelves(16.dp, posterWidth(false)) }
    }
}

internal val GUTTER = 112.dp

@Composable
internal fun Section(title: String) =
    CapsLabel(title, Modifier.padding(start = GUTTER, end = 16.dp, top = 28.dp, bottom = 12.dp), Colors.text)

internal fun art(library: Library, s: Show, e: Episode): Any? =
    if (library.settings.blurUnwatched && !e.watched) s.poster else e.thumb

@Composable
private fun Hero(library: Library, s: Show, e: Episode, onShow: () -> Unit, onPlay: () -> Unit, onHold: () -> Unit, top: @Composable () -> Unit, stats: @Composable () -> Unit) {
    val config = androidx.compose.ui.platform.LocalConfiguration.current
    val roomy = config.screenWidthDp >= 1100
    Box(Modifier.fillMaxWidth().height((config.screenHeightDp * 0.62f).dp).pointerInput(s, e) { detectTapGestures(onLongPress = { onHold() }) }) {
        val haze = dev.chrisbanes.haze.rememberHazeState()
        Box(Modifier.matchParentSize().hazeSource(haze)) {
            NeutralPoster(s.title, Modifier.matchParentSize(), showTitle = false)
            AsyncImage(heroArt(library, s, e), null, contentScale = ContentScale.Crop, alignment = Alignment.TopCenter, modifier = Modifier.matchParentSize())
            Box(Modifier.matchParentSize().background(Brush.horizontalGradient(0f to Glass.page.copy(alpha = 0.85f), 0.6f to Color.Transparent)))
            Box(Modifier.matchParentSize().background(Brush.verticalGradient(0f to Glass.page.copy(alpha = 0.5f), 0.2f to Color.Transparent, 0.6f to Color.Transparent, 1f to Glass.page)))
        }
        androidx.compose.runtime.CompositionLocalProvider(LocalHaze provides haze) {
            top()
            Column(Modifier.align(Alignment.BottomStart).padding(start = GUTTER, end = 24.dp, bottom = 24.dp).widthIn(max = 600.dp)) {
                Text(tr("Continue watching").uppercase(), color = Color.White.copy(alpha = 0.85f), fontFamily = io.github.pedrubik2000.kumapie.ui.LookFonts.caps, fontSize = 14.sp, letterSpacing = 0.14.em)
                Text(s.shown, color = Color.White, fontSize = 52.sp, lineHeight = 58.sp, fontWeight = FontWeight.Bold, maxLines = 2, overflow = TextOverflow.Ellipsis)
                Text(listOf(e.title, resumeLine(e)).filter { it.isNotBlank() }.joinToString(" · "), color = Color.White.copy(alpha = 0.85f), fontSize = 18.sp,
                    maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(top = 6.dp))
                Row(Modifier.padding(top = 20.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    Pill(tr("Resume"), onPlay, primary = true, icon = Icons.Default.PlayArrow)
                    Pill(tr("Episodes"), onShow)
                }
                if (!roomy) Box(Modifier.padding(top = 16.dp)) { stats() }
            }
            if (roomy) Box(Modifier.align(Alignment.BottomEnd).padding(end = 24.dp, bottom = 24.dp)) { stats() }
        }
    }
}

@Composable
private fun AniListRows(prefs: android.content.SharedPreferences, mines: List<Mine>, inset: Dp, width: Dp, onOpen: (io.github.pedrubik2000.kumapie.data.Found) -> Unit) {
    val watching = remember(mines) { mines.filter { it.watching } }
    val planning = remember(mines) { planningOrder(mines) }
    if (watching.isNotEmpty()) SortedAniListRow(prefs, true, watching, inset, width, onOpen)
    if (planning.isNotEmpty()) SortedAniListRow(prefs, false, planning, inset, width, onOpen)
}
