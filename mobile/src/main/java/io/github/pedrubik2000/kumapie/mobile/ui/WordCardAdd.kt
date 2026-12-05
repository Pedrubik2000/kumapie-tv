package io.github.pedrubik2000.kumapie.mobile.ui

import android.content.Context
import androidx.media3.ui.PlayerView
import io.github.pedrubik2000.kumapie.data.Lang
import io.github.pedrubik2000.kumapie.data.EpisodeDetail
import io.github.pedrubik2000.kumapie.data.Scene
import io.github.pedrubik2000.kumapie.data.Segment
import io.github.pedrubik2000.kumapie.lang.Japanese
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
import kotlinx.coroutines.Deferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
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

internal class Look(val forms: List<JapaneseLookup.Form>, val head: Headword?)

internal class Shot(val scene: Scene, val episode: EpisodeDetail, val line: Int, val look: Deferred<Look?>, val pcm: Deferred<PlayedAudio.Pcm?>) {
    @Volatile var picture: File? = null
}

internal fun shoot(library: Library, ctl: SceneController, language: Japanese, line: Int, offset: Int, segment: Segment, lemma: String): Shot {
    val scene = ctl.scene
    val cue = scene.cues[line]
    val reading = ctl.words[segment.word]?.reading.orEmpty()
    val (startMs, endMs) = Miner.lineMs(listOf(cue))
    val look = WordMining.scope.async(Dispatchers.Default) {
        val forms = runCatching { language.forms(cue.text, offset) }.getOrDefault(emptyList())
        Look(forms, WordCard.headword(forms, reading, segment.text, lemma) { language.yomitan.query(Lang.JAPANESE, it) })
    }
    return Shot(scene, ctl.episode, line, look, WordMining.scope.async(Dispatchers.IO) { PlayedAudio.now.range(startMs, endMs) })
}

internal suspend fun defaultsFor(app: Context, library: Library, ctl: SceneController, view: PlayerView?, shot: Shot, segment: Segment,
                                 key: String, head: suspend () -> Headword?, lemma: String): Miner.Request {
    val scene = shot.scene
    val cue = scene.cues[shot.line]
    val picture = shot.picture ?: runCatching { screenFrame(view, app.cacheDir, "card-${System.nanoTime()}.webp") }.getOrNull().also { shot.picture = it }
    val hw = head()
    val audio = withContext(Dispatchers.IO) {
        val dir = File(app.cacheDir, "mining").apply { mkdirs() }
        shot.pcm.await()?.let { pcm -> File(dir, "line-${System.nanoTime()}.wav").also { PlayedAudio.wav(pcm, it) } }
    }
    val word = withContext(Dispatchers.Default) {
        if (hw == null) Miner.Word(segment.text, key, lemma, "", reading = ctl.words[key]?.reading?.takeIf { it.isNotBlank() })
        else WordCard.japanese(library.languages.japanese.yomitan, hw, hw.expression.takeIf { it in cue.text } ?: segment.text, key, null, null, SensePick.english(scene, shot.line))
    }
    return Miner.Request(shot.episode, scene, shot.line, word, picture, audio)
}
