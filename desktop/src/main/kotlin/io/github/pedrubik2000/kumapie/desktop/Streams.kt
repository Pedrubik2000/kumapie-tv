package io.github.pedrubik2000.kumapie.desktop

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.PointerMatcher
import androidx.compose.foundation.background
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
import androidx.compose.foundation.onClick
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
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
import io.github.pedrubik2000.kumapie.data.Api
import io.github.pedrubik2000.kumapie.data.EpisodeDetail
import io.github.pedrubik2000.kumapie.data.Found
import io.github.pedrubik2000.kumapie.data.Mine
import io.github.pedrubik2000.kumapie.data.Settings
import io.github.pedrubik2000.kumapie.data.Show
import io.github.pedrubik2000.kumapie.data.StreamStart
import io.github.pedrubik2000.kumapie.data.TitlePage
import io.github.pedrubik2000.kumapie.data.watchReady
import io.github.pedrubik2000.kumapie.ui.Colors
import kotlinx.coroutines.launch
import org.json.JSONObject

fun Mine.found(): Found? = kitsuId.takeIf { it.isNotEmpty() }?.let {
    Found("kitsu:$it", if (format == "MOVIE") "movie" else "series", romaji, cover, year.takeIf { y -> y > 0 }?.toString().orEmpty(),
        background = banner, nameJa = native)
}

fun Show.found() = io.github.pedrubik2000.kumapie.data.streamFound(this, episodes.first()).copy(nameJa = titleJa)

fun pickName(name: String, number: Int?) = number?.takeIf { it > 0 }?.let { "$name $it" } ?: name

suspend fun anilistLists(settings: Settings, shown: (List<Mine>) -> Unit) {
    val user = settings.anilist.ifEmpty { return }
    shown(kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) { AniListLists.cached(settings.prefs, user) })
    val last = settings.prefs.getLong(REFRESHED, 0)
    if (System.getProperty("kumapie.shot") != null || System.currentTimeMillis() - last < 6 * 3_600_000L) return
    runCatching { AniListLists.refresh(settings.prefs, user, settings.anilistToken) }
        .onSuccess { settings.prefs.edit().putLong(REFRESHED, System.currentTimeMillis()).apply(); shown(it) }
}

private const val REFRESHED = "desktop_anilist_refreshed"

class StreamPick(val title: Found, val episode: String, val name: String, val ready: Boolean)

