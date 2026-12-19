package io.github.pedrubik2000.kumapie.mobile.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.MutableState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.media3.ui.PlayerView
import io.github.pedrubik2000.kumapie.data.Lang
import io.github.pedrubik2000.kumapie.i18n.tr
import io.github.pedrubik2000.kumapie.lang.minedNote
import io.github.pedrubik2000.kumapie.lang.removeMined
import io.github.pedrubik2000.kumapie.lang.Alts
import io.github.pedrubik2000.kumapie.lang.CardIndex
import io.github.pedrubik2000.kumapie.lang.alternatives
import io.github.pedrubik2000.kumapie.lang.GlossaryHtml
import io.github.pedrubik2000.kumapie.lang.Headword
import io.github.pedrubik2000.kumapie.lang.Japanese
import io.github.pedrubik2000.kumapie.lang.JapaneseLookup
import io.github.pedrubik2000.kumapie.lang.RateFlow
import io.github.pedrubik2000.kumapie.lang.SensePick
import io.github.pedrubik2000.kumapie.lang.WordChoices
import io.github.pedrubik2000.kumapie.mobile.offline.Library
import io.github.pedrubik2000.kumapie.player.SceneController
import io.github.pedrubik2000.kumapie.player.WordPicker
import io.github.pedrubik2000.kumapie.ui.AboveAnchor
import io.github.pedrubik2000.kumapie.ui.Colors
import io.github.pedrubik2000.kumapie.ui.LookFonts
import io.github.pedrubik2000.kumapie.ui.block
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull

private const val ADDED_CLOSE_MS = 1_000L
private const val RATED_CLOSE_MS = 700L
private const val LOOKUP_WAIT_MS = 10_000L

