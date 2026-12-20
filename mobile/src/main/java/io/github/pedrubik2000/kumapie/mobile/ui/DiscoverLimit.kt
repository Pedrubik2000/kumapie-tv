package io.github.pedrubik2000.kumapie.mobile.ui

import androidx.compose.runtime.Composable
import io.github.pedrubik2000.kumapie.data.Found
import io.github.pedrubik2000.kumapie.data.Settings
import io.github.pedrubik2000.kumapie.ui.LIMIT_MAX

internal fun Found.browseKitsu(): String? = id.takeIf { it.startsWith("kitsu:") }?.removePrefix("kitsu:")?.takeIf { it.isNotEmpty() }

internal fun Found.withinLimit(limit: Int, band: (String) -> Int?): Boolean =
    limit <= 0 || browseKitsu()?.let(band)?.let { it < limit } != false

@Composable
internal fun browseFilter(limit: Int, titles: List<Found>): (Found) -> Boolean {
    val level = rememberLevelOf(null, titles.mapNotNull { it.browseKitsu() }.distinct())
    return { title -> title.withinLimit(limit) { level(it)?.band } }
}
