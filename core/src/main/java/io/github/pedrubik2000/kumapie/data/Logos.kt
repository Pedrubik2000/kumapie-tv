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

    fun backdrop(context: Context, key: String): String? = if (tmdbKey(context).isEmpty()) null else saved(context, "tmdbbd:$key")?.ifEmpty { null }

    fun backdropSettled(context: Context, key: String): Boolean = tmdbKey(context).isEmpty() || saved(context, "tmdbbd:$key") != null || key in failed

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
            val old = saved(context, "tmdb:$key")?.takeIf { saved(context, "tmdbbd:$key") == null }
            if (old != null) store(context).edit().remove("tmdb:$key").apply()
            get(context, "tmdb:$key") { once().let { m -> if (!m.has("imdb_id")) error("no imdb_id") else tmdb(context, tmdbKey, key, m.optString("imdb_id")) } }?.let { return@withContext it }
            if (old != null && saved(context, "tmdb:$key") == null) { store(context).edit().putString("tmdb:$key", old).apply(); return@withContext old.ifEmpty { null } }
            if (saved(context, "tmdb:$key") == null) synchronized(failed) { failed += key }
        }
        get(context, key) { once().optString("logo") }
    }

    private suspend fun tmdb(context: Context, key: String, show: String, imdb: String): String = withContext(Dispatchers.IO) {
        val found = if (imdb.startsWith("tt")) JSONObject(read("$TMDB/find/$imdb?api_key=$key&external_source=imdb_id")) else null
        val (kind, id) = listOf("tv" to "tv_results", "movie" to "movie_results")
            .firstNotNullOfOrNull { (k, f) -> found?.optJSONArray(f)?.optJSONObject(0)?.optInt("id")?.takeIf { it > 0 }?.let { k to it } }
            ?: ("" to 0)
        val images = if (id > 0) read("$TMDB/$kind/$id/images?api_key=$key&include_image_language=ja,en,null") else "{}"
        store(context).edit().putString("tmdbbd:$show", pickBackdrop(images)).apply()
        pickLogo(images)
    }

    private fun read(url: String): String =
        URL(url).openConnection().apply { connectTimeout = 5_000; readTimeout = 5_000 }.getInputStream().bufferedReader().use { it.readText() }

    fun pickBackdrop(json: String): String {
        val list = JSONObject(json).optJSONArray("backdrops") ?: return ""
        val all = (0 until list.length()).map { list.getJSONObject(it) }
        val best = listOf<String?>(null, "ja", "en").firstNotNullOfOrNull { lang ->
            all.filter { b -> if (lang == null) b.isNull("iso_639_1") else b.optString("iso_639_1") == lang }.maxByOrNull { it.optDouble("vote_average") }
        }
        return best?.optString("file_path")?.takeIf { it.isNotEmpty() }?.let { "https://image.tmdb.org/t/p/w780$it" }.orEmpty()
    }

    fun pickLogo(json: String): String {
        val logos = JSONObject(json).optJSONArray("logos") ?: return ""
        val all = (0 until logos.length()).map { logos.getJSONObject(it) }
        val best = listOf("ja", "en").firstNotNullOfOrNull { lang -> all.filter { it.optString("iso_639_1") == lang }.maxByOrNull { it.optDouble("vote_average") } }
        return best?.optString("file_path")?.takeIf { it.isNotEmpty() }?.let { "https://image.tmdb.org/t/p/original$it" }.orEmpty()
    }
}
