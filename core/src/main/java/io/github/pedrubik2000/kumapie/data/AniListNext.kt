package io.github.pedrubik2000.kumapie.data

import android.content.SharedPreferences
import io.github.pedrubik2000.kumapie.i18n.tr
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject

object AniListNext {
    class Head(val media: Int, val banner: String, val cover: String, val native: String, val romaji: String, val format: String, val episodes: Int?, val year: String)

    class Poster(val found: Found, val romaji: String, val meta: String, val watched: Boolean)

    private const val DAY_MS = 86_400_000L
    private const val MAX_NODES = 100
    private const val PAGE = 50
    private const val PICKS = 6
    private const val PV_MINUTES = 5
    private val WALK = setOf("SEQUEL", "PREQUEL", "SIDE_STORY", "PARENT", "SPIN_OFF", "SUMMARY", "ALTERNATIVE")
    private const val LITE = "id type format episodes startDate{year month day} title{romaji native} coverImage{extraLarge} averageScore mediaListEntry{status}"
    private const val NODE = "$LITE duration relations{edges{relationType node{id type}}}"

    private fun edges(node: JSONObject): List<Pair<Int, String>> = node.optJSONObject("relations")?.optJSONArray("edges")?.objects().orEmpty()
        .filter { it.optString("relationType") in WALK && it.getJSONObject("node").optString("type") == "ANIME" }
        .map { it.getJSONObject("node").getInt("id") to it.optString("relationType") }

    fun walkIds(node: JSONObject): List<Int> = edges(node).map { it.first }

    private fun rankOf(relation: String) = when (relation) { "SEQUEL" -> 0; "PREQUEL" -> 2; else -> 1 }

    private fun dateOf(n: JSONObject): Int {
        val d = n.optJSONObject("startDate") ?: return Int.MAX_VALUE
        val year = d.optInt("year").takeIf { it > 0 } ?: return Int.MAX_VALUE
        return year * 10_000 + (d.optInt("month").takeIf { it > 0 } ?: 12) * 100 + (d.optInt("day").takeIf { it > 0 } ?: 31)
    }

    private fun worth(n: JSONObject): Boolean {
        val t = n.optJSONObject("title")
        val name = listOf("romaji", "native").joinToString(" ") { t?.optString(it).orEmpty() }
        val short = n.optInt("episodes") <= 1 && n.has("duration") && !n.isNull("duration") && n.optInt("duration") <= PV_MINUTES
        return n.optString("format") != "MUSIC" && !short && !name.contains("Recap", ignoreCase = true) && !name.contains("総集編")
    }

    fun order(nodes: Map<Int, JSONObject>, from: Int): List<JSONObject> {
        val at = nodes[from]?.let(::dateOf) ?: return emptyList()
        return nodes.values.filter { it.getInt("id") != from && worth(it) && dateOf(it) > at }.sortedBy(::dateOf)
    }

    private fun pageOf(ids: List<Int>, token: String): List<JSONObject> =
        AniList.gql(token, "query(\$ids:[Int]){Page(perPage:50){media(id_in:\$ids,type:ANIME){$NODE}}}", JSONObject().put("ids", JSONArray(ids)))
            .getJSONObject("Page").getJSONArray("media").objects()

    fun walk(from: Int, fetch: (List<Int>) -> List<JSONObject>): Map<Int, JSONObject> {
        val seen = LinkedHashMap<Int, JSONObject>()
        var frontier = listOf(from)
        while (frontier.isNotEmpty() && seen.size < MAX_NODES) {
            val found = frontier.take(MAX_NODES - seen.size).chunked(PAGE).flatMap(fetch)
            found.forEach { seen[it.getInt("id")] = it }
            val ranks = HashMap<Int, Int>()
            found.flatMap(::edges).filter { it.first !in seen }.forEach { (id, relation) -> ranks.merge(id, rankOf(relation), ::minOf) }
            frontier = ranks.entries.sortedBy { it.value }.map { it.key }
        }
        return seen
    }

    private fun title(m: JSONObject, field: String) = m.optJSONObject("title")?.optString(field)?.takeIf { it.isNotEmpty() && it != "null" }

