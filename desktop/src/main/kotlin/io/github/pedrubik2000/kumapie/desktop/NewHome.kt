package io.github.pedrubik2000.kumapie.desktop

import io.github.pedrubik2000.kumapie.i18n.tr
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.items
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.pedrubik2000.kumapie.data.AniListBrowse
import io.github.pedrubik2000.kumapie.data.Found
import io.github.pedrubik2000.kumapie.data.Mine
import io.github.pedrubik2000.kumapie.data.Settings
import io.github.pedrubik2000.kumapie.ui.factLine
import io.github.pedrubik2000.kumapie.ui.shown
import kotlinx.coroutines.CancellationException

internal val EASY_SHOWS = listOf(98444, 17549, 5680)

private object Picks {
    var easy by mutableStateOf<List<Mine>?>(null)
    var popular by mutableStateOf<List<Mine>?>(null)

    suspend fun load(settings: Settings) {
        suspend fun page(q: AniListBrowse.Query) = runCatching { AniListBrowse.page(q, 1, settings.anilistToken, settings.prefs).items.filter { it.kitsuId.isNotEmpty() } }
            .onFailure { if (it is CancellationException) throw it }.getOrDefault(emptyList())
        if (easy.isNullOrEmpty()) easy = page(AniListBrowse.Query(idIn = EASY_SHOWS)).sortedBy { EASY_SHOWS.indexOf(it.anilistId) }
        if (popular.isNullOrEmpty()) popular = page(AniListBrowse.Query())
    }
}

internal fun nextAired(m: Mine, nowSeconds: Long = System.currentTimeMillis() / 1000): Int? {
    val next = m.progress + 1
    return next.takeIf { m.format != "MOVIE" && next <= (m.episodes ?: Int.MAX_VALUE) && (m.nextEp <= 0 || next < m.nextEp || m.nextAt in 1..nowSeconds) }
}

@Composable
internal fun NewHome(settings: Settings, openFound: (Found) -> Unit, playFound: (Found, Int) -> Unit) {
    val easy = Picks.easy
    val popular = Picks.popular
    var hasKey by remember { mutableStateOf(settings.jimakuKey.isNotEmpty()) }
    var adding by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) { Picks.load(settings) }
    val hero = easy?.firstOrNull()
    Column {
        if (hero != null) MineHero(hero, tr("Easy to start · new to Japanese"), 1, openFound, playFound)
        if (!hasKey) Column(Modifier.padding(start = 48.dp, top = if (hero == null) 48.dp else 4.dp).widthIn(max = 720.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
                Line(tr("Words in the subtitles need a free Jimaku key."), Look.body.copy(color = Look.muted))
                if (!adding) Caps(tr("Add it"), Modifier.clicks { adding = true }, Look.ink, 13.sp)
            }
            if (adding) JimakuRows(settings, primary = false) { hasKey = true; adding = false }
        }
        when {
            !popular.isNullOrEmpty() -> {
                Row(Modifier.padding(start = 48.dp, top = 28.dp, bottom = 12.dp)) { Caps(tr("Popular now"), color = Look.ink, size = 13.sp) }
                DragRow {
                    items(popular.filter { it.anilistId != hero?.anilistId }, key = { it.anilistId }) { m ->
                        Tile(m.shown(), m.cover, factLine(m.year.takeIf { it > 0 }?.toString(), m.episodes?.let { "$it ep" }), Modifier.width(140.dp), caption = true) { m.found()?.let(openFound) }
                    }
                }
            }
            easy == null || popular == null -> Caps(tr("Loading…"), Modifier.padding(start = 48.dp, top = 28.dp))
            else -> Caps(tr("Can't reach AniList: find something in Discover"), Modifier.padding(start = 48.dp, top = 28.dp))
        }
    }
}

@Composable
internal fun MineHero(m: Mine, label: String, episode: Int, openFound: (Found) -> Unit, playFound: (Found, Int) -> Unit) = Box(Modifier.fillMaxWidth().height(470.dp)) {
    UrlImage(m.banner.ifEmpty { m.cover }, Modifier.align(Alignment.TopEnd).fillMaxWidth(0.78f).fillMaxSize().fadeLeftAndDown(), Alignment.TopCenter)
    Column(Modifier.align(Alignment.BottomStart).padding(start = 48.dp, bottom = 26.dp).widthIn(max = 720.dp)) {
        Caps(label, color = Look.accent)
        Line(m.shown(), Look.mincho(46.sp), Modifier.padding(top = 8.dp).clicks { m.found()?.let(openFound) }, maxLines = 2)
        if (m.romaji.isNotEmpty() && m.romaji != m.shown()) Line(m.romaji, Look.body.copy(fontSize = 20.sp), Modifier.padding(top = 4.dp))
        Line(factLine(m.year.takeIf { it > 0 }?.toString(), m.episodes?.let { tr("%d episodes", it) }, m.genres.take(2).joinToString(", ").ifEmpty { null }),
            Look.mono.copy(color = Look.ink), Modifier.padding(top = 10.dp))
        Row(Modifier.padding(top = 18.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Button(tr("Play episode %d", episode), primary = true, icon = "▶") { m.found()?.let { playFound(it, episode) } }
            Button(tr("About this show")) { m.found()?.let(openFound) }
        }
    }
}
