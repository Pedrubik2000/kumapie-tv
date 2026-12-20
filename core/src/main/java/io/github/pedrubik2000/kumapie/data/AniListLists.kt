package io.github.pedrubik2000.kumapie.data

import android.content.SharedPreferences
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject

data class Mine(
    val anilistId: Int, val kitsuId: String, val native: String, val romaji: String, val cover: String, val banner: String,
    val format: String, val episodes: Int?, val status: String, val progress: Int, val score: Double, val average: Int,
    val genres: List<String>, val year: Int, val tags: List<String> = emptyList(), val airing: String = "", val season: String = "",
    val nextEp: Int = 0, val nextAt: Long = 0, val updatedAt: Long = 0, val addedAt: Long = 0, val start: Int = 0,
) {
    val watching get() = status == "CURRENT" || status == "REPEATING"
    val finished get() = status == "COMPLETED" || (status != "REPEATING" && episodes?.let { it > 0 && progress >= it } == true)
}

object AniListLists {
    const val CACHE = "anilist_mine"
    private const val QUERY = "query(\$u:String,\$c:Int){MediaListCollection(userName:\$u,type:ANIME,chunk:\$c,perChunk:500," +
        "status_in:[CURRENT,PLANNING,COMPLETED,PAUSED,DROPPED,REPEATING]){hasNextChunk lists{entries{status progress score updatedAt createdAt media{id format episodes " +
        "averageScore genres tags{name rank isMediaSpoiler isGeneralSpoiler} status season nextAiringEpisode{episode airingAt} title{romaji native} coverImage{extraLarge} bannerImage startDate{year month day}}}}}}"

    private fun key(user: String) = CACHE + "_" + user.trim().lowercase()

    fun cached(prefs: SharedPreferences, user: String): List<Mine> = runCatching {
        JSONArray(prefs.getString(key(user), "[]")).let { a -> (0 until a.length()).map { mine(a.getJSONObject(it)) } }
    }.getOrDefault(emptyList())

    suspend fun refresh(
        prefs: SharedPreferences, user: String, token: String,
        ask: (JSONObject) -> JSONObject = { AniList.gql(token, QUERY, it) },
        kitsu: suspend (List<Int>, SharedPreferences) -> Map<Int, String> = AniList::kitsuIds,
    ): List<Mine> = withContext(Dispatchers.IO) {
        val entries = ArrayList<JSONObject>()
        var chunk = 1
        do {
            val data = ask(JSONObject().put("u", user).put("c", chunk)).getJSONObject("MediaListCollection")
            entries += data.getJSONArray("lists").objects().flatMap { it.getJSONArray("entries").objects() }
            chunk++
        } while (data.optBoolean("hasNextChunk") && chunk <= 40)
        val unique = entries.distinctBy { it.getJSONObject("media").getInt("id") }
        val all = parse(unique, kitsu(unique.map { it.getJSONObject("media").getInt("id") }, prefs))
        prefs.edit().putString(key(user), JSONArray(all.map(::json)).toString()).apply()
        all
    }

    fun cacheFirst(prefs: SharedPreferences, user: String, token: String, scope: CoroutineScope, fresh: (List<Mine>) -> Unit): List<Mine> {
        if (user.isNotEmpty()) scope.launch { runCatching { refresh(prefs, user, token) }.onSuccess(fresh) }
        return cached(prefs, user)
    }

    private const val TAG_MIN_RANK = 60

    private fun tags(a: JSONArray?): List<String> =
        a?.objects().orEmpty().filter { it.optInt("rank") >= TAG_MIN_RANK && !it.optBoolean("isMediaSpoiler") && !it.optBoolean("isGeneralSpoiler") }.map { it.getString("name") }

    fun parse(entries: List<JSONObject>, kitsu: Map<Int, String>): List<Mine> = entries.mapNotNull { e ->
        val m = e.getJSONObject("media")
        val k = kitsu[m.getInt("id")] ?: return@mapNotNull null
        fun text(o: JSONObject?, f: String) = o?.optString(f)?.takeIf { it != "null" }.orEmpty()
        val t = m.optJSONObject("title")
        Mine(m.getInt("id"), k, text(t, "native"), text(t, "romaji"), text(m.optJSONObject("coverImage"), "extraLarge"), text(m, "bannerImage"),
            text(m, "format"), m.optInt("episodes").takeIf { it > 0 }, e.optString("status"), e.optInt("progress"), e.optDouble("score", 0.0),
            m.optInt("averageScore"), m.optJSONArray("genres")?.let { a -> (0 until a.length()).map { a.getString(it) } }.orEmpty(),
            m.optJSONObject("startDate")?.optInt("year") ?: 0, tags(m.optJSONArray("tags")), text(m, "status"), text(m, "season"),
            m.optJSONObject("nextAiringEpisode")?.optInt("episode") ?: 0, m.optJSONObject("nextAiringEpisode")?.optLong("airingAt") ?: 0L,
            e.optLong("updatedAt"), e.optLong("createdAt"), startDate(m.optJSONObject("startDate")))
    }

    private fun startDate(d: JSONObject?): Int {
        val y = d?.optInt("year") ?: 0
        if (y <= 0) return 0
        return y * 10000 + (d?.optInt("month") ?: 0) * 100 + (d?.optInt("day") ?: 0)
    }

    private fun json(m: Mine) = JSONObject().put("id", m.anilistId).put("kitsu", m.kitsuId).put("native", m.native).put("romaji", m.romaji)
        .put("cover", m.cover).put("banner", m.banner).put("format", m.format).put("episodes", m.episodes ?: 0).put("status", m.status)
        .put("progress", m.progress).put("score", m.score).put("average", m.average).put("genres", JSONArray(m.genres)).put("year", m.year)
        .put("tags", JSONArray(m.tags)).put("airing", m.airing).put("season", m.season).put("next", m.nextEp).put("nextAt", m.nextAt)
        .put("updatedAt", m.updatedAt).put("addedAt", m.addedAt).put("start", m.start)

    private fun mine(j: JSONObject) = Mine(j.getInt("id"), j.getString("kitsu"), j.getString("native"), j.getString("romaji"), j.getString("cover"),
        j.getString("banner"), j.getString("format"), j.getInt("episodes").takeIf { it > 0 }, j.getString("status"), j.getInt("progress"),
        j.getDouble("score"), j.getInt("average"), j.getJSONArray("genres").let { a -> (0 until a.length()).map { a.getString(it) } },
        j.getInt("year"), j.optJSONArray("tags")?.let { a -> (0 until a.length()).map { a.getString(it) } }.orEmpty(), j.optString("airing"), j.optString("season"), j.optInt("next"), j.optLong("nextAt"),
        j.optLong("updatedAt"), j.optLong("addedAt"), j.optInt("start"))
}
