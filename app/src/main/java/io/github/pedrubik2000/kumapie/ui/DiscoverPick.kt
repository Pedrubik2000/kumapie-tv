package io.github.pedrubik2000.kumapie.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Explore
import androidx.compose.material.icons.filled.VideoLibrary
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.produceState
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.tv.material3.Card
import androidx.tv.material3.CardDefaults
import androidx.tv.material3.Text
import io.github.pedrubik2000.kumapie.data.BestForYou
import io.github.pedrubik2000.kumapie.data.Mine
import io.github.pedrubik2000.kumapie.i18n.tr
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

private val BUTTON_PADDING = PaddingValues(horizontal = 14.dp, vertical = 10.dp)

@Composable
internal fun PickContent(env: DiscoverEnv, picks: Picks?, ranked: Ranked?, state: PickState) {
    val loggedIn = env.settings.anilistToken.isNotEmpty()
    val m = picks?.current
    val undo = state.liveUndo()
    LaunchedEffect(state.undo) {
        val u = state.undo ?: return@LaunchedEffect
        delay((u.until - state.clock()).coerceAtLeast(0))
        if (state.undo === u) state.undo = null
    }
    LinkWhen(env.link, !loggedIn || m != null || undo != null)
    AskTitles(env.levels, m?.kitsuId, picks?.let { p -> listOfNotNull(p.current) + p.next }.orEmpty().map { it.kitsuId })
    when {
        !loggedIn -> LoginPrompt(env)
        picks == null -> Text(tr("Loading…"), color = Colors.dim, modifier = Modifier.padding(start = CONTENT_START, top = 100.dp))
        m == null -> EmptyPick(env, undo, state)
        else -> PickBig(env, m, ranked, state)
    }
}

@Composable
private fun EmptyPick(env: DiscoverEnv, undo: Undo?, state: PickState) {
    LookEmpty(androidx.compose.material.icons.Icons.Default.Explore, tr("Pick for me"), tr("Nothing left to pick right now. Add titles to your Planning list on AniList, or open Browse."),
        button = if (undo != null) "↶ " + tr("Undo") else null, onButton = { state.toHome = state.undoLast() },
        buttonModifier = Modifier.hint(HintKind.CHOOSE).focusRequester(env.link.to).focusProperties { left = env.entry },
        modifier = Modifier.padding(start = CONTENT_START, top = PAGE_BODY))
    if (undo != null) LaunchedEffect(Unit) { env.link.to.focusSoon() }
}

@Composable
internal fun LoginPrompt(env: DiscoverEnv) =
    LookEmpty(androidx.compose.material.icons.Icons.Default.VideoLibrary, tr("Discover"), tr("Log in with AniList to see your lists here"), button = tr("Log in"), onButton = env.onSettings,
        buttonModifier = Modifier.focusRequester(env.link.to).focusProperties { left = env.entry }, modifier = Modifier.padding(start = CONTENT_START, top = PAGE_BODY))

@Composable
private fun PickBig(env: DiscoverEnv, m: Mine, ranked: Ranked?, state: PickState) {
    val cover = remember { FocusRequester() }
    val title = remember { FocusRequester() }
    var coverOn by remember { mutableStateOf(false) }
    Box(Modifier.fillMaxSize().onBackKey { runCatching { env.entry.requestFocus() } }) {
        Row(Modifier.fillMaxWidth().padding(start = CONTENT_START, top = 64.dp, end = 40.dp), horizontalArrangement = Arrangement.spacedBy(24.dp)) {
            Card(scale = CardDefaults.scale(focusedScale = 1.06f), onClick = { env.open(m.found(), "cover") }, shape = arcadeCardShape(PosterSlab), border = CardDefaults.border(), colors = arcadeCardColors(),
                modifier = Modifier.hint(HintKind.COVER).width(140.dp).aspectRatio(2f / 3f).focusRequester(cover).focusProperties { right = title; left = env.entry; up = MissingKeyLine.up(cover) }
                    .onFocusChanged { coverOn = it.isFocused }) {
                Box(Modifier.fillMaxSize()) {
                    Cover(m.cover, m.shown(), Modifier.fillMaxSize(), fontSize = 13.sp, description = m.shown())
                    env.levels?.of(m.kitsuId)?.let { DifficultyTag(it, Modifier.align(Alignment.TopStart).padding(6.dp)) }
                    if (coverOn) Box(Modifier.align(Alignment.BottomStart).fillMaxWidth().height(6.dp).background(Arcade.accent))
                }
            }
            PickText(env, m, ranked, state, cover, title, Modifier.weight(1f))
        }
    }
}

