package io.github.pedrubik2000.kumapie.desktop

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import io.github.pedrubik2000.kumapie.data.Addons
import io.github.pedrubik2000.kumapie.data.AniListBrowse
import io.github.pedrubik2000.kumapie.data.Found
import io.github.pedrubik2000.kumapie.data.Jimaku
import io.github.pedrubik2000.kumapie.data.Settings
import io.github.pedrubik2000.kumapie.lang.SavedEpisodes
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.io.File

object LocalFiles {
    private const val FOLDER = "local_folder"
    private const val MATCHES = "local_match"
    private const val MISSES = "local_miss"
    private const val ADDED = "local_saved"
    private const val RETRY_MS = 7 * 24 * 3_600_000L
    private const val SEARCH_GAP_MS = 1_000L
    const val MIN_LINES = 30
    private val VIDEO = setOf("mkv", "mp4", "avi", "webm", "m4v", "mov", "ts")
    private val SUBS = setOf("srt", "ass", "ssa")
    private val JA = Regex("""(?i)[._-](ja|jp|jpn|japanese)[._-]""")
    private val TAGS = Regex("""\[[^\]]*]|\([^)]*\)|【[^】]*】""")
    private val PATTERNS = listOf(
        Regex("""(?i)\bS(\d{1,2})\s?E(\d{1,3})\b"""), Regex("""第\s*(\d{1,3})\s*[話话回集]"""), Regex("""(?i)\b(?:EP?|Episode|Folge)\.?\s?(\d{1,3})\b"""),
        Regex("""\s-\s(\d{1,3})(?:v\d)?\b"""), Regex("""\s(\d{1,3})\s*$"""),
    )

    class Ep(val file: File, val number: Int)

    class Group(val key: String, val show: String, val season: Int?, val eps: List<Ep>) {
        val query get() = show + if ((season ?: 1) > 1) " Season $season" else ""
    }

    var groups by mutableStateOf(emptyList<Group>())
    var matches by mutableStateOf(emptyMap<String, Found>())
    var scanning by mutableStateOf(false)
    val founds get() = matches.values.distinctBy { it.id }

    fun folder(settings: Settings): String? = settings.prefs.getString(FOLDER, null)?.takeIf { it.isNotBlank() }

    fun setFolder(settings: Settings, dir: File) = settings.prefs.edit().putString(FOLDER, dir.path).apply()

    internal fun parse(path: String): Triple<String, Int?, Int>? {
        val file = File(path)
        var s = file.nameWithoutExtension.replace(TAGS, " ").replace('_', ' ')
        if (' ' !in s.trim()) s = s.replace('.', ' ')
        val trim = charArrayOf(' ', '-', '.', '_')
        for (p in PATTERNS) {
            val m = p.find(s) ?: continue
            val title = s.substring(0, m.range.first).trim(*trim).ifEmpty { file.parentFile?.name?.replace(TAGS, " ")?.trim(*trim).orEmpty() }
            val season = if (m.groupValues.size > 2) m.groupValues[1].toInt() else null
            return title.takeIf { it.isNotEmpty() }?.let { Triple(it, season, m.groupValues.last().toInt()) }
        }
        return s.trim(*trim).takeIf { it.isNotEmpty() }?.let { Triple(it, null, 1) }
    }

    internal fun group(files: List<File>): List<Group> = files.mapNotNull { f -> parse(f.path)?.let { (t, s, n) -> Triple(t, s, Ep(f, n)) } }
        .groupBy { (t, s, _) -> t.lowercase().filter(Char::isLetterOrDigit) + "|" + (s ?: 1) }
        .map { (k, v) -> Group(k, v.first().first, v.firstNotNullOfOrNull { it.second }, v.map { it.third }.sortedBy { it.number }) }
        .sortedBy { it.show.lowercase() }

    fun scan(root: File) = group(root.walk().filter { it.isFile && it.extension.lowercase() in VIDEO }.toList())

    private fun stored(settings: Settings): Map<String, Found> = runCatching {
        JSONObject(settings.prefs.getString(MATCHES, "{}")).let { o ->
            o.keys().asSequence().associateWith { k -> o.getJSONObject(k).let { Found(it.getString("id"), it.optString("type", "series"), it.optString("name"), it.optString("poster"), it.optString("year"), it.optString("background"), nameJa = it.optString("name_ja")) } }
        }
    }.getOrDefault(emptyMap())

    private fun keep(settings: Settings, all: Map<String, Found>) {
        matches = all
        val o = JSONObject()
        all.forEach { (k, f) -> o.put(k, JSONObject().put("id", f.id).put("type", f.type).put("name", f.name).put("poster", f.poster).put("year", f.year).put("background", f.background).put("name_ja", f.nameJa)) }
        settings.prefs.edit().putString(MATCHES, o.toString()).apply()
    }

    private suspend fun lookup(settings: Settings, text: String): List<Found>? = runCatching {
        AniListBrowse.page(AniListBrowse.Query(search = text, sort = listOf("SEARCH_MATCH")), 1, settings.anilistToken, settings.prefs).items.mapNotNull { it.found() }
    }.getOrNull()

