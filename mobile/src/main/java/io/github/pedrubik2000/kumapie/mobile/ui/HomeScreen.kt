package io.github.pedrubik2000.kumapie.mobile.ui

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
import io.github.pedrubik2000.kumapie.mobile.offline.DownloadState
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
/**
 * The languages this device learns: the ones its shows are in (saved each time Home gets the list), so a parent's phone
 * shows nothing German or Japanese. Before the first list: all; without a PC, Japanese (the only one at launch,
 * kumapie_plan.md "for other people").
 */
fun io.github.pedrubik2000.kumapie.data.Settings.learning(): Set<String> =
    io.github.pedrubik2000.kumapie.data.Lang.SHOWN.map { it.code }.toSet()

internal class Dest(val icon: ImageVector, val label: String, val go: () -> Unit, val badge: Int = 0, val short: String = label)

/** A tablet (or anything as big): the Glass menu of round buttons. A phone on its side (~410 dp tall) is not. */
@Composable
internal fun wide(): Boolean = androidx.compose.ui.platform.LocalConfiguration.current.let { it.screenWidthDp >= 600 && it.screenHeightDp >= 560 }

/** The menu's destinations: the main ones (round buttons / bottom bar), then More's. */
@Composable
internal fun destinations(homeLang: String, onDiscover: () -> Unit, onLibrary: () -> Unit,
                          onStats: () -> Unit, onReview: (() -> Unit)? = null,
                          /** Counted again when this changes (the screen shown: back from Review). */
                          refresh: Any? = null,
                          onSettings: () -> Unit): Pair<List<Dest>, List<Dest>> {
    // Review (no PC: kumapie's own cards; with a PC they are reviewed in kuma3): its count of due and new cards.
    val context = androidx.compose.ui.platform.LocalContext.current
    val due by androidx.compose.runtime.produceState(0, homeLang, onReview != null, refresh) {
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


/** More's list as a bottom sheet. */
@Composable
internal fun MoreSheet(items: List<Dest>, onClose: () -> Unit) = PhoneMoreSheet(items, onClose)

/**
 * Home: the language switch, then rows of posters (streaming-app style): "Continue watching", then one row per category.
 * Navigation: a bottom bar on a phone (Home, Reels, Downloads, More), a side rail on a tablet (everything).
 * Offline: the last list the PC sent, with only downloaded episodes playable.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun HomeScreen(
    library: Library,
    onShows: (List<Show>) -> Unit,
    onShow: (Show) -> Unit,
    onStats: () -> Unit,
    onSettings: (section: String?) -> Unit,
    /** Review: kumapie's own cards (no PC); null: no Review (with a PC, kuma3 reviews). */
    onReview: (() -> Unit)? = null,
    /** Discover (Japanese): Stremio-like catalog, streamed from Real-Debrid. */
    onDiscover: () -> Unit = {},
    onLibrary: () -> Unit = {},
    /** A Discover title kept on Home ("Streaming" row): its page. */
    onDiscovered: (io.github.pedrubik2000.kumapie.data.Found) -> Unit = {},
    /** An episode of "Continue watching": straight to the player, where it was left. */
    onPlay: (Show, Episode) -> Unit = { s, _ -> onShow(s) },
    /** The language Home, the feed and i+1 show ([io.github.pedrubik2000.kumapie.data.Lang.code]). */
    homeLang: String = "ja",
    onHomeLang: (String) -> Unit = {},
) {
    var shows by remember { mutableStateOf<List<Show>?>(null) }
    var attempt by remember { mutableIntStateOf(0) }
    var more by remember { mutableStateOf(false) }
    val states by library.downloads.states().collectAsState(initial = emptyMap())
    // Continue watching: the card long-pressed (its menu), the one just removed (snackbar with Undo), and what is hidden (shared with the TV).
    var menu by remember { mutableStateOf<ContinuePick?>(null) }
    var removed by remember { mutableStateOf<ContinuePick?>(null) }; var picking by remember { mutableStateOf<ContinuePick?>(null) }
    var hidden by remember { mutableStateOf(ContinueHidden.read(library.settings.prefs, "")) }
    val mines by rememberLists(library.settings)

    // A new episode finished on the tablet: show it.
    val context = androidx.compose.ui.platform.LocalContext.current
    val jobs by remember { io.github.pedrubik2000.kumapie.mobile.local.ProcessWorker.states(context) }.collectAsState(initial = emptyList())
    val finished = jobs.count { it.startsWith("Done") }
    LaunchedEffect(finished) { if (finished > 0) attempt++ }

    LaunchedEffect(attempt) {
        // The saved list at once, then the PC's: the PC answers in ~0.3 s at home, 8 s when it can't be reached.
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
    // The chosen language without shows (a parent's phone has only English; the default is German): the first that has some.
    val lang = if (shows == null || all.any { it.lang == homeLang }) homeLang else langs.firstOrNull()?.code ?: homeLang
    LaunchedEffect(lang) { if (lang != homeLang) onHomeLang(lang) }
    val streams by androidx.compose.runtime.produceState(emptyList<Pair<Show, Episode>>(), lang) { if (lang == "ja") io.github.pedrubik2000.kumapie.data.goingThatExist(library.discovery, context, library.settings) { value = it } else value = emptyList() }

    // Glass (tablet): the bear and the language pill sit on the top picture and scroll away with it.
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

    val rowsShown = shows != null // the AniList card (the only other branch) has no streams, so no hero there
    val heroUp = rowsShown && !(langs.size > 1) &&
        androidx.compose.ui.platform.LocalConfiguration.current.screenWidthDp < 840 &&
        ContinueHidden.shown(io.github.pedrubik2000.kumapie.data.continueRow(all.filter { it.lang == lang }, streams), hidden).isNotEmpty()

    val content = @Composable { padding: PaddingValues ->
        Column(Modifier.fillMaxSize().padding(padding)) {
            if (langs.size > 1 && !wide) Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(horizontal = 16.dp, vertical = 4.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                langs.forEach { l -> FilterChip(selected = lang == l.code, onClick = { onHomeLang(l.code) }, label = { Text(tr(l.name)) },
                    colors = FilterChipDefaults.filterChipColors(selectedContainerColor = Colors.accent, selectedLabelColor = Color.Black)) }
            }
            Box(Modifier.fillMaxSize()) {
                // Glass (tablet): the page runs under the status bar and the round buttons, as the rows' own top does.
                val edge = if (wide) Modifier.statusBarsPadding().padding(start = GUTTER) else Modifier
                when {
                    shows == null -> CircularProgressIndicator(Modifier.align(Alignment.Center).then(edge))
                    // The one empty Home: not logged in to AniList (what was kept from Discover, then the log-in card).
                    all.isEmpty() && library.settings.server.isEmpty() && streams.isEmpty() && library.settings.anilistToken.isEmpty() -> Column(Modifier.fillMaxSize().then(edge)) {
                        Column(Modifier.fillMaxWidth().weight(1f), verticalArrangement = Arrangement.Bottom) {
                            PhoneAniListCard(onLogIn = { onSettings("anilist") }, onDiscover = onDiscover, modifier = Modifier.padding(bottom = 24.dp))
                        }
                    }
                    else -> Rows(library, all.filter { it.lang == lang }, streams, states, wide, onShow, onPlay, hidden, { menu = it },
                        mines = mines.orEmpty(), onMine = onDiscovered, top = top,
                        phoneTop = { if (heroUp) PhoneHeader { attempt++ } }) { LangCard(library, lang, all, onStats) }
                }
            }
        }
    }

    // Glass (tablet): the page runs under the status bar; the menu is round buttons down the left edge, the rest under More.
    if (wide) androidx.compose.material3.Surface(Modifier.fillMaxSize(), color = Color.Transparent, contentColor = Colors.text) { Box(Modifier.fillMaxSize()) {
        // The round buttons blur the page scrolling under them.
        val haze = dev.chrisbanes.haze.rememberHazeState()
        Box(Modifier.fillMaxSize().hazeSource(haze)) { content(PaddingValues(0.dp)) }
        androidx.compose.runtime.CompositionLocalProvider(LocalHaze provides haze) {
            TabletRail(main, "", {}, { more = true }, Modifier.align(Alignment.CenterStart))
        }
    } } else Scaffold(
        topBar = { if (!heroUp) PhoneHeader { attempt++ } },
        bottomBar = { PhoneTabBar(main) { more = true } },
        contentWindowInsets = WindowInsets.safeDrawing.only(WindowInsetsSides.Horizontal),
    ) { content(it) }

    menu?.let { m ->
        ContinueMenu(m, wide, onOpen = { menu = null; onShow(m.show) }, onRemove = { menu = null; removed = m; hidden = ContinueHidden.hide(library.settings.prefs, "", m.show, m.episode) },
            onClose = { menu = null }, onPicture = { menu = null; picking = m })
    }
    picking?.let { PictureBand(it, library) { picking = null } }
    removed?.let { m ->
        Box(Modifier.fillMaxSize()) {
            RemovedBand(m, onUndo = { removed = null; hidden = ContinueHidden.unhide(library.settings.prefs, "", m.show.id) }, onExpire = { removed = null },
                modifier = Modifier.align(Alignment.BottomCenter).padding(bottom = if (wide) 0.dp else 72.dp).navigationBarsPadding())
        }
    }

    // The tablet's More also holds what the rail's "+" and the top bar's refresh did.
    if (more) MoreSheet(extra + if (wide) listOf(Dest(Icons.Default.Refresh, tr("Refresh"), { attempt++ })) else emptyList()) { more = false }
}

private val shownProgress = mutableMapOf<String, io.github.pedrubik2000.kumapie.data.LangTotal>()

/**
 * The first thing on Home (user, 2026-10-15): hours in this language and words known, so watching shows up as progress.
 * One tap opens Stats.
 */
@Composable
private fun LangCard(library: Library, lang: String, shows: List<Show>, onStats: () -> Unit) {
    // This language's last numbers while fresh ones load (~2 s): not the other language's, and the list doesn't jump.
    var p by remember(lang) { mutableStateOf(shownProgress[lang]) }
    LaunchedEffect(lang, shows) { p = runCatching { library.langProgress(lang, shows) }.getOrNull()?.also { shownProgress[lang] = it } }
    val s = p ?: return
    PhoneStatsLine(minutes(s.today), minutes(s.week), String.format(java.util.Locale.ROOT, "%.1f h", s.total / 3600), "%,d".format(s.known), onStats)
}

/**
 * What you were watching owns the top: the last episode as a big card (one tap plays it where it was left), the other
 * shows in progress as small tiles. Then the library, one media type per tab, easiest first. A tablet puts the
 * library beside the resume column (user, 2026-10-15: Home is for resuming fast).
 */
@Composable
private fun Rows(library: Library, shows: List<Show>, streams: List<Pair<Show, Episode>>, states: Map<String, DownloadState>, wide: Boolean,
                 onShow: (Show) -> Unit, onPlay: (Show, Episode) -> Unit,
                 hidden: Map<String, Long>, onHold: (ContinuePick) -> Unit,
                 /** Your AniList lists (Watching, Planning) as poster rows after the episodes in progress; tap = the title page. */
                 mines: List<Mine>, onMine: (io.github.pedrubik2000.kumapie.data.Found) -> Unit, top: @Composable () -> Unit = {}, phoneTop: @Composable () -> Unit = {}, header: @Composable () -> Unit) {
    val going = ContinueHidden.shown(io.github.pedrubik2000.kumapie.data.continueRow(shows, streams), hidden)
    // Resume column beside the library only at expanded width (a tablet on its side); upright it's one column.
    val split = androidx.compose.ui.platform.LocalConfiguration.current.screenWidthDp >= 840
    val shelves = @Composable { inset: Dp, width: Dp -> AniListRows(mines, inset, width, onMine) }
    val resume = @Composable {
        val (s, e) = going[0]
        ResumeCard(library.poster(s.id, s.poster), s, e, { onHold(ContinuePick(s, e)) }) { onPlay(s, e) }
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
                            WideTile(heroArt(library, s, e), s.shown, listOf(e.title, resumeLine(e)).filter { it.isNotBlank() }.joinToString(" · "), ((e.resume ?: 0.0) / e.duration).toFloat(), onLongClick = hold) { onPlay(s, e) }
                        }
                    }
                }
            }
        }
        item(key = "shelves") { shelves(GUTTER, 150.dp) }
    } else if (split && going.isNotEmpty()) Column { Box(Modifier.padding(horizontal = 16.dp, vertical = 8.dp)) { header() }; Row(Modifier.fillMaxSize()) {
        BoxWithConstraints(Modifier.weight(0.42f).fillMaxHeight()) {
        // A phone on its side is short: the card narrows until its art and text fit the height (~110 dp under the art).
        val cardWidth = minOf(maxWidth, (maxHeight - 126.dp) * 16f / 9f + 32.dp)
        Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Box(Modifier.width(cardWidth)) { resume() }
            going.drop(1).forEach { (s, e) -> Tile(library.poster(s.id, s.poster), s, e, Modifier.fillMaxWidth().padding(horizontal = 16.dp), { onHold(ContinuePick(s, e)) }) { onPlay(s, e) } }
        }
        }
        Column(Modifier.weight(0.58f).fillMaxHeight().verticalScroll(rememberScrollState())) { shelves(16.dp, posterWidth(true)) }
    } } else LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(bottom = 24.dp)) {
        if (going.isNotEmpty()) item(key = "resume") { going[0].let { (s, e) -> PhoneHero(art(library, s, e), s, e, { onShow(s) }, { onPlay(s, e) }, { onHold(ContinuePick(s, e)) }, phoneTop, header) } }
        else item(key = "card") { Box(Modifier.padding(start = 18.dp, top = 12.dp)) { header() } }
        if (going.size > 1) item(key = "going") {
            PhoneGoing(going.drop(1).map { (s, e) -> Triple(library.poster(s.id, s.poster), s, e) }, going.size, onPlay) { s, e -> onHold(ContinuePick(s, e)) }
        }
        item(key = "shelves") { shelves(16.dp, posterWidth(false)) }
    }
}

