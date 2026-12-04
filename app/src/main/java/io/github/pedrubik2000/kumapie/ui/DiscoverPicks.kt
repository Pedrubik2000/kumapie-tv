package io.github.pedrubik2000.kumapie.ui

import io.github.pedrubik2000.kumapie.data.Mine
import io.github.pedrubik2000.kumapie.i18n.tr

private fun formatName(format: String): String? = when (format) {
    "TV", "OVA", "ONA" -> format
    "MOVIE" -> tr("Movie")
    else -> null
}

internal fun pickFacts(m: Mine): String = factLine(formatName(m.format), ListTarget(m).facts(), m.average.takeIf { it > 0 }?.let { tr("AniList %d", it) })

internal fun duelFacts(m: Mine): String =
    factLine(m.episodes?.let { tr("%d ep", it) }, m.year.takeIf { it > 0 }?.toString(), m.average.takeIf { it > 0 }?.let { tr("AniList %d", it) })
