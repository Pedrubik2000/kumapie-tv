package io.github.pedrubik2000.kumapie.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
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
import io.github.pedrubik2000.kumapie.lang.TitleDifficulty
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

@Composable
internal fun DuelContent(env: DiscoverEnv, field: List<Mine>?, ranked: Ranked?, state: PickState) {
    val loggedIn = env.settings.anilistToken.isNotEmpty()
    val playable = loggedIn && field != null && field.size >= 2
    LinkWhen(env.link, !loggedIn || playable)
    AskTitles(env.levels, null, field.orEmpty().map { it.kitsuId })
    when {
        !loggedIn -> LoginPrompt(env)
        field == null || ranked == null -> Text(tr("Loading…"), color = Colors.dim, modifier = Modifier.padding(start = CONTENT_START, top = 100.dp))
        !playable -> Text(tr("Not enough titles on your Planning list to choose between. Add more on AniList, or open Browse."), color = Colors.dim, modifier = Modifier.padding(start = CONTENT_START, top = 100.dp))
        else -> Bracket(env, field.take(DUEL_SIZE), ranked, state)
    }
}

@Composable
private fun Bracket(env: DiscoverEnv, field: List<Mine>, ranked: Ranked, state: PickState) {
    val fieldIds = remember(field) { field.map { it.anilistId } }
    val rankedIds = remember(ranked) { ranked.list.map { it.anilistId }.toSet() }
    val saved = state.duel?.takeIf { it.usableWith(rankedIds) }
    LaunchedEffect(saved == null) { if (saved == null) state.duel = null }
    var game by remember(if (saved != null) null else fieldIds) { mutableStateOf(saved ?: Knockout(fieldIds)) }
    val byId = remember(ranked) { ranked.list.associateBy { it.anilistId } }
    val reasons by produceState(emptyMap<Int, String>(), game.entrants, ranked) {
        val tenth = scaleTo10(env.settings.anilistFormat)
        value = withContext(Dispatchers.Default) {
            game.entrants.mapNotNull { byId[it] }.mapNotNull { m -> whyLines(m, BestForYou.why(ranked.items, m.anilistId), tenth).firstOrNull()?.let { m.anilistId to it } }.toMap()
        }
    }
    val scope = rememberCoroutineScope()
    val pair = game.pair
    val winner = game.winner?.let { byId[it] }
    Box(Modifier.fillMaxSize().onBackKey { runCatching { env.entry.requestFocus() } }) {
        Column(Modifier.padding(start = CONTENT_START, top = 72.dp, end = 28.dp)) {
            if (pair != null) Duel(env, game, pair, byId, reasons) { first ->
                val next = game.choose(first)
                game = next
                state.duel = next
                if (next.winner != null) scope.launch { env.link.to.focusSoon() }
            }
            if (winner != null) Winner(env, winner, onAgain = {
                state.duel = null
                game = Knockout(fieldIds)
                scope.launch { env.link.to.focusSoon() }
            })
            Strip(game)
        }
    }
}

private val DUEL_ORIGIN = TransformOrigin(0.5f, 0f)
private val DUEL_WIDTH = 190.dp

@Composable
private fun Duel(env: DiscoverEnv, game: Knockout, pair: Pair<Int, Int>, byId: Map<Int, Mine>, reasons: Map<Int, String>, onChoose: (Boolean) -> Unit) {
    val dim = remember { RowDim() }
    val round = tr("Round %1\$d of %2\$d", game.round, game.rounds)
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        Caps(tr("This or that"), color = Colors.dim, fontSize = 14.sp, mono = true)
        Text("·", color = Colors.dim, fontSize = 14.sp, modifier = Modifier.clearAndSetSemantics {})
        Caps(tr("Keep one"), color = Colors.dim, fontSize = 14.sp, mono = true)
        Text(round, color = Arcade.accent, fontFamily = LookFonts.mono, fontWeight = FontWeight.Bold, fontSize = 14.sp, modifier = Modifier.padding(start = 14.dp))
    }
    Row(Modifier.padding(top = 16.dp).fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(48.dp)) {
        listOf(pair.first, pair.second).forEachIndexed { i, id ->
            val m = byId[id] ?: return@forEachIndexed
            DuelCard(m, dim, env.levels?.of(m.kitsuId), reasons[id],
                if (i == 0) Modifier.focusRequester(env.link.to).focusProperties { left = env.entry; up = MissingKeyLine.up(env.link.to) } else Modifier) { onChoose(i == 0) }
            if (i == 0) Text(tr("OR"), color = Colors.text, fontFamily = LookFonts.mono, fontWeight = FontWeight.Bold, fontSize = 18.sp)
        }
    }
}

