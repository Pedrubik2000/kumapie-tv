package io.github.pedrubik2000.kumapie.mobile.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import io.github.pedrubik2000.kumapie.ui.LookFonts
import io.github.pedrubik2000.kumapie.ui.block
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.pedrubik2000.kumapie.data.Stats
import io.github.pedrubik2000.kumapie.mobile.offline.Library
import io.github.pedrubik2000.kumapie.ui.Colors
import io.github.pedrubik2000.kumapie.i18n.tr
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.format.TextStyle
import java.util.Locale

/**
 * Watch time and what was done, from kumapie's progress in Anki (every device, plus the PC's history: TV): today / 7 days / total / streak, a year
 * heatmap, the last 30 days as bars, scenes, lookups, words marked known. A study day starts at 4 am.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun StatsScreen(library: Library) {
    var stats by remember { mutableStateOf<Stats?>(null) }
    var error by remember { mutableStateOf<String?>(null) }
    var attempt by remember { mutableIntStateOf(0) }
    LaunchedEffect(attempt) {
        error = null
        runCatching { library.stats() }
            .onSuccess { stats = it }.onFailure { error = it.message ?: it.toString() }
    }
    Scaffold(containerColor = Color.Black, topBar = { LookTopBar(tr("Stats")) }) { padding ->
        Box(Modifier.fillMaxSize().padding(padding)) {
            val s = stats
            when {
                error != null -> Column(Modifier.align(Alignment.Center).padding(24.dp),
                    horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Text(tr("The stats couldn't be worked out."))
                    Text(error ?: "", color = Colors.dim, fontSize = 13.sp)
                    Button(onClick = { attempt++ }) { Text(tr("Try again")) }
                }
                s == null -> CircularProgressIndicator(Modifier.align(Alignment.Center))
                else -> StatsContent(s)
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun StatsContent(s: Stats) {
    val today = io.github.pedrubik2000.kumapie.lang.Progress.today()
    LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(18.dp), verticalArrangement = Arrangement.spacedBy(22.dp)) {
        item {
            Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
                Row(horizontalArrangement = Arrangement.spacedBy(3.dp)) {
                    Tile(tr("Today"), minutes(s.today), Modifier.weight(1f))
                    Tile(tr("Last 7 days"), minutes(s.week), Modifier.weight(1f))
                }
                Row(horizontalArrangement = Arrangement.spacedBy(3.dp)) {
                    Tile(tr("Total"), minutes(s.total), Modifier.weight(1f))
                    Tile(tr("Streak"), if (s.streak == 1) tr("1 day") else tr("%d days", s.streak), Modifier.weight(1f))
                }
            }
        }
        item {
            Column {
                Heading(tr("The last year"))
                // Scrolled to today (the right end) at first.
                val scroll = rememberScrollState(Int.MAX_VALUE)
                Box(Modifier.horizontalScroll(scroll)) { Heatmap(s.days, today, Modifier.padding(top = 8.dp)) }
                Text(tr("A square is a day: the more minutes, the brighter. Weeks start on Monday."), fontSize = 13.sp,
                    color = Colors.dim, modifier = Modifier.padding(top = 6.dp))
            }
        }
        item {
            Column {
                Heading(tr("The last 30 days"))
                Bars(s.days, today, Modifier.padding(top = 8.dp))
            }
        }
        item {
            Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
                Heading(tr("Lines and words"), Modifier.padding(bottom = 5.dp))
                if (s.scenesTotal > 0) StatRow(tr("Lines heard"), "${s.scenesSeen} / ${s.scenesTotal}")
                StatRow(tr("Words looked up"), "${s.wordsLookedUp} (${s.lookups}×)")
                StatRow(tr("Marked known"), "${s.markedKnown}")
            }
        }
        if (s.shows.isNotEmpty()) item {
            Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
                Heading(tr("Shows"), Modifier.padding(bottom = 5.dp))
                s.shows.forEach { sh ->
                    Column(Modifier.fillMaxWidth().background(block(6)).padding(horizontal = 12.dp, vertical = 10.dp)) {
                        Row {
                            Text(sh.title, fontSize = 14.sp, color = Colors.text, modifier = Modifier.weight(1f))
                            Text("${sh.seen} / ${sh.scenes}", color = Colors.dim, fontFamily = LookFonts.mono, fontSize = 12.sp)
                        }
                        ProgressBar(if (sh.scenes > 0) sh.seen.toFloat() / sh.scenes else 0f, Modifier.fillMaxWidth().padding(top = 6.dp))
                    }
                }
            }
        }
        if (s.topLookups.isNotEmpty()) item {
            Column {
                Heading(tr("Looked up most"), Modifier.padding(bottom = 5.dp))
                s.topLookups.forEachIndexed { n, t ->
                    Row(Modifier.fillMaxWidth().background(if (n % 2 == 0) block(6) else androidx.compose.ui.graphics.Color.Transparent).padding(horizontal = 12.dp, vertical = 12.dp), verticalAlignment = Alignment.CenterVertically) {
                        Text("%02d".format(n + 1), color = Colors.accent, fontFamily = LookFonts.mono, fontWeight = FontWeight.Bold, fontSize = 12.sp, modifier = Modifier.width(34.dp))
                        Column(Modifier.weight(1f)) {
                            Text(t.word, fontSize = 15.sp, color = Colors.text)
                            if (t.meaning.isNotBlank()) Text(t.meaning, fontSize = 13.sp, color = Colors.dim, maxLines = 1, overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis)
                        }
                        Text("${t.times}×", color = Colors.dim, fontFamily = LookFonts.mono, fontSize = 13.sp)
                    }
                }
            }
        }
    }
}

@Composable
private fun Heading(text: String, modifier: Modifier = Modifier) = CapsLabel(text, modifier, Colors.dim)

@Composable
private fun StatRow(label: String, value: String) =
    Row(Modifier.fillMaxWidth().background(block(6)).padding(horizontal = 12.dp, vertical = 12.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(label, fontSize = 14.sp, color = Colors.text, modifier = Modifier.weight(1f))
        Text(value, fontSize = 14.sp, color = Colors.text, fontFamily = LookFonts.mono, fontWeight = FontWeight.Bold)
    }

/** A stat tile: the number in the text colour (mono), its label in caps under it. */
@Composable
private fun Tile(label: String, value: String, modifier: Modifier = Modifier) {
    Column(modifier.background(block(6)).padding(horizontal = 14.dp, vertical = 14.dp)) {
        Text(value, fontSize = 22.sp, color = Colors.text, fontFamily = LookFonts.mono, fontWeight = FontWeight.Bold)
        Text(label.uppercase(), fontSize = 10.sp, color = Colors.dim, fontFamily = LookFonts.mono, letterSpacing = 1.5.sp, modifier = Modifier.padding(top = 4.dp))
    }
}

