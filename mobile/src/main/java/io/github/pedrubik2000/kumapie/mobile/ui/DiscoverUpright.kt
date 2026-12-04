package io.github.pedrubik2000.kumapie.mobile.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import coil3.compose.AsyncImage
import io.github.pedrubik2000.kumapie.data.Found
import io.github.pedrubik2000.kumapie.data.Mine
import io.github.pedrubik2000.kumapie.i18n.tr
import io.github.pedrubik2000.kumapie.lang.TitleDifficulty
import io.github.pedrubik2000.kumapie.ui.Colors
import io.github.pedrubik2000.kumapie.ui.Knockout
import io.github.pedrubik2000.kumapie.ui.LookFonts
import io.github.pedrubik2000.kumapie.ui.PickState
import io.github.pedrubik2000.kumapie.ui.bandColour
import io.github.pedrubik2000.kumapie.ui.block
import io.github.pedrubik2000.kumapie.ui.factLine
import io.github.pedrubik2000.kumapie.ui.found
import io.github.pedrubik2000.kumapie.ui.shown

@Composable
internal fun upright(): Boolean = LocalConfiguration.current.let { wide() && it.screenHeightDp > it.screenWidthDp }

@Composable
private fun rememberDescription(m: Mine, describe: suspend (Mine) -> String): String {
    val description by produceState("", m.anilistId) { value = describe(m).replace(Regex("""\s+"""), " ") }
    return description
}

@Composable
private fun Poster(m: Mine, level: TitleDifficulty?, modifier: Modifier) =
    Box(modifier.aspectRatio(2f / 3f).background(block(6))) {
        AsyncImage(m.cover, m.shown(), contentScale = ContentScale.Crop, modifier = Modifier.matchParentSize())
        DifficultyBadge(level)
    }

