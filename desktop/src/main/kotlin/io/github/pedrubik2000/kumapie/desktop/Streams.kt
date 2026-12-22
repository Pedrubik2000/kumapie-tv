package io.github.pedrubik2000.kumapie.desktop

import io.github.pedrubik2000.kumapie.i18n.tr
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.PointerMatcher
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.window.Popup
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.onClick
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.type
import androidx.compose.ui.input.pointer.PointerButton
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.pedrubik2000.kumapie.data.AniListLists
import io.github.pedrubik2000.kumapie.data.Addons
import io.github.pedrubik2000.kumapie.data.Cue
import io.github.pedrubik2000.kumapie.data.Jimaku
import io.github.pedrubik2000.kumapie.data.Scene
import io.github.pedrubik2000.kumapie.data.Segment
import io.github.pedrubik2000.kumapie.data.StreamedEpisode
import io.github.pedrubik2000.kumapie.data.EpisodeDetail
import io.github.pedrubik2000.kumapie.data.Found
import io.github.pedrubik2000.kumapie.data.isLast
import io.github.pedrubik2000.kumapie.data.Mine
import io.github.pedrubik2000.kumapie.data.Settings
import io.github.pedrubik2000.kumapie.data.Show
import io.github.pedrubik2000.kumapie.data.StreamStart
import io.github.pedrubik2000.kumapie.torrent.TorrentEngine
import io.github.pedrubik2000.kumapie.torrent.TorrentRef
import io.github.pedrubik2000.kumapie.data.TitlePage
import io.github.pedrubik2000.kumapie.lang.EpisodeBuilder
import io.github.pedrubik2000.kumapie.ui.Colors
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONObject

fun Mine.found(): Found? = kitsuId.takeIf { it.isNotEmpty() }?.let {
    Found("kitsu:$it", if (format == "MOVIE") "movie" else "series", romaji, cover, year.takeIf { y -> y > 0 }?.toString().orEmpty(),
        background = banner, nameJa = native)
}

fun Show.found() = io.github.pedrubik2000.kumapie.data.streamFound(this, episodes.first()).copy(nameJa = titleJa)

fun pickName(name: String, number: Int?) = number?.takeIf { it > 0 }?.let { "$name $it" } ?: name

suspend fun anilistLists(settings: Settings, shown: (List<Mine>) -> Unit) {
    val user = settings.anilist.ifEmpty { return }
    shown(withContext(Dispatchers.IO) { AniListLists.cached(settings.prefs, user) })
    val last = settings.prefs.getLong(REFRESHED, 0)
    if (System.getProperty("kumapie.shot") != null || System.currentTimeMillis() - last < 6 * 3_600_000L) return
    runCatching { AniListLists.refresh(settings.prefs, user, settings.anilistToken) }
        .onSuccess { settings.prefs.edit().putLong(REFRESHED, System.currentTimeMillis()).apply(); shown(it) }
}

private const val REFRESHED = "desktop_anilist_refreshed"

class StreamPick(val title: Found, val episode: String, val name: String, val query: Map<String, String>? = null)

