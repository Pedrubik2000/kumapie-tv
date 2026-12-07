package io.github.pedrubik2000.kumapie.data

import io.github.pedrubik2000.kumapie.i18n.tr
import kotlinx.coroutines.delay
import org.json.JSONObject

suspend fun Api.watchReady(query: Map<String, String>, step: (String) -> Unit, url: (String) -> Unit, next: (String) -> Unit,
                           file: (String) -> Unit = {}): JSONObject {
    while (true) {
        val r = watch(query)
        next(r.optString("next"))
        r.optString("file").takeIf { it.isNotEmpty() }?.let(file)
        if (r.has("url")) url(r.getString("url"))
        when (r.optString("state")) {
            "ready" -> return r
            "none" -> error(tr("No file is ready for this episode yet: pick one in its files"))
            "failed" -> error(tr("The PC couldn't get it: %1\$s", r.optString("error")))
            else -> step(r.optString("step"))
        }
        delay(3_000)
    }
}

fun resumeAt(at: Double, saved: Double?): Double? = if (at > 1 && at >= (saved ?: 0.0)) at else saved

sealed interface StreamStart {
    data class Alone(val url: String, val resumeAt: Double?) : StreamStart
    data class Pc(val query: Map<String, String>) : StreamStart

    companion object {
        fun of(query: Map<String, String>, saved: Double?): StreamStart =
            query["url"]?.takeIf { it.isNotEmpty() }?.let { Alone(it, saved?.takeIf { s -> s > RESUME_AFTER_S }) } ?: Pc(query)

        fun of(query: Map<String, String>, prefs: android.content.SharedPreferences): StreamStart =
            of(query, prefs.getFloat("alone_pos_${query["id"]}", 0f).toDouble())

        fun ready(title: Found, id: String, name: String) = mapOf("lang" to "ja", "type" to title.type, "id" to id, "title" to name, "show" to title.name)

        suspend fun picked(d: Discovery, title: Found, id: String, name: String, f: JSONObject, kept: Boolean?): Pair<Map<String, String>, List<Found>?> {
            if (!f.has("url")) return mapOf("lang" to "ja", "type" to title.type, "id" to id, "hash" to f.optString("hash"), "file" to f.optString("file"),
                "idx" to f.optInt("idx", -1).toString(), "title" to name, "show" to title.name, "label" to f.optString("short")) to null
            val list = if (kept == true) null else runCatching { d.save(title, true) }.getOrNull()
            return mapOf("lang" to "ja", "type" to title.type, "id" to id, "url" to f.getString("url"), "file" to f.optString("file"),
                "title" to name, "show" to title.name) to list
        }
    }
}

const val EPISODE_MIN_MS = 60_000L

fun notAnEpisode(durationMs: Long) = durationMs in 1 until EPISODE_MIN_MS

fun notReady() = tr("This file isn't ready on your debrid service yet: pick another file, or try again in a few minutes.")

suspend fun Addons.next(query: Map<String, String>, durationMs: Long, delta: Int = 1, ended: Boolean = true, looking: (Int) -> Unit = {}): Map<String, String>? {
    if (notAnEpisode(durationMs)) error(notReady())
    val type = query["type"] ?: "series"
    val id = query["id"].orEmpty()
    if (delta > 0 && ended) done(id, type)
    val next = Addons.nextId(type, id, delta) ?: return null
    val n = next.substringAfterLast(':').toInt()
    looking(n)
    val files = discoverStreams(type, next).let { a -> (0 until a.length()).mapNotNull { a.optJSONObject(it) } }
    return (nextQuery(query, files, delta = delta) ?: error(tr("No files found for episode %1\$d", n))).also { if (delta > 0 && !ended) done(id, type) }
}

fun nextQuery(query: Map<String, String>, next: String): Map<String, String>? {
    if (next.isEmpty()) return null
    val show = query["show"].orEmpty()
    return mapOf("lang" to (query["lang"] ?: "ja"), "type" to (query["type"] ?: "series"), "id" to next, "show" to show,
        "title" to "$show ${next.substringAfterLast(':')}")
}

fun nextQuery(query: Map<String, String>, files: List<JSONObject>, has: Set<String> = Playable.device, narrow: Boolean = Playable.narrow, delta: Int = 1): Map<String, String>? {
    val next = Addons.nextId(query["type"] ?: "series", query["id"].orEmpty(), delta) ?: return null
    val plays = files.filter { Playable.missing(it.optString("label") + " " + it.optString("about") + " " + it.optString("file"), has).isEmpty() }
    val group = Regex("""^\[[^\]]+\]""").find(query["file"].orEmpty())?.value
    fun weight(f: JSONObject) = Playable.weight(f.optString("label") + " " + f.optString("about") + " " + f.optString("file"), narrow)
    val light = plays.sortedWith(compareBy<JSONObject>({ weight(it) }, { f -> if (f.optBoolean("torrent") && f.optInt("seeders") == 0) 1 else 0 }))
    val chosen = Playable.weight(query["file"].orEmpty(), narrow)
    val f = light.firstOrNull { group != null && it.optString("file").startsWith(group, ignoreCase = true) && weight(it) <= chosen } ?: light.firstOrNull() ?: files.firstOrNull() ?: return null
    return nextQuery(query, next)?.plus(listOf("url" to f.optString("url"), "file" to f.optString("file")))
}

fun hasEpisode(type: String, id: String, delta: Int) = Addons.nextId(type, id, delta) != null

object StreamedEpisode {
    private const val PREFIX = "alone:"
    fun id(addonId: String) = PREFIX + addonId
    fun isOne(episodeId: String) = episodeId.startsWith(PREFIX)
    fun addonId(episodeId: String) = episodeId.removePrefix(PREFIX)
}
