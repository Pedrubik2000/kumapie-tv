package io.github.pedrubik2000.kumapie.player

import android.media.AudioAttributes
import android.media.MediaPlayer
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import io.github.pedrubik2000.kumapie.data.Backend
import io.github.pedrubik2000.kumapie.data.Cue
import io.github.pedrubik2000.kumapie.data.LineDef
import io.github.pedrubik2000.kumapie.data.Segment
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch

class WordPicker(
    private val ctl: SceneController,
    private val api: Backend,
    private val scope: CoroutineScope,
) {
    data class Spot(val line: Int, val seg: Int)

    var isOpen by mutableStateOf(false)
        private set
    var line by mutableIntStateOf(0)
        private set
    var seg by mutableIntStateOf(0)
        private set
    var inDef by mutableStateOf(false)
        private set
    var defSeg by mutableIntStateOf(0)
        private set
    var cardOpen by mutableStateOf(false)
        private set
    private var lastOk = 0L

    private val audio = WordAudio(api)

    val selected: Segment? get() = ctl.scene.cues.getOrNull(line)?.segments?.getOrNull(seg)

    val definition: LineDef? get() = selected?.word?.let { ctl.scene.def(line, it) }

    val selectedInDef: Segment? get() = if (inDef) definition?.target?.getOrNull(defSeg) else null

    fun open(): Boolean {
        val spots = spots()
        if (spots.isEmpty() || ctl.cuesNow().isEmpty()) return false
        ctl.pause()
        isOpen = true
        landFirst(spots)
        return true
    }

    fun close() {
        isOpen = false
        inDef = false
        cardOpen = false
    }

    fun right(coloured: Boolean = false) = if (inDef) stepInDef(+1) else step(+1, coloured)
    fun left(coloured: Boolean = false) = if (inDef) stepInDef(-1) else step(-1, coloured)

    fun down() { if (inDef) inDef = false else changeLine(+1) }

    fun up() {
        if (inDef) return
        val spots = defSpots()
        if (cardOpen && spots.isNotEmpty()) {
            inDef = true
            defSeg = spots.first()
        } else {
            changeLine(-1)
        }
    }

    fun hearAgain() {
        if (!cardOpen) {
            openCard()
            return
        }
        val now = android.os.SystemClock.uptimeMillis()
        val def = definition
        val word = selected?.word
        if (def != null && word != null && now - lastOk < 1_500) {
            audio.play(api.definitionAudio(ctl.scene.source, ctl.scene.sourceLineOf(line), word))
            lastOk = 0L
            return
        }
        lastOk = now
        (selectedInDef ?: selected)?.let { audio.play(api.wordAudio(it.text, ctl.lang.code), it.text) }
    }


    fun tap(line: Int, seg: Int) {
        if (ctl.scene.cues.getOrNull(line)?.segments?.getOrNull(seg)?.word == null) return
        if (!isOpen) ctl.pause()
        isOpen = true
        land(Spot(line, seg))
        openCard()
    }

    fun tapInDef(seg: Int) {
        val segment = definition?.target?.getOrNull(seg) ?: return
        if (segment.word == null) return
        inDef = true
        defSeg = seg
        audio.play(api.wordAudio(segment.text, ctl.lang.code), segment.text)
    }

    fun hearWord() { (selectedInDef ?: selected)?.let { audio.play(api.wordAudio(it.text, ctl.lang.code), it.text) } }

    fun hearDefinition() {
        val word = selected?.word ?: return
        if (definition != null) audio.play(api.definitionAudio(ctl.scene.source, ctl.scene.sourceLineOf(line), word))
    }

    fun replayLine() = ctl.replayCue(line)

    fun toggleKnown() {
        val word = (selectedInDef ?: selected)?.word ?: return
        val now = ctl.words[word] ?: return
        val mark = !now.marked
        scope.launch {
            runCatching { api.markKnown(word, mark, ctl.scene.source) }.onSuccess { s ->
                ctl.words[word] = now.copy(status = s, marked = mark)
            }
        }
    }

    fun release() = audio.release()


    private fun status(spot: Spot): String? =
        ctl.scene.cues[spot.line].segments[spot.seg].let { s -> s.word?.let { ctl.words[it]?.shownFor(s.text) ?: "u" } }

    var stops: (String) -> Boolean = { true }
    var looked: (String) -> Unit = {}

    private fun spots(): List<Spot> = wordStops(ctl.scene.cues, Spot(line, seg).takeIf { isOpen }, ::status, stops)

    private fun step(by: Int, coloured: Boolean) {
        val here = Spot(line, seg)
        val spots = everyWord(ctl.scene.cues, stops).filter { !coloured || ctl.plainWords || it == here || status(it) != "k" }
        val i = spots.indexOf(Spot(line, seg))
        spots.getOrNull(if (i < 0) 0 else i + by)?.let(::land)
    }

    private fun changeLine(by: Int) {
        val spots = spots()
        val lines = spots.map { it.line }.distinct()
        val target = lines.getOrNull(lines.indexOf(line) + by) ?: return
        landFirst(spots.filter { it.line == target })
    }

    private fun landFirst(spots: List<Spot>) = land(if (ctl.plainWords) spots.first() else firstColoured(spots, ::status))

    private fun defSpots(): List<Int> =
        definition?.target?.mapIndexedNotNull { i, s -> if (s.word != null) i else null } ?: emptyList()

    private fun stepInDef(by: Int) {
        val spots = defSpots()
        val i = spots.indexOf(defSeg)
        spots.getOrNull(if (i < 0) 0 else i + by)?.let { defSeg = it }
    }

    private fun land(spot: Spot) {
        inDef = false
        cardOpen = false
        line = spot.line
        seg = spot.seg
    }

    private fun openCard() {
        val segment = selected ?: return
        cardOpen = true
        lastOk = 0L
        audio.play(api.wordAudio(segment.text, ctl.lang.code), segment.text)
        val word = segment.word ?: return
        looked(word)
        val scene = ctl.scene.source
        scope.launch {
            runCatching { api.lookup(word, scene) }.onSuccess { n ->
                ctl.words[word]?.let { ctl.words[word] = it.copy(lookups = n) }
            }
        }
    }
}

