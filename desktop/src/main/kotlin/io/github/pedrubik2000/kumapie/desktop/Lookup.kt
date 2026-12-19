package io.github.pedrubik2000.kumapie.desktop

import io.github.pedrubik2000.kumapie.i18n.tr
import androidx.compose.foundation.background
import androidx.compose.foundation.combinedClickable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.Alignment
import androidx.compose.ui.input.pointer.PointerIcon
import androidx.compose.ui.input.pointer.pointerHoverIcon
import io.github.pedrubik2000.kumapie.data.Settings
import io.github.pedrubik2000.kumapie.lang.AudioSources
import io.github.pedrubik2000.kumapie.lang.FastAudio
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import kotlin.concurrent.thread
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.pedrubik2000.kumapie.data.Lang
import io.github.pedrubik2000.kumapie.data.Word
import io.github.pedrubik2000.kumapie.lang.CardDefinition
import io.github.pedrubik2000.kumapie.lang.GlossaryHtml
import io.github.pedrubik2000.kumapie.lang.Headword
import io.github.pedrubik2000.kumapie.lang.dictionaryEngineError
import io.github.pedrubik2000.kumapie.lang.JapaneseLookup
import io.github.pedrubik2000.kumapie.lang.SensePick
import io.github.pedrubik2000.kumapie.lang.WordChoices
import io.github.pedrubik2000.kumapie.lang.YomitanDictionaries
import io.github.pedrubik2000.kumapie.player.SceneController
import io.github.pedrubik2000.kumapie.ui.FrequencyLine
import io.github.pedrubik2000.kumapie.ui.WordStatus
import io.github.pedrubik2000.kumapie.ui.block

internal object PcDicts {
    val yomitan: YomitanDictionaries by lazy { YomitanDictionaries.get(Japanese.context) }
    val finder by lazy { JapaneseLookup(Japanese.model, yomitan) }
}

internal object PcWordAudio {
    private val player by lazy { Vlc.factory.mediaPlayers().newMediaPlayer() }

    fun candidates(hw: Headword, all: Boolean): List<AudioSources.Candidate> {
        val order = AudioSources.on(Settings(Japanese.context).prefs.getString(AudioSources.KEY, null))
        val (e, r) = hw.expression to hw.reading
        return AudioSources.gather(order, mapOf(
            AudioSources.PACK to { AudioSources.packCandidates(AudioSources.pack(FastAudio.dir(Japanese.context)), e, r) },
            AudioSources.HUB to { hubAudio(e, r, all) },
            AudioSources.JPOD to { AudioSources.jpodCandidates(e, r) },
        ), all)
    }

    @Synchronized fun play(hw: Headword, c: AudioSources.Candidate, i: Int = 0) {
        val bytes = runCatching { c.bytes() }.getOrNull() ?: return
        val key = "${hw.expression}|${hw.reading}|$i".hashCode().toUInt().toString(16)
        player.controls().stop()
        val f = File(File(Japanese.context.cacheDir, "ja-audio").apply { mkdirs() }, "pc-$key.${c.ext}")
        if (runCatching { f.writeBytes(bytes) }.isSuccess) player.media().play(f.absolutePath)
    }
}

internal object PcLookup {
    class Entry(val head: Headword?, val choices: WordChoices.Choices?) {
        val gloss get() = choices?.choices?.getOrNull(choices.chosen)?.gloss.orEmpty()
    }

    fun look(ctl: SceneController, line: Int, seg: Int): Entry {
        if (dictionaryEngineError() != null) return Entry(null, null)
        val cue = ctl.scene.cues[line]
        val segment = cue.segments[seg]
        val key = segment.word.orEmpty()
        val word = ctl.words[key]
        val lemma = ctl.scene.def(line, key)?.lemma?.takeIf { it.isNotBlank() } ?: word?.lemma?.takeIf { it.isNotBlank() } ?: key
        if (key in ctl.episode.portraits) JapaneseLookup.nameHeadword(PcDicts.yomitan, segment.text, key, PcCharacters.series)?.let { return Entry(it, WordChoices.japaneseChoices(PcDicts.yomitan, it, SensePick.english(ctl.scene, line))) }
        val offset = cue.segments.take(seg).sumOf { it.text.length }
        val forms = if (Japanese.model.isReady) runCatching { PcDicts.finder.forms(cue.text, offset) }.getOrDefault(emptyList()) else emptyList()
        val head = WordChoices.headword(forms, word?.reading.orEmpty(), segment.text, lemma) { PcDicts.yomitan.query(Lang.JAPANESE, it) }
        return Entry(head, head?.let { WordChoices.japaneseChoices(PcDicts.yomitan, it, SensePick.english(ctl.scene, line)) })
    }

    fun card(e: Entry, surface: String, sentence: String): Pair<String, String?>? {
        val hw = e.head?.takeIf { dictionaryEngineError() == null } ?: return null
        val written = hw.expression.takeIf { it in sentence } ?: surface
        val formOf = hw.expression.takeIf { written != hw.expression }
        val kanji = written.any { it.code in 0x3400..0x9FFF }
        val definition = CardDefinition.find(PcDicts.yomitan, written, hw.reading.takeIf { kanji })
            ?: formOf?.let { CardDefinition.find(PcDicts.yomitan, it, null) }
        return (definition?.second ?: GlossaryHtml.esc(e.gloss)) to e.choices?.monos?.firstOrNull()?.gloss
    }
}

