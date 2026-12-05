package io.github.pedrubik2000.kumapie.data

import android.content.Context
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL

/**
 * A title's big picture, the one its title page shows (its meta's "background"), for Home's and Discover's heroes too
 * (Pedro, 2026-11-18: Home showed the episode's frame, Discover the catalog's banner cropped). Kept on the device, so
 * Home's first frame has it; a title with none (or a failed ask) is asked again next time the app runs.
 */
object Backdrops {
    private const val HERO = " hero" // not a title id
    private val missing = java.util.Collections.synchronizedSet(HashSet<String>())

    private fun store(context: Context) = context.getSharedPreferences("backdrops_kitsu", Context.MODE_PRIVATE).also { if (!it.getBoolean(BACKDROP_FIRST, false)) backdropFirst(it) }

    private const val BACKDROP_FIRST = " backdrop first"

    private fun backdropFirst(prefs: android.content.SharedPreferences) {
        val keys = prefs.all.keys
        val chosen = keys.filter { it.startsWith(CHOSEN) }.map { it.removePrefix(CHOSEN) }.toSet()
        prefs.edit().apply { keys.filter { it != HERO && !it.startsWith(CHOSEN) && it !in chosen }.forEach(::remove) }.putBoolean(BACKDROP_FIRST, true).apply()
    }

    /** The saved picture of [id], or null (not asked yet / none). */
    fun saved(context: Context, id: String): String? = store(context).getString(id, null)

    fun put(context: Context, id: String, image: String) {
        if (kitsuNumber(id) == null) keep(context, id, image)
    }

    private fun keep(context: Context, id: String, image: String) {
        if (image.isNotEmpty() && saved(context, id) == null) store(context).edit().putString(id, image).apply()
    }

    private fun kitsuNumber(id: String): String? =
        id.removePrefix("kitsu:").takeIf { id.startsWith("kitsu:") && it.isNotEmpty() && it.all(Char::isDigit) && it !in noKitsuCover }

    /** The picture Home's top showed last: decoded again as the TV app opens, before Home asks for it. */
    fun lastHero(context: Context): String? = store(context).getString(HERO, null)

    fun putHero(context: Context, image: String) {
        if (image.isNotEmpty() && lastHero(context) != image) store(context).edit().putString(HERO, image).apply()
    }

    val noKitsuCover = setOf("10016", "49537", "50021", "46729")

    /** The picture of [id], asked once ([api]'s meta background, else Kitsu's cover for a `kitsu:` title); null when it has none. */
    suspend fun get(context: Context, api: Discovery, type: String, id: String): String? =
        get(context, id, ::kitsuCover) { api.discoverMeta(type, id).optString("background") }

    suspend fun get(context: Context, id: String, kitsu: suspend (String) -> String, meta: suspend () -> String): String? {
        saved(context, id)?.let { return it }
        if (id in missing || Playing.holds()) return null
        var asked = true
        val image = runCatching { meta() }.onFailure { asked = false }.getOrDefault("")
        if (image.isNotEmpty()) { keep(context, id, image); return image }
        val cover = kitsuNumber(id)?.let { n -> runCatching { kitsu(n) }.onFailure { asked = false }.getOrDefault("") }.orEmpty()
        if (cover.isEmpty()) { if (asked) missing += id; return null }
        if (asked) keep(context, id, cover)
        return cover
    }

    class Choice(val kind: String, val url: String, val episode: Int = 0)

    suspend fun choices(context: Context, api: Discovery, type: String, id: String): List<Choice> = kotlinx.coroutines.coroutineScope {
        val meta = async { runCatching { api.discoverMeta(type, id) }.getOrNull() }
        val cover = async { kitsuNumber(id)?.let { runCatching { kitsuCover(it) }.getOrNull() }.orEmpty() }
        val banner = async { runCatching { AniList.idOfKitsu(id, Settings(context).prefs)?.let { AniList.banner(it) } }.getOrNull().orEmpty() }
        val m = meta.await()
        val stills = m?.optJSONArray("videos")?.objects().orEmpty().filter { it.optInt("season", 1) > 0 }
            .map { Choice("episode", it.optString("thumbnail"), it.optInt("episode")) }.take(MAX_STILLS)
        (listOf(Choice("kitsu", cover.await()), Choice("backdrop", m?.optString("background").orEmpty()), Choice("anilist", banner.await())) + stills)
            .filter { it.url.startsWith("http") }.distinctBy { it.url }
    }

    private const val MAX_STILLS = 12

    fun chosen(context: Context, id: String): String? = store(context).takeIf { it.getBoolean(CHOSEN + id, false) }?.getString(id, null)

    fun choose(context: Context, id: String, url: String?) {
        missing -= id
        store(context).edit().apply { if (url == null) remove(id).remove(CHOSEN + id) else putString(id, url).putBoolean(CHOSEN + id, true) }.apply()
    }

    private const val CHOSEN = " chosen "

    private suspend fun kitsuCover(n: String): String = withContext(Dispatchers.IO) {
        val url = URL("https://kitsu.app/api/edge/anime/$n")
        val body = (url.openConnection() as HttpURLConnection).run {
            connectTimeout = 15_000; readTimeout = 30_000
            setRequestProperty("Accept", "application/vnd.api+json")
            inputStream.use { BodyText.text(it) }
        }
        val cover = JSONObject(body).getJSONObject("data").getJSONObject("attributes").optJSONObject("coverImage")
        cover?.optString("original").orEmpty().ifEmpty { cover?.optString("large").orEmpty() }
    }
}
