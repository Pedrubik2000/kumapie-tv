package io.github.pedrubik2000.kumapie.ui

import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.padding
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import io.github.pedrubik2000.kumapie.lang.minedNote
import io.github.pedrubik2000.kumapie.lang.removeMined
import io.github.pedrubik2000.kumapie.lang.alternatives
import io.github.pedrubik2000.kumapie.lang.longer
import io.github.pedrubik2000.kumapie.lang.Alts
import io.github.pedrubik2000.kumapie.lang.PersonalDictionary
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.sp
import androidx.tv.material3.Text
import io.github.pedrubik2000.kumapie.data.Lang
import io.github.pedrubik2000.kumapie.data.Settings
import io.github.pedrubik2000.kumapie.i18n.tr
import io.github.pedrubik2000.kumapie.lang.CardDefinition
import kumahub.glossary.GlossaryNodes
import io.github.pedrubik2000.kumapie.lang.Headword
import io.github.pedrubik2000.kumapie.player.SceneController
import io.github.pedrubik2000.kumapie.player.WordPicker
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.delay
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext

internal object TvLookAhead {
    const val REST_MS = 150L
    private val scope = kotlinx.coroutines.CoroutineScope(kotlinx.coroutines.SupervisorJob() + Dispatchers.IO)
    private var spot: List<Any?>? = null
    private var job: kotlinx.coroutines.Deferred<Headword?>? = null

    @Synchronized fun of(ctl: SceneController, line: Int, seg: Int): kotlinx.coroutines.Deferred<Headword?>? {
        val cue = ctl.scene.cues.getOrNull(line) ?: return null
        val segment = cue.segments.getOrNull(seg) ?: return null
        val key = segment.word ?: return null
        val now = listOf(System.identityHashCode(ctl.scene), line, seg, TvMining.yomitan.version)
        job?.takeIf { spot == now }?.let { return it }
        val word = ctl.words[key]
        val lemma = ctl.scene.def(line, key)?.lemma?.takeIf { it.isNotBlank() } ?: word?.lemma?.takeIf { it.isNotBlank() }
        val text = cue.text
        val offset = cue.segments.take(seg).sumOf { it.text.length }
        spot = now
        return scope.async {
            runCatching { io.github.pedrubik2000.kumapie.lang.WordCard.japaneseHeadwords(TvMining.languages.japanese, text, offset, segment.text, lemma ?: key, word?.reading.orEmpty(), key in ctl.episode.portraits).firstOrNull() }
                .onFailure { android.util.Log.w("kumapie", "word lookup failed: $it") }.getOrNull()
        }.also { job = it }
    }
}

@Composable
fun TvLookAheadEffect(settings: Settings, ctl: SceneController, picker: WordPicker) {
    val context = LocalContext.current
    LaunchedEffect(picker.line, picker.seg, ctl.scene) {
        delay(TvLookAhead.REST_MS)
        TvMining.languages(context, settings)
        if (TvMining.fetching == null && TvMining.yomitan.of(Lang.JAPANESE).isNotEmpty()) TvLookAhead.of(ctl, picker.line, picker.seg)
    }
}

@Composable
internal fun TvJapaneseCard(settings: Settings, ctl: SceneController, picker: WordPicker, anchor: Rect, ui: TvCardState, rating: TvRating) {
    val context = LocalContext.current
    val segment = picker.selected ?: return
    val key = segment.word ?: return
    val word = ctl.words[key] ?: io.github.pedrubik2000.kumapie.data.Word("u", "")
    var hw by remember(picker.line, picker.seg) { mutableStateOf<Headword?>(null) }
    var sections by remember(picker.line, picker.seg) { mutableStateOf<List<DictSection>?>(null) }
    var status by remember { mutableStateOf<String?>(null) }
    DisposableEffect(Unit) { onDispose { ui.open = false; ui.more = false; ui.reset() } }
    val message = status ?: when { sections == null -> tr("Looking it up…"); sections?.isEmpty() == true -> tr("Not in your %s dictionaries.", ctl.lang.displayName); else -> null }
    val used = ui.used
    val head = used ?: hw
    CompactCard(settings, anchor, ui, rating, TvCardWord(head?.expression ?: word.lemma.ifBlank { segment.text }, head?.reading?.takeIf { it.isNotBlank() } ?: word.reading,
        ui.alts?.let { it.readings.isNotEmpty() || it.words.isNotEmpty() } == true, cardState(word, segment.text), settings.japaneseFont,
        if (used != null) "" else (ctl.scene.meanings[key] ?: word.meaning).substringAfter(" = ").trim(), head?.pitches?.flatMap { it.second }?.firstOrNull(),
        head?.frequencies.orEmpty(), settings.frequencyStyle, ctl.episode.portraits[key].takeIf { used == null },
        head?.terms?.flatMap { it.glossaries }?.firstNotNullOfOrNull { io.github.pedrubik2000.kumapie.lang.YomitanDictionaries.who(it.raw) }.orEmpty(), word.card != null && word.card != "u", TvMining.languages.of(ctl.lang).known.minedNote(key) != null),
        message, if (used != null) ui.info[altKey(used)].orEmpty() else sections.orEmpty())
    LaunchedEffect(picker.line, picker.seg) {
        ui.open = false
        ui.more = false
        ui.reset()
        val t0 = android.os.SystemClock.elapsedRealtime()
        TvMining.languages(context, settings)
        val y = TvMining.yomitan
        if (y.of(Lang.JAPANESE).isEmpty()) TvMining.fetchJapanese(context, settings)
        while (TvMining.fetching != null) { status = TvMining.fetching; delay(2_000) }
        status = null
        val found = (TvLookAhead.of(ctl, picker.line, picker.seg) ?: return@LaunchedEffect).await()
        hw = found
        val tFound = android.os.SystemClock.elapsedRealtime()
        val tShown = android.os.SystemClock.elapsedRealtime()
        sections = if (found == null) emptyList() else withContext(Dispatchers.IO) { dictSections(found, y.of(Lang.JAPANESE)) }
        ui.more = moreMeanings(sections.orEmpty()) > 0
        if (found != null) {
            val lemma = ctl.scene.def(picker.line, key)?.lemma?.takeIf { it.isNotBlank() } ?: word.lemma.takeIf { it.isNotBlank() } ?: key
            val ja = TvMining.languages.japanese
            val cue = ctl.scene.cues[picker.line]
            val near = alternatives(ja, found, segment.text, lemma)
            val others = Alts(near.readings, near.shorter, near.words, longer(ja, cue.text, cue.segments.take(picker.seg).sumOf { it.text.length }, segment.text, found))
            ui.info = withContext(Dispatchers.IO) { (others.longer + others.shorter + others.readings + others.words).associate { coroutineContext.ensureActive(); altKey(it) to dictSections(it, y.of(Lang.JAPANESE)) } }
            ui.alts = others
        }
        android.util.Log.i("kumapie", "word card: found in ${tFound - t0} ms, readings ${tShown - tFound}, definition ${android.os.SystemClock.elapsedRealtime() - tShown}")
    }
}

