package io.github.pedrubik2000.kumapie.ui

import io.github.pedrubik2000.kumapie.i18n.tr
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.focusable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.tv.material3.Text
import io.github.pedrubik2000.kumapie.data.Api
import io.github.pedrubik2000.kumapie.data.Discovery
import io.github.pedrubik2000.kumapie.data.Stats
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.format.TextStyle
import java.util.Locale

/**
 * Watch time and what was done: today / 7 days / total / streak, a year heatmap, the last 30 days as bars,
 * scenes, lookups and words marked known. Each section can be focused, so ↑↓ scroll through them.
 * A study day starts at 4 am (as in Anki). [load]: the PC's (`api.stats()`), or without a PC this TV's own
 * ([io.github.pedrubik2000.kumapie.lang.Progress.stats], as the phone's).
 */
@Composable
internal fun StatsScreen(load: suspend () -> Stats, onSettings: () -> Unit, api: Discovery, nav: RailNav) {
    var stats by remember { mutableStateOf<Stats?>(null) }
    var error by remember { mutableStateOf<String?>(null) }
    var attempt by remember { mutableIntStateOf(0) }
    LaunchedEffect(attempt) {
        error = null
        runCatching { load() }.onSuccess { stats = it }.onFailure { error = it.message ?: it.toString() }
    }
    val first = remember { FocusRequester() }
    TvPage(api, RailAt.STATS, nav, stats?.let { tr("%s this week", hoursMinutes(it.week)) }, toContent = first.takeIf { stats != null }) {
        when {
            error != null -> ErrorBox(error!!, onRetry = { attempt++ }, onSettings = onSettings)
            stats == null -> Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) { Text(tr("Loading…"), color = Colors.dim) }
            else -> StatsScroll { StatsContent(stats!!, first) }
        }
    }
}

@Composable
internal fun StatsContent(s: Stats, first: FocusRequester) {
    val today = io.github.pedrubik2000.kumapie.lang.Progress.today() // the study day, as the server counts it
    val context = androidx.compose.ui.platform.LocalContext.current
    var visits by androidx.compose.runtime.remember { androidx.compose.runtime.mutableIntStateOf(0) }
    androidx.lifecycle.compose.LifecycleEventEffect(androidx.lifecycle.Lifecycle.Event.ON_RESUME) { visits++ }
    val mine by androidx.compose.runtime.produceState(emptyList<io.github.pedrubik2000.kumapie.lang.LoggedWord>(), visits) {
        value = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) { io.github.pedrubik2000.kumapie.lang.WordLog.of(context).words() }
    }
    Column(Modifier.fillMaxSize()) {
    Row(Modifier.padding(top = 8.dp, bottom = 20.dp), horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                    Tile(tr("Today"), hoursMinutes(s.today), Modifier.focusRequester(first))
                    Tile(tr("Last 7 days"), hoursMinutes(s.week))
                    Tile(tr("Total"), if (s.total < 36000) hoursMinutes(s.total) else "${"%.1f".format(s.total / 3600)} h")
                    Tile(tr("Streak"), if (s.streak == 1) tr("1 day") else tr("%d days", s.streak))
                    Tile(tr("My words"), "${mine.size}")
    }
    val list = androidx.compose.foundation.lazy.rememberLazyListState()
    ReportsScroll(false, list.canScrollForward)
    LazyColumn(Modifier.weight(1f), state = list, contentPadding = PaddingValues(end = 48.dp, bottom = 32.dp),
        verticalArrangement = Arrangement.spacedBy(20.dp)) {
        item {
            Section {
                SectionCaps(tr("The last year"))
                Heatmap(s.days, today, Modifier.padding(top = 10.dp))
                Text(tr("A square is a day: the more minutes, the brighter. Weeks start on Monday."), fontSize = 13.sp, fontFamily = LookFonts.mono,
                    color = Colors.dim, modifier = Modifier.padding(top = 6.dp))
            }
        }
        item {
            Section {
                SectionCaps(tr("The last 30 days"))
                Bars(s.days, today, Modifier.padding(top = 10.dp))
            }
        }
        item { MyWordsSection(mine) { replayLine(context, it) } }
        linesAndWords(s)
    }
    }
    LaunchedEffect(Unit) { runCatching { first.requestFocus() } }
}

@Composable
private fun Section(modifier: Modifier = Modifier, scroll: Boolean = true, content: @Composable () -> Unit) =
    Column(modifier.fillMaxWidth().let { if (scroll) it.focusable() else it }) { content() }

@Composable
private fun Tile(label: String, value: String, modifier: Modifier = Modifier) {
    val raw = remember { mutableStateOf(false) }
    val focused by remember { derivedStateOf { raw.value } }
    Column(modifier.onFocusChanged { raw.value = it.isFocused }.focusable().background(if (focused) Arcade.accent else block(6))
        .padding(horizontal = 22.dp, vertical = 12.dp)) {
        Text(value, fontSize = 22.sp, color = if (focused) Color.Black else Colors.text, fontFamily = LookFonts.mono, fontWeight = FontWeight.Bold, maxLines = 1, softWrap = false)
        Caps(label, color = if (focused) Color.Black else Colors.dim, fontSize = 13.sp, mono = true)
    }
}

@Composable
internal fun SectionCaps(text: String) = Caps(text, color = Colors.dim, fontSize = 20.sp, mono = true)

