package io.github.pedrubik2000.kumapie.player

import io.github.pedrubik2000.kumapie.data.Scene

data class Song(val start: Double, val end: Double, val ending: Boolean)

const val SONG_PILL_S = 10.0
private const val LYRIC_JOIN_S = 8.0
private const val LYRIC_MIN_S = 30.0

fun lyricSongs(scenes: List<Scene>): List<Song> {
    val runs = ArrayList<Pair<Double, Double>>()
    for (s in scenes.filter { it.song }.sortedBy { it.start }) {
        val last = runs.lastOrNull()
        if (last != null && s.start - last.second <= LYRIC_JOIN_S) runs[runs.lastIndex] = last.first to maxOf(last.second, s.end)
        else runs += s.start to s.end
    }
    val spoken = scenes.filter { !it.song }
    val middle = spoken.getOrNull(spoken.size / 2)?.start ?: Double.MAX_VALUE
    return runs.filter { it.second - it.first >= LYRIC_MIN_S }.map { (a, b) -> Song(a, b, ending = a > middle) }
}

fun songAt(songs: List<Song>, pos: Double): Song? = songs.firstOrNull { pos >= it.start && pos < it.end - 1 }

fun lineAfter(starts: List<Double>, pos: Double, step: Double): Int? =
    starts.indexOfFirst { it > pos + 0.05 }.takeIf { it >= 0 && starts[it] - pos <= step }

fun lineBefore(starts: List<Double>, shown: Int, pos: Double, step: Double): Int? =
    (shown - 1).takeIf { it >= 0 && pos - starts[it] <= step }

val SKIP_MODES = listOf(io.github.pedrubik2000.kumapie.data.SKIP_OFF, io.github.pedrubik2000.kumapie.data.SKIP_OPENING, io.github.pedrubik2000.kumapie.data.SKIP_BOTH)

fun skipLabel(mode: String) = when (mode) {
    io.github.pedrubik2000.kumapie.data.SKIP_OPENING -> io.github.pedrubik2000.kumapie.i18n.tr("Opening")
    io.github.pedrubik2000.kumapie.data.SKIP_BOTH -> io.github.pedrubik2000.kumapie.i18n.tr("Opening + ending")
    else -> io.github.pedrubik2000.kumapie.i18n.tr("Off")
}

val STEP_SECONDS = listOf(5, 10, 15, 30)
