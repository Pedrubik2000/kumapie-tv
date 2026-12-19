package io.github.pedrubik2000.kumapie.mobile.ui

import android.content.Context
import android.content.SharedPreferences
import android.util.Log
import android.widget.Toast
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.VolumeUp
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.MutableState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.pedrubik2000.kumapie.i18n.tr
import io.github.pedrubik2000.kumapie.lang.Headword
import io.github.pedrubik2000.kumapie.lang.Alts
import io.github.pedrubik2000.kumapie.lang.Japanese
import io.github.pedrubik2000.kumapie.lang.folded
import io.github.pedrubik2000.kumapie.lang.Miner
import io.github.pedrubik2000.kumapie.lang.Progress
import io.github.pedrubik2000.kumapie.lang.RateFlow
import io.github.pedrubik2000.kumapie.player.SceneController
import io.github.pedrubik2000.kumapie.player.WordPicker
import io.github.pedrubik2000.kumapie.ui.Colors
import io.github.pedrubik2000.kumapie.ui.LookFonts
import io.github.pedrubik2000.kumapie.ui.block
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.delay

private val Dark = Color(0xFF111111)
private const val CHIP_MS = 5_000L

@Composable
internal fun BackChip(ctl: SceneController, to: Pair<Int, Int>, onClick: () -> Unit) {
    val text = ctl.scene.cues.getOrNull(to.first)?.segments?.getOrNull(to.second)?.text ?: return
    Text("↺ $text", color = Colors.text, fontSize = 16.sp, modifier = Modifier.background(block(12)).clickable(onClick = onClick).padding(horizontal = 10.dp, vertical = 6.dp))
}

@Composable
internal fun CardTop(language: Japanese, hw: Headword?, looked: Boolean, surface: String, kind: CardKind, state: String?, frequencyStyle: String) {
    if (hw != null) Header(hw, language::say, language.audio, frequencyStyle)
    else Text(surface, color = Colors.text, fontSize = 40.sp, fontWeight = FontWeight.Bold)
    val (text, color) = when (kind) {
        CardKind.RATE -> (tr("in your reviews") + " · " + when (state) { "d" -> tr("due today"); "b" -> tr("not reviewed yet"); else -> tr("not due yet") }) to
            (if (state == "d") Colors.due else Colors.dim)
        CardKind.KNOWN -> tr("known (marked)") to Colors.dim
        CardKind.ADD -> (tr("new word") + (if (hw != null && hw.expression != surface) " · " + tr("from %s", surface) else "")) to Colors.unknown
    }
    Text(text, color = color, fontFamily = LookFonts.mono, fontSize = 13.sp)
    if (!looked) Text(tr("Dictionaries loading…"), color = Colors.dim, fontFamily = LookFonts.mono, fontSize = 13.sp)
}

@Composable
internal fun AltRows(language: Japanese, alts: Alts, pick: (Headword) -> Unit) {
    AltGroup(language, tr("Other readings"), alts.readings, pick)
    AltGroup(language, tr("Shorter"), alts.shorter, pick)
    AltGroup(language, tr("Other words"), alts.words, pick)
}

@Composable
private fun AltGroup(language: Japanese, title: String, rows: List<Headword>, pick: (Headword) -> Unit) {
    if (rows.isEmpty()) return
    var all by remember(rows) { mutableStateOf(false) }
    val (shown, hidden) = folded(rows, all)
    Text(title.uppercase(), color = Colors.accent, fontFamily = LookFonts.mono, fontSize = 12.sp, letterSpacing = 1.sp, modifier = Modifier.padding(top = 6.dp))
    shown.forEach { h ->
        Row(Modifier.fillMaxWidth().background(block(6)).clickable { pick(h) }.padding(8.dp), verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            Icon(Icons.AutoMirrored.Filled.VolumeUp, tr("Say it"), tint = Colors.text, modifier = Modifier.clickable { language.say(h) })
            Text(h.expression, color = Colors.text, fontSize = 18.sp)
            if (h.reading != h.expression) Text(h.reading, color = Colors.text, fontSize = 18.sp, fontWeight = FontWeight.Bold)
            Text(tr("%d dictionaries", h.terms.flatMap { it.glossaries }.map { it.dict }.distinct().size), color = Colors.dim, fontSize = 13.sp, modifier = Modifier.weight(1f))
            Text("▸", color = Colors.dim)
        }
    }
    if (hidden > 0) Text(tr("+%d more", hidden), color = Colors.dim, fontFamily = LookFonts.mono, fontSize = 12.sp, modifier = Modifier.clickable { all = true }.padding(vertical = 4.dp))
}