@Composable
internal fun ColumnScope.LookupBody(entry: PcLookup.Entry?, surface: String, word: Word) {
    val hw = entry?.head
    if (hw == null) {
        Line(surface, Look.mincho(34.sp))
        Line(if (entry == null) tr("Dictionaries loading…") else tr("No entry in your dictionaries"), Look.mono)
        if (entry != null && PcDicts.yomitan.all.value.none { it.enabled }) Line(tr("No dictionaries yet: get them in Settings › Dictionaries & word audio."), Look.mono)
        return
    }
    val downsteps = hw.pitches.flatMap { it.second }.distinct()
    val kana = hw.reading.ifBlank { hw.expression }
    if (kana != hw.expression || downsteps.isNotEmpty()) PitchReading(kana, downsteps.firstOrNull())
    var heard by remember(hw) { mutableStateOf<List<AudioSources.Candidate>?>(null) }
    var listing by remember(hw) { mutableStateOf(false) }
    Row(verticalAlignment = Alignment.Bottom, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        Line(hw.expression, Look.mincho(34.sp))
        Line(tr("▶ say"), Look.mono, Modifier.padding(bottom = 6.dp).pointerHoverIcon(PointerIcon.Hand).combinedClickable(onLongClick = { listing = true }) {
            thread(isDaemon = true) { PcWordAudio.candidates(hw, all = false).firstOrNull()?.let { PcWordAudio.play(hw, it) } }
        })
    }
    if (listing) {
        LaunchedEffect(hw) { heard = withContext(Dispatchers.IO) { PcWordAudio.candidates(hw, all = true) } }
        Column(Modifier.fillMaxWidth().background(block(6)).padding(horizontal = 12.dp, vertical = 8.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            val got = heard
            when {
                got == null -> Line(tr("Looking it up…"), Look.mono)
                got.isEmpty() -> Line(tr("No recording found"), Look.mono)
                else -> got.forEachIndexed { i, c -> Line("▶ ${c.name}", Look.mono, Modifier.clicks { thread(isDaemon = true) { PcWordAudio.play(hw, c, i) } }) }
            }
        }
    }
    val settings = remember { Settings(Japanese.context) }
    FrequencyLine(hw.frequencies, settings.frequencyStyle, hw.expression.any { it in '一'..'鿿' || it == '々' }, 12.sp)
    WordStatus(word, surface)
    var more by remember(entry) { mutableStateOf(false) }
    val first = entry.choices?.let { it.choices.getOrNull(it.chosen) }
    val glossaries = hw.terms.flatMap { it.glossaries }.groupBy { it.dict }
    if (more) {
        Line(tr("▾ less"), Look.mono, Modifier.clicks { more = false })
        Column(Modifier.heightIn(max = 360.dp).verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            glossaries.entries.forEachIndexed { i, (dict, entries) ->
                val key = "popup_open_$dict"
                var open by remember(hw, dict) { mutableStateOf(settings.prefs.getBoolean(key, i < 2)) }
                Column(Modifier.fillMaxWidth().background(block(6)).padding(horizontal = 12.dp, vertical = 10.dp), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                    Caps((if (open) "▾ " else "▸ ") + WordChoices.shortDictName(dict), Modifier.fillMaxWidth().clicks {
                        open = !open
                        settings.prefs.edit().putBoolean(key, open).apply()
                    })
                    if (open) entries.flatMap { it.senses }.forEach { Line(it, Look.body.copy(fontSize = 16.sp), maxLines = 6) }
                }
            }
        }
        return
    }
    if (first == null) Line(tr("No entry in your dictionaries"), Look.mono)
    else Column(Modifier.fillMaxWidth().background(block(6)).padding(horizontal = 12.dp, vertical = 10.dp)) {
        Caps(first.label.substringBefore(": "))
        Line(first.gloss, Look.body.copy(fontSize = 18.sp), Modifier.padding(top = 4.dp), maxLines = 4)
    }
    Line(if (glossaries.size == 1) tr("Tap more · 1 dictionary") else tr("Tap more · %d dictionaries", glossaries.size), Look.mono, Modifier.clicks { more = true }.padding(vertical = 4.dp))
}

@Composable
private fun PitchReading(reading: String, downstep: Int?) {
    Row {
        JapaneseLookup.morae(reading).forEachIndexed { i, m ->
            val high = downstep != null && JapaneseLookup.high(i, downstep)
            val drop = downstep != null && downstep > 0 && i == downstep - 1
            Line(m, Look.body.copy(color = Look.muted, fontSize = 20.sp), Modifier.padding(top = 4.dp).drawBehind {
                if (high) drawLine(Look.accent, Offset(0f, 0f), Offset(size.width, 0f), 3f)
                if (drop) drawLine(Look.accent, Offset(size.width, 0f), Offset(size.width, size.height * 0.45f), 3f)
            })
        }
    }
}
