package io.github.pedrubik2000.kumapie.ui

import io.github.pedrubik2000.kumapie.i18n.tr
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.tv.material3.Text
import io.github.pedrubik2000.kumapie.data.Api
import io.github.pedrubik2000.kumapie.data.Episode
import io.github.pedrubik2000.kumapie.data.Settings
import io.github.pedrubik2000.kumapie.data.Show
import io.github.pedrubik2000.kumapie.data.continueRow
import io.github.pedrubik2000.kumapie.data.nextUp
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.ui.focus.focusProperties
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import kotlinx.coroutines.launch

/**
 * A show's episodes. Focus starts on the next episode ([nextUp]). Holding OK on
 * an episode: mark it, or its whole season, watched or not watched (every device).
 */
@Composable
fun ShowScreen(api: Api, settings: Settings, initial: Show, onEpisode: (Show, Episode) -> Unit) {
    var show by remember { mutableStateOf(initial) }
    var menu by remember { mutableStateOf<Episode?>(null) }
    var marked by remember { mutableStateOf(0) }
    val scope = rememberCoroutineScope()
    LaunchedEffect(initial.id, marked) { // fresh progress after coming back from the player, or after a mark
        runCatching { api.shows() }.getOrNull()?.firstOrNull { it.id == initial.id }?.let { show = it }
    }
    val episodes = show.episodes.filter { it.scenes > 0 } // nothing to play scene by scene (a reel without speech)
    val start = episodes.indexOf(nextUp(episodes, continueRow(listOf(show)).firstOrNull()?.second?.id)).coerceAtLeast(0)
    val focus = remember { FocusRequester() }
    val list = rememberLazyListState()
    val seasons = remember(episodes) { episodes.mapNotNull { it.season }.distinct().sorted() }
    val firstOf = remember(episodes) { HashMap<Int, Int>().also { m -> episodes.forEachIndexed { i, e -> e.season?.let { m.putIfAbsent(it, i) } } } }
    val firsts = remember { HashMap<Int, FocusRequester>() }
    val tabs = remember { HashMap<Int, FocusRequester>() }
    var inSeason by remember { mutableStateOf<Int?>(null) }

    Box(Modifier.fillMaxSize()) {
        Column(Modifier.fillMaxSize().padding(start = 48.dp)) {
            LookCaption(show.title, right = factLine(tr("%d episodes", episodes.size), tr("%d watched", episodes.count { it.watched })))
            Text(tr("All episodes"), color = Colors.text, fontSize = 30.sp, fontWeight = FontWeight.Bold, fontFamily = LookFonts.ui, modifier = Modifier.padding(top = 6.dp))
            if (seasons.size > 1) SeasonTabs(seasons, inSeason ?: episodes.getOrNull(start)?.season, tabs) { s ->
                val at = firstOf[s] ?: 0
                scope.launch { list.scrollToItem(at); (if (at == start) focus else firsts.getOrPut(s) { FocusRequester() }).focusSoon() }
            }
            LazyColumn(state = list, modifier = Modifier.weight(1f), contentPadding = PaddingValues(end = 32.dp, top = 16.dp, bottom = HINT_ROOM + 16.dp)) {
                itemsIndexed(episodes, key = { _, e -> e.id }) { i, ep ->
                    val hold = rememberOpenOnRelease { menu = ep }
                    val s = ep.season
                    val entry = when {
                        i == start -> Modifier.focusRequester(focus)
                        s != null && i == firstOf[s] -> Modifier.focusRequester(firsts.getOrPut(s) { FocusRequester() })
                        else -> Modifier
                    }
                    val top = if (i == 0) Modifier.focusProperties { up = (inSeason ?: s)?.takeIf { seasons.size > 1 }?.let { tabs[it] } ?: FocusRequester.Default } else Modifier
                    EpisodeLine(i, ep, i == start, settings.blurUnwatched, top.then(entry).then(hold.key).hint(HintKind.EPISODE).onFocusChanged { if (it.isFocused) inSeason = ep.season },
                        hold::arm) { onEpisode(show, ep) }
                }
            }
        }
        HintBar()
    }
    LaunchedEffect(show.id, start) { // the episode must be laid out before it can take the focus
        if (episodes.isNotEmpty()) { list.scrollToItem(start); focus.focusSoon() }
    }
    menu?.let { ep ->
        val season = episodes.filter { it.season == ep.season }
        MarkMenu(ep, season.size, onClose = { menu = null }) { whole, watched ->
            menu = null
            scope.launch {
                runCatching { api.mark((if (whole) season else listOf(ep)).map { it.id }, watched) }
                marked++
            }
        }
    }
}

