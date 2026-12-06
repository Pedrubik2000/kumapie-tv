package io.github.pedrubik2000.kumapie.ui

import androidx.compose.runtime.Composable
import androidx.compose.runtime.State
import androidx.compose.runtime.produceState
import androidx.compose.ui.platform.LocalContext
import io.github.pedrubik2000.kumapie.data.Discovery
import io.github.pedrubik2000.kumapie.data.Episode
import io.github.pedrubik2000.kumapie.data.Found
import io.github.pedrubik2000.kumapie.data.Mine
import io.github.pedrubik2000.kumapie.data.SavedMeta
import io.github.pedrubik2000.kumapie.data.Show
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

internal val LOCAL_LISTS = listOf(LibraryList.WATCHING, LibraryList.COMPLETED, LibraryList.PLANNING)

internal fun localFilters(f: LibraryFilters) = LibraryFilters(limit = f.limit, sort = f.sort, query = f.query)

internal fun localMine(saved: List<Found>, going: List<Pair<Show, Episode>>, played: Map<String, Long>, episodes: (String) -> Int?): List<Mine> {
    val next = going.associate { (s, e) -> s.id to e }
    val shows = saved + going.map { (s, e) -> Found(s.id, if (e.id == s.id) "movie" else "series", s.title, s.poster, "", nameJa = s.titleJa) }
    return shows.distinctBy { it.id }.filter { it.id.startsWith("kitsu:") && it.id.removePrefix("kitsu:").toIntOrNull() != null }
        .sortedByDescending { played[it.id] ?: next[it.id]?.resumedAt ?: 0L }
        .map { f ->
            val kitsu = f.id.removePrefix("kitsu:")
            val total = episodes(f.id)
            val e = next[f.id]?.takeIf { e -> e.resume != null || total == null || (e.number ?: 0) <= total }
            val status = when { e != null -> "CURRENT"; f.id in played || f.id in next -> "COMPLETED"; else -> "PLANNING" }
            val progress = when (status) { "CURRENT" -> (e?.number ?: 1) - 1; "COMPLETED" -> total ?: 0; else -> 0 }
            Mine(-kitsu.toInt(), kitsu, f.nameJa, f.name, f.poster, "", if (f.type == "movie") "MOVIE" else "TV", total, status, progress,
                0.0, 0, emptyList(), f.year.take(4).toIntOrNull() ?: 0)
        }
}

@Composable
internal fun rememberLocal(api: Discovery): State<List<Mine>?> {
    val context = LocalContext.current
    return produceState<List<Mine>?>(null, api) {
        value = withContext(Dispatchers.IO) {
            runCatching { localMine(api.saved(), api.going(), api.playedAt()) { id -> SavedMeta.episodeIds(context, id).size.takeIf { it > 0 } } }
                .getOrDefault(emptyList())
        }
    }
}