/** 53 weeks × 7 days, Monday on top, today in the last column. */
@Composable
private fun Heatmap(days: Map<String, Double>, today: LocalDate, modifier: Modifier = Modifier) {
    val start = today.minusWeeks(52).with(DayOfWeek.MONDAY)
    val months = remember(start) {
        (0..52).mapNotNull { w ->
            val d = start.plusWeeks(w.toLong())
            if (d.dayOfMonth <= 7) w to d.month.getDisplayName(TextStyle.SHORT, menuLocale()) else null
        }
    }
    val cell = 12.dp
    val gap = 3.dp
    Column(modifier) {
        Box(Modifier.width((cell + gap) * 53).height(18.dp)) {
            months.forEach { (w, name) ->
                Text(name, fontSize = 11.sp, color = Colors.dim, fontFamily = LookFonts.mono, modifier = Modifier.padding(start = (cell + gap) * w))
            }
        }
        Canvas(Modifier.width((cell + gap) * 53).height((cell + gap) * 7)) {
            val c = cell.toPx()
            val g = gap.toPx()
            for (w in 0..52) for (d in 0..6) {
                val day = start.plusDays((w * 7 + d).toLong())
                if (day.isAfter(today)) continue
                val secs = days[day.toString()] ?: 0.0
                drawRect(if (secs < 60) block(6) else heat(secs), Offset(w * (c + g), d * (c + g)), Size(c, c))
            }
        }
    }
}

internal fun barShares(minutes: List<Double>): List<Double> {
    val max = minutes.maxOrNull() ?: 0.0
    return minutes.map { if (max < 1.0 || it < 1.0) 0.0 else it / max }
}

/** Minutes per day for the last 30 days, with the longest day's minutes on top. */
@Composable
private fun Bars(days: Map<String, Double>, today: LocalDate, modifier: Modifier = Modifier) {
    val values = (29 downTo 0).map { (days[today.minusDays(it.toLong()).toString()] ?: 0.0) / 60 }
    val shares = barShares(values)
    val max = values.maxOrNull() ?: 0.0
    Column(modifier) {
        Text(tr("most: %s", hoursMinutes(max * 60)), fontSize = 12.sp, color = Colors.dim, fontFamily = LookFonts.mono)
        Canvas(Modifier.width(840.dp).height(120.dp)) {
            val w = size.width / 30
            shares.forEachIndexed { i, share ->
                val h = (share * size.height).toFloat()
                drawRect(if (i == 29) Colors.text else Colors.accent,
                    Offset(i * w + w * 0.15f, size.height - h), Size(w * 0.7f, h.coerceAtLeast(if (share > 0) 2f else 0f)))
            }
        }
        Row(Modifier.width(840.dp)) {
            Text(today.minusDays(29).let { "${it.dayOfMonth} ${it.month.getDisplayName(TextStyle.SHORT, menuLocale())}" },
                fontSize = 12.sp, color = Colors.dim, fontFamily = LookFonts.mono)
            Box(Modifier.weight(1f))
            Text(tr("Today").lowercase(), fontSize = 12.sp, color = Colors.text, fontFamily = LookFonts.mono)
        }
    }
}

internal fun hoursMinutes(seconds: Double): String = io.github.pedrubik2000.kumapie.data.hoursMinutes(seconds) // shared with the phone

private fun menuLocale(): Locale = io.github.pedrubik2000.kumapie.i18n.Tr.locale

private fun androidx.compose.foundation.lazy.LazyListScope.linesAndWords(s: Stats) {
        item {
            Section(scroll = false) {
                SectionCaps(tr("Lines and words"))
                Row(Modifier.padding(top = 12.dp), horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                    if (s.scenesTotal > 0) Tile(tr("Lines heard"), tr("%1\$d of %2\$d", s.scenesSeen, s.scenesTotal))
                    Tile(tr("Words looked up"), "${s.wordsLookedUp} (${s.lookups}×)")
                    Tile(tr("Marked known"), "${s.markedKnown}")
                }
                if (s.shows.isNotEmpty()) {
                    Column(Modifier.padding(top = 16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        s.shows.forEach { sh ->
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Text(sh.title, color = Colors.text, fontSize = 16.sp, fontFamily = lookFace(sh.title), modifier = Modifier.width(360.dp))
                                ProgressBar(if (sh.scenes > 0) sh.seen.toFloat() / sh.scenes else 0f, Modifier.width(300.dp))
                                Text("  " + tr("%1\$d / %2\$d lines", sh.seen, sh.scenes), color = Colors.dim, fontSize = 14.sp, fontFamily = LookFonts.mono)
                            }
                        }
                    }
                }
            }
        }
        if (s.topLookups.isNotEmpty()) {
            item {
                Section {
                    SectionCaps(tr("Looked up most"))
                    Column(Modifier.padding(top = 10.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        s.topLookups.forEach { t ->
                            Row {
                                Text("${t.times}×", color = Colors.dim, fontSize = 16.sp, fontFamily = LookFonts.mono, fontWeight = FontWeight.Bold, modifier = Modifier.width(56.dp))
                                // The word, then its meaning: the meaning alone ("Este, esta.") hid which word it was.
                                Text(t.word, color = Colors.text, fontSize = 16.sp, fontFamily = lookFace(t.word), modifier = Modifier.width(200.dp), maxLines = 1,
                                    overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis)
                                if (t.meaning.isNotBlank()) Text(t.meaning, color = Colors.dim, fontSize = 16.sp, fontFamily = lookFace(t.meaning), maxLines = 1,
                                    overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis)
                            }
                        }
                    }
                }
            }
        }
}
