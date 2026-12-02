package io.github.pedrubik2000.kumapie.mobile.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.filled.ChevronRight
import androidx.compose.ui.text.font.FontWeight
import io.github.pedrubik2000.kumapie.ui.LookFonts
import io.github.pedrubik2000.kumapie.ui.block
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.pedrubik2000.kumapie.data.Episode
import io.github.pedrubik2000.kumapie.data.Show
import io.github.pedrubik2000.kumapie.mobile.lang.Improve
import io.github.pedrubik2000.kumapie.mobile.offline.Library
import io.github.pedrubik2000.kumapie.ui.Colors
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import io.github.pedrubik2000.kumapie.i18n.tr

/** What the screen was showing, kept while a scene plays (back from the player lands here again). */
private object ImproveKept {
    var lang = ""
    var cards: List<Improve.Struggling>? = null
    var card: Improve.Struggling? = null
    var candidates: List<Improve.Candidate>? = null
    var chosen: Improve.Candidate? = null
    var sentence = ""
    var bilingual = ""
    var monolingual = ""
    var recording = false
}

/**
 * Cards that don't stick (home: the bandage icon): pick one, then another scene with its word (▶ to watch it first),
 * edit the sentence and the definition, take the word's recording; Save changes the note and flags it orange.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ImproveScreen(library: Library, shows: List<Show>, lang: String, onPlay: (Show, Episode, Double) -> Unit, onBack: () -> Unit) {
    val improve = remember(lang) { Improve(library, lang) }
    val scope = rememberCoroutineScope()
    // A card asked for (MainActivity's improve_note from Anki XP, or improve_word): read once, start fresh on that card.
    val prefs = library.settings.prefs
    val wanted = remember { prefs.getLong("improve_note", 0L).also { if (it != 0L) prefs.edit().remove("improve_note").apply() } }
    val wantedWord = remember { prefs.getString("improve_word", null).also { if (it != null) prefs.edit().remove("improve_word").apply() } }
    val kept = wanted == 0L && wantedWord == null && ImproveKept.lang == lang
    var cards by remember { mutableStateOf(if (kept) ImproveKept.cards else null) }
    var card by remember { mutableStateOf(if (kept) ImproveKept.card else null) }
    var candidates by remember { mutableStateOf(if (kept) ImproveKept.candidates else null) }
    var chosen by remember { mutableStateOf(if (kept) ImproveKept.chosen else null) }
    var sentence by remember { mutableStateOf(ImproveKept.sentence) }
    var bilingual by remember { mutableStateOf(ImproveKept.bilingual) }
    var monolingual by remember { mutableStateOf(ImproveKept.monolingual) }
    var recording by remember { mutableStateOf(ImproveKept.recording) }
    var said by remember { mutableStateOf("") }
    var busy by remember { mutableStateOf(false) }
    fun keep() {
        ImproveKept.lang = lang; ImproveKept.cards = cards; ImproveKept.card = card; ImproveKept.candidates = candidates; ImproveKept.chosen = chosen
        ImproveKept.sentence = sentence; ImproveKept.bilingual = bilingual; ImproveKept.monolingual = monolingual; ImproveKept.recording = recording
    }
    // The card's fields in the boxes at once: filled only by the search's effect, Save in the moment before blanked them.
    fun fill(c: io.github.pedrubik2000.kumapie.mobile.lang.Improve.Struggling) { sentence = c.sentence; bilingual = c.bilingual; monolingual = c.monolingual }
    fun leave() { ImproveKept.cards = null; ImproveKept.card = null; onBack() }

    LaunchedEffect(Unit) {
        if (cards != null) return@LaunchedEffect
        said = tr("Reading Anki…")
        runCatching { withContext(Dispatchers.IO) { improve.struggling() } }
            .onSuccess {
                cards = it; said = if (it.isEmpty()) tr("No cards are struggling right now.") else ""
                // The card asked for, struggling or not.
                val asked = withContext(Dispatchers.IO) {
                    runCatching { if (wanted != 0L) improve.forNote(wanted) else wantedWord?.let { w -> improve.forWord(w) } }.getOrNull()
                }
                if (asked != null) { card = asked; fill(asked) }
                else if (wanted != 0L || wantedWord != null) said = tr("That card isn't in %s.", lang.let { io.github.pedrubik2000.kumapie.data.Lang.of(it).deck })
            }
            .onFailure { said = it.message ?: it.toString() }
    }
    // Opened from an intent, the shows may arrive after the card: search again once they're there.
    var searchedIn by remember { mutableStateOf(-1) }
    LaunchedEffect(card, shows.size) {
        val c = card ?: return@LaunchedEffect
        if (candidates != null && (searchedIn == shows.size || searchedIn == -1 && kept)) return@LaunchedEffect
        if (candidates == null) { sentence = c.sentence; bilingual = c.bilingual; monolingual = c.monolingual; chosen = null }
        searchedIn = shows.size
        candidates = withContext(Dispatchers.IO) { runCatching { improve.candidates(c, shows) { said = it } }.getOrDefault(emptyList()) }
        said = ""
    }
    val hasRecording by androidx.compose.runtime.produceState(false, card) {
        value = card?.let { s -> withContext(Dispatchers.IO) { improve.recording(s) != null } } ?: false
    }
    BackHandler { if (card != null) { card = null; candidates = null; said = "" } else leave() }

    Scaffold(containerColor = androidx.compose.ui.graphics.Color.Black, topBar = {
        LookTopBar(card?.let { tr("Improve: %s", it.word) } ?: tr("Cards that don't stick"),
            onBack = { if (card != null) { card = null; candidates = null; said = "" } else leave() })
    }) { padding ->
        val c = card
        LazyColumn(Modifier.fillMaxSize().padding(padding), contentPadding = PaddingValues(18.dp), verticalArrangement = Arrangement.spacedBy(3.dp)) {
            if (said.isNotEmpty()) item { Text(said, color = Colors.dim) }
            if (c == null) {
                itemsIndexed(cards.orEmpty(), key = { _, s -> s.note.id }) { n, s ->
                    Row(Modifier.fillMaxWidth().background(block(6)).clickable { card = s; candidates = null; fill(s) }.padding(14.dp),
                        verticalAlignment = Alignment.CenterVertically) {
                        Text("%02d".format(n + 1), color = Colors.accent, fontFamily = LookFonts.mono, fontWeight = FontWeight.Bold, fontSize = 12.sp, modifier = Modifier.width(34.dp))
                        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                            Text(s.word, fontSize = 18.sp, color = Colors.text, fontWeight = FontWeight.SemiBold)
                            Text(s.sentence, fontSize = 14.sp, color = Colors.text)
                            Text((if (s.lapses == 1) tr("1 lapse") else tr("%d lapses", s.lapses)) +(s.stability?.let { tr(" · stability %.1f days", it) } ?: ""),
                                fontSize = 11.sp, color = Colors.dim, fontFamily = LookFonts.mono)
                        }
                        Icon(Icons.Default.ChevronRight, null, tint = Colors.dim)
                    }
                }
                return@LazyColumn
            }
            item {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(tr("Now: %s", c.sentence), fontSize = 12.sp, color = Colors.dim, fontFamily = LookFonts.mono)
                    LookField(sentence, { sentence = it }, tr("Sentence"), Modifier.fillMaxWidth())
                    LookField(bilingual, { bilingual = it }, tr("Definition (bilingual)"), Modifier.fillMaxWidth())
                    LookField(monolingual, { monolingual = it }, tr("Definition (monolingual)"), Modifier.fillMaxWidth())
                    if (hasRecording) Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(tr("Use a person's recording of \"%s\"", c.word), color = Colors.text, fontSize = 14.sp, modifier = Modifier.weight(1f))
                        LookSwitch(recording) { recording = !recording }
                    }
                    Pill(tr("Save and flag orange"), modifier = Modifier.fillMaxWidth(), primary = !busy, onClick = {
                        if (busy) return@Pill
                        busy = true
                        scope.launch {
                            said = runCatching { improve.apply(c, chosen, sentence, bilingual, monolingual, recording) { said = it } }.getOrElse { it.message ?: it.toString() }
                            busy = false
                            cards = cards?.filter { it.note.id != c.note.id }
                            card = null; candidates = null
                        }
                    })
                    Text(modifier = Modifier.padding(top = 12.dp), text = if (candidates == null) tr("Looking for lines with \"%s\"…", c.key ?: c.word)
                        else tr("%1\$d other lines with \"%2\$s\" (easiest first). Tap one to use it, ▶ to watch it.", candidates?.size ?: 0, c.key ?: c.word),
                        fontSize = 13.sp, color = Colors.dim)
                }
            }
            items(candidates.orEmpty(), key = { it.scene.id }) { k ->
                val on = chosen === k
                Row(Modifier.fillMaxWidth().height(androidx.compose.foundation.layout.IntrinsicSize.Min).background(block(if (on) 14 else 6))
                    .clickable { chosen = k; sentence = k.sentence }.padding(end = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                    Box(Modifier.width(3.dp).fillMaxHeight().background(if (on) Colors.accent else androidx.compose.ui.graphics.Color.Transparent))
                    Spacer(Modifier.width(10.dp))
                    Column(Modifier.weight(1f).padding(vertical = 10.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        Text(k.sentence, fontSize = 16.sp, color = Colors.text)
                        Text(k.english, fontSize = 13.sp, color = Colors.dim)
                        Text("${k.show.title} · ${k.episode.title}" + " · i+${k.unknown}", fontSize = 11.sp, color = Colors.dim, fontFamily = LookFonts.mono)
                    }
                    IconButton(onClick = { keep(); onPlay(k.show, k.episode, k.scene.start) }) { Icon(Icons.Default.PlayArrow, tr("Watch the line")) }
                }
            }
        }
    }
}
