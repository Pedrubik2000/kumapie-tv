package io.github.pedrubik2000.kumapie.data

import android.content.Context
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.net.URL
import kotlin.coroutines.cancellation.CancellationException

object Logos {
    private const val TMDB = "https://api.themoviedb.org/3"

    private fun store(context: Context) = context.getSharedPreferences("logos", Context.MODE_PRIVATE)

    fun saved(context: Context, key: String): String? = store(context).getString(key, null)

    private val failed = mutableSetOf<String>()
    private var failedWith = ""

    private fun tmdbKey(context: Context) = context.getSharedPreferences("kumapie", Context.MODE_PRIVATE).getString("tmdb_key", "").orEmpty()

    fun tmdbSaved(context: Context, key: String): String? = if (tmdbKey(context).isEmpty()) null else saved(context, "tmdb:$key")?.ifEmpty { null }

    fun settled(context: Context, key: String): Boolean = tmdbKey(context).isEmpty() || saved(context, "tmdb:$key") != null || key in failed

    fun put(context: Context, key: String, logo: String) {
        if (logo.isNotEmpty() && saved(context, key) != logo) store(context).edit().putString(key, logo).apply()
    }

    suspend fun get(context: Context, key: String, ask: suspend () -> String): String? {
        saved(context, key)?.let { return it.ifEmpty { null } }
        if (Playing.holds()) return null
        val logo = try { ask() } catch (e: CancellationException) { throw e } catch (e: Exception) { return null }
        store(context).edit().putString(key, logo).apply()
        return logo.ifEmpty { null }
    }

    suspend fun lookup(context: Context, key: String, meta: suspend () -> JSONObject): String? = withContext(NonCancellable) {
        if (Playing.holds()) return@withContext tmdbSaved(context, key) ?: saved(context, key)?.ifEmpty { null }
        var asked: JSONObject? = null
        val once: suspend () -> JSONObject = { asked ?: meta().also { asked = it } }
        val tmdbKey = tmdbKey(context)
        synchronized(failed) { if (failedWith != tmdbKey) { failed.clear(); failedWith = tmdbKey } }
        if (tmdbKey.isNotEmpty() && key !in failed) {
            get(context, "tmdb:$key") { once().let { m -> if (!m.has("imdb_id")) error("no imdb_id") else tmdb(tmdbKey, m.optString("imdb_id")) } }?.let { return@withContext it }
            if (saved(context, "tmdb:$key") == null) synchronized(failed) { failed += key }
        }
        get(context, key) { once().optString("logo") }
    }

    private suspend fun tmdb(key: String, imdb: String): String = withContext(Dispatchers.IO) {
        if (!imdb.startsWith("tt")) return@withContext ""
        val found = JSONObject(read("$TMDB/find/$imdb?api_key=$key&external_source=imdb_id"))
        val (kind, id) = listOf("tv" to "tv_results", "movie" to "movie_results")
            .firstNotNullOfOrNull { (k, f) -> found.optJSONArray(f)?.optJSONObject(0)?.optInt("id")?.takeIf { it > 0 }?.let { k to it } }
            ?: return@withContext ""
        pickLogo(read("$TMDB/$kind/$id/images?api_key=$key&include_image_language=ja,en"))
    }

    private fun read(url: String): String =
        URL(url).openConnection().apply { connectTimeout = 5_000; readTimeout = 5_000 }.getInputStream().bufferedReader().use { it.readText() }

    fun pickLogo(json: String): String {
        val logos = JSONObject(json).optJSONArray("logos") ?: return ""
        val all = (0 until logos.length()).map { logos.getJSONObject(it) }
        val best = listOf("ja", "en").firstNotNullOfOrNull { lang -> all.filter { it.optString("iso_639_1") == lang }.maxByOrNull { it.optDouble("vote_average") } }
        return best?.optString("file_path")?.takeIf { it.isNotEmpty() }?.let { "https://image.tmdb.org/t/p/original$it" }.orEmpty()
    }
}
