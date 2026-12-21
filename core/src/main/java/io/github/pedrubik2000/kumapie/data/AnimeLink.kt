package io.github.pedrubik2000.kumapie.data

import android.content.SharedPreferences
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONObject

object AnimeLink {
    private const val NOT_FOUND = 404
    private val FORM = Regex("kumapie(?:-debug)?://anime/(\\d{1,9})/?")
    private const val QUERY = "query(\$id:Int){Media(id:\$id,type:ANIME){id idMal format episodes averageScore genres tags{name rank isMediaSpoiler isGeneralSpoiler} " +
        "status season title{romaji native} coverImage{extraLarge} bannerImage startDate{year month day}}}"

    var asked by mutableStateOf<Int?>(null)

    fun id(link: String?): Int? = link?.let { FORM.matchEntire(it.trim()) }?.groupValues?.get(1)?.toInt()?.takeIf { it > 0 }

    suspend fun anime(
        id: Int, prefs: SharedPreferences, user: String,
        ask: suspend (JSONObject) -> JSONObject = { AniList.gqlCancellable("", QUERY, it, short = true) },
        kitsu: suspend (Int, Int, SharedPreferences) -> String? = AniList::kitsuOf,
    ): Mine? = withContext(Dispatchers.IO) {
        AniListLists.cached(prefs, user).firstOrNull { it.anilistId == id && it.kitsuId.isNotEmpty() }?.let { return@withContext it }
        val media = try {
            ask(JSONObject().put("id", id)).getJSONObject("Media")
        } catch (e: AniList.Failed) {
            if (e.code == NOT_FOUND) return@withContext null
            throw e
        }
        val k = kitsu(id, media.optInt("idMal"), prefs) ?: return@withContext null
        AniListLists.parse(listOf(JSONObject().put("media", media)), mapOf(id to k)).first()
    }
}
