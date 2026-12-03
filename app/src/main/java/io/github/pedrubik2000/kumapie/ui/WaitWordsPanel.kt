package io.github.pedrubik2000.kumapie.ui

import android.content.Context
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.tv.material3.Text
import io.github.pedrubik2000.kumapie.data.EpisodeDetail
import io.github.pedrubik2000.kumapie.data.Lang
import io.github.pedrubik2000.kumapie.data.Settings
import io.github.pedrubik2000.kumapie.i18n.tr
import io.github.pedrubik2000.kumapie.lang.WaitPick
import io.github.pedrubik2000.kumapie.lang.WaitState
import io.github.pedrubik2000.kumapie.lang.WaitWord
import io.github.pedrubik2000.kumapie.lang.WaitWords
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File

private const val DEBUG_FILE = "debug_wait_words.txt"

private fun stateOf(code: String?): WaitState? = when (code) {
    "u" -> WaitState.NEW
    "d" -> WaitState.DUE
    "b" -> WaitState.MINED
    else -> null
}

internal fun debugWords(context: Context): WaitWords? {
    if (context.applicationInfo.flags and android.content.pm.ApplicationInfo.FLAG_DEBUGGABLE == 0) return null
    val rows = File(context.cacheDir, DEBUG_FILE).takeIf { it.exists() }?.readLines().orEmpty().mapNotNull { line ->
        val p = line.split('|')
        val state = stateOf(p.getOrNull(3))
        if (state == null) null else WaitWord(p[0], state, reading = p[1], gloss = p[2])
    }
    return rows.takeIf { it.isNotEmpty() }?.let { WaitWords(it, it.count { r -> r.state == WaitState.NEW }, it.count { r -> r.state == WaitState.DUE }) }
}

@Composable
internal fun rememberWaitWords(episode: EpisodeDetail?, settings: Settings, off: Boolean): WaitWords? {
    val context = LocalContext.current
    var words by remember { mutableStateOf(debugWords(context)) }
    LaunchedEffect(episode, off) {
        val ep = episode?.takeUnless { off } ?: return@LaunchedEffect
        val langs = withContext(Dispatchers.Default) { TvMining.languages(context, settings) }
        val named = named(langs)
        val picked = withContext(Dispatchers.Default) { WaitPick.pick(ep, isName = named) }
        words = picked
        words = withContext(Dispatchers.Default) { WaitPick.fill(picked, langs.japanese, TvMining.yomitan) }
    }
    return words
}

private fun named(langs: io.github.pedrubik2000.kumapie.lang.Languages) =
    { w: String -> langs.japanese.autoKnown(w) || (WaitPick.katakanaOnly(w) && runCatching { TvMining.yomitan.query(Lang.JAPANESE, w).isEmpty() }.getOrDefault(false)) }

@Composable
internal fun WordsPanel(number: Int?, words: WaitWords?, noLines: Boolean, modifier: Modifier) {
    Column(modifier) {
        Caps(if (number != null) tr("Words you'll meet in episode %d", number) else tr("Words you'll meet in this video"), color = Colors.dim, fontSize = 13.sp, mono = true)
        Text(io.github.pedrubik2000.kumapie.lang.waitSummary(words, noLines), color = Colors.dim, fontSize = 13.sp, modifier = Modifier.padding(top = 4.dp, bottom = 10.dp))
        words?.rows?.let { WordList(it) }
    }
}

@Composable
private fun WordList(rows: List<WaitWord>) = Column { rows.forEachIndexed { i, w -> WordRow(w, i) } }

@Composable
private fun WordRow(w: WaitWord, index: Int) {
    Row(Modifier.fillMaxWidth().background(if (index % 2 == 0) block(6) else Color.Transparent).padding(horizontal = 12.dp, vertical = 7.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        Text(w.word, color = Colors.text, fontFamily = LookFonts.jpBig, fontSize = 20.sp, fontWeight = FontWeight.Bold, maxLines = 1, modifier = Modifier.width(110.dp))
        Column(Modifier.weight(1f)) {
            if (w.reading.isNotEmpty()) Text(w.reading, color = Colors.dim, fontSize = 11.sp, maxLines = 1)
            Text(w.gloss, color = Colors.dim, fontSize = 14.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
        Tag(w.state)
    }
}

@Composable
private fun Tag(state: WaitState) {
    val label = when (state) { WaitState.NEW -> tr("new"); WaitState.DUE -> tr("due today"); WaitState.MINED -> tr("mined") }
    val color = wordColor(when (state) { WaitState.NEW -> "u"; WaitState.DUE -> "d"; WaitState.MINED -> "b" })
    Text(label, color = color, fontFamily = LookFonts.mono, fontSize = 11.sp, maxLines = 1, modifier = Modifier.background(block(10)).padding(horizontal = 8.dp, vertical = 2.dp))
}