    private fun kind(format: String) = when (format) { "MOVIE" -> tr("Movie"); "SPECIAL" -> tr("Special"); else -> format.replace('_', ' ') }

    private fun metaOf(m: JSONObject, last: String): String = listOf(kind(m.optString("format")), last).filter { it.isNotEmpty() }.joinToString(" · ")

    private suspend fun posters(nodes: List<JSONObject>, store: SharedPreferences, last: (JSONObject) -> String): List<Poster> {
        val kitsu = AniList.kitsuIds(nodes.map { it.getInt("id") }, store)
        return nodes.mapNotNull { m ->
            val k = kitsu[m.getInt("id")] ?: return@mapNotNull null
            val romaji = title(m, "romaji").orEmpty()
            val year = m.optJSONObject("startDate")?.optInt("year")?.takeIf { it > 0 }?.toString().orEmpty()
            Poster(Found("kitsu:$k", "anime", title(m, "native") ?: romaji, m.optJSONObject("coverImage")?.optString("extraLarge").orEmpty(), year),
                romaji, metaOf(m, last(m)), m.optJSONObject("mediaListEntry")?.optString("status") == "COMPLETED")
        }
    }

    private suspend fun cached(store: SharedPreferences, key: String, load: () -> List<JSONObject>): List<JSONObject> = withContext(Dispatchers.IO) {
        val at = JSONObject(store.getString(key, "{}").orEmpty())
        if (System.currentTimeMillis() - at.optLong("at") < DAY_MS) return@withContext at.getJSONArray("nodes").objects()
        val nodes = load()
        store.edit().putString(key, JSONObject().put("at", System.currentTimeMillis()).put("nodes", JSONArray(nodes)).toString()).apply()
        nodes
    }

    private suspend fun safe(load: suspend () -> List<Poster>): List<Poster> =
        try { load() } catch (e: CancellationException) { throw e } catch (e: Exception) { emptyList() }

    suspend fun head(media: Int, store: SharedPreferences): Head? = try {
        cached(store, "anilist_head_$media") {
            listOf(AniList.gql("", "query(\$id:Int){Media(id:\$id,type:ANIME){id bannerImage format episodes startDate{year} title{romaji native} coverImage{extraLarge}}}", JSONObject().put("id", media)).getJSONObject("Media"))
        }.firstOrNull()?.let { m ->
            Head(media, m.optString("bannerImage").takeIf { it != "null" }.orEmpty(), m.optJSONObject("coverImage")?.optString("extraLarge").orEmpty(), title(m, "native").orEmpty(),
                title(m, "romaji").orEmpty(), m.optString("format"), m.optInt("episodes").takeIf { it > 0 }, m.optJSONObject("startDate")?.optInt("year")?.takeIf { it > 0 }?.toString().orEmpty())
        }
    } catch (e: CancellationException) { throw e } catch (e: Exception) { null }

    suspend fun watchNext(media: Int, token: String, store: SharedPreferences): List<Poster> = safe {
        posters(cached(store, "anilist_next_$media") { order(walk(media) { pageOf(it, token) }, media) }, store) { m ->
            m.optInt("episodes").takeIf { it > 0 }?.let { n -> tr(if (n == 1) "%d ep" else "%d eps", n) }.orEmpty() + (dateOf(m).takeIf { it != Int.MAX_VALUE }?.let { " · ${it / 10_000}" } ?: "")
        }
    }

    suspend fun alsoLike(media: Int, token: String, store: SharedPreferences): List<Poster> = safe {
        val picks = cached(store, "anilist_like_$media") {
            AniList.gql(token, "query(\$id:Int){Media(id:\$id,type:ANIME){recommendations(sort:RATING_DESC,perPage:25){nodes{mediaRecommendation{$LITE}}}}}", JSONObject().put("id", media))
                .getJSONObject("Media").getJSONObject("recommendations").getJSONArray("nodes").objects().mapNotNull { it.optJSONObject("mediaRecommendation") }
                .filter { it.optString("type") == "ANIME" && it.optJSONObject("mediaListEntry")?.optString("status") != "COMPLETED" }.take(PICKS)
        }
        posters(picks, store) { m -> m.optInt("averageScore").takeIf { it > 0 }?.let { "$it%" }.orEmpty() }
    }
}
