package io.github.pedrubik2000.kumapie.desktop

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.type
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.pedrubik2000.kumapie.data.Discovery
import io.github.pedrubik2000.kumapie.data.BestForYou
import io.github.pedrubik2000.kumapie.data.Found
import io.github.pedrubik2000.kumapie.data.Mine
import io.github.pedrubik2000.kumapie.data.Settings
import io.github.pedrubik2000.kumapie.i18n.tr
import io.github.pedrubik2000.kumapie.ui.DUEL_SIZE
import io.github.pedrubik2000.kumapie.ui.DiscoverMode
import io.github.pedrubik2000.kumapie.ui.Knockout
import io.github.pedrubik2000.kumapie.ui.PickState
import io.github.pedrubik2000.kumapie.ui.PickStore
import io.github.pedrubik2000.kumapie.ui.bestItems
import io.github.pedrubik2000.kumapie.ui.block
import io.github.pedrubik2000.kumapie.ui.candidates
import io.github.pedrubik2000.kumapie.ui.factLine
import io.github.pedrubik2000.kumapie.ui.pickFrom
import io.github.pedrubik2000.kumapie.ui.planningOrder
import io.github.pedrubik2000.kumapie.ui.scaleTo10
import io.github.pedrubik2000.kumapie.ui.shown
import io.github.pedrubik2000.kumapie.ui.whyLines
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext

@Composable
fun Chip(label: String, on: Boolean, onClick: () -> Unit) =
    Line(label.uppercase(), Look.caps(11.sp, if (on) Color.Black else Look.ink, true), Modifier.clicks(onClick).background(if (on) Look.accent else block(10)).padding(horizontal = 12.dp, vertical = 7.dp))

@Composable
fun DiscoverScreen(api: Discovery, settings: Settings, mines: List<Mine>, openFound: (Found) -> Unit) {
    var mode by remember { mutableStateOf(if (settings.anilistToken.isNotEmpty()) DiscoverMode.PICK else DiscoverMode.BROWSE) }
    val pick = remember { PickState(PickStore(settings.prefs)).also { it.ready = true } }
    Column(Modifier.fillMaxSize().padding(start = 48.dp, end = 48.dp, top = 36.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Caps(tr("Discover"), color = Look.ink, size = 20.sp)
            Spacer(Modifier.width(28.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(3.dp)) { DiscoverMode.entries.forEach { Chip(it.label(), it == mode) { mode = it } } }
        }
        Box(Modifier.fillMaxSize().padding(top = 24.dp)) {
            when {
                mode == DiscoverMode.BROWSE -> DiscoverBrowse(settings, openFound)
                settings.anilistToken.isEmpty() -> Empty(tr("Log in with AniList to see your lists here")) { mode = DiscoverMode.BROWSE }
                mines.isEmpty() -> Caps(tr("Loading…"))
                else -> DiscoverPicks(api, settings, mines, pick, mode == DiscoverMode.DUEL, openFound) { mode = DiscoverMode.BROWSE }
            }
        }
    }
}

@Composable
private fun Empty(text: String, onBrowse: () -> Unit) = Column(Modifier.fillMaxWidth().padding(top = 60.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(16.dp)) {
    Line(text, Look.body.copy(fontSize = 18.sp), maxLines = 3)
    Button(tr("Open Browse"), primary = true, onClick = onBrowse)
}

@Composable
private fun Keys(on: (Key) -> Boolean) {
    val current by rememberUpdatedState(on)
    DisposableEffect(Unit) { keys = { it.type == KeyEventType.KeyDown && current(it.key) }; onDispose { keys = null } }
}

private fun facts(m: Mine) = factLine(m.year.takeIf { it > 0 }?.toString(), m.episodes?.let { tr("%d ep", it) }, m.average.takeIf { it > 0 }?.let { tr("AniList %d", it) })

@Composable
private fun DiscoverPicks(api: Discovery, settings: Settings, mines: List<Mine>, pick: PickState, duel: Boolean, openFound: (Found) -> Unit, onBrowse: () -> Unit) {
    val ranked by produceState(emptyList<Mine>(), mines) { value = withContext(Dispatchers.Default) { planningOrder(mines) } }
    val field = remember(ranked, pick.hidden) { candidates(ranked, pick.hidden) }
    val items = remember(mines) { bestItems(mines) }
    LaunchedEffect(pick.undo) {
        val u = pick.undo ?: return@LaunchedEffect
        delay((u.until - pick.clock()).coerceAtLeast(0))
        if (pick.undo === u) pick.undo = null
    }
    val open = { m: Mine -> m.found()?.let(openFound); Unit }
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState())) {
        if (field.size < if (duel) 2 else 1) Empty(if (duel) tr("Not enough titles on your Planning list to choose between. Add more on AniList, or open Browse.") else tr("Nothing left to pick right now."), onBrowse)
        else if (duel) Duel(api, settings, field, mines, pick, open)
        else {
            val m = pickFrom(field, pick.chosen).current!!
            LaunchedEffect(m.anilistId) { pick.chosen = m.anilistId }
            val why by produceState(emptyList<String>(), m.anilistId) { value = withContext(Dispatchers.Default) { whyLines(m, BestForYou.why(items, m.anilistId), scaleTo10(settings.anilistFormat)) } }
            Keys { k -> when (k) { Key.Enter -> open(m); Key.DirectionRight -> pick.skip(m.anilistId); else -> return@Keys false }; true }
            Box {
                Hero(api, m, why, tr("Pick for me") + " · " + tr("From your Planning list")) {
                    Button(tr("Watch"), primary = true) { open(m) }
                    Button(tr("Another"), icon = "↻") { pick.skip(m.anilistId) }
                    Button(tr("Not for me"), icon = "✕") { pick.notForMe(m.anilistId, m.shown()) }
                }
            }
        }
        pick.liveUndo()?.let { u ->
            Row(Modifier.padding(top = 24.dp), horizontalArrangement = Arrangement.spacedBy(16.dp), verticalAlignment = Alignment.CenterVertically) {
                Line(if (u.skip) tr("Skipped") else tr("Not for me"), Look.body.copy(color = Look.muted))
                Button(tr("Undo"), icon = "↶") { pick.undoLast() }
            }
        }
    }
}

