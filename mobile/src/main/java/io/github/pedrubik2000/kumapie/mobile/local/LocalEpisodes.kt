package io.github.pedrubik2000.kumapie.mobile.local

import android.content.Context
import android.net.Uri
import io.github.pedrubik2000.kumapie.data.Episode
import io.github.pedrubik2000.kumapie.data.Show
import org.json.JSONArray
import org.json.JSONObject
import java.io.File

class LocalEpisodes(context: Context) {
    val base = File(context.getExternalFilesDir(null) ?: context.filesDir, "local").apply { mkdirs() }
    private val index = File(base, "index.json")

    fun dir(id: String) = File(base, id)
    fun video(id: String) = File(dir(id), "video.mp4")
    fun json(id: String) = File(dir(id), "episode.json")
    fun thumb(id: String) = File(dir(id), "thumb.jpg")

    data class Entry(val id: String, val show: String, val title: String, val duration: Double, val source: String,
                     val season: Int? = null, val number: Int? = null, val scenes: Int = -1,
                     val lang: String = "de",
                     val kind: String = "")

    @Synchronized
    fun entries(): List<Entry> = runCatching {
        val a = JSONArray(index.readText())
        (0 until a.length()).map { i -> fromJson(a.getJSONObject(i)) }
    }.getOrDefault(emptyList()).filter { json(it.id).exists() }.let { list ->
        if (list.none { it.kind.isEmpty() }) list
        else list.map { e ->
            if (e.kind.isNotEmpty()) e else {
                val lang = runCatching { JSONObject(json(e.id).readText()).optString("lang", "de") }.getOrDefault(e.lang)
                e.copy(lang = lang, kind = category(e.source, lang, e.number))
            }
        }.also { save(it) }
    }.let { list ->
        if (list.none { it.scenes < 0 }) list
        else list.map { e -> if (e.scenes >= 0) e else e.copy(scenes = runCatching { JSONObject(json(e.id).readText()).getJSONArray("scenes").let { s -> (0 until s.length()).count { !song(s.getJSONObject(it)) } } }.getOrDefault(0)) }
            .also { save(it) }
    }

    private fun song(scene: JSONObject): Boolean = scene.getJSONArray("cues").let { c ->
        c.length() > 0 && (0 until c.length()).all { c.getJSONObject(it).getJSONArray("seg").optJSONArray(0)?.optString(0)?.startsWith("♪") == true }
    }

    @Synchronized
    fun add(e: Entry) {
        save(entries().filter { it.id != e.id } + e)
    }

    @Synchronized
    fun shift(id: String, seconds: Double): Double {
        val o = JSONObject(json(id).readText())
        fun moved(t: Double) = Math.round((t + seconds).coerceAtLeast(0.0) * 1000) / 1000.0
        val scenes = o.getJSONArray("scenes")
        for (i in 0 until scenes.length()) {
            val sc = scenes.getJSONObject(i)
            sc.put("start", moved(sc.getDouble("start"))).put("end", moved(sc.getDouble("end")))
            val cues = sc.getJSONArray("cues")
            for (k in 0 until cues.length()) cues.getJSONObject(k).let { c -> c.put("start", moved(c.getDouble("start"))).put("end", moved(c.getDouble("end"))) }
            val en = sc.optJSONArray("english") ?: continue
            for (k in 0 until en.length()) en.getJSONArray(k).let { e -> e.put(0, moved(e.getDouble(0))).put(1, moved(e.getDouble(1))) }
        }
        json(id).writeText(o.toString())
        val total = shifted(id) + seconds
        setShifted(id, total)
        retimed(id).writeText("")
        return total
    }

    fun setShifted(id: String, total: Double) = File(dir(id), "shift.txt").writeText("%.2f".format(java.util.Locale.ROOT, total))

    fun retimed(id: String) = File(dir(id), "retime.txt")

    fun shifted(id: String): Double = File(dir(id), "shift.txt").takeIf { it.exists() }?.readText()?.toDoubleOrNull() ?: 0.0

    @Synchronized
    fun remove(id: String) {
        dir(id).deleteRecursively()
        save(entries().filter { it.id != id })
    }

    private fun save(list: List<Entry>) = index.writeText(JSONArray(list.map(::toJson)).toString())

    @Synchronized
    fun setKind(showId: String, kind: String) =
        save(entries().map { if (showId(it.show) == showId && kind.isNotEmpty()) it.copy(kind = kind) else it })

    fun showId(show: String) = "local-show-" + show.hashCode().toUInt().toString(16)

    fun showDir(showId: String) = File(base, "shows/" + showId.removePrefix("local-show-"))

    fun showPoster(show: String) = File(showDir(showId(show)), "poster.jpg")

    fun meta(showId: String): org.json.JSONObject? = runCatching { org.json.JSONObject(File(showDir(showId), "meta.json").readText()) }.getOrNull()

    fun shows(): List<Show> = entries().groupBy { it.show }.map { (show, all) ->
        val meta = meta(showId(show))
        val eps = all.sortedWith(compareBy({ it.season ?: 0 }, { it.number ?: Int.MAX_VALUE }))
        val first = eps.first()
        Show(id = showId(show), title = meta?.takeIf { first.kind in setOf("anime", "shows", "movies") }
                ?.let { ShowMeta.title(it, io.github.pedrubik2000.kumapie.data.Lang.speaker) } ?: show, kind = first.kind.ifEmpty { "youtube" }, lang = first.lang,
            poster = showPoster(show).takeIf { it.exists() }?.let { Uri.fromFile(it).toString() } ?: "",
            episodes = eps.map { e ->
                Episode(id = e.id, title = e.title, season = e.season, number = e.number, duration = e.duration,
                    thumb = Uri.fromFile(thumb(e.id)).toString(), scenes = maxOf(e.scenes, 0), seen = 0, easy = 0, resume = null)
            })
    }

    companion object {
        fun isLocal(id: String) = id.startsWith("local-")

        fun toJson(e: Entry): JSONObject = JSONObject().put("id", e.id).put("show", e.show).put("title", e.title)
            .put("duration", e.duration).put("source", e.source)
            .put("season", e.season).put("number", e.number)
            .put("scenes", e.scenes).put("lang", e.lang).put("kind", e.kind)

        fun fromJson(o: JSONObject) = Entry(o.getString("id"), o.getString("show"), o.getString("title"), o.optDouble("duration"),
            o.optString("source"), o.optInt("season").takeIf { o.has("season") }, o.optInt("number").takeIf { o.has("number") },
            o.optInt("scenes", -1), o.optString("lang", "de"), o.optString("kind"))

        fun category(source: String, lang: String, number: Int?): String = when {
            Regex("""youtube\.com/shorts/""").containsMatchIn(source) || ProcessWorker.isTikTok(source) -> "reels"
            ProcessWorker.isYouTube(source) -> "youtube"
            lang == "ja" -> "anime"
            number != null -> "shows"
            else -> "movies"
        }
    }
}
