package io.github.pedrubik2000.kumapie.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.mutableIntStateOf
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import io.github.pedrubik2000.kumapie.data.AniList
import kotlinx.coroutines.CancellationException
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.type
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.tv.material3.Text
import io.github.pedrubik2000.kumapie.data.Addons
import io.github.pedrubik2000.kumapie.data.AniListLists
import io.github.pedrubik2000.kumapie.data.AniListSync
import io.github.pedrubik2000.kumapie.data.Backdrops
import io.github.pedrubik2000.kumapie.data.Logos
import io.github.pedrubik2000.kumapie.data.Discovery
import io.github.pedrubik2000.kumapie.data.Found
import io.github.pedrubik2000.kumapie.data.Mine
import io.github.pedrubik2000.kumapie.data.SavedMeta
import io.github.pedrubik2000.kumapie.data.Settings
import io.github.pedrubik2000.kumapie.data.TitlePage
import io.github.pedrubik2000.kumapie.data.partway
import io.github.pedrubik2000.kumapie.i18n.tr
import io.github.pedrubik2000.kumapie.lang.JitenQueue
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONObject

internal class TitleFocus {
    val main = FocusRequester()
    val status = FocusRequester()
    val score = FocusRequester()
    val episodes = FocusRequester()
    val row = FocusRequester()
    var retried = false
}

private fun Mine.data() = CardData(status, score, progress, episodes, average)

private fun AniList.Entry.data(average: Int) = CardData(status, score, progress, episodes, average)

@Composable
private fun rememberAniState(settings: Settings, writer: AniListSync, title: Found, kitsu: String?, edits: TitleEdits): AniState {
    val signedIn = settings.anilistToken.isNotEmpty() && kitsu != null
    var again by remember { mutableIntStateOf(0) }
    var opened by remember { mutableStateOf(false) }
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) { if (opened) again++ else opened = true }
    val state by produceState(AniState(if (settings.anilistToken.isEmpty()) AniPhase.LOGGED_OUT else AniPhase.LOADING, null, settings.anilistFormat, null), kitsu, signedIn, again) {
        if (!signedIn) return@produceState
        val user = settings.anilist
        val mine = withContext(Dispatchers.IO) { if (user.isEmpty()) null else AniListLists.cached(settings.prefs, user).firstOrNull { it.kitsuId == kitsu } }
        if (value.phase == AniPhase.FAILED) value = AniState(AniPhase.FAILED, null, settings.anilistFormat, mine, busy = true)
        else if (value.phase != AniPhase.READY) value = AniState(AniPhase.LOADING, mine?.data(), settings.anilistFormat, mine)
        value = try {
            val seen = settings.withAniList { writer.read(it, title.id) }
            if (seen == null) AniState(AniPhase.LOGGED_OUT, null, settings.anilistFormat, mine)
            else {
                val data = seen.entry.data(mine?.average ?: 0)
                edits.rebase(data, seen.format)
                seen.format?.let { settings.anilistFormat = it }
                AniState(AniPhase.READY, data, settings.anilistFormat, mine)
            }
        } catch (e: AniList.LoggedOut) {
            AniState(AniPhase.LOGGED_OUT, null, settings.anilistFormat, mine)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            AniState(AniPhase.FAILED, null, settings.anilistFormat, mine)
        }
    }
    return AniState(state.phase, state.data, state.format, state.mine, state.busy) { again++ }
}

private fun titleFinished(data: CardData?, eps: List<JSONObject>): Boolean =
    data?.let { it.status == "COMPLETED" || it.episodes?.let { n -> it.progress >= n } == true } == true ||
        eps.isNotEmpty() && eps.all { it.optBoolean("watched") }
@Composable
private fun TitleBackdrop(api: Discovery, title: Found) {
    val context = LocalContext.current
    var picture by remember(title.id) { mutableStateOf(Backdrops.saved(context, title.id) ?: title.background.ifEmpty { title.poster }) }
    LaunchedEffect(title.id) { Backdrops.get(context, api, title.type, title.id)?.let { picture = it } }
    HeroBackdrop(picture, { HOME_FADE_SHORT }, Modifier.fillMaxWidth().fillMaxHeight(ART_HEIGHT), HOME_LEFT, HOME_BOTTOM, HOME_TOP)
}

private const val ART_HEIGHT = 0.7f

@Composable
private fun OnReturn(action: () -> Unit) {
    var opened by remember { mutableStateOf(false) }
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) { if (opened) action() else opened = true }
}

@Composable
private fun RetryFocus(phase: AniPhase, focus: TitleFocus) {
    var wasFailed by remember { mutableStateOf(false) }
    LaunchedEffect(phase) {
        if (phase == AniPhase.FAILED) wasFailed = true
        else if (phase == AniPhase.READY && wasFailed) {
            wasFailed = false
            if (focus.retried) {
                focus.retried = false
                focus.status.focusSoon()
            }
        }
    }
}