@Composable
internal fun CardBottom(kind: CardKind, ctl: SceneController, picker: WordPicker, added: Boolean, rated: Int?, answered: Rating?, busy: Boolean, reading: String?,
                        add: () -> Unit, undo: () -> Unit, rate: (Int) -> Unit, undoRate: () -> Unit) {
    val marked = (picker.selected?.word)?.let { ctl.words[it]?.marked } == true
    if (kind == CardKind.RATE && answered != null) return Row(Modifier.fillMaxWidth().height(64.dp)) {
        Cell(Modifier.weight(1f), Dark, answered.label, Colors.dim, false) {}
        Cell(Modifier.weight(1f), Colors.accent, tr("Undo"), Color.Black, !busy, undoRate)
    }
    if (kind == CardKind.RATE) return Row(Modifier.fillMaxWidth().height(64.dp)) {
        val tints = listOf(Colors.unknown, Colors.ratingHard, Colors.due, Colors.mined)
        listOf("Again", "Hard", "Good", "Easy").forEachIndexed { i, label ->
            val lit = rated == i + 1 || (rated == null && i == 0)
            Cell(Modifier.weight(1f), if (lit) tints[i] else Dark, tr(label), if (lit) Color.Black else Colors.text, rated == null && !busy) { rate(i + 1) }
        }
    }
    Row(Modifier.fillMaxWidth().height(56.dp)) {
        Cell(Modifier.weight(1f), Dark, if (marked) tr("Known") + " ✓" else tr("Mark known"), Colors.dim, true) { picker.toggleKnown() }
        when {
            added -> Cell(Modifier.weight(1f), Colors.accent, tr("Added · Undo"), Color.Black, true, undo)
            kind == CardKind.KNOWN -> Cell(Modifier.weight(0.7f), Dark, tr("Add anyway"), Colors.accent, true, add)
            else -> Cell(Modifier.weight(1f), Colors.accent, "+ " + tr("Add") + (reading?.let { " · $it" } ?: ""), Color.Black, true, add)
        }
    }
}

@Composable
private fun Cell(modifier: Modifier, fill: Color, label: String, ink: Color, enabled: Boolean, onClick: () -> Unit) {
    Box(modifier.background(fill).height(56.dp).clickable(enabled = enabled, onClick = onClick), contentAlignment = Alignment.Center) {
        Text(label.uppercase(), color = ink, fontWeight = FontWeight.Bold, fontSize = 16.sp, letterSpacing = 1.sp, maxLines = 1)
    }
}

@Composable
internal fun MiningChip(app: Context, library: io.github.pedrubik2000.kumapie.mobile.offline.Library, ctl: SceneController, modifier: Modifier) {
    val chip = WordMining.chip?.takeIf { it.episode == ctl.episode.id } ?: return
    LaunchedEffect(chip) { if (chip.retry == null) { delay(CHIP_MS); if (WordMining.chip === chip) WordMining.dismiss() } }
    val failed = chip.retry != null
    Text((if (failed) tr("Not added · Retry") else tr("Added · Undo")).uppercase(), color = Color.Black, fontWeight = FontWeight.Bold,
        letterSpacing = 1.sp, fontSize = 14.sp,
        modifier = modifier.background(if (failed) Colors.unknown else Colors.accent)
            .clickable { chip.retry?.invoke() ?: chip.job?.let { WordMining.undo(app, library, ctl, it) } }.padding(horizontal = 16.dp, vertical = 10.dp))
}

private fun countRated(prefs: SharedPreferences, n: Int) {
    val day = "rated_" + Progress.studyDay()
    prefs.edit().putInt(day, (prefs.getInt(day, 0) + n).coerceAtLeast(0)).apply()
}

internal suspend fun rateOne(app: Context, ctl: SceneController, language: Japanese, flow: RateFlow, ratings: Ratings, prefs: SharedPreferences, key: String,
                             ease: Int, ms: Long, watch: kumahub.srs.Srs.Watch, at: Miner.Request, busy: MutableState<Boolean>) {
    busy.value = true
    try {
        val done = flow.rate(key, ease, ms, watch, at)
        if (done != null) { ratings[key] = Rating(done, tr("Answered: %s", tr(listOf("Again", "Hard", "Good", "Easy")[ease - 1]))); countRated(prefs, done.cards) }
        else Toast.makeText(app, tr("The rating didn't go in."), Toast.LENGTH_SHORT).show()
        repaintWords(ctl, language.known)
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        Log.w("kumapie", "rating failed: $e")
        Toast.makeText(app, tr("The rating didn't go in."), Toast.LENGTH_SHORT).show()
    } finally {
        busy.value = false
    }
}

internal suspend fun undoOne(app: Context, ctl: SceneController, language: Japanese, flow: RateFlow, ratings: Ratings, prefs: SharedPreferences, key: String,
                             rating: Rating, busy: MutableState<Boolean>) {
    busy.value = true
    try {
        if (flow.undo(rating.rated)) { ratings.remove(key); countRated(prefs, -rating.rated.cards) }
        else Toast.makeText(app, tr("Couldn't undo it (something else was done since?)."), Toast.LENGTH_SHORT).show()
        repaintWords(ctl, language.known)
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        Log.w("kumapie", "undo failed: $e")
        Toast.makeText(app, tr("Couldn't undo it (something else was done since?)."), Toast.LENGTH_SHORT).show()
    } finally {
        busy.value = false
    }
}
