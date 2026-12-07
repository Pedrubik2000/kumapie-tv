package io.github.pedrubik2000.kumapie.ui

import io.github.pedrubik2000.kumapie.data.fileUsed
import io.github.pedrubik2000.kumapie.lang.LoggedWord
import io.github.pedrubik2000.kumapie.player.SceneController
import io.github.pedrubik2000.kumapie.player.WordPicker

internal fun loggedWord(ctl: SceneController, picker: WordPicker, word: String): LoggedWord {
    val cue = ctl.scene.cues.getOrNull(picker.line)
    return LoggedWord(word, cue?.text.orEmpty(), ctl.words[word]?.meaning.orEmpty(), ctl.episode.id, ctl.episode.show, ctl.episode.title,
        cue?.start ?: ctl.scene.start, 0L, 0, false)
}

internal fun playableQuery(context: android.content.Context, episode: String): Map<String, String>? =
    episode.takeIf { io.github.pedrubik2000.kumapie.data.StreamedEpisode.isOne(it) }?.let { io.github.pedrubik2000.kumapie.data.Settings(context).prefs.fileUsed(io.github.pedrubik2000.kumapie.data.StreamedEpisode.addonId(it)) }