    suspend fun search(settings: Settings, text: String): List<Found> = lookup(settings, text).orEmpty()

    private fun misses(settings: Settings): Map<String, Long> = runCatching {
        JSONObject(settings.prefs.getString(MISSES, "{}")).let { o -> o.keys().asSequence().associateWith { o.getLong(it) } }
    }.getOrDefault(emptyMap())

    private fun keepMisses(settings: Settings, all: Map<String, Long>) = settings.prefs.edit().putString(MISSES, JSONObject(all).toString()).apply()

    suspend fun refresh(settings: Settings, force: Boolean = false) {
        if (scanning) return
        val root = folder(settings)?.let(::File)?.takeIf { it.isDirectory } ?: run { groups = emptyList(); return }
        scanning = true
        try {
            withContext(Dispatchers.IO) { matches = stored(settings); groups = scan(root) }
            if (System.getProperty("kumapie.shot") == null) {
                var missed = misses(settings)
                var asked = false
                for (g in groups.filter { it.key !in matches && (force || System.currentTimeMillis() - (missed[it.key] ?: 0) > RETRY_MS) }) {
                    if (asked) delay(SEARCH_GAP_MS)
                    asked = true
                    val hits = lookup(settings, g.query) ?: break
                    hits.firstOrNull()?.let { keep(settings, matches + (g.key to it)) } ?: run { missed = missed + (g.key to System.currentTimeMillis()); keepMisses(settings, missed) }
                }
            }
        } finally { scanning = false }
    }

    suspend fun fix(settings: Settings, addons: Addons, key: String, found: Found) {
        val old = matches[key]
        keep(settings, matches + (key to found))
        keepMisses(settings, misses(settings) - key)
        val added = settings.prefs.getStringSet(ADDED, emptySet()).orEmpty()
        if (old != null && old.id in added && matches.values.none { it.id == old.id }) {
            runCatching { addons.save(old, false) }
            settings.prefs.edit().putStringSet(ADDED, added - old.id).apply()
        }
    }

    fun fileFor(episode: String): File? {
        val title = Addons.titleOf(episode)
        val n = episode.takeIf { it != title }?.substringAfterLast(':')?.toIntOrNull() ?: return null
        return groups.filter { matches[it.key]?.id == title }.flatMap { it.eps }.firstOrNull { it.number == n && it.file.isFile }?.file
    }

    suspend fun query(addons: Addons, settings: Settings, pick: StreamPick): Map<String, String>? {
        val title = Addons.titleOf(pick.episode)
        val found = matches.values.firstOrNull { it.id == title } ?: return null
        val file = fileFor(pick.episode) ?: return null
        if (addons.saved().none { it.id == title }) runCatching { addons.save(found, true) }.onSuccess { settings.prefs.edit().putStringSet(ADDED, settings.prefs.getStringSet(ADDED, emptySet()).orEmpty() + title).apply() }
        return mapOf("lang" to "ja", "type" to "series", "id" to pick.episode, "title" to pick.name, "show" to found.name, "url" to file.toPath().toUri().toASCIIString(), "file" to file.name)
    }

    fun shared(): List<Pair<SavedEpisodes.Meta, File>> = groups.flatMap { g ->
        val f = matches[g.key] ?: return@flatMap emptyList()
        g.eps.filter { it.file.isFile }.map { SavedEpisodes.Meta("${f.id}:${it.number}", f.id, f.name, it.number, it.file.length(), it.file.lastModified(), it.file.extension) to it.file }
    }.distinctBy { it.first.id }

    fun subtitles(url: String): List<Jimaku.Line>? {
        val video = runCatching { File(java.net.URI(url)) }.getOrNull()?.takeIf { it.isFile } ?: return null
        return embedded(video) ?: sidecar(video)
    }

    private fun embedded(video: File): List<Jimaku.Line>? {
        if (video.extension.lowercase() !in setOf("mkv", "webm")) return null
        val tracks = runCatching { Mkv.read(video) }.getOrNull().orEmpty()
        fun lines(t: Mkv.Track) = runCatching { Jimaku.japanese(Jimaku.cues(if (t.codec == "S_TEXT/UTF8") "x.srt" else "x.ass", Mkv.text(t).toByteArray())) }.getOrNull()?.takeIf { it.isNotEmpty() }
        return tracks.sortedBy { it.lang !in setOf("jpn", "ja", "jp") }.firstNotNullOfOrNull(::lines)
    }

    private fun sidecar(video: File): List<Jimaku.Line>? {
        return video.parentFile.listFiles { f -> f.extension.lowercase() in SUBS && f.name.startsWith(video.nameWithoutExtension + ".") }.orEmpty()
            .sortedBy { if (JA.containsMatchIn(it.name)) 0 else 1 }
            .firstNotNullOfOrNull { f -> runCatching { Jimaku.japanese(Jimaku.cues(f.name, f.readBytes())) }.getOrNull()?.takeIf { it.isNotEmpty() } }
    }
}