private fun JSONObject.label() = optInt("number").takeIf { it > 0 }?.let { tr("Episode %d", it) } ?: optString("title")

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun StreamTitlePage(addons: Addons, settings: Settings, title: Found, onBack: () -> Unit, play: (StreamPick) -> Unit) {
    val page = remember(title.id) { TitlePage(addons, title) }
    val scope = rememberCoroutineScope()
    var menu by remember(title.id) { mutableStateOf<String?>(null) }
    var failed by remember(title.id) { mutableStateOf<String?>(null) }
    LaunchedEffect(title.id) { page.load(); page.loadKept() }
    var here by remember(title.id) { mutableStateOf(emptySet<String>() to emptySet<String>()) }
    var peer by remember(title.id) { mutableStateOf(emptyMap<String, io.github.pedrubik2000.kumapie.lang.SavedEpisodes.Meta>()) }
    LaunchedEffect(title.id) { peer = PcShare.peers(true) }
    LaunchedEffect(title.id) { while (true) { here = withContext(Dispatchers.IO) { PcShare.store.list().map { it.id }.toSet() to io.github.pedrubik2000.kumapie.lang.SubsAhead.ready(settings.prefs) }; kotlinx.coroutines.delay(5_000) } }
    LaunchedEffect(page.picking) { if (page.picking != null) page.loadFiles() }
    DisposableEffect(Unit) {
        keys = { e ->
            if (e.type == KeyEventType.KeyDown && e.key == Key.Escape) {
                when {
                    page.picking != null -> page.closeFiles()
                    aniListOpen -> aniListOpen = false
                    menu != null -> menu = null
                    fullScreen -> toggleFullscreen()
                    else -> onBack()
                }
                true
            } else false
        }
        onDispose { keys = null }
    }
    val shown = page.shown
    fun name(e: JSONObject) = pickName(title.name, e.optInt("number"))
    fun auto(e: JSONObject) = play(StreamPick(title, e.getString("id"), name(e)))
    val next = page.next?.optString("id")
    Box(Modifier.fillMaxSize()) {
        UrlImage(shown.background.ifEmpty { shown.poster }, Modifier.align(Alignment.TopEnd).fillMaxWidth(0.72f).aspectRatio(16f / 9f).fadeLeftAndDown(), Alignment.TopCenter)
        LazyVerticalGrid(GridCells.Adaptive(260.dp), Modifier.fillMaxSize(), contentPadding = PaddingValues(start = 48.dp, end = 48.dp, top = 28.dp, bottom = 40.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp), verticalArrangement = Arrangement.spacedBy(18.dp)) {
            item("top", span = { GridItemSpan(maxLineSpan) }) {
                Column(Modifier.widthIn(max = 760.dp).padding(bottom = 18.dp)) {
                    Box(Modifier.clicks(onBack).background(io.github.pedrubik2000.kumapie.ui.block(14)).padding(horizontal = 12.dp, vertical = 6.dp)) {
                        Line("←", Look.body.copy(fontSize = 16.sp))
                    }
                    Line(shown.shownName, Look.mincho(44.sp), Modifier.padding(top = 60.dp), maxLines = 2)
                    Line(listOf(shown.line, tr("%d episodes", page.episodes.size).takeIf { page.episodes.isNotEmpty() }.orEmpty()).filter { it.isNotEmpty() }.joinToString(" · "),
                        Look.mono.copy(color = Look.ink), Modifier.padding(top = 10.dp))
                    Row(Modifier.padding(top = 18.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        page.next?.let { e ->
                            Button(tr("Play %s", e.label()), primary = true, icon = "▶") { auto(e) }
                            Button(tr("Choose a file")) { page.others(e) }
                        }
                        if (title.type == "series" && page.episodes.size > 1) Button(tr("Download series")) { PcShare.series(addons, title, next) }
                    }
                    var pinned by remember(title.id) { mutableStateOf(io.github.pedrubik2000.kumapie.player.JimakuFix.pinned(settings.prefs, title.name)) }
                    pinned?.let {
                        Row(Modifier.padding(top = 12.dp), horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.CenterVertically) {
                            Line(tr("Subtitles"), Look.mono)
                            Line(it, Look.body)
                            Caps(tr("Forget"), Modifier.clicks { io.github.pedrubik2000.kumapie.player.JimakuFix.forget(settings.prefs, title.name); pinned = null }, color = Look.ink)
                        }
                    }
                    AniListLine(settings, title.id, Modifier.padding(top = 12.dp)) { page.aniProgress = it }
                    (failed ?: page.error ?: PcShare.said.ifEmpty { null })?.let { Line(it, Look.body.copy(color = Colors.unknown), Modifier.padding(top = 12.dp)) }
                    if (shown.description.isNotBlank()) Line(shown.description, Look.body.copy(lineHeight = 21.sp), Modifier.padding(top = 18.dp), maxLines = 5)
                    if (page.meta == null && page.error == null) Caps(tr("Loading episodes…"), Modifier.padding(top = 18.dp))
                    if (page.episodes.isNotEmpty()) Row(Modifier.padding(top = 36.dp), horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.Bottom) {
                        Caps(tr("Episodes"), color = Look.ink, size = 13.sp)
                        Line("${page.episodes.size}", Look.mono.copy(color = Look.accent))
                        Line(tr("click = play · right-click = other files, mark watched"), Look.mono)
                        SpoilerSwitch()
                    }
                }
            }
            items(page.episodes, key = { it.getString("id") }) { e ->
                val id = e.getString("id")
                val hide = NoSpoilers.hides(e.optBoolean("watched"), page.resuming?.id == id)
                Box {
                    Column(Modifier.onClick { auto(e) }.onClick(matcher = PointerMatcher.mouse(PointerButton.Secondary)) { menu = id }) {
                        Box(Modifier.fillMaxWidth().aspectRatio(16f / 9f)) {
                            UrlImage(e.optString("thumb"), Modifier.fillMaxSize().spoiler(hide)) {
                                UrlImage(shown.background.ifEmpty { shown.poster }, Modifier.fillMaxSize(), Alignment.TopCenter)
                                Box(Modifier.fillMaxSize().background(Color.Black.copy(alpha = 0.55f)))
                                Line("${e.optInt("number")}", Look.mincho(44.sp), Modifier.align(Alignment.Center))
                            }
                            when {
                                id == next -> Tag("▶", Look.accent, Modifier.align(Alignment.TopStart))
                                e.optBoolean("watched") -> Tag("✓", Color.Black, Modifier.align(Alignment.TopStart), Look.ink)
                            }
                            if (id in here.first) Tag(if (id in here.second) tr("DOWNLOADED · SUBTITLES READY") else tr("DOWNLOADED"), Color.Black, Modifier.align(Alignment.BottomEnd), Look.ink)
                            else peer[id]?.let { Tag(io.github.pedrubik2000.kumapie.lang.SharePick.badge(it).uppercase(), Color.Black, Modifier.align(Alignment.BottomEnd), Look.ink) }
                        }
                        Caps(e.label(), Modifier.padding(top = 8.dp), Look.ink, 12.sp)
                        Line(listOf(if (hide) "" else e.optString("title"), e.optString("source")).filter { it.isNotBlank() }.joinToString(" · "), Look.mono, Modifier.padding(top = 2.dp))
                    }
                    if (menu == id) EpisodeMenu(e.optBoolean("watched"), onDismiss = { menu = null }, others = { menu = null; page.others(e) }) {
                        menu = null
                        val was = e.optBoolean("watched")
                        scope.launch {
                            page.mark(e)
                            failed = if (page.episodes.firstOrNull { it.optString("id") == id }?.optBoolean("watched") == was) tr("Couldn't change %s", e.label()) else null
                        }
                    }
                }
            }
        }
        page.picking?.let { at ->
            val local = remember(at.first, LocalFiles.groups, LocalFiles.matches) { LocalFiles.fileFor(at.first) }
            Files(page, at.second, local, onLocal = { page.closeFiles(); play(StreamPick(title, at.first, at.second)) }, onClose = { page.closeFiles() }) { f ->
                page.closeFiles()
                scope.launch {
                    val q = page.pick(at, f)
                    play(StreamPick(title, at.first, at.second, q))
                }
            }
        }
    }
}

@Composable
private fun Files(page: TitlePage, name: String, local: java.io.File?, onLocal: () -> Unit, onClose: () -> Unit, pick: (JSONObject) -> Unit) {
    Box(Modifier.fillMaxSize().background(Color.Black.copy(alpha = 0.8f)).clickable(interactionSource = null, indication = null, onClick = onClose)) {
        Column(Modifier.align(Alignment.BottomStart).fillMaxWidth().fillMaxHeight(0.62f).background(Color.Black)
            .drawBehind { drawRect(Look.accent, size = androidx.compose.ui.geometry.Size(size.width, 3.dp.toPx())) }
            .clickable(interactionSource = null, indication = null) {}.padding(start = 48.dp, end = 48.dp, top = 24.dp)) {
            Row(verticalAlignment = Alignment.Bottom, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                Caps(tr("Files for %s", name), color = Look.ink, size = 14.sp)
                page.files?.let { Line("${it.size}", Look.mono.copy(color = Look.accent)) }
                androidx.compose.foundation.layout.Spacer(Modifier.weight(1f))
                Line(tr("Esc close"), Look.mono)
            }
            local?.let { f ->
                Row(Modifier.fillMaxWidth().padding(top = 14.dp).background(io.github.pedrubik2000.kumapie.ui.block(10)).clicks(onLocal)
                    .padding(horizontal = 14.dp, vertical = 10.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(18.dp)) {
                    Line("PC", Look.mono.copy(color = Look.accent))
                    Column(Modifier.weight(1f)) {
                        Line(f.name, Look.mono.copy(color = Look.ink, fontSize = 13.sp))
                        Line(tr("On this PC  ·  ") + f.length().let { if (it >= 1e9) "%.2f GB".format(it / 1e9) else "%d MB".format(it / 1_000_000) }, Look.mono, Modifier.padding(top = 3.dp))
                    }
                }
            }
            val files = page.files
            when {
                page.error != null -> Line(page.error!!, Look.body.copy(color = Colors.unknown), Modifier.padding(top = 18.dp))
                files == null -> Caps(tr("Asking Real-Debrid and the torrent sites…"), Modifier.padding(top = 18.dp))
                files.isEmpty() -> Caps(if (local != null) tr("No other file found") else tr("No file found for this episode"), Modifier.padding(top = 18.dp))
                else -> LazyColumn(Modifier.fillMaxSize().padding(top = 14.dp), contentPadding = PaddingValues(bottom = 24.dp)) {
                    itemsIndexed(files) { i, f ->
                        val missing = page.missing(f)
                        Row(Modifier.fillMaxWidth().background(if (i % 2 == 0) io.github.pedrubik2000.kumapie.ui.block(6) else Color.Transparent)
                            .clicks { pick(f) }.padding(horizontal = 14.dp, vertical = 10.dp), verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(18.dp)) {
                            Line("%02d".format(i + 1), Look.mono.copy(color = Look.accent))
                            Column(Modifier.weight(1f)) {
                                Line(f.optString("label"), Look.mono.copy(color = Look.ink, fontSize = 13.sp))
                                Line(f.optString("about").replace("\n", "  ·  "), Look.mono, Modifier.padding(top = 3.dp))
                            }
                            if (missing.isNotEmpty()) Line(tr("needs %s", missing.joinToString()), Look.mono.copy(color = Colors.unknown))
                        }
                    }
                }
            }
        }
    }
}

private class Started(val query: Map<String, String>, val episode: EpisodeDetail, val fit: PcFit?, val subsProblem: String? = null, val unaligned: Boolean = false, val jimaku: Boolean = false)

internal const val JIMAKU_NAME = "jimaku_name"
internal const val JIMAKU_URL = "jimaku_url"

private suspend fun streamEpisode(settings: Settings, pick: StreamPick, query: Map<String, String>, start: StreamStart.Alone, torrent: Boolean, step: (Stage, String?) -> Unit): Started {
    val id = query["id"].orEmpty()
    val show = query["show"] ?: pick.title.name
    val number = id.substringAfterLast(':').toIntOrNull()
    val file = query["file"].orEmpty()
    val own = withContext(Dispatchers.IO) { LocalFiles.subtitles(start.url) }
    val chosen = query[JIMAKU_URL]?.let { (query[JIMAKU_NAME] ?: it) to it }
    var problem: String? = null
    val ownUsed = own?.takeIf { it.size >= LocalFiles.MIN_LINES && chosen == null }
    val lines = ownUsed ?: runCatching {
        if (chosen != null) Jimaku.picked(settings.jimakuKey, chosen, show, null, number, file, settings.songLyrics)
        else Jimaku.lines(settings.jimakuKey, show, null, number, file, songs = settings.songLyrics, id = id, prefs = settings.prefs)
    }.onFailure { if (it is kotlinx.coroutines.CancellationException) throw it }.let { r ->
        r.getOrNull()?.takeIf { it.isNotEmpty() } ?: run { problem = Jimaku.why(show, number, r.exceptionOrNull()); own.orEmpty() }
    }
    step(Stage.SUBS, if (problem != null) tr("0 lines") else tr("%d lines", lines.size) + if (ownUsed != null) " · " + tr("from the video") else "")
    val chars = withContext(Dispatchers.IO) { PcCharacters.open(settings, id) }
    if (!Japanese.model.splitterReady) Japanese.fetchInBackground()
    val fit = lines.takeIf { it.isNotEmpty() && Japanese.model.splitterReady }
        ?.let { PcFit(settings.prefs, id, settings.jimakuKey, show, number, file, settings.songLyrics, it) }
    var words: EpisodeDetail? = null
    var aligned = true
    try {
        fit?.let { step(Stage.WORDS, tr("Aligning subtitles")); aligned = it.fit(start.url, torrent) }
        if (fit != null) step(Stage.WORDS, tr("Splitting into words"))
        words = fit?.let { f ->
            val fitted = f.lines.ifEmpty { lines.map { Triple(it.start, it.end, it.text) } }
            runCatching { EpisodeBuilder.fromLines(Japanese.context, StreamedEpisode.id(id), pick.title.shownName, pick.name, start.url, 0.0, fitted, f.offset, start.resumeAt ?: 0.0) }
                .onFailure { if (it is kotlinx.coroutines.CancellationException) throw it; if (it.stackTrace.any { e -> e.className.startsWith("com.worksap.nlp.sudachi") }) Japanese.model.dic.delete() }
                .getOrNull()?.takeIf { it.scenes.isNotEmpty() }?.let { withContext(Dispatchers.IO) { PcCharacters.join(settings, it, chars) } }
        }
    } finally { if (words == null) fit?.close() }
    val plain = lines.map { l -> plainScene(l.start, l.end, l.text) }.ifEmpty { listOf(plainScene(0.0, NO_LINES_END, "")) }
        .mapIndexed { i, s -> s.copy(id = "$i", index = i) }
    return Started(query, words ?: EpisodeDetail(StreamedEpisode.id(id), pick.title.shownName, pick.name, "ja", 0.0, start.url, start.resumeAt, plain, emptyMap()), fit.takeIf { words != null },
        problem.takeIf { lines.isEmpty() || chosen != null }, torrent && !aligned && words != null, ownUsed == null && problem == null)
}

@Composable
private fun AlignNote(modifier: Modifier) {
    var shown by remember { mutableStateOf(true) }
    LaunchedEffect(Unit) { kotlinx.coroutines.delay(10_000); shown = false }
    if (shown) Line(tr("Couldn't align the subtitles. Z and X move them."), Look.body.copy(color = Look.ink, fontSize = 14.sp),
        modifier.background(Color.Black).padding(horizontal = 16.dp, vertical = 10.dp))
}

private const val NO_LINES_END = 6 * 3600.0

private fun plainScene(start: Double, end: Double, text: String) =
    Scene("", 0, start, end, true, null, false, listOf(Cue(start, end, listOf(Segment(text, null)))), emptyList(), emptyMap())

@Composable
fun StreamPlayer(addons: Addons, settings: Settings, pick: StreamPick, onClose: () -> Unit, onOpen: (Found) -> Unit, onPlay: (StreamPick) -> Unit) {
    var last by remember(pick) { mutableStateOf(false) }
    LaunchedEffect(pick) { last = addons.isLast(pick.title.type, pick.episode) }
    var next by remember(pick) { mutableStateOf<StreamPick?>(null) }
    LaunchedEffect(pick) { next = runCatching { nextPick(addons, pick) }.getOrNull() }
    var started by remember(pick) { mutableStateOf<Started?>(null) }
    val finding = remember(pick) { pick.query == null && LocalFiles.fileFor(pick.episode) == null }
    val wait = remember(pick) { Wait(listOfNotNull(Stage.SOURCES.takeIf { finding }, Stage.SUBS, Stage.WORDS)) }
    var error by remember(pick) { mutableStateOf<String?>(null) }
    var without by remember(pick) { mutableStateOf(false) }
    LaunchedEffect(pick) {
        runCatching {
            val query = pick.query ?: LocalFiles.query(addons, settings, pick) ?: PcShare.source(addons, settings).let { it.find(pick.title, it.query(pick.title, pick.episode, pick.name)) } ?: error(tr("No file plays for this episode"))
            if (finding) wait.detail[Stage.SOURCES] = query["file"].orEmpty()
            val first = StreamStart.of(query, settings.prefs) ?: error(tr("No file plays for this episode"))
            val ref = TorrentRef.parse(first.url)
            val start = if (ref == null) first else {
                if (!settings.torrents) error(tr("Torrent streaming is off: turn it on in Settings."))
                wait.reach(Stage.TORRENT)
                if (pick.query == null && settings.rdToken.isNotEmpty()) wait.note = tr("No Real-Debrid copy of this episode, so it plays from the torrent.")
                first.copy(url = TorrentEngine.open(pick, ref, android.content.Context().cacheDir) { wait.torrentStep(it) }.url)
            }
            wait.reach(Stage.SUBS)
            streamEpisode(settings, pick, query, start, ref != null) { stage, text -> wait.reach(stage, text) }.let { s ->
                try { Started(s.query, withContext(Dispatchers.IO) { Store.local(s.episode, s.episode.resume) }, s.fit, s.subsProblem, s.unaligned, s.jimaku) } catch (e: Exception) { s.fit?.close(); throw e }
            }
        }.onSuccess { started = it; if (it.subsProblem != null) wait.failed = Stage.SUBS }.onFailure { wait.failed = wait.at; error = it.message ?: "$it" }
    }
    val s = started
    val ready = s != null && (s.subsProblem == null || without)
    val played by rememberUpdatedState(without)
    DisposableEffect(s) { onDispose { if (s?.subsProblem != null && !played) s.fit?.close() } }
    val again = {
        onPlay(StreamPick(pick.title, pick.episode, pick.name, if (error != null) pick.query else s?.query?.minus(JIMAKU_NAME)?.minus(JIMAKU_URL)))
    }
    val live by rememberUpdatedState(ready to again.takeIf { error != null || s?.subsProblem != null })
    val close by rememberUpdatedState { if (fullScreen) toggleFullscreen() else onClose() }
    DisposableEffect(pick) {
        keys = { e ->
            val (done, retry) = live
            if (done || e.type != KeyEventType.KeyDown) false
            else if (e.key == Key.Escape) { close(); true }
            else if (e.key == Key.Enter && retry != null && !subsSearching) { retry(); true }
            else false
        }
        onDispose { keys = null; TorrentEngine.release(pick); PcShare.store.sweep(settings.prefs, pick.episode) }
    }
    Box(Modifier.fillMaxSize().background(Color.Black)) {
        if (s != null && ready) {
            ScenePlayer(settings, s.episode, pick.name.removePrefix(pick.title.name).trim().let { if (it.isEmpty()) "" else tr("Episode %s", it) }, next?.let { n -> { onPlay(n) } }, onClose,
                remember(s) { StreamBackend(addons, settings.prefs, s.query) }, last, onOpen, show = pick.title.name, titleId = pick.title.id, fit = s.fit,
                fix = remember(s) { io.github.pedrubik2000.kumapie.player.JimakuFix(null, settings.prefs, s.query["show"] ?: pick.title.name, pick.episode.substringAfterLast(':').toIntOrNull(), s.query["file"].orEmpty(), pick.episode).takeIf { s.jimaku } },
                onFile = { f -> onPlay(StreamPick(pick.title, pick.episode, pick.name, s.query + (JIMAKU_NAME to f.first) + (JIMAKU_URL to f.second))) })
            if (s.unaligned && s.subsProblem == null) AlignNote(Modifier.align(Alignment.TopCenter).padding(top = 72.dp))
        } else WaitScreen(pick.title, pick.episode.substringAfterLast(':').toIntOrNull(), wait, onClose, when {
            error != null -> ({ ErrorBand(wait.failed?.let { if (it == Stage.TORRENT) tr("Torrent") else if (it == Stage.SOURCES) tr("Sources") else tr("Playback") } ?: tr("Playback"), tr("Can't play %s", pick.name), error!!, onClose, again) })
            s?.subsProblem != null -> ({
                SubsProblem(settings, pick, s.query["show"] ?: pick.title.name, s.query["file"].orEmpty(), s.subsProblem, onClose, again, { without = true },
                    { f -> onPlay(StreamPick(pick.title, pick.episode, pick.name, s.query + (JIMAKU_NAME to f.first) + (JIMAKU_URL to f.second))) })
            })
            else -> null
        })
    }
}

@Composable
internal fun EpisodeMenu(watched: Boolean, onDismiss: () -> Unit, others: () -> Unit, toggle: () -> Unit) {
    Popup(alignment = Alignment.BottomStart, onDismissRequest = onDismiss, properties = androidx.compose.ui.window.PopupProperties(focusable = true), content = {
        Column(Modifier.width(220.dp).background(Color.Black).drawBehind { drawRect(Look.accent, size = Size(3.dp.toPx(), size.height)) }.padding(vertical = 6.dp)) {
            Line(tr("Other files…"), Look.body, Modifier.fillMaxWidth().clicks(others).padding(horizontal = 16.dp, vertical = 9.dp))
            Line(if (watched) tr("Mark as not watched") else tr("Mark as watched"), Look.body,
                Modifier.fillMaxWidth().clicks(toggle).padding(horizontal = 16.dp, vertical = 9.dp))
        }
    })
}

private suspend fun nextPick(addons: Addons, pick: StreamPick): StreamPick? = TitlePage(addons, pick.title).run {
    load()
    val i = episodes.indexOfFirst { it.getString("id") == pick.episode }
    episodes.getOrNull(i + 1)?.takeIf { i >= 0 }?.let { StreamPick(pick.title, it.getString("id"), pickName(pick.title.name, it.optInt("number"))) }
}