@Composable
private fun SeasonTabs(seasons: List<Int>, current: Int?, tabs: MutableMap<Int, FocusRequester>, onPick: (Int) -> Unit) =
    Row(Modifier.padding(top = 14.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        seasons.forEach { s ->
            var focused by remember { mutableStateOf(false) }
            val here = s == current
            Box(Modifier.focusRequester(tabs.getOrPut(s) { FocusRequester() }).onFocusChanged { focused = it.isFocused }
                .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null) { onPick(s) }
                .background(if (focused) Arcade.accent else Color.Transparent)
                .drawBehind { if (here) drawRect(if (focused) Color.Black else Arcade.accent, Offset(0f, size.height - 3.dp.toPx()), Size(size.width, 3.dp.toPx())) }
                .padding(horizontal = 12.dp, vertical = 8.dp)) {
                Caps(tr("Season %d", s), color = if (focused) Color.Black else if (here) Colors.text else Colors.dim, fontSize = 14.sp)
            }
        }
    }

/** Mark an episode, or every episode of its season ([count]), watched or not watched. Back closes it. */
@Composable
private fun MarkMenu(ep: Episode, count: Int, onClose: () -> Unit, onMark: (whole: Boolean, watched: Boolean) -> Unit) {
    val focus = remember { FocusRequester() }
    val season = ep.season?.let { tr("Season %d", it) } ?: tr("All episodes")
    Box(Modifier.fillMaxSize().background(Color(0x66000000)).swallowHeldOk().onBackKey(onBack = onClose), contentAlignment = Alignment.Center) {
        Column(Modifier.width(560.dp).dialogPanel().padding(32.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Title(ep.title, fontSize = 24.sp)
            Button(onClick = { onMark(false, !ep.watched) }, modifier = Modifier.fillMaxWidth().focusRequester(focus)) {
                Text((if (ep.watched) tr("Mark as not watched") else tr("Mark as watched")))
            }
            if (count > 1) {
                Button(onClick = { onMark(true, true) }, modifier = Modifier.fillMaxWidth()) {
                    Text(tr("%1\$s: mark all %2\$d as watched", season, count))
                }
                Button(onClick = { onMark(true, false) }, modifier = Modifier.fillMaxWidth()) {
                    Text(tr("%1\$s: mark all %2\$d as not watched", season, count))
                }
            }
        }
    }
    BackHandler(onBack = onClose)
    LaunchedEffect(Unit) { runCatching { focus.requestFocus() } }
}

@Composable
private fun EpisodeLine(at: Int, ep: Episode, next: Boolean, blur: Boolean, modifier: Modifier, onLongClick: () -> Unit, onClick: () -> Unit) {
    val meta = if (ep.easy > 0) tr("%1\$d min · %2\$d lines · %3\$d easy today", minutes(ep.duration), ep.scenes, ep.easy) else tr("%1\$d min · %2\$d lines", minutes(ep.duration), ep.scenes)
    val seen = if (ep.seen > 0) " · " + tr(" · %d seen", ep.seen).removePrefix(" · ") else ""
    val title = if (showsEpisodeTitle(blur, ep.watched) && ep.episodeTitle.isNotBlank()) "${ep.title} · ${ep.episodeTitle}" else ep.title
    val resume = ep.resume
    LookRow(at, title, meta + seen, if (ep.watched) "✓ " + tr("Watched") else if (next) tr("Next up") else null, modifier,
        progress = if (resume != null && ep.duration > 0) (resume / ep.duration).toFloat() else null, number = ep.number ?: (at + 1), onLongClick = onLongClick, onClick = onClick)
}

private fun minutes(seconds: Double) = (seconds / 60).toInt().coerceAtLeast(1)
