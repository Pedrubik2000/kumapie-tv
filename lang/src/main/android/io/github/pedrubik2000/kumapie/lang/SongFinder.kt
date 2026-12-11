package io.github.pedrubik2000.kumapie.lang

import android.content.SharedPreferences
import io.github.pedrubik2000.kumapie.data.EpisodeDetail
import io.github.pedrubik2000.kumapie.player.Song
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import kotlin.math.abs

object SongFinder {
    private const val LENGTH_SLACK_S = 3.0
    private const val MISS_MS = 7 * 24 * 3_600_000L
    private const val TIMEOUT = 5_000
    private val opening = Regex("^(op|opening|intro)(?![a-z])", RegexOption.IGNORE_CASE)
    private val ending = Regex("^(ed|ending|outro|credits)(?![a-z])", RegexOption.IGNORE_CASE)

    fun find(prefs: SharedPreferences, episode: EpisodeDetail, durationS: Double): List<Song> =
        runCatching { aniSkip(prefs, episode, durationS) }.getOrDefault(emptyList()).ifEmpty { if (episode.video.substringBefore('?').endsWith(".mkv", true)) fromChapters(MkvIndex.chapters(episode.video), durationS) else emptyList() }

    fun parse(json: String, durationS: Double): List<Song> {
        val all = JSONObject(json).optJSONArray("results") ?: return emptyList()
        return (0 until all.length()).map { all.getJSONObject(it) }.mapNotNull { r ->
            val kind = r.optString("skipType")
            val i = r.optJSONObject("interval") ?: return@mapNotNull null
            if (abs(r.optDouble("episodeLength") - durationS) > LENGTH_SLACK_S || kind !in listOf("op", "mixed-op", "ed", "mixed-ed")) return@mapNotNull null
            Song(i.getDouble("startTime"), i.getDouble("endTime"), kind.endsWith("ed"))
        }.sortedBy { it.start }
    }

    fun isEnding(name: String): Boolean? = when {
        ending.containsMatchIn(name.trim()) || name.contains("ending", true) -> true
        opening.containsMatchIn(name.trim()) || name.contains("opening", true) -> false
        else -> null
    }

    fun fromChapters(chapters: List<MkvIndex.Chapter>, durationS: Double): List<Song> = chapters.mapIndexedNotNull { i, c ->
        val kind = c.names.firstNotNullOfOrNull(::isEnding) ?: return@mapIndexedNotNull null
        val end = c.end ?: chapters.getOrNull(i + 1)?.start ?: durationS
        Song(c.start, end, kind).takeIf { end > c.start }
    }

    private fun aniSkip(prefs: SharedPreferences, episode: EpisodeDetail, durationS: Double): List<Song> {
        val number = AloneStream.episodeNumber(episode.id) ?: return emptyList()
        val mal = malOf(prefs, SubReports.anilistOf(prefs, episode.id) ?: return emptyList()) ?: return emptyList()
        val key = "aniskip_${mal}_$number"
        val cached = prefs.getString(key, null)?.let { runCatching { JSONObject(it) }.getOrNull() }
        if (cached != null && (cached.optBoolean("found") || System.currentTimeMillis() - cached.optLong("at") < MISS_MS)) return parse(cached.toString(), durationS)
        val url = "https://api.aniskip.com/v2/skip-times/$mal/$number?types=op&types=ed&types=mixed-op&types=mixed-ed&episodeLength=0"
        val answer = JSONObject(request(url, null)).put("at", System.currentTimeMillis())
        prefs.edit().putString(key, answer.toString()).apply()
        return parse(answer.toString(), durationS)
    }

    private fun malOf(prefs: SharedPreferences, anilist: Int): Int? {
        val key = "mal_of_anilist_$anilist"
        if (prefs.contains(key)) return prefs.getInt(key, -1).takeIf { it > 0 }
        val body = JSONObject().put("query", "query(\$id:Int){Media(id:\$id){idMal}}").put("variables", JSONObject().put("id", anilist)).toString()
        val mal = JSONObject(request("https://graphql.anilist.co", body)).getJSONObject("data").getJSONObject("Media").optInt("idMal", -1)
        prefs.edit().putInt(key, if (mal > 0) mal else -1).apply()
        return mal.takeIf { it > 0 }
    }

    private fun request(url: String, body: String?): String = (URL(url).openConnection() as HttpURLConnection).run {
        connectTimeout = TIMEOUT; readTimeout = TIMEOUT
        setRequestProperty("User-Agent", "kumapie")
        if (body != null) { requestMethod = "POST"; doOutput = true; setRequestProperty("Content-Type", "application/json"); outputStream.use { it.write(body.toByteArray()) } }
        try {
            if (responseCode !in 200..299 && responseCode != 404) throw java.io.IOException("HTTP $responseCode")
            (if (responseCode == 404) errorStream else inputStream).use { it.readBytes().toString(Charsets.UTF_8) }
        } finally { disconnect() }
    }
}