class WordAudio(private val backend: Backend? = null) {
    private var player: MediaPlayer? = null

    fun play(url: String, text: String? = null) {
        release()
        if (url.startsWith("tts:")) {
            backend?.speak(url.removePrefix("tts:"))
            return
        }
        player = MediaPlayer().apply {
            setAudioAttributes(AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_MEDIA)
                .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH).build())
            setOnPreparedListener { it.start() }
            setOnErrorListener { _, _, _ -> text?.let { backend?.speak(it) }; true }
            runCatching {
                setDataSource(url)
                prepareAsync()
            }.onFailure { text?.let { backend?.speak(it) } }
        }
    }

    fun release() {
        player?.release()
        player = null
    }
}

fun wordStops(cues: List<Cue>, here: WordPicker.Spot?, status: (WordPicker.Spot) -> String?, stops: (String) -> Boolean = { true }): List<WordPicker.Spot> =
    cues.flatMapIndexed { l, cue ->
        val all = everyWord(listOf(cue), stops).map { WordPicker.Spot(l, it.seg) }
        if (all.none { status(it).isRed() }) all else all.filter { status(it) != "k" || it == here }
    }

fun everyWord(cues: List<Cue>, stops: (String) -> Boolean = { true }): List<WordPicker.Spot> =
    cues.flatMapIndexed { l, cue -> cue.segments.indices.filter { cue.segments[it].word != null && stops(cue.segments[it].text) }.map { WordPicker.Spot(l, it) } }

fun firstColoured(spots: List<WordPicker.Spot>, status: (WordPicker.Spot) -> String?): WordPicker.Spot =
    spots.firstOrNull { status(it) != "k" } ?: spots.first()

private fun String?.isRed() = this == "u" || this == "b"
