package io.github.pedrubik2000.kumapie.mobile.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil3.compose.AsyncImage
import io.github.pedrubik2000.kumapie.data.Found
import io.github.pedrubik2000.kumapie.data.Mine
import io.github.pedrubik2000.kumapie.i18n.tr
import io.github.pedrubik2000.kumapie.lang.TitleDifficulty
import io.github.pedrubik2000.kumapie.ui.Colors
import io.github.pedrubik2000.kumapie.ui.DUEL_SIZE
import io.github.pedrubik2000.kumapie.ui.Knockout
import io.github.pedrubik2000.kumapie.ui.LookFonts
import io.github.pedrubik2000.kumapie.ui.PickState
import io.github.pedrubik2000.kumapie.ui.block
import io.github.pedrubik2000.kumapie.ui.found
import io.github.pedrubik2000.kumapie.ui.shown

@Composable
internal fun DuelPhone(pick: PickState, field: List<Mine>, all: List<Mine>, levelOf: (String) -> TitleDifficulty?, describe: suspend (Mine) -> String, onOpen: (Found) -> Unit, onBrowse: () -> Unit) {
    val columns = Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(horizontal = if (wide()) 24.dp else 18.dp, vertical = 12.dp)
    if (field.size < 2) return Column(columns) {
        NothingToPick(tr("Not enough titles on your Planning list to choose between. Add more on AniList, or open Browse."), "", onBrowse)
        NotForMeList(pick, Modifier.padding(top = 12.dp))
    }
    val ids = remember(field) { field.take(DUEL_SIZE).map { it.anilistId } }
    val allIds = remember(all) { all.map { it.anilistId }.toSet() }
    val byId = remember(all) { all.associateBy { it.anilistId } }
    val saved = pick.duel?.takeIf { it.usableWith(allIds) }
    LaunchedEffect(saved == null) { if (saved == null) pick.duel = null }
    var game by remember(if (saved != null) null else ids) { mutableStateOf(saved ?: Knockout(ids)) }
    val pair = game.pair
    val winner = game.winner?.let { byId[it] }
    Column(columns) {
        if (winner != null) {
            CapsLabel(tr("Last one standing"), Modifier.padding(bottom = 6.dp))
            TitleBlock(winner, levelOf(winner.kitsuId), describe, wide()) {
                Pill(tr("Watch"), { onOpen(winner.found()) }, primary = true, icon = Icons.Default.PlayArrow, modifier = Modifier.fillMaxWidth())
                LookButton({ pick.duel = null; game = Knockout(ids) }, Modifier.fillMaxWidth()) { CapsText(tr("Again")) }
            }
        } else if (pair != null) {
            CapsLabel(tr("This or that") + " · " + tr("Round %1\$d of %2\$d", game.round, game.rounds), Modifier.padding(bottom = 10.dp), Colors.dim)
            val choose = { first: Boolean -> game = game.choose(first).also { pick.duel = it } }
            val a = byId[pair.first]
            val b = byId[pair.second]
            if (a != null && b != null) {
                if (upright()) DuelUpright(game, a, b, game.waiting.mapNotNull { byId[it] }, levelOf, describe, choose)
                else if (wide()) Row(horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
                    DuelCard(a, levelOf(a.kitsuId), describe, true, Modifier.weight(1f)) { choose(true) }
                    Text(tr("or"), color = Colors.dim, fontFamily = LookFonts.mono, fontSize = 12.sp)
                    DuelCard(b, levelOf(b.kitsuId), describe, true, Modifier.weight(1f)) { choose(false) }
                } else Column(verticalArrangement = Arrangement.spacedBy(8.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                    DuelCard(a, levelOf(a.kitsuId), describe, false, Modifier.fillMaxWidth()) { choose(true) }
                    Text(tr("or"), color = Colors.dim, fontFamily = LookFonts.mono, fontSize = 12.sp)
                    DuelCard(b, levelOf(b.kitsuId), describe, false, Modifier.fillMaxWidth()) { choose(false) }
                }
            }
            Text(tr("Tap the one you'd rather watch. The winner goes on to the next round."), color = Colors.dim, fontSize = 13.sp, textAlign = TextAlign.Start, modifier = Modifier.padding(top = 12.dp))
        }
        NotForMeList(pick, Modifier.padding(top = 12.dp))
    }
}

@Composable
private fun DuelCard(m: Mine, level: TitleDifficulty?, describe: suspend (Mine) -> String, wide: Boolean, modifier: Modifier, onClick: () -> Unit) {
    val description by produceState("", m.anilistId, wide) { value = if (wide) describe(m).replace(Regex("""\s+"""), " ") else "" }
    Row(modifier.background(block(6)).clickable(onClick = onClick).padding(10.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        Box(Modifier.width(if (wide) 150.dp else 96.dp).aspectRatio(2f / 3f).background(block(6))) {
            AsyncImage(m.cover, m.shown(), contentScale = ContentScale.Crop, modifier = Modifier.matchParentSize())
            DifficultyBadge(level)
        }
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
            Name(m, if (wide) 22 else 18)
            Text(pickFacts(m), color = Colors.text, fontFamily = LookFonts.mono, fontSize = 12.sp, maxLines = 2, overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(top = 4.dp))
            Text(m.genres.take(3).joinToString(", "), color = Colors.text, fontFamily = LookFonts.mono, fontSize = 12.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
            DifficultyText(level)
            if (description.isNotEmpty()) Text(description, color = Colors.dim, fontSize = 13.sp, maxLines = 4, overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(top = 6.dp))
        }
    }
}
