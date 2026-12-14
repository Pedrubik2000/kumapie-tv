package io.github.pedrubik2000.kumapie.desktop

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.width
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.pedrubik2000.kumapie.data.Stats
import io.github.pedrubik2000.kumapie.ui.block
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import io.github.pedrubik2000.kumapie.lang.OwnCards

private fun minutes(seconds: Double): String {
    val m = (seconds / 60).toInt()
    return if (m < 60) "$m min" else "${m / 60} h ${m % 60} min"
}

@Composable
fun StatsScreen() {
    val loaded by produceState<Result<Pair<Stats, OwnCards.Counts>>?>(null) {
        value = withContext(Dispatchers.IO) { runCatching { Store.progress.stats() to Store.own.counts() } }
    }
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 48.dp, vertical = 36.dp), verticalArrangement = Arrangement.spacedBy(28.dp)) {
        Line("Stats", Look.mincho(26.sp))
        val result = loaded ?: return@Column Caps("Loading…")
        val (s, c) = result.getOrElse { return@Column Line("Can't read your stats: ${it.message}", Look.body.copy(color = Look.muted)) }
        Row(horizontalArrangement = Arrangement.spacedBy(3.dp)) {
            Tile("Today", minutes(s.today), Modifier.weight(1f))
            Tile("Last 7 days", minutes(s.week), Modifier.weight(1f))
            Tile("Total", minutes(s.total), Modifier.weight(1f))
            Tile("Streak", if (s.streak == 1) "1 day" else "${s.streak} days", Modifier.weight(1f))
        }
        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Caps("The last year")
            Heatmap(s.days)
            Caps("A square is a day: the more minutes, the brighter. Weeks start on Monday.", size = 10.sp)
        }
        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Caps("The last 30 days")
            Days(s.days)
        }
        Row(horizontalArrangement = Arrangement.spacedBy(48.dp)) {
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Caps("Cards")
                Fact("Cards", "${c.cards}")
                Fact("Due now", "${c.due}")
                Fact("Reviewed today", "${c.reviewedToday}")
            }
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Caps("Words")
                Fact("Looked up", if (s.lookups == 0) "0" else "${s.wordsLookedUp} (${s.lookups}×)")
                if (s.scenesTotal > 0) Fact("Lines heard", "${s.scenesSeen} / ${s.scenesTotal}")
                Fact("Marked known", "${s.markedKnown}")
            }
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Caps("Looked up most")
                s.topLookups.take(6).forEach { Fact(it.word, "${it.times}×") }
            }
        }
        if (s.shows.isNotEmpty()) Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
            Caps("Shows", Modifier.padding(bottom = 7.dp))
            s.shows.forEach { sh ->
                Column(Modifier.fillMaxWidth().background(block(6)).padding(horizontal = 16.dp, vertical = 12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row { Line(sh.title, Look.body, Modifier.weight(1f)); Line("${sh.seen} / ${sh.scenes}", Look.mono) }
                    Progress(if (sh.scenes > 0) sh.seen.toFloat() / sh.scenes else 0f, Modifier.fillMaxWidth())
                }
            }
        }
        MyWords()
    }
}

@Composable
private fun Tile(label: String, value: String, modifier: Modifier) =
    Column(modifier.background(block(6)).padding(20.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Caps(label)
        Line(value, Look.mincho(32.sp))
    }

@Composable
private fun Fact(label: String, value: String) = Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
    Line(label, Look.body.copy(color = Look.muted))
    Line(value, Look.body)
}

@Composable
private fun Days(watch: Map<String, Double>) {
    val today = io.github.pedrubik2000.kumapie.lang.Progress.today()
    val days = (29L downTo 0L).map { watch[today.minusDays(it).toString()] ?: 0.0 }
    val max = days.max().coerceAtLeast(60.0)
    Row(Modifier.fillMaxWidth().height(120.dp), horizontalArrangement = Arrangement.spacedBy(4.dp), verticalAlignment = Alignment.Bottom) {
        days.forEachIndexed { n, v ->
            Box(Modifier.weight(1f).fillMaxHeight(), contentAlignment = Alignment.BottomCenter) {
                Box(Modifier.fillMaxWidth().fillMaxHeight(((v / max).toFloat()).coerceAtLeast(0.02f)).background(if (n == 29) Look.accent else if (v > 0) block(40) else block(8)))
            }
        }
    }
    Caps("Most: ${minutes(days.max())} · today in orange", size = 10.sp)
}

@Composable
private fun Heatmap(days: Map<String, Double>) {
    val today = io.github.pedrubik2000.kumapie.lang.Progress.today()
    val start = today.minusWeeks(52).with(java.time.DayOfWeek.MONDAY)
    androidx.compose.foundation.layout.BoxWithConstraints(Modifier.fillMaxWidth()) {
        val cell = maxWidth / (53 + 52 * 0.2f)
        val gap = cell * 0.2f
        Column {
            Box(Modifier.fillMaxWidth().height(18.dp)) {
                (0..52).forEach { w ->
                    val d = start.plusWeeks(w.toLong())
                    if (d.dayOfMonth <= 7 && w < 51) Caps(d.month.getDisplayName(java.time.format.TextStyle.SHORT, java.util.Locale.ENGLISH), Modifier.padding(start = (cell + gap) * w), size = 10.sp)
                }
            }
            Canvas(Modifier.fillMaxWidth().height(cell * 7 + gap * 6)) {
                val c = cell.toPx()
                val g = gap.toPx()
                for (w in 0..52) for (d in 0..6) {
                    val day = start.plusDays((w * 7 + d).toLong())
                    if (!day.isAfter(today)) drawRect(io.github.pedrubik2000.kumapie.ui.heat(days[day.toString()] ?: 0.0), Offset(w * (c + g), d * (c + g)), Size(c, c))
                }
            }
        }
    }
}