/** Where the tablet's content starts: right of the round menu buttons. */
internal val GUTTER = 112.dp

@Composable
internal fun Section(title: String) =
    CapsLabel(title, Modifier.padding(start = GUTTER, end = 16.dp, top = 28.dp, bottom = 12.dp), Colors.text)

/** An episode's picture, or the show's poster while that setting hides unwatched frames (spoilers). */
internal fun art(library: Library, s: Show, e: Episode): Any? =
    if (library.settings.blurUnwatched && !e.watched) library.poster(s.id, s.poster) else library.thumb(e.id, e.thumb)

/**
 * Glass Home's top (tablet): the episode left last, full width, about half the screen: "CONTINUE WATCHING", the
 * title, where it was left, Resume (plays from there) and Episodes (the show's page); the stats as chips.
 */
@Composable
private fun Hero(library: Library, s: Show, e: Episode, onShow: () -> Unit, onPlay: () -> Unit, onHold: () -> Unit, top: @Composable () -> Unit, stats: @Composable () -> Unit) {
    val config = androidx.compose.ui.platform.LocalConfiguration.current
    // Stats beside the title only where both fit (the Tab S7+ on its side, 1317 dp); else under the buttons.
    val roomy = config.screenWidthDp >= 1100
    Box(Modifier.fillMaxWidth().height((config.screenHeightDp * 0.62f).dp).pointerInput(s, e) { detectTapGestures(onLongPress = { onHold() }) }) {
        val haze = dev.chrisbanes.haze.rememberHazeState() // the picture the pills, chips and language pill blur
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

/** "Watching on AniList" and "Planning on AniList" (as on the TV), each only when it has titles; nothing when not logged in. Tap: the title page. */
@Composable
private fun AniListRows(mines: List<Mine>, inset: Dp, width: Dp, onOpen: (io.github.pedrubik2000.kumapie.data.Found) -> Unit) {
    val rows = remember(mines) { listOf(tr("Watching on AniList") to mines.filter { it.watching }, tr("Planning on AniList") to planningOrder(mines)).filter { it.second.isNotEmpty() } }
    rows.forEach { (label, list) ->
        CapsLabel(label, Modifier.padding(start = inset, end = 16.dp, top = 28.dp, bottom = 12.dp), Colors.text)
        LazyRow(contentPadding = PaddingValues(start = inset, end = 24.dp), horizontalArrangement = Arrangement.spacedBy(14.dp)) {
            items(list, key = { it.anilistId }) { m ->
                Poster(m.cover, m.shown(), if (m.watching) m.episodes?.let { tr("Ep %1\$d / %2\$d", m.progress, it) } ?: tr("Ep %d", m.progress) else "", width) { onOpen(m.found()) }
            }
        }
    }
}
