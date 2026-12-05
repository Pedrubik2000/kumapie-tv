package io.github.pedrubik2000.kumapie.mobile.ui

import android.content.Context
import androidx.media3.ui.PlayerView
import io.github.pedrubik2000.kumapie.data.Lang
import io.github.pedrubik2000.kumapie.data.Segment
import io.github.pedrubik2000.kumapie.lang.Headword
import io.github.pedrubik2000.kumapie.lang.JapaneseLookup
import io.github.pedrubik2000.kumapie.lang.Miner
import io.github.pedrubik2000.kumapie.lang.SensePick
import io.github.pedrubik2000.kumapie.lang.Tap
import io.github.pedrubik2000.kumapie.lang.WordCard
import io.github.pedrubik2000.kumapie.mobile.offline.Library
import io.github.pedrubik2000.kumapie.player.PlayedAudio
import io.github.pedrubik2000.kumapie.player.SceneController
import io.github.pedrubik2000.kumapie.player.screenFrame
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File

internal class Alts(val readings: List<Headword>, val shorter: List<Headword>, val words: List<Headword>)

private fun headwordsOf(terms: List<io.github.pedrubik2000.kumapie.lang.YomitanDictionaries.Term>) =
    terms.groupBy { it.expression to JapaneseLookup.hiragana(it.reading) }.map { (k, v) -> Headword(k.first, k.second, v) }

internal suspend fun alternatives(library: Library, hw: Headword, surface: String, lemma: String): Alts = withContext(Dispatchers.Default) {
    val ja = library.languages.japanese
    fun query(s: String) = ja.yomitan.query(Lang.JAPANESE, s)
    val readings = ja.readings(hw.expression).filter { it != hw.reading }
        .mapNotNull { r -> headwordsOf(query(hw.expression).filter { it.expression == hw.expression }).firstOrNull { it.reading == r } }
    val shorter = if (!matchMayBeWrong(hw.expression, surface, lemma)) emptyList()
    else shorterPieces(surface).mapNotNull { p -> headwordsOf(query(p).filter { it.expression == p }).firstOrNull() }
    val words = if (!JapaneseLookup.kana(hw.expression) || hw.reading.isEmpty()) emptyList()
    else ja.lookup(Tap(hw.reading, 0, hw.reading.length)).filter { it.expression != hw.expression && !JapaneseLookup.kana(it.expression) && it.reading == hw.reading }
    Alts(readings, shorter, words)
}

internal suspend fun defaultsFor(app: Context, library: Library, ctl: SceneController, view: PlayerView?, line: Int, segment: Segment,
                                 key: String, hw: Headword?, lemma: String): Miner.Request {
    val scene = ctl.scene
    val cue = scene.cues[line]
    val dir = File(app.cacheDir, "mining").apply { mkdirs() }
    val picture = runCatching { screenFrame(view, app.cacheDir, "card-${System.nanoTime()}.webp") }.getOrNull()
    val (startMs, endMs) = Miner.lineMs(listOf(cue))
    val audio = PlayedAudio.now.range(startMs, endMs)?.let { pcm -> File(dir, "line-${System.nanoTime()}.wav").also { PlayedAudio.wav(pcm, it) } }
    val word = withContext(Dispatchers.Default) {
        if (hw == null) Miner.Word(segment.text, key, lemma, "", reading = ctl.words[key]?.reading?.takeIf { it.isNotBlank() })
        else WordCard.japanese(library.languages.japanese.yomitan, hw, hw.expression.takeIf { it in cue.text } ?: segment.text, key, null, null, SensePick.english(scene, line))
    }
    return Miner.Request(ctl.episode, scene, line, word, picture, audio)
}
