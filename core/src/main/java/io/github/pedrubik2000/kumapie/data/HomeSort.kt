package io.github.pedrubik2000.kumapie.data

import android.content.SharedPreferences
import io.github.pedrubik2000.kumapie.i18n.tr

object HomeSort {
    const val WATCHING_KEY = "home_sort_watching"
    const val PLANNING_KEY = "home_sort_planning"

    enum class Sort(val id: String) {
        BEST("best"), RECENT("recent"), CATCH_UP("catch_up"), RATED("rated"), NEWEST("newest"), OLDEST("oldest"), ADDED("added"), SHORTEST("shortest");

        fun label(): String = when (this) {
            BEST -> tr("Best for you")
            RECENT -> tr("Most recent")
            CATCH_UP -> tr("Fewest to catch up")
            RATED -> tr("Best rated")
            NEWEST -> tr("Newest release")
            OLDEST -> tr("Oldest release")
            ADDED -> tr("Recently added")
            SHORTEST -> tr("Shortest first")
        }
    }

    val WATCHING = listOf(Sort.RECENT, Sort.CATCH_UP, Sort.RATED, Sort.NEWEST, Sort.OLDEST)
    val PLANNING = listOf(Sort.BEST, Sort.ADDED, Sort.RATED, Sort.NEWEST, Sort.OLDEST, Sort.SHORTEST)

    fun watching(prefs: SharedPreferences): Sort = read(prefs, WATCHING_KEY, WATCHING)
    fun planning(prefs: SharedPreferences): Sort = read(prefs, PLANNING_KEY, PLANNING)

    fun choose(prefs: SharedPreferences, watching: Boolean, sort: Sort) {
        prefs.edit().putString(if (watching) WATCHING_KEY else PLANNING_KEY, sort.id).apply()
    }

    private fun read(prefs: SharedPreferences, key: String, allowed: List<Sort>): Sort =
        allowed.firstOrNull { it.id == prefs.getString(key, null) } ?: allowed.first()

    fun left(m: Mine): Int? {
        val aired = if (m.nextEp > 0) m.nextEp - 1 else m.episodes ?: return null
        return (aired - m.progress).coerceAtLeast(0)
    }

    fun sort(list: List<Mine>, sort: Sort): List<Mine> = when (sort) {
        Sort.BEST -> list
        Sort.RECENT -> list.sortedByDescending { it.updatedAt }
        Sort.ADDED -> list.sortedByDescending { it.addedAt }
        Sort.CATCH_UP -> missingLast(list, ::left, descending = false)
        Sort.RATED -> missingLast(list, { m -> m.average.takeIf { it > 0 } }, descending = true)
        Sort.NEWEST -> missingLast(list, { m -> m.start.takeIf { it > 0 } }, descending = true)
        Sort.OLDEST -> missingLast(list, { m -> m.start.takeIf { it > 0 } }, descending = false)
        Sort.SHORTEST -> missingLast(list, { m -> m.episodes }, descending = false)
    }

    private fun missingLast(list: List<Mine>, value: (Mine) -> Int?, descending: Boolean): List<Mine> {
        val known = list.mapNotNull { m -> value(m)?.let { m to it } }
        val ordered = if (descending) known.sortedByDescending { it.second } else known.sortedBy { it.second }
        return ordered.map { it.first } + list.filter { value(it) == null }
    }

    fun line(m: Mine, sort: Sort): String? = when (sort) {
        Sort.RATED -> m.average.takeIf { it > 0 }?.let { "★ $it" }
        Sort.NEWEST, Sort.OLDEST -> (m.start / 10000).takeIf { it > 0 }?.toString()
        Sort.CATCH_UP -> left(m)?.let { tr("%d left", it) }
        Sort.SHORTEST -> m.episodes?.let { tr("%d ep", it) }
        Sort.BEST, Sort.RECENT, Sort.ADDED -> null
    }
}