@Composable
internal fun TitleScreen(api: Discovery, title: Found, rail: @Composable BoxScope.() -> Unit, jiten: JitenQueue?, sync: AniListSync?, onSettings: (() -> Unit)? = null) {
    val context = LocalContext.current
    val settings = remember { Settings(context) }
    val page = remember(title.id) {
        TitlePage(api, title) {
            withContext(Dispatchers.IO) { SavedMeta.put(context, title.id, it) }
            Backdrops.put(context, title.id, it.optString("background"))
        }
    }
    val writer = sync ?: remember { (api as? Addons)?.sync ?: AniListSync(settings.prefs) }
    val edits = remember(title.id) { TitleEdits({ writer.status(title.id, it) }, { writer.score(title.id, it) }) }
    val focus = remember { TitleFocus() }
    val scope = rememberCoroutineScope()
    LaunchedEffect(page) { page.loadKept() }
    LaunchedEffect(title.id) { io.github.pedrubik2000.kumapie.lang.SeriesCharacters.openedSoon(context.applicationContext, title.id, waitForPlay = false) }
    LaunchedEffect(page) { page.load(withContext(Dispatchers.IO) { SavedMeta.get(context, title.id) }) }
    LaunchedEffect(page.picking) { page.loadFiles() }
    val kitsu = AniListSync.titleOf(title.id)?.removePrefix("kitsu:")
    val ani = rememberAniState(settings, writer, title, kitsu, edits)
    val tick by writer.changes.collectAsState()
    val syncState = remember(tick) { writer.stateOf(title.id) }
    OnReturn { scope.launch { page.back() } }
    LaunchedEffect(page, ani.data?.progress) { page.aniProgress = ani.data?.progress }
    CommitOnExit(edits, ani.phase == AniPhase.READY)
    val side = page.error != null || page.meta == null || page.picking != null
    val finished = titleFinished(ani.data, page.episodes)
    RetryFocus(ani.phase, focus)
    val cardOn = kitsu != null && !side
    var added by remember(title.id) { mutableStateOf(false) }
    val canAdd = kitsu != null && page.meta != null && ani.phase == AniPhase.READY && ani.data?.status == null && !added
    var touched by remember { mutableStateOf(false) }
    var toEpisodes by remember(title.id) { mutableStateOf(TitleEntry.take()) }
    LaunchedEffect(page.meta != null, side) {
        if (side) return@LaunchedEffect
        if (toEpisodes && page.meta != null) { toEpisodes = false; focus.episodes.focusOr(focus.main) } else focus.main.focusSoon()
    }
    LaunchedEffect(side, ani.phase) {
        if (!side && !touched && ani.phase == AniPhase.READY && finished && ani.data?.status != null && edits.scoreOn && ani.data.score <= 0.0) focus.score.focusSoon()
    }
    val (peer, play) = rememberPeerPlay(title, page)
    Box(Modifier.fillMaxSize().recoverFocus(canAdd, focus.main).onPreviewKeyEvent { touched = true; if (it.type == KeyEventType.KeyDown && it.key != androidx.compose.ui.input.key.Key.DirectionCenter) focus.retried = false; false }.onBackKey(page.picking != null) { page.closeFiles() }) {
        Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState())) {
        Box(Modifier.fillMaxWidth().height(androidx.compose.ui.platform.LocalConfiguration.current.screenHeightDp.dp)) {
        TitleBackdrop(api, title)
        Column(Modifier.fillMaxSize().padding(start = RAIL, top = 12.dp, end = 32.dp, bottom = 24.dp + if (side && settings.showHelp) HINT_ROOM else 0.dp)) {
            TitleInfo(page, ani.mine, rememberLevels(rememberQueue(jiten)), kitsu, finished, side, cardOn && (ani.phase == AniPhase.READY || ani.phase == AniPhase.FAILED), focus, play, canAdd, settings.prefs to title.name) {
                writer.added(title.id); added = true; ani.retry()
            }
            if (cardOn) AniListCard(ani, edits, finished, page.next?.optInt("number")?.takeIf { it > 0 }, focus, Modifier.padding(top = 8.dp), syncState)
            if (side) TitleSide(api, page, focus, onSettings, Modifier.weight(1f).padding(top = 28.dp))
        }
        if (page.meta != null && !side) EpisodeRow(page, settings.blurUnwatched, focus, play, { e -> scope.launch { page.mark(e); io.github.pedrubik2000.kumapie.lang.DeviceSync.soon(context.applicationContext) } },
            Modifier.align(Alignment.BottomStart).padding(bottom = 8.dp + if (settings.showHelp) HINT_ROOM else 0.dp), peer)
        }
        if (!side) CompletedRows(settings, title, ani.data?.status == "COMPLETED", Modifier.padding(start = RAIL, bottom = 40.dp))
        }
        rail()
        HintBar()
    }
}