@Composable
private fun PickText(env: DiscoverEnv, m: Mine, ranked: Ranked?, state: PickState, cover: FocusRequester, title: FocusRequester, modifier: Modifier) {
    val why by produceState(emptyList<String>(), m.anilistId, ranked) {
        value = ranked?.let { r ->
            withContext(Dispatchers.Default) { whyLines(m, BestForYou.why(r.items, m.anilistId), scaleTo10(env.settings.anilistFormat)) }
        }.orEmpty()
    }
    LaunchedEffect(Unit) {
        when (env.hold.take(DiscoverMode.PICK)) {
            "title" -> title.focusSoon()
            "cover" -> cover.focusSoon()
            "watch" -> env.link.to.focusSoon()
        }
        env.hold.restoring = false
    }
    Column(modifier) {
        Caps(tr("Pick for me") + " · " + tr("From your Planning list"), color = Colors.dim, fontSize = 14.sp, mono = true)
        PickTitle(env, m, title, cover)
        Text(pickFacts(m), color = Colors.dim, fontFamily = LookFonts.mono, fontSize = 15.sp, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(top = 4.dp, start = 8.dp))
        env.levels?.of(m.kitsuId)?.let { Box(Modifier.padding(top = 4.dp, start = 8.dp)) { DifficultyLine(it) } }
        if (why.isNotEmpty()) Why(why)
        PickButtons(env, m, state, title, cover)
    }
}

@Composable
private fun PickTitle(env: DiscoverEnv, m: Mine, title: FocusRequester, cover: FocusRequester) {
    var on by remember { mutableStateOf(false) }
    val name = m.shown()
    Card(onClick = { env.open(m.found(), "title") }, shape = arcadeCardShape(RowSlab), border = CardDefaults.border(),
        colors = CardDefaults.colors(containerColor = Color.Transparent, focusedContainerColor = Arcade.accent, pressedContainerColor = Arcade.accent), scale = CardDefaults.scale(focusedScale = 1f),
        modifier = Modifier.hint(HintKind.COVER).fillMaxWidth().focusRequester(title).onFocusChanged { on = it.isFocused }
            .focusProperties { left = cover; right = FocusRequester.Cancel; down = env.link.to; up = MissingKeyLine.up(title) }) {
        Text(name, color = if (on) Color.Black else Colors.text, fontSize = 40.sp, lineHeight = 46.sp, fontFamily = lookFace(name), fontWeight = FontWeight.Bold, maxLines = 2, style = BALANCED,
            overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(horizontal = 8.dp))
    }
}

@Composable
private fun Why(lines: List<String>) {
    Caps(tr("Why this one"), color = Colors.dim, fontSize = 13.sp, mono = true, modifier = Modifier.padding(top = 18.dp, start = 8.dp))
    lines.forEachIndexed { i, line ->
        Row(Modifier.padding(top = 6.dp).fillMaxWidth().background(block(6)).padding(horizontal = 12.dp, vertical = 10.dp), horizontalArrangement = Arrangement.spacedBy(14.dp)) {
            Text("%02d".format(i + 1), color = Arcade.accent, fontFamily = LookFonts.mono, fontWeight = FontWeight.Bold, fontSize = 16.sp, modifier = Modifier.clearAndSetSemantics {})
            Text(line, color = Colors.text, fontSize = 17.sp, maxLines = 2, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
        }
    }
}

@Composable
private fun PickButtons(env: DiscoverEnv, m: Mine, state: PickState, title: FocusRequester, cover: FocusRequester) {
    val found = remember(m) { m.found() }
    LaunchedEffect(Unit) {
        if (state.toHome) {
            state.toHome = false
            env.link.to.focusSoon()
        }
    }
    Row(Modifier.padding(top = 18.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        Button(onClick = { env.open(found, "watch") },
            padding = BUTTON_PADDING, modifier = Modifier.hint(HintKind.PICK).focusRequester(env.link.to).focusProperties { left = cover; up = title; down = FocusRequester.Cancel }) { Caps("▶ " + tr("Watch")) }
        val undo = state.liveUndo()
        Button(onClick = { if (undo?.skip == false) state.undoLast() else state.notForMe(m.anilistId, m.shown()) }, padding = BUTTON_PADDING,
            modifier = Modifier.hint(HintKind.PICK).focusProperties { down = FocusRequester.Cancel }) { Caps(if (undo?.skip == false) "↶ " + tr("Undo") else "✕ " + tr("Not for me")) }
        Button(onClick = { if (undo?.skip == true) state.undoLast() else state.skip(m.anilistId) }, padding = BUTTON_PADDING,
            modifier = Modifier.hint(HintKind.PICK).focusProperties { right = FocusRequester.Cancel; down = FocusRequester.Cancel }) { Caps(if (undo?.skip == true) "↶ " + tr("Undo") else "» " + tr("Skip")) }
    }
}
