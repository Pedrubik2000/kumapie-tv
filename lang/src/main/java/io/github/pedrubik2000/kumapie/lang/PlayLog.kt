package io.github.pedrubik2000.kumapie.lang

import io.github.pedrubik2000.kumapie.player.LiveLines
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.util.Locale

data class Play(
    val at: Long, val show: String, val episode: Int?, val mode: String, val addon: String,
    val subtitles: String, val second: String, val fit: String, val audio: String,
    val length: Double?, val lastLine: Double?, val errors: List<String> = emptyList(),
) {
    fun json(): JSONObject = JSONObject().put("at", at).put("show", show).put("episode", episode ?: JSONObject.NULL).put("mode", mode)
        .put("addon", addon).put("subtitles", subtitles).put("second", second).put("fit", fit).put("audio", audio)
        .put("length", length ?: JSONObject.NULL).put("lastLine", lastLine ?: JSONObject.NULL).put("errors", JSONArray(errors))

    fun lines(): List<String> = listOf(
        "Stream: $mode" + if (addon.isEmpty()) "" else " ($addon)",
        "Subtitles: $subtitles",
        "Second line: $second",
        "Fit: $fit",
        "Audio: " + audio.ifEmpty { "?" },
        "Length: video ${Plays.secs(length)}, last line ends ${Plays.secs(lastLine)}",
    ) + errors.map { "Error: $it" }

    companion object {
        fun of(o: JSONObject) = Play(o.optLong("at"), o.optString("show"), o.opt("episode").let { (it as? Number)?.toInt() }, o.optString("mode"),
            o.optString("addon"), o.optString("subtitles"), o.optString("second"), o.optString("fit"), o.optString("audio"),
            (o.opt("length") as? Number)?.toDouble(), (o.opt("lastLine") as? Number)?.toDouble(),
            o.optJSONArray("errors")?.let { a -> List(a.length()) { a.optString(it) } }.orEmpty())
    }
}

object Plays {
    const val MAX = 200
    private const val TEXT_MAX = 160
    private const val ERRORS_MAX = 5

    @Volatile var dir: File? = null
    @Volatile var current: (() -> Play)? = null
    @Volatile var sink: ((Play) -> Unit)? = null
    private val lock = Any()

    fun now(): Play? = runCatching { current?.invoke() }.getOrNull()

    private fun file() = dir?.let { File(it, "plays.json") }

    fun all(): JSONArray = synchronized(lock) {
        file()?.takeIf { it.exists() }?.let { runCatching { JSONArray(it.readText()) }.getOrNull() } ?: JSONArray()
    }

    fun add(p: Play) {
        val f = file() ?: return
        synchronized(lock) {
            val old = all()
            val keep = JSONArray()
            for (i in maxOf(0, old.length() - MAX + 1) until old.length()) keep.put(old.get(i))
            keep.put(p.json())
            f.parentFile?.mkdirs()
            HubReports.write(f, keep.toString())
        }
    }

    fun clean(s: String) = CrashReports.scrub(s).take(TEXT_MAX)

    fun secs(x: Double?) = x?.let { "%.1f s".format(Locale.ROOT, it) } ?: "?"

    fun mode(url: String): String {
        val u = url.lowercase(Locale.ROOT)
        val host = u.substringAfter("://", "").substringBefore('/').substringBefore(':')
        return when {
            u.startsWith("torrent") || u.startsWith("magnet:") -> "torrent"
            "/share/file?" in u -> "from another device"
            u.startsWith("http") && (host.endsWith("real-debrid.com") || host.endsWith("rdeb.io") || host.endsWith("rdb.so")) -> "Real-Debrid"
            u.startsWith("http") -> "stream"
            "/downloads/" in u || "/android/data/" in u || "/files/" in u -> "downloaded"
            else -> "local file"
        }
    }

    fun fit(source: String, fitted: Double?, unfitted: Boolean, offset: Double, how: String, ms: Long?, nudge: Double): String {
        val hand = if (nudge != 0.0) ", nudged %+.2f s by hand".format(Locale.ROOT, nudge) else ""
        return when {
            source == "file" -> "embedded subtitles, nothing to fit"
            source.isEmpty() -> "no subtitles"
            fitted == null -> "couldn't align, offset %.2f s kept".format(Locale.ROOT, offset) + hand
            else -> "offset %.2f s from %s".format(Locale.ROOT, offset, how.ifEmpty { "?" }) +
                (ms?.let { " in %.1f s".format(Locale.ROOT, it / 1000.0) } ?: "") +
                (if (unfitted) ", some parts couldn't align" else "") + hand
        }
    }

    fun of(live: LiveLines, show: String, episode: Int?, video: String, addon: String, jimakuFile: String, addonEnglish: Boolean,
           length: Double?, nudge: Double, errors: List<String>, at: Long = System.currentTimeMillis(), audio: String = live.audio): Play {
        val subtitles = when (live.source) {
            "jimaku" -> SubReports.fileName(jimakuFile).ifEmpty { null }?.let { "Jimaku $it" } ?: "subtitle file"
            "file" -> "embedded " + live.textTrack.ifEmpty { "track" }
            else -> "none"
        }
        val second = when {
            addonEnglish -> "English file from the addon"
            live.englishTrack -> "embedded English track " + live.textTrack
            else -> "none"
        }
        val lastLine = live.lines.lastOrNull()?.second?.plus(live.offset)?.takeIf { live.source == "jimaku" }
        return Play(at, clean(show), episode, mode(video), clean(addon), clean(subtitles), clean(second),
            fit(live.source, live.fitted, live.unfitted, live.offset, live.fitHow, live.fitMs, nudge), clean(audio),
            length?.takeIf { it > 0 }, lastLine, errors.distinct().takeLast(ERRORS_MAX).map(::clean))
    }
}