@Composable
private fun TitleInfo(page: TitlePage, mine: Mine?, levels: Levels?, kitsu: String?, finished: Boolean, side: Boolean, toCard: Boolean,
                      focus: TitleFocus, onPlay: (JSONObject?) -> Unit, canAdd: Boolean, show: Pair<android.content.SharedPreferences, String>, onAdd: () -> Unit) {
    var pinned by remember(show.second) { mutableStateOf(io.github.pedrubik2000.kumapie.player.JimakuFix.pinned(show.first, show.second)) }
    OnReturn { pinned = io.github.pedrubik2000.kumapie.player.JimakuFix.pinned(show.first, show.second) }
    val t = page.shown.let { if (it.nameJa.isEmpty() && mine != null && mine.native.isNotEmpty()) it.copy(nameJa = mine.native) else it }
    val next = page.next
    val context = LocalContext.current
    val logoKey = kitsu?.let { "kitsu:$it" } ?: t.id
    LaunchedEffect(logoKey, t.logo) { Logos.put(context, logoKey, t.logo) }
    val logo = Logos.tmdbSaved(context, logoKey) ?: t.logo.ifEmpty { Logos.saved(context, logoKey).orEmpty() }
    LaunchedEffect(levels, kitsu) { if (kitsu != null) withContext(Dispatchers.Default) { levels?.ask(listOf(kitsu), true) } }
    val below = if (side) FocusRequester.Default else if (toCard) focus.status else focus.row
    Column(Modifier.fillMaxWidth(HERO_WIDTH)) {
        HeroLabel(factLine(kindText(mine), (mine?.year?.takeIf { it > 0 }?.toString() ?: t.year).ifEmpty { null },
            episodesText(mine?.episodes ?: page.episodes.size)))
        LogoTitle(logo) { FitTitle(t.shownName, 44, 2, Modifier.padding(top = 2.dp), Colors.text, look = true, tight = true, wrapSize = WRAP_SIZE) }
        Row(Modifier.padding(top = 10.dp), horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
            if (page.meta != null) Button(onClick = { onPlay(next) }, modifier = Modifier.focusRequester(focus.main)
                .focusProperties { down = below }) { Caps("▶ " + playLabel(page, next, finished)) }
            if (canAdd) Button(onClick = onAdd, modifier = Modifier.focusProperties { down = below }) { Caps("+ AniList") }
            if (pinned != null) Button(onClick = { io.github.pedrubik2000.kumapie.player.JimakuFix.forget(show.first, show.second); pinned = null }, modifier = Modifier.focusProperties { down = below }) { Caps(tr("Subtitles") + ": " + pinned + " · " + tr("Forget")) }
            Column(Modifier.padding(start = 12.dp)) {
                Text(factLine(capGenres(t.genres).ifEmpty { mine?.genres?.take(GENRES_SHOWN)?.joinToString(", ") }), color = Colors.text, fontFamily = LookFonts.mono, fontSize = 16.sp,
                    maxLines = 1, overflow = TextOverflow.Ellipsis)
                levels?.of(kitsu)?.let { Box(Modifier.padding(top = 4.dp)) { DifficultyLine(it) } }
            }
        }
    }
}

private const val HERO_WIDTH = 0.86f
private const val WRAP_SIZE = 28

private fun kindText(mine: Mine?): String? = mine?.format?.takeIf { it.isNotEmpty() }?.let { if (it == "MOVIE") tr("Movie") else it.replace('_', ' ') }

private fun playLabel(page: TitlePage, next: JSONObject?, finished: Boolean): String {
    val n = next?.optInt("number") ?: return tr("Watch")
    val going = page.resuming?.let { it.id == next.optString("id") && partway(it.resume, it.duration) } == true
    return when {
        finished -> tr("Watch again from Ep %d", n)
        going -> tr("Resume Ep %d", n)
        else -> tr("Episode %1\$d", n) + (if (next.optBoolean("ready") && next.optString("source").isNotEmpty()) " · " + next.optString("source") else "")
    }
}

@Composable
private fun Modifier.recoverFocus(adding: Boolean, main: FocusRequester): Modifier {
    var inside by remember { mutableStateOf(false) }
    var had by remember { mutableStateOf(false) }
    LaunchedEffect(adding) {
        if (!adding && had) {
            repeat(2) { withFrameNanos { } }
            if (!inside) main.focusSoon()
        }
        had = adding
    }
    return onFocusChanged { inside = it.hasFocus }
}
