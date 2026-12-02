package io.github.pedrubik2000.kumapie.ui

import android.content.Context
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.tv.material3.Text
import io.github.pedrubik2000.kumapie.data.AniList
import io.github.pedrubik2000.kumapie.data.AniListBrowse
import io.github.pedrubik2000.kumapie.data.AniListLists
import io.github.pedrubik2000.kumapie.data.Settings
import io.github.pedrubik2000.kumapie.data.SimilarPick
import io.github.pedrubik2000.kumapie.data.SimilarPicks
import io.github.pedrubik2000.kumapie.i18n.tr
import io.github.pedrubik2000.kumapie.torrent.TorrentStatus
import io.github.pedrubik2000.kumapie.torrent.WaitText
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File

private const val ADVANCE_S = 10
private const val DEBUG_SEARCH = "debug_wait_similar.txt"

@Stable
class SimilarState(private val settings: Settings, private val scope: kotlinx.coroutines.CoroutineScope) {
    val picks = mutableStateListOf<SimilarPick>()
    var index by mutableIntStateOf(0)
    var left by mutableIntStateOf(ADVANCE_S)
    val added = mutableStateMapOf<Int, String>()
    var failed by mutableStateOf(false)
    val button = FocusRequester()
    var root: FocusRequester? = null
    var canAdd by mutableStateOf(settings.anilistToken.isNotEmpty())
    var buttonFocused by mutableStateOf(false)
    val current: SimilarPick? get() = picks.getOrNull(index)

    fun next() {
        if (picks.size < 2) return
        index = (index + 1) % picks.size
        left = ADVANCE_S
        failed = false
    }

    fun listed(p: SimilarPick): String = added[p.id] ?: p.listed

    fun add(p: SimilarPick) {
        scope.launch {
            val status = runCatching { settings.withAniList { token -> SimilarPicks.addToPlanning(token, p.id) } }.getOrNull()
            failed = status == null
            canAdd = settings.anilistToken.isNotEmpty()
            if (status != null) {
                added[p.id] = status
                runCatching { root?.requestFocus() }
            }
        }
    }
}

@Composable
internal fun rememberSimilar(settings: Settings, info: WaitInfo, enabled: Boolean, active: Boolean): SimilarState {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val state = remember { SimilarState(settings, scope) }
    LaunchedEffect(enabled) {
        if (!enabled) return@LaunchedEffect
        val found = withContext(Dispatchers.IO) { runCatching { load(context, settings, info) }.getOrDefault(emptyList()) }
        state.picks.clear()
        state.picks.addAll(found)
    }
    LaunchedEffect(state.index, state.picks.size, active) {
        state.left = ADVANCE_S
        while (active && state.picks.size > 1) {
            delay(1000)
            if (!state.buttonFocused && --state.left <= 0) state.next()
        }
    }
    return state
}

private suspend fun load(context: Context, settings: Settings, info: WaitInfo): List<SimilarPick> {
    val prefs = settings.prefs
    val token = settings.anilistToken
    val debug = File(context.cacheDir, DEBUG_SEARCH).takeIf { context.applicationInfo.flags and android.content.pm.ApplicationInfo.FLAG_DEBUGGABLE != 0 && it.exists() }?.readText()?.trim()
    val id = if (debug == null) AniList.idOfKitsu(info.id, prefs) else null
    val query = when {
        debug != null -> AniListBrowse.Query(search = debug)
        id != null -> AniListBrowse.Query(idIn = listOf(id))
        else -> AniListBrowse.Query(search = info.show)
    }
    val me = AniListBrowse.page(query, 1, token, prefs).items.firstOrNull() ?: return emptyList()
    val candidates = AniListBrowse.page(SimilarPicks.query(me), 1, token, prefs).items
    val mine = AniListLists.cached(prefs, settings.anilist).associate { it.anilistId to it.status }
    return SimilarPicks.pick(me, candidates, mine)
}

internal fun androidx.compose.ui.input.key.KeyEvent.pressedNext(): Boolean = type == KeyEventType.KeyDown &&
    key in setOf(Key.DirectionRight, Key.MediaNext, Key.MediaPlay, Key.MediaPlayPause, Key.MediaFastForward)

