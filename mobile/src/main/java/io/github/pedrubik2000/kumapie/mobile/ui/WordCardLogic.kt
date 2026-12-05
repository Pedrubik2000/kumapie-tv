package io.github.pedrubik2000.kumapie.mobile.ui

import io.github.pedrubik2000.kumapie.data.Lang
import io.github.pedrubik2000.kumapie.lang.Noise

internal enum class CardKind { ADD, RATE, KNOWN }

internal fun cardKind(state: String?, marked: Boolean) = when {
    state != null && state != "u" -> CardKind.RATE
    marked -> CardKind.KNOWN
    else -> CardKind.ADD
}

internal fun opensCard(surface: String, lang: Lang) = Noise.opensCard(surface, lang)

internal fun tapWord(ctl: io.github.pedrubik2000.kumapie.player.SceneController, picker: io.github.pedrubik2000.kumapie.player.WordPicker, line: Int, seg: Int): Boolean {
    val text = ctl.scene.cues.getOrNull(line)?.segments?.getOrNull(seg)?.text ?: return false
    if (!opensCard(text, ctl.lang) || (picker.isOpen && picker.line == line && picker.seg == seg)) return false
    val first = !picker.isOpen
    picker.tap(line, seg)
    return first
}
