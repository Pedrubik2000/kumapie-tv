package io.github.pedrubik2000.kumapie.ui

import io.github.pedrubik2000.kumapie.data.Settings
import io.github.pedrubik2000.kumapie.data.SubtitleStyle
import io.github.pedrubik2000.kumapie.i18n.tr

class StyleRow(val group: String?, val label: String, val value: String, val note: String?, val step: (by: Int, wrap: Boolean) -> Unit)

fun subtitleStyleRows(settings: Settings, tv: Boolean): List<StyleRow> {
    val s = settings.subtitleStyle
    fun row(group: String?, label: String, options: List<String>, index: Int, note: String? = null, set: (SubtitleStyle, Int) -> SubtitleStyle) =
        StyleRow(group?.let { tr(it) }, tr(label), options[index.coerceIn(options.indices)], note) { by, wrap ->
            val next = SubtitleStyle.pick(options.size, index, by, wrap)
            if (next != index) settings.subtitleStyle = set(settings.subtitleStyle, next)
        }
    val fonts = JapaneseFonts.NAMES
    return listOf(
        StyleRow(null, tr("Font"), JapaneseFonts.label(settings.japaneseFont), null) { by, wrap ->
            val i = fonts.indexOf(settings.japaneseFont).coerceAtLeast(0)
            settings.japaneseFont = fonts[SubtitleStyle.pick(fonts.size, i, by, wrap)]
        },
        row(null, "Size", SubtitleStyle.SIZES.map { "$it%" }, SubtitleStyle.SIZES.indexOf(s.size)) { c, i -> c.copy(size = SubtitleStyle.SIZES[i]) },
        row(null, "Plain-word colour", listOf(tr("white"), tr("cream"), tr("pale yellow")), s.color) { c, i -> c.copy(color = i) },
        row(null, "Border", SubtitleStyle.BORDERS.map { if (it == 0) tr("none") else "$it dp" }, SubtitleStyle.BORDERS.indexOf(s.borderDp(tv))) { c, i -> c.copy(border = SubtitleStyle.BORDERS[i]) },
        row(null, "Position", listOf(tr("low"), tr("middle-low"), tr("middle")), s.position) { c, i -> c.copy(position = i) },
        row(null, "Background box", listOf(tr("off"), tr("light"), tr("dark")), s.boxIndex(tv)) { c, i -> c.copy(box = i) },
    )
}