private fun JSONObject.label() = optInt("number").takeIf { it > 0 }?.let { "Episode $it" } ?: optString("title")

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun StreamTitlePage(api: Api, title: Found, onBack: () -> Unit, play: (StreamPick) -> Unit) {
    val page = remember(title.id) { TitlePage(api, title) }
    val scope = rememberCoroutineScope()
    var menu by remember(title.id) { mutableStateOf<String?>(null) }
    LaunchedEffect(title.id) { page.load() }
    DisposableEffect(Unit) {
        keys = { e -> if (e.type == KeyEventType.KeyDown && e.key == Key.Escape) { if (menu != null) menu = null else if (fullScreen) toggleFullscreen() else onBack(); true } else false }
        onDispose { keys = null }
    }
    val shown = page.shown
    fun pick(e: JSONObject) = play(StreamPick(title, e.getString("id"), pickName(title.name, e.optInt("number")), e.optBoolean("ready")))
    var failed by remember(title.id) { mutableStateOf<String?>(null) }
    Box(Modifier.fillMaxSize()) {
        UrlImage(shown.background.ifEmpty { shown.poster }, Modifier.align(Alignment.TopEnd).fillMaxWidth(0.78f).height(560.dp).fadeLeftAndDown(), Alignment.TopCenter)
        LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(top = 28.dp, bottom = 40.dp)) {
            item("top") {
                Column(Modifier.padding(start = 48.dp).widthIn(max = 680.dp)) {
                    Box(Modifier.clicks(onBack).background(io.github.pedrubik2000.kumapie.ui.block(14)).padding(horizontal = 12.dp, vertical = 6.dp)) {
                        Line("←", Look.body.copy(fontSize = 16.sp))
                    }
                    Line(shown.shownName, Look.mincho(44.sp), Modifier.padding(top = 60.dp), maxLines = 2)
                    Line(listOf(shown.line, "${page.episodes.size} episodes".takeIf { page.episodes.isNotEmpty() }.orEmpty()).filter { it.isNotEmpty() }.joinToString(" · "),
                        Look.mono.copy(color = Look.ink), Modifier.padding(top = 10.dp))
                    Row(Modifier.padding(top = 18.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        page.next?.let { e -> Button("Play ${e.label()}", primary = true, icon = "▶") { pick(e) } }
                    }
                    (failed ?: page.error)?.let { Line(it, Look.body.copy(color = Colors.unknown), Modifier.padding(top = 12.dp)) }
                    if (shown.description.isNotBlank()) Line(shown.description, Look.body.copy(lineHeight = 21.sp), Modifier.padding(top = 18.dp), maxLines = 5)
                    if (page.meta == null && page.error == null) Caps("Loading episodes…", Modifier.padding(top = 18.dp))
                }
            }
            if (page.episodes.isNotEmpty()) item("eps") {
                Row(Modifier.padding(start = 48.dp, top = 28.dp, bottom = 12.dp), horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.Bottom) {
                    Caps("Episodes", color = Look.ink, size = 13.sp)
                    Line("${page.episodes.size}", Look.mono.copy(color = Look.accent))
                }
                val next = page.next?.optString("id")
                LazyRow(contentPadding = PaddingValues(horizontal = 48.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    items(page.episodes, key = { it.getString("id") }) { e ->
                        val id = e.getString("id")
                        Box {
                            Column(Modifier.width(250.dp).onClick { pick(e) }.onClick(matcher = PointerMatcher.mouse(PointerButton.Secondary)) { menu = id }) {
                                Box(Modifier.fillMaxWidth().aspectRatio(16f / 9f)) {
                                    UrlImage(e.optString("thumb"), Modifier.fillMaxSize()) {
                                        Line("${e.optInt("number")}", Look.mincho(40.sp, Look.muted), Modifier.align(Alignment.Center))
                                    }
                                    when {
                                        id == next -> Tag("▶", Look.accent, Modifier.align(Alignment.TopStart))
                                        e.optBoolean("watched") -> Tag("✓", Color.Black, Modifier.align(Alignment.TopStart), Look.ink)
                                    }
                                }
                                Caps(e.label(), Modifier.padding(top = 8.dp), Look.ink, 12.sp)
                                Line(listOf(e.optString("title"), e.optString("source")).filter { it.isNotBlank() }.joinToString(" · "), Look.mono, Modifier.padding(top = 2.dp))
                            }
                            if (menu == id) EpisodeMenu(e.optBoolean("watched"), onDismiss = { menu = null }) {
                                menu = null
                                val was = e.optBoolean("watched")
                                scope.launch {
                                    page.mark(e)
                                    failed = if (page.episodes.firstOrNull { it.optString("id") == id }?.optBoolean("watched") == was) "Couldn't change ${e.label()}" else null
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun StreamPlayer(api: Api, settings: Settings, pick: StreamPick, onClose: () -> Unit) {
    var detail by remember(pick) { mutableStateOf<EpisodeDetail?>(null) }
    var step by remember(pick) { mutableStateOf("Looking for a file…") }
    var error by remember(pick) { mutableStateOf<String?>(null) }
    LaunchedEffect(pick) {
        runCatching {
            val query = if (pick.ready) StreamStart.ready(pick.title, pick.episode, pick.name)
                else TitlePage(api, pick.title).run { loadKept(); best(pick.episode, pick.name) } ?: error("No file plays on this PC for this episode")
            val r = api.watchReady(query, step = { s -> if (s.isNotEmpty()) step = s }, url = {}, next = {})
            api.episode(r.getString("id")).copy(video = r.getString("url"), show = pick.title.shownName)
        }.onSuccess { detail = it }.onFailure { error = it.message ?: "$it" }
    }
    DisposableEffect(pick) {
        keys = { e -> if (detail == null && e.type == KeyEventType.KeyDown && e.key == Key.Escape) { if (fullScreen) toggleFullscreen() else onClose(); true } else false }
        onDispose { keys = null }
    }
    Box(Modifier.fillMaxSize().background(Color.Black)) {
        val d = detail
        when {
            error != null -> Column(Modifier.align(Alignment.Center), horizontalAlignment = Alignment.CenterHorizontally) {
                Caps("Can't play ${pick.name}", color = Look.ink, size = 16.sp)
                Line(error!!, Look.body.copy(color = Look.muted), Modifier.padding(top = 10.dp, bottom = 18.dp))
                Button("Back", primary = true, onClick = onClose)
            }
            d == null -> Column(Modifier.align(Alignment.Center), horizontalAlignment = Alignment.CenterHorizontally) {
                Line(pick.title.shownName, Look.mincho(28.sp))
                Caps(step, Modifier.padding(top = 12.dp))
            }
            else -> ScenePlayer(api, settings, d, pick.name.removePrefix(pick.title.name).trim().let { if (it.isEmpty()) "" else "Episode $it" }, null, onClose)
        }
    }
}
