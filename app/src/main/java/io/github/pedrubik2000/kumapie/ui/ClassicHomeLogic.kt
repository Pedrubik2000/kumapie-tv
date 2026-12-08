package io.github.pedrubik2000.kumapie.ui

import androidx.compose.ui.graphics.Color
import io.github.pedrubik2000.kumapie.data.ContinueHidden
import io.github.pedrubik2000.kumapie.data.Episode
import io.github.pedrubik2000.kumapie.data.Found
import io.github.pedrubik2000.kumapie.data.LangTotal
import io.github.pedrubik2000.kumapie.data.Mine
import io.github.pedrubik2000.kumapie.data.Show
import io.github.pedrubik2000.kumapie.data.hoursMinutes
import io.github.pedrubik2000.kumapie.data.resumeLine
import io.github.pedrubik2000.kumapie.data.shortTitle
import io.github.pedrubik2000.kumapie.data.shown
import io.github.pedrubik2000.kumapie.i18n.tr

data class StripChip(val text: String, val current: Boolean)

fun episodeStrip(number: Int?, left: String, total: Int?): List<StripChip> {
    val n = number ?: return emptyList()
    val before = if (n > 1) listOf(StripChip(tr("Ep %d · watched", n - 1), false)) else emptyList()
    val after = (n + 1..n + 3).filter { total == null || it <= total }.map { StripChip(tr("Ep %d", it), false) }
    return before + StripChip(tr("Ep %d", n) + " · " + left, true) + after
}

fun Mine.statusName(): String = when (status) {
    "REPEATING" -> tr("Rewatching")
    "PLANNING" -> tr("Planning")
    else -> tr("Watching")
}

fun ListTarget.chips(): List<String> = listOfNotNull(
    if (mine.watching) tr("On AniList: %s", mine.statusName()) else null,
    if (mine.watching) mine.progressLine() else null,
    mine.average.takeIf { it > 0 }?.let { tr("AniList %d", it) },
)

fun HeroTarget.classicEyebrow(): String = when (this) {
    is ResumeTarget -> tr("Continue watching")
    is ContinueTarget -> tr("Continue watching") + " · " + tr("%1\$d of %2\$d", index + 1, of)
    is ListTarget -> if (mine.watching) tr("Watching on AniList") else tr("Planning on AniList") + " · " + tr("Not started")
    is FoundTarget -> ""
}.uppercase()
