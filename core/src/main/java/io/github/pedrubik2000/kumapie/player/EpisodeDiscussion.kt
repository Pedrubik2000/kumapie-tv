package io.github.pedrubik2000.kumapie.player

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalUriHandler
import io.github.pedrubik2000.kumapie.data.StreamedEpisode
import io.github.pedrubik2000.kumapie.data.objects
import io.github.pedrubik2000.kumapie.i18n.tr
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONObject

data class EpisodeDiscussion(private val show: String, private val number: Int) {
    private val phrase = "\"Episode $number discussion\""
    private fun encode(text: String) = URLEncoder.encode(text, "UTF-8")
    val search = "https://www.google.com/search?q=" + encode("site:reddit.com/r/anime $show $phrase")
    private val query = "https://www.reddit.com/r/anime/search.json?restrict_sr=on&raw_json=1&limit=25&q=" +
        encode("author:AutoLovepon $show $phrase")

    fun resolve(fetch: (String) -> String = ::request): String = runCatching {
        JSONObject(fetch(query)).getJSONObject("data").getJSONArray("children").objects()
            .map { it.getJSONObject("data") }
            .filter { it.optString("subreddit").equals("anime", true) && it.optString("author").equals("AutoLovepon", true) }
            .filter { matches(it.optString("title")) }
            .map { it.getString("id") }.distinct().singleOrNull()?.takeIf { it.matches(Regex("[a-z0-9]+")) }
            ?.let { "https://www.reddit.com/r/anime/comments/$it/" }
    }.getOrElse { runCatching { rankings(fetch("https://abysswatcherbel.github.io/")) }.getOrNull() } ?: search

    private fun rankings(page: String): String? {
        val romanized = Regex("""<img [^>]*alt="([^"]+)"[^>]*class="anime-img"""")
        val english = Regex("""<span class="anime-name">([^<]+)</span>""")
        val link = Regex("""href="https://www\.reddit\.com/r/anime/comments/([a-z0-9]+)/""")
        val expected = normal(show)
        return page.split("<tr>").asSequence().map { it.substringBefore("</tr>") }
            .filter { it.contains("""<span class="episode">Episode $number</span>""") }
            .filter { row ->
                listOf(romanized, english).any { pattern ->
                    pattern.find(row)?.groupValues?.get(1)?.let { normal(it.replace("&amp;", "&").replace("&#39;", "'")) } == expected
                }
            }
            .mapNotNull { link.find(it)?.groupValues?.get(1) }.distinct().singleOrNull()
            ?.let { "https://www.reddit.com/r/anime/comments/$it/" }
    }

    private fun matches(title: String): Boolean {
        val suffix = Regex("""\s+-\s+Episode 0*$number discussion(?:\s+-\s+FINAL|\s+\((?:final|end)\))?\s*$""", RegexOption.IGNORE_CASE)
        val names = suffix.find(title)?.let { title.take(it.range.first) } ?: return false
        return names.split('•').any { normal(it) == normal(show) }
    }

    private fun normal(text: String) = text.lowercase().filter { it.isLetterOrDigit() || it in "!?+" }

    private fun request(url: String): String {
        val connection = URL(url).openConnection() as HttpURLConnection
        return try {
            connection.connectTimeout = 2500
            connection.readTimeout = 2500
            connection.setRequestProperty("User-Agent", "kumapie:episode-discussion:1.0")
            connection.inputStream.bufferedReader().use { it.readText() }
        } finally {
            connection.disconnect()
        }
    }

    companion object {
        fun of(show: String, id: String): EpisodeDiscussion? {
            val parts = StreamedEpisode.addonId(id).split(':')
            val number = parts.last().toIntOrNull()?.takeIf { it > 0 } ?: return null
            if (parts.size < 3) return null
            val season = parts[parts.lastIndex - 1].toIntOrNull()?.takeIf { parts.first() != "kitsu" }
            return numbered(show, number, season)
        }

        fun numbered(show: String, number: Int?, season: Int?): EpisodeDiscussion? {
            if (number == null || number <= 0 || show.isBlank() || season == 0) return null
            return EpisodeDiscussion(if (season == null || season <= 1) show else "$show Season $season", number)
        }
    }
}

@Composable
fun DiscussionButton(discussion: EpisodeDiscussion?, pause: () -> Unit, lookup: (EpisodeDiscussion) -> String = { it.resolve() },
                     button: @Composable (String, () -> Unit) -> Unit) {
    if (discussion == null) return
    val browser = LocalUriHandler.current
    val scope = rememberCoroutineScope()
    var busy by remember(discussion) { mutableStateOf(false) }
    var failed by remember(discussion) { mutableStateOf(false) }
    val label = when {
        busy -> tr("Finding discussion…")
        failed -> tr("Couldn’t open Reddit. Try again")
        else -> tr("Reddit discussion")
    }
    button(label) {
        if (!busy) {
            busy = true
            pause()
            scope.launch {
                val url = withContext(Dispatchers.IO) { lookup(discussion) }
                failed = runCatching { browser.openUri(url) }.isFailure
                busy = false
            }
        }
    }
}
