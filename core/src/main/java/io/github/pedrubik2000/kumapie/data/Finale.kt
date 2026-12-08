package io.github.pedrubik2000.kumapie.data

import android.content.SharedPreferences
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

suspend fun Addons.isLast(type: String, id: String): Boolean {
    val meta = runCatching { discoverMeta(type, AniListSync.titleOf(id) ?: id.substringBefore(':')) }.getOrNull() ?: return false
    if (AIRING.any { meta.optString("status").contains(it, ignoreCase = true) }) return false
    return meta.optJSONArray("episodes")?.objects().orEmpty().lastOrNull()?.optString("id") == id
}

private val AIRING = listOf("contin", "current", "airing", "releasing", "upcoming")

suspend fun mediaOfTitle(titleId: String, store: SharedPreferences): Int? =
    if (titleId.isEmpty()) null else withContext(Dispatchers.IO) { runCatching { AniList.idOfKitsu(titleId, store) }.getOrNull() }