@Composable
internal fun WordCardA(library: Library, ctl: SceneController, picker: WordPicker, anchor: Rect, view: () -> PlayerView?, ratings: Ratings,
                       rateFlow: RateFlow, queueScope: CoroutineScope, queueBusy: MutableState<Boolean>, onClose: () -> Unit) {
    val language = library.languages.of(ctl.lang) as? Japanese ?: return
    val line = picker.line
    val cue = ctl.scene.cues.getOrNull(line) ?: return
    val segment = cue.segments.getOrNull(picker.seg) ?: return
    val key = segment.word ?: return
    val spot = line to picker.seg
    val word = ctl.words[key]
    val offset = cue.segments.take(picker.seg).sumOf { it.text.length }
    val lemma = ctl.scene.def(line, key)?.lemma?.takeIf { it.isNotBlank() } ?: word?.lemma?.takeIf { it.isNotBlank() } ?: key
    val shot = remember(spot) { shoot(library, ctl, language, line, offset, segment, lemma) }
    val look by produceState<Look?>(null, shot) { value = shot.look.await() }
    var picked by remember(spot) { mutableStateOf<Headword?>(null) }
    val hw = picked ?: look?.head
    val keys = if (picked != null) listOf(CardIndex.japaneseKey(hw!!.expression, hw.reading))
    else look?.forms?.map { it.key }.orEmpty().ifEmpty { listOfNotNull(hw?.let { CardIndex.japaneseKey(it.expression, it.reading) }) }
    val cardKey = keys.firstOrNull { language.known.cardIndex.rateable(it).let { s -> s != null && s != "u" } }
    val state = cardKey?.let { language.known.cardIndex.rateable(it) }
    val kind = cardKind(state, word?.marked == true)
    val alts by produceState<Alts?>(null, hw) { value = hw?.let { alternatives(library.languages.japanese, it, segment.text, lemma) } }
    val app = LocalContext.current.applicationContext
    var more by remember(spot) { mutableStateOf(false) }
    var added by remember(spot) { mutableStateOf<WordMining.Job?>(null) }
    val removable by produceState<Long?>(null, cardKey, state, added) {
        value = if (added != null || cardKey == null) null else kotlinx.coroutines.withContext(Dispatchers.IO) { language.known.minedNote(cardKey) }
    }
    var rated by remember(spot) { mutableStateOf<Int?>(null) }
    var previous by remember { mutableStateOf(spot) }
    var back by remember { mutableStateOf<Pair<Int, Int>?>(null) }
    LaunchedEffect(spot) { if (previous != spot) { back = previous; previous = spot } }
    LaunchedEffect(added) { if (added != null) { delay(ADDED_CLOSE_MS); onClose() } }
    LaunchedEffect(rated) { if (rated != null) { delay(RATED_CLOSE_MS); onClose() } }
    val opened = remember(spot) { System.currentTimeMillis() }
    val scope = rememberCoroutineScope()
    val add = {
        val chosen = picked
        added = WordMining.add(app, library, ctl, key) {
            defaultsFor(app, library, ctl, view(), shot, segment, key, { chosen ?: withTimeoutOrNull(LOOKUP_WAIT_MS) { shot.look.await() }?.head }, lemma)
        }
    }
    val answered = ratings[cardKey ?: key]
    val prefs = library.settings.prefs
    val undoRate = { answered?.let { a -> queueScope.launch { undoOne(app, ctl, language, rateFlow, ratings, prefs, cardKey ?: key, a, queueBusy) } }; Unit }
    val rate = { ease: Int ->
        rated = ease
        val watch = kumahub.srs.Srs.Watch(ctl.episode.id, ctl.scene.ms, library.settings.subtitles.name.lowercase(), true, ctl.speed.toDouble())
        val at = io.github.pedrubik2000.kumapie.lang.Miner.Request(ctl.episode, ctl.scene, line, io.github.pedrubik2000.kumapie.lang.Miner.Word(segment.text, key, null, ""))
        queueScope.launch { rateOne(app, ctl, language, rateFlow, ratings, prefs, cardKey ?: key, ease, System.currentTimeMillis() - opened, watch, at, queueBusy) }
        Unit
    }
    AboveAnchor(anchor) {
        Column(Modifier.widthIn(max = 480.dp).fillMaxWidth().pointerInput(Unit) { detectTapGestures { } }) {
            Column(Modifier.background(Color.Black).padding(horizontal = 20.dp, vertical = 16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                back?.let { b -> BackChip(ctl, b) { picker.tap(b.first, b.second) } }
                CardTop(language, hw, look != null, segment.text, kind, state, library.settings.frequencyStyle)
                CardContent(library, ctl, hw, line, more, { more = it })
                if (!more) alts?.let { AltRows(language, it) { h -> picked = h } }
                removable?.let { n -> Text("− " + tr("Remove card"), color = Colors.dim, fontFamily = LookFonts.mono, fontSize = 12.sp,
                    modifier = Modifier.clickable { WordMining.remove(app, library, ctl, n); onClose() }.padding(vertical = 4.dp)) }
            }
            CardBottom(kind, ctl, picker, added != null, rated, answered, queueBusy.value, hw?.reading.orEmpty().takeIf { (alts?.readings?.size ?: 0) > 0 },
                add, { added?.let { j -> WordMining.undo(app, library, ctl, j); added = null } }, rate, undoRate)
            Column(Modifier.fillMaxWidth().height(2.dp).background(Colors.accent)) {}
        }
    }
}

@Composable
private fun CardContent(library: Library, ctl: SceneController, hw: Headword?, line: Int, more: Boolean, setMore: (Boolean) -> Unit) {
    if (hw == null) return
    val choices = remember(hw) { WordChoices.japaneseChoices(library.yomitan, hw, SensePick.english(ctl.scene, line)) }
    val pictures = remember(hw) { hw.terms.any { t -> t.glossaries.any { library.yomitan.groupOf(Lang.JAPANESE, it.dict) == GlossaryHtml.PICTURES } } }
    val tall = (LocalConfiguration.current.screenHeightDp - 340).coerceAtLeast(160)
    if (more) {
        Text("▾ " + tr("less"), color = Colors.dim, fontFamily = LookFonts.mono, fontSize = 12.sp, modifier = Modifier.clickable { setMore(false) })
        NativeEntry(library, Lang.JAPANESE, hw, null, Modifier, tall, onOpen = {}, onTapText = { _, _ -> })
        return
    }
    if (pictures) NativeEntry(library, Lang.JAPANESE, hw, GlossaryHtml.PICTURES, Modifier, 220, onOpen = {}, onTapText = { _, _ -> })
    val first = choices.choices.getOrNull(choices.chosen)
    if (first == null) Text(tr("No entry in your dictionaries"), color = Colors.dim, fontFamily = LookFonts.mono, fontSize = 13.sp)
    else Column(Modifier.fillMaxWidth().background(block(6)).padding(horizontal = 12.dp, vertical = 10.dp)) {
        Text(first.label.substringBefore(": ").uppercase(), color = Colors.dim, fontSize = 11.sp, fontFamily = LookFonts.mono, letterSpacing = 1.sp)
        Text(first.gloss, color = Colors.text, fontSize = 18.sp, modifier = Modifier.padding(top = 4.dp))
    }
    val n = hw.terms.flatMap { it.glossaries }.map { it.dict }.distinct().size
    Text("${tr("Tap more")} · ${tr("%d dictionaries", n)}", color = Colors.dim, fontFamily = LookFonts.mono, fontSize = 12.sp,
        modifier = Modifier.clickable { setMore(true) }.padding(vertical = 4.dp))
}