/** 53 weeks × 7 days, Monday on top, today in the last column. */
@Composable
private fun Heatmap(days: Map<String, Double>, today: LocalDate, modifier: Modifier = Modifier) {
    val start = today.minusWeeks(52).with(DayOfWeek.MONDAY)
    val months = remember(start) {
        (0..52).mapNotNull { w ->
            val d = start.plusWeeks(w.toLong())
            if (d.dayOfMonth <= 7) w to d.month.getDisplayName(TextStyle.SHORT, io.github.pedrubik2000.kumapie.i18n.Tr.locale) else null
        }
    }
    val cell = 11.dp
    val gap = 3.dp
    Column(modifier) {
        Box(Modifier.width((cell + gap) * 53).height(16.dp)) {
            months.forEach { (w, name) ->
                Text(name, fontSize = 10.sp, color = Colors.dim, modifier = Modifier.padding(start = (cell + gap) * w))
            }
        }
        Canvas(Modifier.width((cell + gap) * 53).height((cell + gap) * 7)) {
            val c = cell.toPx()
            val g = gap.toPx()
            for (w in 0..52) for (d in 0..6) {
                val day = start.plusDays((w * 7 + d).toLong())
                if (day.isAfter(today)) continue
                drawRect(heat(days[day.toString()] ?: 0.0), Offset(w * (c + g), d * (c + g)), Size(c, c))
            }
        }
    }
}

private fun heat(seconds: Double) = io.github.pedrubik2000.kumapie.ui.heat(seconds) // shared with the TV

/** Minutes per day for the last 30 days, the longest day's minutes on top. */
@Composable
private fun Bars(days: Map<String, Double>, today: LocalDate, modifier: Modifier = Modifier) {
    val values = (29 downTo 0).map { (days[today.minusDays(it.toLong()).toString()] ?: 0.0) / 60 }
    val max = values.maxOrNull()?.takeIf { it > 0 } ?: 1.0
    Column(modifier.fillMaxWidth()) {
        Text(tr("most: %s", minutes(max * 60)), fontSize = 11.sp, color = Colors.dim, fontFamily = LookFonts.mono)
        Canvas(Modifier.fillMaxWidth().height(100.dp)) {
            val w = size.width / 30
            values.forEachIndexed { i, v ->
                val h = (v / max * size.height).toFloat()
                drawRect(if (i == 29) Colors.text else Colors.accent,
                    Offset(i * w + w * 0.15f, size.height - h), Size(w * 0.7f, h.coerceAtLeast(if (v > 0) 2f else 0f)))
            }
        }
        Row(Modifier.fillMaxWidth()) {
            Text(today.minusDays(29).let { "${it.dayOfMonth} ${it.month.getDisplayName(TextStyle.SHORT, io.github.pedrubik2000.kumapie.i18n.Tr.locale)}" },
                fontSize = 11.sp, color = Colors.dim)
            Box(Modifier.weight(1f))
            Text(tr("today"), fontSize = 11.sp, color = Colors.text) // Glass: no orange (user 2026-11-17)
        }
    }
}
