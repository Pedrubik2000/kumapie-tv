package io.github.pedrubik2000.kumapie.desktop

import io.github.pedrubik2000.kumapie.i18n.tr
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.pedrubik2000.kumapie.lang.LoggedWord
import io.github.pedrubik2000.kumapie.lang.WordLog
import io.github.pedrubik2000.kumapie.lang.WordSort
import io.github.pedrubik2000.kumapie.lang.sortedFor
import io.github.pedrubik2000.kumapie.player.SceneController
import io.github.pedrubik2000.kumapie.ui.block
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

internal fun loggedWord(ctl: SceneController, line: Int, word: String): LoggedWord {
    val cue = ctl.scene.cues.getOrNull(line)
    return LoggedWord(word, cue?.text.orEmpty(), ctl.words[word]?.meaning.orEmpty(), ctl.episode.id, ctl.episode.show, ctl.episode.title, cue?.start ?: ctl.scene.start, 0L, 0, false)
}

internal fun wordLog() = WordLog.of(android.content.Context())

private fun sortLabel(s: WordSort) = when (s) {
    WordSort.RECENT -> tr("Recent")
    WordSort.MOST -> tr("Most looked up")
    WordSort.ADDED -> tr("Added")
    WordSort.NOT_ADDED -> tr("Not added")
}

internal fun meta(w: LoggedWord): String {
    return listOf(w.show, w.title, clock(w.at), if (w.looks > 0) tr("looked up %d×", w.looks) else "", if (w.added) tr("added") else "").filter { it.isNotBlank() }.joinToString(" · ")
}

@Composable
internal fun MyWords() {
    val words by produceState(emptyList<LoggedWord>()) { value = withContext(Dispatchers.IO) { runCatching { wordLog().words() }.getOrDefault(emptyList()) } }
    var sort by remember { mutableStateOf(WordSort.RECENT) }
    var picked by remember { mutableStateOf<String?>(null) }
    val shown = remember(words, sort) { words.sortedFor(sort) }
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Caps(tr("My words"))
        if (words.isEmpty()) return@Column Line(tr("Look a word up while you watch and it shows here."), Look.body.copy(color = Look.muted))
        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            WordSort.entries.forEach { s -> Button(sortLabel(s), primary = s == sort) { sort = s; picked = null } }
        }
        val at = shown.firstOrNull { it.word == picked } ?: shown.firstOrNull()
        Row(horizontalArrangement = Arrangement.spacedBy(24.dp)) {
            Column(Modifier.width(360.dp), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                shown.take(12).forEachIndexed { n, w ->
                    Row(Modifier.fillMaxWidth().background(if (w === at) block(14) else block(6)).clicks { picked = w.word }.padding(horizontal = 14.dp, vertical = 10.dp), verticalAlignment = Alignment.CenterVertically) {
                        Line("%02d".format(n + 1), Look.mono.copy(color = Look.accent), Modifier.width(34.dp))
                        Line(w.word, Look.mincho(20.sp), Modifier.weight(1f))
                        if (w.looks > 0) Line("${w.looks}×", Look.mono)
                    }
                }
            }
            at?.let { w ->
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Line(w.sentence, Look.mincho(24.sp), maxLines = 4)
                    Line(meta(w), Look.mono)
                    if (w.meaning.isNotBlank()) Line(w.meaning, Look.body.copy(fontSize = 16.sp), maxLines = 3)
                }
            }
        }
    }
}