@Composable
private fun Hero(api: Discovery, m: Mine, why: List<String>, label: String, buttons: @Composable () -> Unit) {
    val description by produceState("", m.anilistId) {
        value = withContext(Dispatchers.IO) { runCatching { api.discoverMeta("anime", "kitsu:" + m.kitsuId).optString("description") }.getOrDefault("") }.replace(Regex("""\s+"""), " ")
    }
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(40.dp)) {
        UrlImage(m.banner.ifEmpty { m.cover }, Modifier.weight(0.6f).aspectRatio(16f / 9f))
        Column(Modifier.weight(0.4f), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Caps(label)
            Line(m.shown(), Look.mincho(40.sp), Modifier.padding(top = 8.dp), maxLines = 3)
            m.romaji.takeIf { it.isNotEmpty() && it != m.shown() }?.let { Line(it, Look.mono) }
            Line(facts(m), Look.mono.copy(color = Look.ink), Modifier.padding(top = 6.dp))
            Line(m.genres.take(3).joinToString(", "), Look.mono.copy(color = Look.ink))
            why.forEach { Line(it, Look.body.copy(color = Look.accent), Modifier.padding(top = 4.dp), maxLines = 2) }
            if (description.isNotEmpty()) Line(description, Look.body.copy(color = Look.muted, lineHeight = 21.sp), Modifier.padding(top = 10.dp), maxLines = 5)
            Row(Modifier.padding(top = 18.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) { buttons() }
        }
    }
}

@Composable
private fun Duel(api: Discovery, settings: Settings, field: List<Mine>, all: List<Mine>, pick: PickState, open: (Mine) -> Unit) {
    val ids = remember(field) { field.take(DUEL_SIZE).map { it.anilistId } }
    val allIds = remember(all) { all.map { it.anilistId }.toSet() }
    val byId = remember(all) { all.associateBy { it.anilistId } }
    val saved = pick.duel?.takeIf { it.usableWith(allIds) }
    var game by remember(if (saved != null) null else ids) { mutableStateOf(saved ?: Knockout(ids)) }
    val winner = game.winner?.let { byId[it] }
    val pair = game.pair?.let { (a, b) -> byId[a]?.let { x -> byId[b]?.let { y -> x to y } } }
    if (winner != null) Hero(api, winner, emptyList(), tr("Last one standing")) {
        Button(tr("Watch"), primary = true) { open(winner) }
        Button(tr("Again")) { pick.duel = null; game = Knockout(ids) }
    } else if (pair != null) {
        val choose = { first: Boolean -> game = game.choose(first).also { pick.duel = it } }
        Keys { k -> when (k) { Key.DirectionLeft -> choose(true); Key.DirectionRight -> choose(false); else -> return@Keys false }; true }
            Box {
            Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(20.dp)) {
                Caps(tr("This or that") + " · " + tr("Round %1\$d of %2\$d", game.round, game.rounds))
                Row(horizontalArrangement = Arrangement.spacedBy(32.dp), verticalAlignment = Alignment.Top) {
                    DuelCard(pair.first) { choose(true) }
                    Line(tr("or"), Look.mono.copy(fontSize = 14.sp), Modifier.padding(top = 300.dp))
                    DuelCard(pair.second) { choose(false) }
                }
                Line(tr("Click the one you'd rather watch. The winner goes on to the next round."), Look.body.copy(color = Look.muted))
                Line(tr("Neither"), Look.body.copy(color = Look.muted), Modifier.clicks { pick.skip(pair.first.anilistId); pick.skip(pair.second.anilistId) })
            }
        }
    }
}

@Composable
private fun DuelCard(m: Mine, onClick: () -> Unit) = Column(Modifier.width(400.dp).clicks(onClick), verticalArrangement = Arrangement.spacedBy(4.dp)) {
    UrlImage(m.cover, Modifier.fillMaxWidth().aspectRatio(2f / 3f))
    Line(m.shown(), Look.mincho(22.sp), Modifier.padding(top = 8.dp), maxLines = 2)
    Line(facts(m), Look.mono)
    Line(m.genres.take(3).joinToString(", "), Look.mono.copy(color = Look.ink))
}
