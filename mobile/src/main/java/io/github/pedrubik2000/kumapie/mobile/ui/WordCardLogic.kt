package io.github.pedrubik2000.kumapie.mobile.ui

import io.github.pedrubik2000.kumapie.data.Lang
import io.github.pedrubik2000.kumapie.lang.Noise

internal enum class CardKind { ADD, RATE, KNOWN }

internal fun cardKind(state: String?, marked: Boolean) = when {
    state != null && state != "u" -> CardKind.RATE
    marked -> CardKind.KNOWN
    else -> CardKind.ADD
}

private const val PARTICLES = "はがをにのへでともやかて"

internal fun opensCard(surface: String, lang: Lang) = !Noise.isNoise(surface, lang) && !(surface.length == 1 && surface[0] in PARTICLES)

internal fun <T> folded(rows: List<T>, expanded: Boolean): Pair<List<T>, Int> =
    if (expanded || rows.size < 4) rows to 0 else rows.take(2) to rows.size - 2

internal fun shorterPieces(surface: String): List<String> = (surface.length - 1 downTo 1).map { surface.take(it) }

internal fun matchMayBeWrong(headword: String, surface: String, lemma: String) = headword != surface && headword != lemma

internal fun tapWord(ctl: io.github.pedrubik2000.kumapie.player.SceneController, picker: io.github.pedrubik2000.kumapie.player.WordPicker, line: Int, seg: Int): Boolean {
    val text = ctl.scene.cues.getOrNull(line)?.segments?.getOrNull(seg)?.text ?: return false
    if (!opensCard(text, ctl.lang) || (picker.isOpen && picker.line == line && picker.seg == seg)) return false
    val first = !picker.isOpen
    picker.tap(line, seg)
    return first
}
