package io.github.pedrubik2000.kumapie.player

import io.github.pedrubik2000.kumapie.data.Cue
import io.github.pedrubik2000.kumapie.data.Line

fun SceneController.cuesNow(): List<Cue> = shownAt().let { t -> nearScenes().flatMap { s -> s.cues.filter { t >= it.start && t < it.end } }.sortedBy { it.start } }

fun SceneController.englishNow(): List<Line> {
    val held = if (!playing && heldEnd >= 0) cuesNow() else emptyList()
    val t = shownAt()
    return nearScenes().flatMap { s ->
        s.english.filter { l -> if (held.isEmpty()) t >= l.start && t < l.end else held.any { minOf(l.end, it.end) - maxOf(l.start, it.start) > (l.end - l.start) / 2 } }
    }.sortedBy { it.start }
}

private fun SceneController.shownAt(): Double = preview.time ?: if (!playing && heldEnd >= 0) heldEnd - 0.01 else position

private fun SceneController.nearScenes() = (index - 1..index + 1).mapNotNull(scenes::getOrNull)
