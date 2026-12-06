package io.github.pedrubik2000.kumapie.data

import android.content.Context
import org.json.JSONObject
import java.io.File

/**
 * A title page's last answer ([Discovery.discoverMeta]), one small file per title: the page shows it at once and the
 * fresh answer replaces it (the addon was asked every time: Home → title page ~1.2 s on the Chromecast, 2026-11-18).
 */
object SavedMeta {
    private fun file(context: Context, id: String) = File(context.cacheDir, "meta/" + id.replace(Regex("[^A-Za-z0-9._-]"), "_") + ".json")

    fun get(context: Context, id: String): JSONObject? = runCatching { JSONObject(file(context, id).readText()) }.getOrNull()

    fun saver(context: Context, id: String): suspend (JSONObject) -> Unit = { meta -> kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) { put(context, id, meta) } }

    fun put(context: Context, id: String, meta: JSONObject) {
        runCatching { file(context, id).apply { parentFile?.mkdirs() }.writeText(meta.toString()) }
        runCatching { idsFile(context, id).writeText(idsOf(meta).joinToString(NL)) }
    }

    fun episodeIds(context: Context, id: String): Set<String> =
        runCatching { idsFile(context, id).readText().lines().filter { it.isNotEmpty() }.toSet() }.getOrNull()
            ?: get(context, id)?.let { m -> idsOf(m).also { ids -> runCatching { idsFile(context, id).writeText(ids.joinToString(NL)) } } }.orEmpty()

    private const val NL = "\n"

    private fun idsFile(context: Context, id: String) = File(file(context, id).path.removeSuffix(".json") + ".ids")

    private fun idsOf(meta: JSONObject): Set<String> =
        meta.optJSONArray("episodes")?.let { a -> (0 until a.length()).mapNotNull { a.optJSONObject(it)?.optString("id")?.takeIf(String::isNotEmpty) }.toSet() }.orEmpty()
}
