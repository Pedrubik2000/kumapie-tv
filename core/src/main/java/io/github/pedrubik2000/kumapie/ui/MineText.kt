package io.github.pedrubik2000.kumapie.ui

import io.github.pedrubik2000.kumapie.data.BestForYou
import io.github.pedrubik2000.kumapie.data.Found
import io.github.pedrubik2000.kumapie.data.Mine
import io.github.pedrubik2000.kumapie.i18n.tr
import kotlin.math.floor

const val GENRES_SHOWN = 3

fun factLine(vararg parts: String?): String = parts.filterNot { it.isNullOrBlank() }.joinToString(" · ")

fun Mine.shown(): String = native.ifEmpty { romaji }

fun Mine.found() = Found("kitsu:$kitsuId", "anime", shown(), cover, year.takeIf { it > 0 }?.toString().orEmpty(), banner, "", "",
    genres.take(GENRES_SHOWN).joinToString(", "), average.takeIf { it > 0 }?.let { "%.1f".format(it / 10.0) }.orEmpty(), "", "")

fun scaleTo10(format: String): Double? = when (format) {
    "POINT_100" -> 0.1
    "POINT_10", "POINT_10_DECIMAL" -> 1.0
    "POINT_5" -> 2.0
    else -> null
}

fun whyLines(m: Mine, why: List<BestForYou.Why>, tenth: Double?): List<String> {
    val taste = why.take(2).mapNotNull { w ->
        val average = w.average * (tenth ?: 0.0)
        when {
            tenth != null && w.scored >= 2 && average >= 7 -> tr("You score %1\$s %2\$d+ on average", w.feature, floor(average).toInt())
            w.finished >= 2 -> tr("You finished %1\$d titles with %2\$s", w.finished, w.feature)
            else -> null
        }
    }
    val facts = listOfNotNull(
        m.average.takeIf { it >= 75 }?.let { tr("AniList %d", it) },
        m.episodes?.takeIf { it in 2..13 }?.let { tr("Short: %d episodes", it) },
    )
    return (taste + facts).take(3)
}