private fun dictSections(found: Headword, dicts: List<io.github.pedrubik2000.kumapie.lang.YomitanDictionaries.Dict>): List<DictSection> {
    val byDict = LinkedHashMap<String, MutableList<String>>()
    for (t in found.terms) for (g in t.glossaries) byDict.getOrPut(g.dict) { ArrayList() }.let { if (g.raw !in it) it += g.raw }
    val budget = GlossaryNodes.Budget(GlossaryNodes.MAX_CARD_CHARS, GlossaryNodes.MAX_CARD_BLOCKS)
    return DictOrder.sorted(byDict.keys.toList(), dicts.map { it.folder }, { t -> dicts.firstOrNull { it.title == t }?.folder.orEmpty() }, { it }).sortedBy { it != PersonalDictionary.TITLE }.map { d ->
        val blocks = byDict.getValue(d).flatMap { raw -> GlossaryNodes.build(raw, budget) }
        val tags = blocks.flatMap { b -> b.runs.filter { it.pill }.map { it.text.trim() } }.filter { it.isNotEmpty() }.distinct().take(MAX_TAGS).joinToString(", ")
        val lines = GlossaryNodes.meaningLines(blocks).filter { it != found.expression }
        DictSection(dictLabel(d), tags, lines)
    }.filter { it.lines.isNotEmpty() }
}

private const val MAX_TAGS = 5

private fun dictLabel(title: String): String {
    val name = Regex("[A-Za-z]+").find(title)?.value?.let { if (it.any(Char::isUpperCase)) it else it.replaceFirstChar(Char::uppercase) } ?: title.take(16)
    val lang = when {
        title.contains("es-jp", true) || title.contains("spanish", true) -> " ES"
        title.contains("en-jp", true) -> " EN"
        else -> ""
    }
    return name + lang
}

internal class DictSection(val title: String, val tags: String, val lines: List<String>) {
    val head: String get() = if (tags.isEmpty()) title else "$title · $tags"
}

internal fun moreMeanings(sections: List<DictSection>): Int =
    sections.sumOf { it.lines.size } - minOf(CLOSED_LINES, sections.firstOrNull()?.lines?.size ?: 0)

internal const val CLOSED_LINES = 2

private var dictionaryStep: ((Int) -> Boolean)? = null

fun scrollTvDictionaries(dir: Int): Boolean = dictionaryStep?.invoke(dir) ?: false

internal fun setDictionaryStep(step: ((Int) -> Boolean)?) { dictionaryStep = step }

internal fun clearDictionaryStep(step: (Int) -> Boolean) { if (dictionaryStep === step) dictionaryStep = null }

@Composable
internal fun MoreLine(sections: List<DictSection>, walks: Boolean = false, focused: Boolean = false) {
    val next = sections.getOrNull(1)?.title ?: sections.firstOrNull()?.title ?: return
    Text("$next · ${tr("%d more meanings", moreMeanings(sections))} · ${if (walks) "OK" else "↓"} ${tr("opens")}", color = if (focused) Color.Black else Colors.dim, fontFamily = LookFonts.mono, fontSize = 11.sp,
        modifier = if (focused) Modifier.background(Colors.accent).padding(horizontal = 4.dp) else Modifier)
}
