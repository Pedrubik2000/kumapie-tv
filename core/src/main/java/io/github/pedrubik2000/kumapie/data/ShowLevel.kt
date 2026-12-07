package io.github.pedrubik2000.kumapie.data

import io.github.pedrubik2000.kumapie.i18n.tr


fun ahead(s: Show) = s.episodes.filterNot { it.watched }

fun easyPercent(s: Show): Int? = ahead(s).filter { it.easy > 0 && it.scenes > 0 }.takeIf { it.isNotEmpty() }
    ?.let { eps -> eps.sumOf { it.easy } * 100 / eps.sumOf { it.scenes } }

fun levelLine(s: Show): String {
    val left = ahead(s).size
    if (left == 0) return tr("Finished")
    return easyPercent(s)?.let { tr("%1\$d%% easy · %2\$d left", it, left) } ?: tr("%d left", left)
}

fun continueRow(shows: List<Show>, streams: List<Pair<Show, Episode>> = emptyList()): List<Pair<Show, Episode>> =
    (shows.filter { it.kind != "reels" }.mapNotNull { s ->
        val partway = s.episodes.filter { !it.watched && partway(it.resume, it.duration) }.maxByOrNull { it.resumedAt }
        val last = s.episodes.filter { it.resumedAt > 0 }.maxByOrNull { it.resumedAt }
        val done = last != null && last !== partway && finished(last.watched, last.resume, last.duration)
        val next = if (done) s.episodes.drop(s.episodes.indexOf(last) + 1).firstOrNull { !it.watched } else null
        (next?.let { n -> n.copy(resume = n.resume?.takeIf { partway(it, n.duration) }, resumedAt = last!!.resumedAt) } ?: partway)
            ?.let { s to it }
    } + streams).sortedByDescending { it.second.resumedAt }

fun streamingRow(saved: List<Found>, playedAt: Map<String, Long>): List<Found> = saved.sortedByDescending { playedAt[it.id] ?: 0L }

const val RESUME_AFTER_S = 20.0

fun partway(at: Double?, duration: Double) = at != null && duration > 0 && at > RESUME_AFTER_S && duration - at > 120

fun finished(watched: Boolean, at: Double?, duration: Double) = watched || at != null && duration > 0 && duration - at <= 120

fun nearEnd(at: Double, duration: Double) = duration > 0 && (at >= duration * 0.9 || duration >= 600 && duration - at <= 120)

data class Watching(val id: String, val watched: Boolean, val resume: Double?, val duration: Double, val resumedAt: Long)

fun <T> nextUp(eps: List<T>, going: String?, w: (T) -> Watching): T? {
    val all = eps.map { it to w(it) }
    val at = all.indexOfFirst { it.second.id == going }
    val here = all.getOrNull(at)?.takeIf { !it.second.watched }
    val after = if (at >= 0 && here == null) all.drop(at + 1).firstOrNull { !it.second.watched } else null
    return (here ?: after
        ?: all.filter { !it.second.watched && partway(it.second.resume, it.second.duration) }.maxByOrNull { it.second.resumedAt }
        ?: all.firstOrNull { (_, e) -> !finished(e.watched, e.resume, e.duration) })?.first ?: eps.firstOrNull()
}

fun nextUp(eps: List<Episode>, going: String?): Episode? = nextUp(eps, going) { Watching(it.id, it.watched, it.resume, it.duration, it.resumedAt) }

@JvmName("nextUpJson")
fun nextUp(eps: List<org.json.JSONObject>, going: String?): org.json.JSONObject? =
    nextUp(eps, going) { Watching(it.optString("id"), it.optBoolean("watched"), null, 0.0, 0) }

val KINDS = listOf("anime" to "Anime", "shows" to "Shows", "movies" to "Movies", "youtube" to "YouTube")

fun libraryRows(shows: List<Show>): List<Pair<String, List<Show>>> {
    val easiest = compareBy<Show>({ ahead(it).isEmpty() }, { -(easyPercent(it) ?: -1) })
    val other = shows.filter { s -> s.kind != "reels" && KINDS.none { it.first == s.kind } }
    return KINDS.map { (k, label) -> label to shows.filter { it.kind == k }.sortedWith(easiest) } + ("Other" to other.sortedWith(easiest))
}

fun hoursMinutes(seconds: Double): String {
    val m = (seconds / 60).toInt()
    return when {
        m < 60 -> "$m min"
        m % 60 == 0 -> "${m / 60} h"
        else -> "${m / 60} h ${m % 60} min"
    }
}

fun streamFound(s: Show, e: Episode) = Found(s.id, if (e.number == null) "movie" else "series", s.title, s.poster, "")

fun streamQuery(s: Show, e: Episode) = mapOf("lang" to "ja", "type" to streamFound(s, e).type, "id" to e.id, "show" to s.title,
    "title" to (e.number?.let { "${s.title} $it" } ?: s.title))

fun shortTitle(title: String): String = title.substringBefore(": ").ifBlank { title }

val Show.shown: String get() = titleJa.ifEmpty { title }

fun resumeLine(e: Episode): String {
    val left = when {
        e.resume == null -> tr("Up next")
        e.duration <= 0 -> tr("At %d min", (e.resume / 60).toInt().coerceAtLeast(1))
        else -> tr("%d min left", ((e.duration - e.resume) / 60).toInt().coerceAtLeast(1))
    }
    val easy = if (e.easy > 0 && e.scenes > 0) e.easy * 100 / e.scenes else null
    return easy?.let { "$left · " + tr("%d%% easy", it) } ?: left
}

sealed interface Route {
    data object Player : Route
    data class Watch(val query: Map<String, String>) : Route
    data class Discover(val found: Found) : Route
}

fun route(show: Show, episode: Episode, hasPc: Boolean): Route = when {
    show.kind != "stream" -> Route.Player
    hasPc && episode.ready -> Route.Watch(streamQuery(show, episode))
    else -> Route.Discover(streamFound(show, episode))
}