@Composable
internal fun SimilarPage(state: SimilarState, pick: SimilarPick, info: WaitInfo, status: TorrentStatus, text: WaitText) {
    Column(Modifier.fillMaxSize().padding(horizontal = PAGE_SIDE, vertical = 32.dp)) {
        Caps(tr("If you like %s…", info.show), color = Arcade.accent, fontSize = 13.sp, mono = true, modifier = Modifier.padding(top = 24.dp))
        Text(tr("A pick from AniList while it loads"), color = Colors.dim, fontSize = 13.sp, modifier = Modifier.padding(top = 4.dp))
        PickBody(pick, state)
        PickCountdown(state)
        Box(Modifier.weight(1f))
        WaitProgress(status, text)
    }
}

@Composable
private fun PickBody(pick: SimilarPick, state: SimilarState) {
    val name = pick.native.ifEmpty { pick.romaji }
    val meta = listOf(SimilarPicks.stats(pick), pick.genres.joinToString(", ")).filter { it.isNotEmpty() }
    Row(Modifier.padding(top = 24.dp), horizontalArrangement = Arrangement.spacedBy(28.dp)) {
        coil3.compose.AsyncImage(model = pick.cover, contentDescription = null, contentScale = ContentScale.Crop, modifier = Modifier.size(150.dp, 225.dp).background(block(6)))
        Column(Modifier.weight(1f).padding(top = 8.dp)) {
            Text(name, color = Colors.text, fontSize = 38.sp, lineHeight = 44.sp, fontWeight = FontWeight.Bold, fontFamily = lookFace(name), maxLines = 2, overflow = TextOverflow.Ellipsis)
            meta.forEachIndexed { i, m -> Text(m, color = Colors.dim, fontFamily = LookFonts.mono, fontSize = 13.sp, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(top = if (i == 0) 8.dp else 2.dp)) }
            if (pick.reasons.isNotEmpty()) Text(pick.reasons.joinToString(" · "), color = Colors.text, fontSize = 15.sp, maxLines = 2, overflow = TextOverflow.Ellipsis,
                modifier = Modifier.padding(top = 12.dp))
            PickButtons(pick, state)
        }
    }
}

private fun Modifier.upToRoot(state: SimilarState) = onPreviewKeyEvent {
    val up = it.type == KeyEventType.KeyDown && it.key == Key.DirectionUp
    if (up) runCatching { state.root?.requestFocus() }
    up
}

@Composable
private fun PickButtons(pick: SimilarPick, state: SimilarState) {
    val listed = state.listed(pick)
    Row(Modifier.padding(top = 20.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        when {
            listed.isNotEmpty() -> Text("✓ " + tr("On your list · %s", statusLabel(listed)), color = Colors.due, fontSize = 14.sp,
                modifier = Modifier.background(block(10)).padding(horizontal = 12.dp, vertical = 8.dp))
            state.canAdd -> {
                PrimaryButton({ state.add(pick) }, Modifier.focusRequester(state.button).onFocusChanged { state.buttonFocused = it.isFocused }.upToRoot(state)) {
                    Caps("＋ " + tr("Plan to watch"))
                }
                if (state.buttonFocused) KeyCap("OK")
            }
        }
        if (state.failed) Text(tr("Couldn't add it"), color = Colors.unknown, fontSize = 14.sp)
    }
}

@Composable
private fun PickCountdown(state: SimilarState) {
    Row(Modifier.padding(top = 18.dp), horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
        if (state.picks.size > 1 && !state.buttonFocused) Text(tr("next in %d s", state.left), color = Colors.dim, fontFamily = LookFonts.mono, fontSize = 13.sp)
        KeyCap("▶")
        Text(tr("next pick"), color = Colors.dim, fontFamily = LookFonts.mono, fontSize = 13.sp)
        KeyCap("BACK")
        Text(tr("cancels the stream"), color = Colors.dim, fontFamily = LookFonts.mono, fontSize = 13.sp)
    }
}
