package io.github.pedrubik2000.kumapie.ui

import io.github.pedrubik2000.kumapie.data.Found
import io.github.pedrubik2000.kumapie.data.Mine

const val GENRES_SHOWN = 3

fun factLine(vararg parts: String?): String = parts.filterNot { it.isNullOrBlank() }.joinToString(" · ")

fun Mine.shown(): String = native.ifEmpty { romaji }

fun Mine.found() = Found("kitsu:$kitsuId", "anime", shown(), cover, year.takeIf { it > 0 }?.toString().orEmpty(), banner, "", "",
    genres.take(GENRES_SHOWN).joinToString(", "), average.takeIf { it > 0 }?.let { "%.1f".format(it / 10.0) }.orEmpty(), "", "")