@Composable
private fun Info(m: Mine, level: TitleDifficulty?, description: String, lines: Int) {
    Text(pickFacts(m), color = Colors.text, fontFamily = LookFonts.mono, fontSize = 13.sp, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(top = 8.dp))
    Text(m.genres.take(3).joinToString(", "), color = Colors.text, fontFamily = LookFonts.mono, fontSize = 13.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
    DifficultyText(level)
    if (description.isNotEmpty()) Text(description, color = Colors.dim, fontSize = 15.sp, maxLines = lines, overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(top = 10.dp))
}

@Composable
private fun BigButton(text: String, onClick: () -> Unit, modifier: Modifier, primary: Boolean = false) =
    Box(modifier.height(if (primary) 76.dp else 64.dp).background(if (primary) Colors.accent else block(14)).clickable(onClick = onClick), contentAlignment = Alignment.Center) {
        Text(text.uppercase(), color = if (primary) Color.Black else Colors.text, fontFamily = LookFonts.caps, fontWeight = FontWeight.Medium, fontSize = if (primary) 24.sp else 20.sp, letterSpacing = 0.08.em)
    }

@Composable
private fun Heading(text: String) = CapsLabel(text, Modifier.padding(top = 22.dp, bottom = 2.dp), Colors.dim)

@Composable
internal fun PickUpright(pick: PickState, m: Mine, next: List<Mine>, levelOf: (String) -> TitleDifficulty?, describe: suspend (Mine) -> String, whyOf: suspend (Mine) -> List<String>, onOpen: (Found) -> Unit) {
    val why by produceState(emptyList<String>(), m.anilistId, whyOf) { value = whyOf(m) }
    val level = levelOf(m.kitsuId)
    CapsLabel(tr("Pick for me") + " · " + tr("From your Planning list"), Modifier.padding(bottom = 6.dp), Colors.dim)
    Row(horizontalArrangement = Arrangement.spacedBy(18.dp)) {
        Poster(m, level, Modifier.width(236.dp))
        Column(Modifier.weight(1f)) {
            Name(m, 34)
            Info(m, level, rememberDescription(m, describe), 5)
        }
    }
    BigButton("▶ " + tr("Watch"), { onOpen(m.found()) }, Modifier.padding(top = 18.dp).fillMaxWidth(), primary = true)
    Row(Modifier.padding(top = 10.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        BigButton("✕ " + tr("Not for me"), { pick.notForMe(m.anilistId, m.shown()) }, Modifier.weight(1f))
        BigButton("↻ " + tr("Another"), { pick.skip(m.anilistId) }, Modifier.weight(1f))
    }
    if (why.isNotEmpty()) {
        Heading(tr("Why this one"))
        why.forEachIndexed { i, line ->
            Row(Modifier.padding(top = 6.dp).fillMaxWidth().background(block(6)).padding(horizontal = 14.dp, vertical = 12.dp), horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                Text("%02d".format(i + 1), color = Colors.accent, fontFamily = LookFonts.mono, fontWeight = FontWeight.Bold, fontSize = 15.sp)
                Text(line, color = Colors.text, fontSize = 15.sp, maxLines = 2, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
            }
        }
    }
    if (next.isNotEmpty()) {
        Heading(tr("Next picks"))
        next.forEach { n -> MineRow(n, levelOf(n.kitsuId)) { pick.chosen = n.anilistId } }
    }
}

@Composable
internal fun DuelUpright(game: Knockout, a: Mine, b: Mine, waiting: List<Mine>, levelOf: (String) -> TitleDifficulty?, describe: suspend (Mine) -> String, choose: (Boolean) -> Unit) {
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
        repeat(game.rounds) { i -> Box(Modifier.weight(1f).height(6.dp).background(if (i < game.round) Colors.accent else block(14))) }
    }
    Row(Modifier.padding(top = 14.dp), horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.CenterVertically) {
        DuelTall(a, levelOf(a.kitsuId), describe, Modifier.weight(1f)) { choose(true) }
        Text(tr("or"), color = Colors.dim, fontFamily = LookFonts.mono, fontSize = 12.sp)
        DuelTall(b, levelOf(b.kitsuId), describe, Modifier.weight(1f)) { choose(false) }
    }
    if (waiting.isNotEmpty()) {
        Heading(tr("Waiting for the winner"))
        waiting.forEach { n -> MineRow(n, levelOf(n.kitsuId), null) }
    }
}

/** A small row: poster, name, year · episodes, difficulty % ([onClick] null = not tappable). */
@Composable
private fun MineRow(n: Mine, l: TitleDifficulty?, onClick: (() -> Unit)?) =
    Row(Modifier.padding(top = 6.dp).fillMaxWidth().background(block(6)).let { if (onClick != null) it.clickable(onClick = onClick) else it }.padding(5.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(14.dp)) {
        AsyncImage(n.cover, n.shown(), contentScale = ContentScale.Crop, modifier = Modifier.width(44.dp).height(66.dp).background(block(6)))
        Column(Modifier.weight(1f)) {
            Text(n.shown(), color = Colors.text, fontFamily = jaFace(n.shown()), fontWeight = FontWeight.Bold, fontSize = 17.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(factLine(n.year.takeIf { it > 0 }?.toString(), n.episodes?.let { tr("%d ep", it) }), color = Colors.dim, fontFamily = LookFonts.mono, fontSize = 12.sp)
        }
        l?.let { Text("${it.percent}%", color = bandColour(it.band), fontFamily = LookFonts.mono, fontSize = 14.sp, modifier = Modifier.padding(end = 9.dp)) }
    }

@Composable
private fun DuelTall(m: Mine, level: TitleDifficulty?, describe: suspend (Mine) -> String, modifier: Modifier, onClick: () -> Unit) =
    Column(modifier.background(block(6)).clickable(onClick = onClick).padding(12.dp)) {
        Poster(m, level, Modifier.fillMaxWidth())
        Name(m, 24, Modifier.padding(top = 10.dp))
        Info(m, level, rememberDescription(m, describe), 4)
    }
