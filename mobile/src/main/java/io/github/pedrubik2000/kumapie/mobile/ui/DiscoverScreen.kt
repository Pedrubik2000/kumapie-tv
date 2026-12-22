package io.github.pedrubik2000.kumapie.mobile.ui

import io.github.pedrubik2000.kumapie.ui.browseLimit
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.graphics.Color
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import dev.chrisbanes.haze.hazeSource
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.material.icons.Icons
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.pedrubik2000.kumapie.data.next
import io.github.pedrubik2000.kumapie.data.Found
import io.github.pedrubik2000.kumapie.i18n.tr
import io.github.pedrubik2000.kumapie.lang.SharePeer
import io.github.pedrubik2000.kumapie.lang.SharePick
import io.github.pedrubik2000.kumapie.mobile.local.Share
import io.github.pedrubik2000.kumapie.mobile.offline.Library
import io.github.pedrubik2000.kumapie.ui.Colors
import io.github.pedrubik2000.kumapie.ui.DiscoverMode
import kotlinx.coroutines.launch
import org.json.JSONObject

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DiscoverScreen(library: Library, onWatch: (Map<String, String>) -> Unit, onBack: () -> Unit, onTitle: (Found) -> Unit, start: Found? = null, keep: DiscoverKeep = remember { DiscoverKeep(library.settings, start) }) {
    var query by rememberSaveable { mutableStateOf("") }
    var searched by rememberSaveable { mutableStateOf("") }
    var found by remember { mutableStateOf<List<Found>?>(null) }
    var rows by remember { mutableStateOf<List<Pair<String, List<Found>>>?>(null) }
    var error by remember { mutableStateOf<String?>(null) }
    var open by keep.open
    var mode by remember { mutableStateOf(library.settings.discoverMode()) }
    val pick = keep.pick
    val (column, grid, rowStates) = Triple(keep.column, keep.grid, keep.rows)
    LaunchedEffect(Unit) {
        if (start == null) {
            if (rows == null) rows = (library.discovery as? io.github.pedrubik2000.kumapie.data.Addons)?.lastBoard()
            runCatching { library.discovery.board() }.onSuccess { rows = it }.onFailure { if (rows == null) error = it.message ?: it.toString() }
        }
    }
    LaunchedEffect(searched) {
        found = null
        if (searched.isEmpty()) return@LaunchedEffect
        error = null
        runCatching { library.discovery.discover(searched) }.onSuccess { found = it }.onFailure { error = it.message ?: it.toString() }
    }
    open?.let { title ->
        val back = { if (start != null) onBack() else open = null }
        BackHandler(onBack = back)
        return TitleScreen(library, title, onWatch, onTitle, onBack = back)
    }
    BackHandler { if (mode == DiscoverMode.BROWSE && searched.isNotEmpty()) { searched = ""; query = "" } else onBack() }
    val switch = { to: DiscoverMode -> pick.modeChanged(mode, to); if (to != DiscoverMode.BROWSE) { searched = ""; query = "" }; mode = to; library.settings.saveDiscoverMode(to) }
    val wide = wide()
    var limit by remember { mutableStateOf(library.settings.browseLimit) }
    val search = @Composable { m: Modifier ->
        val changeLimit = { value: Int -> limit = value; library.settings.browseLimit = value }
        val field = @Composable { modifier: Modifier -> DiscoverSearch(query, { query = it }, { searched = query.trim() }, modifier) }
        if (wide) Row(m, verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            field(Modifier.weight(1f))
            DifficultyChip(limit, changeLimit)
        } else Column(m, verticalArrangement = Arrangement.spacedBy(8.dp)) {
            field(Modifier.fillMaxWidth())
            DifficultyChip(limit, changeLimit)
        }
    }
    val body = @Composable { m: Modifier ->
        Box(m) {
            val searching = searched.isNotEmpty()
            val results = found.takeIf { searching }
            val shelves = rows.takeUnless { searching }
            val accepts = if (limit == 0) null else browseFilter(limit, results ?: shelves.orEmpty().flatMap { it.second })
            val list = if (accepts == null) results else results?.filter(accepts)
            val board = if (accepts == null) shelves else shelves?.mapNotNull { (name, items) ->
                items.filter(accepts).takeIf { it.isNotEmpty() }?.let { name to it }
            }
            val top = if (wide) 16.dp else 12.dp
            when {
                error != null -> Box(Modifier.padding(top = top)) { Message(error!!) }
                searched.isNotEmpty() && list == null || searched.isEmpty() && board == null ->
                    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) { CircularProgressIndicator(color = Colors.accent) }
                list?.isEmpty() == true || board?.isEmpty() == true -> NothingFound(tr("Nothing found"), Modifier.padding(top = top))
                searched.isNotEmpty() -> LazyVerticalGrid(GridCells.Adaptive(110.dp), Modifier.fillMaxSize(), grid, contentPadding = PaddingValues(start = 12.dp, end = 12.dp, top = top, bottom = 12.dp),
                    horizontalArrangement = Arrangement.spacedBy(10.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    items(list!!.distinctBy { it.id }, key = { it.id }) { f -> PosterCard(f, Modifier.fillMaxWidth()) { open = f } }
                }
                else -> {
                    val hero = board!!.firstOrNull()?.second?.firstOrNull()
                    val upright = wide && androidx.compose.ui.platform.LocalConfiguration.current.let { it.screenHeightDp > it.screenWidthDp }
                    if (!upright) hero?.let { DiscoverBackdrop(library, it) }
                    LazyColumn(Modifier.fillMaxSize(), column, contentPadding = PaddingValues(bottom = 24.dp)) {
                        hero?.let { h -> item(key = "hero") { if (upright) DiscoverBanner(library, h, board[0].first) { open = h } else DiscoverHero(library, h, board[0].first) { open = h } } }
                        board.forEachIndexed { index, (name, titles) ->
                            item(key = "row-$index") {
                                RowTitle(tr(name))
                                LazyRow(state = rowStates.getOrPut(index) { androidx.compose.foundation.lazy.LazyListState() }, contentPadding = PaddingValues(horizontal = 16.dp), horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                                    items(titles.distinctBy { it.id }, key = { it.id }) { f -> PosterCard(f, Modifier.width(if (wide) 140.dp else 112.dp), named = false) { open = f } }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
    DiscoverFrame(mode, switch, onBack, search) { m ->
        if (mode == DiscoverMode.BROWSE) body(m) else DiscoverModes(library, pick, mode, { open = it }, { switch(DiscoverMode.BROWSE) }, m)
    }
}

@OptIn(ExperimentalMaterial3Api::class, androidx.compose.foundation.ExperimentalFoundationApi::class, androidx.compose.foundation.layout.ExperimentalLayoutApi::class)
@Composable
private fun TitleScreen(library: Library, title: Found, onWatch: (Map<String, String>) -> Unit, onTitle: (Found) -> Unit, onBack: () -> Unit) {
    val context = LocalContext.current; val page = remember(title.id) { io.github.pedrubik2000.kumapie.data.TitlePage(library.discovery, title, fresh = io.github.pedrubik2000.kumapie.data.SavedMeta.saver(context, title.id)) }
    var more by remember { mutableStateOf(false) }
    val scope = androidx.compose.runtime.rememberCoroutineScope()
    var menu by remember { mutableStateOf<String?>(null) }
    FollowProgress(page, library.settings.prefs)
    LaunchedEffect(page) { page.load() }
    LaunchedEffect(page) { page.loadKept() }
    var media by remember { mutableStateOf<Int?>(null) }
    LaunchedEffect(title.id, aniListLogins.intValue) {
        if (library.settings.anilistToken.isNotEmpty() && title.id.startsWith("kitsu:"))
            media = runCatching { io.github.pedrubik2000.kumapie.data.AniList.idOfKitsu(title.id, library.settings.prefs) }.getOrNull()
    }
    var completed by remember { mutableStateOf(false) }
    LaunchedEffect(media) {
        completed = media != null && runCatching { library.settings.withAniList { io.github.pedrubik2000.kumapie.data.AniListSync(library.settings.prefs).read(it, title.id).entry.status } }.getOrNull() == "COMPLETED"
    }
    val related = io.github.pedrubik2000.kumapie.data.rememberRelated(library.settings, title.id.takeIf { completed })
    var peer by remember(title.id) { mutableStateOf<Map<String, io.github.pedrubik2000.kumapie.lang.SavedEpisodes.Meta>>(emptyMap()) }
    var here by remember(title.id) { mutableStateOf(emptySet<String>()) }
    var subsReady by remember(title.id) { mutableStateOf(emptySet<String>()) }
    var copied by remember { androidx.compose.runtime.mutableIntStateOf(0) }
    LaunchedEffect(title.id) { peer = SharePeer.listed(context) }
    LaunchedEffect(title.id, copied) { while (true) { here = SharePeer.here(context); subsReady = io.github.pedrubik2000.kumapie.lang.SubsAhead.ready(library.settings.prefs); kotlinx.coroutines.delay(5_000) } }
    fun from(e: JSONObject) = SharePick.from(e.getString("id"), here, peer.keys)
    fun play(e: JSONObject?) {
        val source = SharePeer.source(context)
        val base = e?.let { source.query(title, it.getString("id"), "${title.name} ${it.optInt("number")}") }
        val q = library.videos.query(e?.getString("id") ?: title.id) ?: when (e?.let(::from)) {
            SharePick.From.HERE -> source.saved(base!!)
            SharePick.From.PEER -> source.onPeer(base!!)
            else -> null
        }
        (q ?: page.play(e))?.let(onWatch)
    }
    Box(Modifier.fillMaxSize().background(Colors.background)) {
        val m = page.meta
        val error = page.error
        val t = page.shown
        val eps = page.episodes
        val wide = wide()
        val info = @Composable { FoundPlace(library, title)
            androidx.compose.foundation.layout.FlowRow(Modifier.padding(horizontal = 16.dp, vertical = 12.dp), verticalArrangement = Arrangement.spacedBy(12.dp),
                horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                if (m != null) {
                    val first = page.next
                    Pill(if (first != null) tr("Episode %1\$d", first.optInt("number")) +
                        (if (first.optBoolean("ready") && first.optString("source").isNotEmpty()) " · " + first.optString("source") else "") else tr("Watch"),
                        { play(first) }, primary = true, icon = Icons.Default.PlayArrow)
                }
                AniListPill(library.settings, media, title.id)
                var pinned by remember(title.id) { mutableStateOf(io.github.pedrubik2000.kumapie.player.JimakuFix.pinned(library.settings.prefs, title.name)) }
                pinned?.let { Pill(tr("Subtitles") + ": " + it + " · " + tr("Forget"), { io.github.pedrubik2000.kumapie.player.JimakuFix.forget(library.settings.prefs, title.name); pinned = null }) }
                if (m != null && title.type == "series" && eps.size > 1) Pill(tr("Download series"), { Share.series(context.applicationContext, library.discovery, title, page.next?.optString("id")) })
            }
            Text(t.description, color = Colors.text, fontSize = 15.sp, maxLines = if (more) Int.MAX_VALUE else 4, overflow = TextOverflow.Ellipsis,
                modifier = Modifier.clickable { more = !more }.padding(horizontal = 16.dp, vertical = 4.dp))
            when {
                error != null -> Message(error)
                m == null -> Box(Modifier.fillMaxWidth().padding(32.dp), contentAlignment = Alignment.Center) { CircularProgressIndicator(color = Colors.accent) }
            }
        }
        val episode = @Composable { e: JSONObject, row: Int? ->
                val ready = e.optBoolean("ready")
                val watched = e.optBoolean("watched")
                val source = if (ready) e.optString("source") else ""
                val mark = if (watched) "✓" else if (ready) "▶" else ""
                val blur = library.settings.blurUnwatched && !watched
                val shared = peer[e.getString("id")]?.takeIf { from(e) == SharePick.From.PEER }
                val badge = if (from(e) == SharePick.From.HERE) (if (e.getString("id") in subsReady) tr("Subtitles ready") else tr("Downloaded")) else shared?.let(SharePick::badge)
                val strip = @Composable { if (shared != null) ShareStrip(shared.id, { play(e) }, { Share.copy(context.applicationContext, shared) }, { copied++ }) }
                Box {
                    if (row == null) Column(Modifier.width(if (wide) 296.dp else 240.dp)) {
                        WideTile(e.optString("thumb"), episodeName(e), source,
                            null, if (wide) 296.dp else 240.dp, mark, onLongClick = { menu = e.getString("id") }, blur = blur, badge = badge) { play(e) }
                        strip()
                    }
                    else EpisodeRow(e.optString("thumb"), episodeName(e), source, mark, row % 2 == 0, blur, onLongClick = { menu = e.getString("id") }, badge, strip) { play(e) }
                if (menu == e.getString("id")) AccentSheet({ menu = null }) {
                    CapsLabel(tr("Episode %1\$d", e.optInt("number")), Modifier.padding(bottom = 6.dp), Colors.dim)
                    SheetAction(tr("Other files")) { menu = null; page.others(e) }
                    SheetAction(if (watched) tr("Mark not watched") else tr("Mark watched")) { menu = null; scope.launch { page.mark(e); io.github.pedrubik2000.kumapie.lang.DeviceSync.soon(context.applicationContext) } }
                }
                }
        }
        val at = eps.indexOf(page.next).coerceAtLeast(0)
        val row = androidx.compose.foundation.lazy.rememberLazyListState()
        LaunchedEffect(at) { row.scrollToItem(at) }
        val shelf = @Composable {
            if (eps.isNotEmpty()) RowTitle(tr("Episodes"))
            LazyRow(state = row, contentPadding = PaddingValues(horizontal = 16.dp), horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                items(eps, key = { it.getString("id") }) { episode(it, null) }
            }
        }
        val upright = wide && androidx.compose.ui.platform.LocalConfiguration.current.let { it.screenHeightDp > it.screenWidthDp }
        if (upright) {
            val banner by androidx.compose.runtime.produceState<Any?>(io.github.pedrubik2000.kumapie.ui.PicturePreview.of(title.id) ?: io.github.pedrubik2000.kumapie.data.Backdrops.saved(context, title.id), title.id) {
                if (value == null) value = runCatching { io.github.pedrubik2000.kumapie.data.Backdrops.get(context, library.discovery, title.type, title.id) }.getOrNull()
            }
            LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(bottom = 24.dp)) {
                item(key = "head") {
                    androidx.compose.foundation.layout.BoxWithConstraints(Modifier.fillMaxWidth()) {
                        val tall = maxWidth * 9 / 16
                        Box(Modifier.fillMaxWidth().height(tall)) {
                            coil3.compose.AsyncImage(banner ?: t.background.ifEmpty { t.poster }, null, Modifier.matchParentSize(),
                                contentScale = androidx.compose.ui.layout.ContentScale.Crop, alignment = Alignment.TopCenter)
                            Box(Modifier.matchParentSize().background(androidx.compose.ui.graphics.Brush.verticalGradient(0.35f to Color.Transparent, 1f to Colors.background)))
                        }
                        Column(Modifier.padding(top = tall * 0.55f)) {
                            Box(Modifier.padding(horizontal = 16.dp)) { TitleLogo(t) }
                            Text(t.line, color = Colors.text, fontSize = 14.sp, modifier = Modifier.padding(horizontal = 16.dp, vertical = 6.dp))
                            info()
                            if (eps.isNotEmpty()) RowTitle(tr("Episodes"))
                        }
                    }
                }
                itemsIndexed(eps, key = { _, e -> e.getString("id") }) { i, e -> episode(e, i) }
                item(key = "related") { RelatedPhone(related, onTitle) }
            }
        } else if (wide) {
            val haze = dev.chrisbanes.haze.rememberHazeState()
            Box(Modifier.matchParentSize().hazeSource(haze)) {
                Backdrop(t.background.ifEmpty { t.poster })
                Box(Modifier.matchParentSize().background(androidx.compose.ui.graphics.Brush.horizontalGradient(0f to Colors.background, 0.6f to Colors.background.copy(alpha = 0.55f), 1f to Color.Transparent)))
            }
            androidx.compose.runtime.CompositionLocalProvider(LocalHaze provides haze) {
                Column(Modifier.fillMaxSize().statusBarsPadding().padding(bottom = 24.dp)) {
                    Column(Modifier.weight(1f).fillMaxWidth().verticalScroll(androidx.compose.foundation.rememberScrollState()).padding(top = 72.dp)) {
                        Column(Modifier.fillMaxWidth(0.6f)) {
                            Box(Modifier.padding(horizontal = 16.dp)) { TitleLogo(t) }
                            Text(t.line, color = Colors.text, fontSize = 14.sp, modifier = Modifier.padding(horizontal = 16.dp, vertical = 6.dp))
                            info()
                        }
                        RelatedPhone(related, onTitle)
                    }
                    shelf()
                }
            }
        } else LazyColumn(Modifier.fillMaxSize()) {
            item(key = "head") {
                Box(Modifier.fillMaxWidth().height(300.dp)) {
                    Backdrop(t.background.ifEmpty { t.poster })
                    Column(Modifier.align(Alignment.BottomStart).padding(16.dp)) {
                        TitleLogo(t)
                        Text(t.line, color = Colors.text, fontSize = 13.sp, modifier = Modifier.padding(top = 6.dp))
                    }
                }
                info()
            }
            item(key = "episodes") { shelf() }
            item(key = "related") { RelatedPhone(related, onTitle) }
        }
        SquareBack(onBack, Modifier.padding(8.dp).statusBarsPadding())
    }
    LaunchedEffect(page.picking) { page.loadFiles() }
    page.picking?.let { at ->
        AccentSheet({ page.closeFiles() }) {
            Files(library, page) { f ->
                page.closeFiles()
                scope.launch { onWatch(page.pick(at, f)) }
            }
        }
    }
}

@Composable
private fun Files(library: Library, page: io.github.pedrubik2000.kumapie.data.TitlePage, onPick: (JSONObject) -> Unit) {
    val list = page.files
    val error = page.error
    when {
        error != null -> Message(error)
        list == null -> Column(Modifier.fillMaxWidth().padding(32.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            CircularProgressIndicator(color = Colors.accent)
            Text(tr("Asking your addons…"), color = Colors.dim, modifier = Modifier.padding(top = 12.dp))
        }
        list.isEmpty() -> Message(tr("No files found for this"))
        else -> LazyColumn(Modifier.fillMaxWidth().height(480.dp)) {
            item { CapsLabel(tr("%d files", list.size), Modifier.padding(bottom = 8.dp), Colors.dim) }
            itemsIndexed(list) { i, f ->
                Row(Modifier.fillMaxWidth().then(if (i % 2 == 0) Modifier.background(io.github.pedrubik2000.kumapie.ui.block(6)) else Modifier).clickable { onPick(f) }.padding(12.dp, 10.dp),
                    verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    Text("%02d".format(i + 1), color = Colors.accent, fontFamily = io.github.pedrubik2000.kumapie.ui.LookFonts.mono, fontWeight = androidx.compose.ui.text.font.FontWeight.Bold)
                    Column(Modifier.weight(1f)) {
                        Text(f.optString("label"), color = Colors.text, fontWeight = androidx.compose.ui.text.font.FontWeight.Bold)
                        Text(f.optString("about"), color = Colors.dim, fontFamily = io.github.pedrubik2000.kumapie.ui.LookFonts.mono, fontSize = 11.sp, maxLines = 4, overflow = TextOverflow.Ellipsis)
                    }
                }
            }
        }
    }
}

@Composable
private fun Message(text: String) = Text(text, color = Colors.dim, textAlign = TextAlign.Center, modifier = Modifier.fillMaxWidth().padding(32.dp))