@Composable
private fun DuelCard(m: Mine, dim: RowDim, level: TitleDifficulty?, reason: String?, modifier: Modifier, onClick: () -> Unit) {
    val lift = remember(dim) { FocusLift(dim, 1.05f, DUEL_ORIGIN) }
    DisposableEffect(lift) { onDispose { lift.release() } }
    val on by lift.onState()
    Column(Modifier.width(DUEL_WIDTH).then(lift.lift())) {
        Card(scale = noGrow(), onClick = onClick, shape = arcadeCardShape(PosterSlab), border = CardDefaults.border(), colors = arcadeCardColors(),
            modifier = modifier.hint(HintKind.DUEL).then(lift.track()).fillMaxWidth().aspectRatio(2f / 3f).semantics { contentDescription = m.shown() }) {
            Box(Modifier.fillMaxSize()) {
                Cover(m.cover, "", Modifier.fillMaxSize(), showTitle = false, description = null)
                level?.let { DifficultyTag(it, Modifier.align(Alignment.TopStart).padding(6.dp)) }
            }
        }
        FitTitle(m.shown(), 22, 2, Modifier.padding(top = 12.dp).background(if (on) Arcade.accent else Color.Transparent).padding(horizontal = 6.dp, vertical = 2.dp),
            color = if (on) Color.Black else Colors.text, look = true)
        Text(duelFacts(m), color = Colors.dim, fontFamily = LookFonts.mono, fontSize = 12.sp, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(start = 6.dp))
        reason?.let { Text("✓  $it", color = Colors.dim, fontSize = 13.sp, maxLines = 2, overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(start = 6.dp, top = 4.dp)) }
    }
}

@Composable
private fun Winner(env: DiscoverEnv, m: Mine, onAgain: () -> Unit) {
    val found = remember(m) { m.found() }
    LaunchedEffect(Unit) {
        if (env.hold.take(DiscoverMode.DUEL) == "open") env.link.to.focusSoon()
        env.hold.restoring = false
    }
    Caps(tr("Last one standing"), color = Arcade.accent, fontSize = 14.sp, mono = true)
    Row(Modifier.padding(top = 12.dp), horizontalArrangement = Arrangement.spacedBy(20.dp)) {
        Box(Modifier.width(140.dp).height(210.dp)) {
            Cover(m.cover, m.shown(), Modifier.fillMaxSize(), fontSize = 13.sp, description = null)
            env.levels?.of(m.kitsuId)?.let { DifficultyTag(it, Modifier.align(Alignment.TopStart).padding(6.dp)) }
        }
        Column {
            Text(m.shown(), color = Colors.text, fontSize = 40.sp, lineHeight = 46.sp, fontFamily = lookFace(m.shown()), fontWeight = FontWeight.Bold, maxLines = 2, style = BALANCED, overflow = TextOverflow.Ellipsis)
            Text(pickFacts(m), color = Colors.dim, fontFamily = LookFonts.mono, fontSize = 15.sp, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(top = 6.dp))
            Row(Modifier.padding(top = 18.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                Button(onClick = { env.open(found, "open") },
                    modifier = Modifier.hint(HintKind.CHOOSE).focusRequester(env.link.to).focusProperties { left = env.entry; up = MissingKeyLine.up(env.link.to) }) {
                    Caps("▶ " + tr("Watch"))
                }
                Button(onClick = onAgain, modifier = Modifier.hint(HintKind.CHOOSE)) { Caps(tr("Again")) }
            }
        }
    }
}

@Composable
private fun Strip(game: Knockout) {
    Column(Modifier.padding(top = 24.dp)) {
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(tr("%1\$d titles · %2\$d left", game.entrants.size, game.left), color = Colors.dim, fontFamily = LookFonts.mono, fontSize = 13.sp)
            Text("· " + tr("last one standing is your pick"), color = Colors.dim, fontFamily = LookFonts.mono, fontSize = 13.sp)
        }
        ProgressBar(game.dropped.size.toFloat() / (game.entrants.size - 1).coerceAtLeast(1), Modifier.fillMaxWidth().padding(top = 8.dp))
    }
}
