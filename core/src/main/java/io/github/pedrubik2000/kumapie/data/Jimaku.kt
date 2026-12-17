package io.github.pedrubik2000.kumapie.data

import io.github.pedrubik2000.kumapie.data.JimakuRelease.always
import io.github.pedrubik2000.kumapie.data.JimakuRelease.cutOf
import io.github.pedrubik2000.kumapie.data.JimakuRelease.releaseOf
import io.github.pedrubik2000.kumapie.data.JimakuRelease.wordsOf
import io.github.pedrubik2000.kumapie.i18n.tr
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import android.content.SharedPreferences
import java.io.ByteArrayInputStream
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder
import java.text.Normalizer
import java.util.zip.ZipInputStream

object Jimaku {
    private const val API = "https://jimaku.cc/api"
    private const val AGENT = "kumapie (github.com/Pedrubik2000/kumapie-tv)"
    private val SUB_EXT = listOf(".srt", ".ass", ".ssa", ".vtt")

    data class Line(val start: Double, val end: Double, val text: String)

    suspend fun lines(key: String, show: String, season: Int?, episode: Int?, videoName: String = "", skip: Int = 0, duration: suspend () -> Double? = { null }, songs: Boolean = false, id: String? = null, prefs: SharedPreferences? = null): List<Line> {
        if (key.isBlank()) error("Jimaku needs your API key (free, jimaku.cc): add it in Settings")
        if (skip > 0) return fetch(key, show, season, episode, videoName, skip, songs = songs, id = id, prefs = prefs)
        val saved = savedFile(show, season, episode, videoName, songs)
        if (saved != null) kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) { saved.takeIf { it.exists() }?.let { f ->
            runCatching { org.json.JSONArray(f.readText()).let { a -> (0 until a.length()).map { a.getJSONArray(it).let { l -> Line(l.getDouble(0), l.getDouble(1), l.getString(2)) } } } }
                .getOrNull() } }?.takeIf { fitsLength(it, duration()) }?.let(::japanese)?.takeIf { it.isNotEmpty() }?.let { return it }
        return fetch(key, show, season, episode, videoName, 0, duration, songs, id, prefs).also { keep(show, season, episode, videoName, it, songs = songs) }
    }

    fun keep(show: String, season: Int?, episode: Int?, videoName: String, lines: List<Line>, fitted: Boolean = false, songs: Boolean = false) {
        val name = names[slot(show, season, episode, videoName, songs)].orEmpty()
        if (fitted && name.isNotEmpty()) releaseFile(show)?.let { f -> runCatching { f.parentFile?.mkdirs(); f.writeText(name) } }
        val saved = savedFile(show, season, episode, videoName, songs)
        if (saved != null && lines.isNotEmpty()) runCatching {
            saved.parentFile?.mkdirs()
            if (name.isNotEmpty()) java.io.File(saved.path.removeSuffix(".json") + ".name").writeText(name)
            saved.writeText(org.json.JSONArray(lines.map { org.json.JSONArray().put(it.start).put(it.end).put(it.text) }).toString())
        }
    }

    fun drop(show: String, season: Int?, episode: Int?, videoName: String, songs: Boolean) {
        names.remove(slot(show, season, episode, videoName, songs))
        savedFile(show, season, episode, videoName, songs)?.let { f -> f.delete(); java.io.File(f.path.removeSuffix(".json") + ".name").delete() }
    }

    fun use(show: String, season: Int?, episode: Int?, videoName: String, songs: Boolean, name: String) { names[slot(show, season, episode, videoName, songs)] = name }

    fun inUse(show: String, season: Int?, episode: Int?, videoName: String, songs: Boolean): String = names[slot(show, season, episode, videoName, songs)]
        ?: savedFile(show, season, episode, videoName, songs)?.let { java.io.File(it.path.removeSuffix(".json") + ".name") }?.takeIf { it.exists() }
            ?.let { runCatching { it.readText() }.getOrNull() }.orEmpty()

    private val names = java.util.concurrent.ConcurrentHashMap<String, String>()

    private fun slot(show: String, season: Int?, episode: Int?, videoName: String, songs: Boolean) = "$show|$season|$episode|$videoName|4${if (songs) "s" else ""}"

    private fun savedFile(show: String, season: Int?, episode: Int?, videoName: String, songs: Boolean) =
        cache?.let { java.io.File(it, "jimaku/" + slot(show, season, episode, videoName, songs).hashCode().toUInt() + ".json") }

    private fun releaseFile(show: String) = cache?.let { java.io.File(it, "jimaku/release-" + show.hashCode().toUInt() + ".txt") }
    private fun release(show: String) = releaseFile(show)?.takeIf { it.exists() }?.let { runCatching { it.readText() }.getOrNull() }.orEmpty()


    @Volatile var cache: java.io.File? = null

    @Volatile var entryFiles: List<String> = emptyList()
        private set

    val checked = java.util.concurrent.ConcurrentHashMap<String, Boolean>()

    suspend fun entries(key: String, query: String): List<Triple<Int, String, String>> {
        val found = JSONArray(BodyText.text(get("$API/entries/search?anime=true&query=${enc(query)}", key)))
        return (0 until found.length()).map { found.getJSONObject(it) }.map { e ->
            Triple(e.getInt("id"), e.optString("name"), listOf("english_name", "japanese_name").map { e.optString(it) }.filter { it.isNotBlank() && it != "null" }.joinToString(" · "))
        }
    }

    fun forgetMiss(show: String) { misses.keys.removeAll { it.startsWith("$show|") } }

    suspend fun files(key: String, show: String, season: Int?, episode: Int?, videoName: String = "", id: String? = null, prefs: SharedPreferences? = null): List<Pair<String, String>> {
        val raw = java.util.IdentityHashMap<List<Pair<String, String>>, List<String>>()
        return found(key, show, season, episode, videoName, id, prefs, raw).also { entryFiles = raw[it].orEmpty() }
    }

    private suspend fun found(key: String, show: String, season: Int?, episode: Int?, videoName: String, id: String?, prefs: SharedPreferences?,
                              raw: MutableMap<List<Pair<String, String>>, List<String>>): List<Pair<String, String>> {
        if (key.isBlank()) error("Jimaku needs your API key (free, jimaku.cc): add it in Settings")
        suspend fun of(entry: Int): List<Pair<String, String>> {
            val files = JSONArray(BodyText.text(get("$API/entries/$entry/files", key)))
            val all = (0 until files.length()).map { files.getJSONObject(it).let { f -> f.getString("name") to f.getString("url") } }
            return rank(all, episode, videoName, release(show), show, always(prefs, show)).also { raw[it] = all.map { f -> f.first } }
        }
        prefs?.getString(JimakuRelease.ENTRY + show, null)?.toIntOrNull()?.let { return of(it) }
        val missed = "$show|$episode"
        misses[missed]?.takeIf { System.currentTimeMillis() - it.first < MISS_MS }?.let { m -> if (episode != null && m.second.isNotEmpty()) error(noFile(m.second, episode)) else return emptyList() }
        val seen = LinkedHashMap<Int, String>()
        val ran = HashSet<String>()
        var zipOnly: List<Pair<String, String>>? = null
        suspend fun search(q: String, name: String): List<Pair<String, String>>? {
            if (!ran.add(q)) return null
            val found = JSONArray(BodyText.text(get("$API/entries/search?anime=true&$q", key)))
            return walk((0 until found.length()).map { found.getJSONObject(it) }, name, episode, seen) { entry -> of(entry) }
                ?.let { r -> if (direct(r, episode)) r else { if (zipOnly == null) zipOnly = r; null } }
        }
        val mapped = if (id != null && prefs != null) try { AniList.idOfKitsu(id, prefs) } catch (e: kotlinx.coroutines.CancellationException) { throw e } catch (e: Exception) { null } else null
        mapped?.let { search("anilist_id=$it", show)?.let { r -> return r } }
        if (seen.isEmpty()) {
            search("query=${enc(show)}", show)?.let { return it }
            val media = runCatching { anilist(show, season) }.getOrNull()
            if (media != null) {
                search("anilist_id=${media.first}", show)?.let { return it }
                for (t in media.second) search("query=${enc(t)}", t)?.let { return it }
            }
        }
        zipOnly?.let { return it }
        misses[missed] = System.currentTimeMillis() to seen.values.firstOrNull().orEmpty()
        if (episode != null && seen.isNotEmpty()) error(noFile(seen.values.first(), episode))
        return emptyList()
    }

    private val misses = java.util.concurrent.ConcurrentHashMap<String, Pair<Long, String>>()
    private const val MISS_MS = 600_000L

    fun noFile(entry: String, episode: Int) = tr("Jimaku: %1\$s has no file for episode %2\$d", entry, episode)

    fun same(a: String, b: String) = fold(a) == fold(b)

    private fun fold(s: String) = Normalizer.normalize(s, Normalizer.Form.NFKC).lowercase().replace('×', 'x').filter(Char::isLetterOrDigit)

    const val ENTRIES = 4

    fun direct(files: List<Pair<String, String>>, episode: Int?) = files.any { (n, _) -> !n.lowercase().endsWith(".zip") && (episode == null || numbers(n).second == episode) }

    inline fun walk(entries: List<JSONObject>, query: String, episode: Int?, seen: MutableMap<Int, String>, files: (Int) -> List<Pair<String, String>>): List<Pair<String, String>>? {
        val first = entries.sortedBy { e -> if (listOf("name", "english_name", "japanese_name").any { same(e.optString(it), query) }) 0 else 1 }
        var zipOnly: List<Pair<String, String>>? = null
        for (e in first.take(ENTRIES)) {
            val n = e.getInt("id")
            if (seen.put(n, e.optString("name")) != null) continue
            val f = files(n)
            if (direct(f, episode)) return f
            if (zipOnly == null && f.isNotEmpty()) zipOnly = f
        }
        return zipOnly
    }

    suspend fun picked(key: String, file: Pair<String, String>, show: String, season: Int?, episode: Int?, videoName: String = "", songs: Boolean = false): List<Line> {
        val all = read(key, file, episode, songs)
        val ja = japanese(all)?.takeIf { it.isNotEmpty() } ?: error(tr("%s has no Japanese lines", file.first))
        use(show, season, episode, videoName, songs, file.first)
        keep(show, season, episode, videoName, ja, songs = songs)
        return ja
    }

    fun why(show: String, episode: Int?, error: Throwable?): String = error?.message?.takeIf { it.isNotBlank() }
        ?: if (episode == null) tr("Jimaku has no Japanese subtitles for %s", show) else tr("Jimaku has no Japanese subtitles for %1\$s episode %2\$d", show, episode)

    private suspend fun fetch(key: String, show: String, season: Int?, episode: Int?, videoName: String, skip: Int = 0, duration: suspend () -> Double? = { null }, songs: Boolean = false, id: String? = null, prefs: SharedPreferences? = null): List<Line> {
        val ranked = files(key, show, season, episode, videoName, id, prefs)
        if (ranked.isEmpty()) return emptyList()
        if (skip > 0) return ranked.getOrNull(skip)?.let { f -> japanese(attempt(key, f, episode, songs).orEmpty()).orEmpty().also { if (it.isNotEmpty()) use(show, season, episode, videoName, songs, f.first) } }.orEmpty()
        var best: Triple<Int, String, List<Line>>? = null
        var failed = 0
        for (f in ranked.take(CUTS + 1)) {
            val all = attempt(key, f, episode, songs)
            if (all == null) { failed++; continue }
            val ja = japanese(all)?.takeIf { it.isNotEmpty() }
            if (ja == null) continue
            val d = duration()
            if (d != null && d > 0) checked[f.second] = fitsLength(ja, d)
            val score = (if (fitsLength(ja, d)) 2 else 0) + if (ja.size == all.size) 1 else 0
            if (score == 3) { use(show, season, episode, videoName, songs, f.first); return ja }
            if (best == null || score > best.first) best = Triple(score, f.first, ja)
        }
        if (best == null && failed > 0 && failed == minOf(ranked.size, CUTS + 1)) error(tr("Jimaku has subtitles for this episode, but none would download"))
        if (best == null && ranked.isNotEmpty()) error(tr("Jimaku has subtitles for this episode, none in Japanese"))
        best?.let { use(show, season, episode, videoName, songs, it.second) }
        return best?.third.orEmpty()
    }

    fun japanese(lines: List<Line>): List<Line>? {
        val kana = lines.count { KANA.containsMatchIn(it.text) }
        return when {
            lines.isEmpty() || kana * 20 >= lines.size * 17 -> lines
            kana * 5 < lines.size -> null
            else -> lines.filter { KANA.containsMatchIn(it.text) }
        }
    }

    private suspend fun attempt(key: String, best: Pair<String, String>, episode: Int?, songs: Boolean): List<Line>? =
        try { read(key, best, episode, songs) } catch (e: kotlinx.coroutines.CancellationException) { throw e } catch (e: Exception) { null }

    private suspend fun read(key: String, best: Pair<String, String>, episode: Int?, songs: Boolean): List<Line> {
        var name = best.first
        var data = get(best.second, key)
        if (name.lowercase().endsWith(".zip")) {
            val inside = unzip(data) { n -> SUB_EXT.any(n.lowercase()::endsWith) && (episode == null || numbers(n).second == episode) }
                .minByOrNull { (n, _) -> !n.lowercase().endsWith(".srt") } ?: return emptyList()
            name = inside.first
            data = inside.second
        }
        return cues(name, data, songs = songs)
    }

    private const val CUTS = 3

    fun notes(text: String): String = text.replace(Regex("""\s*\([^)]*\)"""), "").trim()

    fun owner(spans: List<Pair<Double, Double>>, start: Double, end: Double): Int = spans.indices.maxByOrNull { i ->
        val (a, b) = spans[i]
        val overlap = minOf(b, end) - maxOf(a, start)
        if (overlap > 0) overlap else -minOf(kotlin.math.abs(start - b), kotlin.math.abs(a - end))
    } ?: -1

    fun withEnglish(scenes: List<Scene>, cues: List<Line>, open: Set<Int> = emptySet()): List<Scene> {
        val spans = scenes.map { it.start to it.end }
        val by = cues.withIndex().groupBy { (i, c) -> owner(spans, c.start, if (i in open) c.start + 0.001 else c.end) }
        return scenes.mapIndexed { i, s ->
            s.copy(english = by[i].orEmpty().map { it.value }.sortedBy { it.start }.map { io.github.pedrubik2000.kumapie.data.Line(it.start, it.end, it.text) })
        }
    }

    fun fitsLength(lines: List<Line>, duration: Double?): Boolean = duration == null || duration <= 0 || lines.isEmpty() ||
        lines.last().start <= duration + 120 && lines.maxOf { it.end } >= duration * 0.6

    fun rank(files: List<Pair<String, String>>, episode: Int?, videoName: String = "", release: String = "", show: String = "", always: String = ""): List<Pair<String, String>> {
        val title = wordsOf(show)
        val words = wordsOf(videoName) - title
        val released = wordsOf(release.substringBeforeLast('.')) - title
        val cut = cutOf(wordsOf(videoName))
        fun score(name: String): List<Int> {
            val n = name.lowercase()
            val zh = ZH_TAG.containsMatchIn(n)
            return listOf(if (episode == null || numbers(n).second == episode) 1 else 0, if (SUB_EXT.any(n::endsWith)) 1 else 0,
                if (!zh) 2 else if (JA_TAG.containsMatchIn(n)) 1 else 0, if (always.isNotEmpty() && releaseOf(name).equals(always, ignoreCase = true)) 1 else 0,
                wordsOf(n.substringBeforeLast('.')).intersect(released).size, if (cut != null && cutOf(wordsOf(n)) == cut) 1 else 0,
                wordsOf(n).intersect(words).size, if (n.endsWith(".srt")) 1 else 0)
        }
        return files.filter { (n, _) -> n.lowercase().let { l -> l.endsWith(".zip") || (SUB_EXT.any(l::endsWith) && (episode == null || numbers(n).second == episode)) } }
            .sortedWith { a, b -> score(b.first).zip(score(a.first)).firstOrNull { it.first != it.second }?.let { it.first - it.second } ?: 0 }
    }

    fun numbers(name: String): Pair<Int?, Int?> {
        val stem = name.substringAfterLast('/').substringBeforeLast('.')
        Regex("""[Ss](\d{1,2})[ ._-]?[Ee](\d{1,3})""").find(stem)?.let { return it.groupValues[1].toInt() to it.groupValues[2].toInt() }
        val season = Regex("""(?:[Ss]taffel|[Ss]eason)[ ._-]?(\d{1,2})""").find(stem)?.groupValues?.get(1)?.toInt()
        for (p in listOf("""\b(?:[Ee][Pp]?|[Ff]olge)[ ._-]?(\d{1,3})\b""", """ - (\d{1,3})\b""", """(?<![\dxp])(\d{1,2})(?![\dp])"""))
            Regex(p).find(stem)?.let { return season to it.groupValues[1].toInt() }
        return season to null
    }

    private val CHINESE_STYLE by lazy { Regex("""CN|CHS|CHT|ZH|[中简繁]|(?i:(?:^|[\W_])(?:cn|chs|cht|zh|chi)(?:$|[\W_]))""") }
    private val SONG_OR_SIGN by lazy { Regex("""sign|\bop\d*\b|\bed\d*\b|opening|ending|song|karaoke|kfx|lyric|\brom|romaji|kanji|title|insert|typeset|\bts\b|credit|staff""", RegexOption.IGNORE_CASE) }
    private val ZH_TAG by lazy { Regex("""(?:^|[^a-z])(?:zh|chs|cht|chi|sc|tc|big5)(?:[^a-z]|$)|[简繁]|中文""") }
    private val JA_TAG by lazy { Regex("""(?:^|[^a-z])(?:ja|jp|jpn|japanese)(?:[^a-z]|$)|日本語""") }
    private val KANA by lazy { Regex("[ぁ-ヿ]") }
    private val JAPANESE by lazy { Regex("[぀-ヿ一-鿿]") }
    private const val STAMP = """(?:(\d+):)?(\d+):(\d+)[,.](\d+)"""

    val ARROW by lazy { Regex("$STAMP\\s*-->\\s*$STAMP") }

    fun cues(name: String, data: ByteArray, said: (String) -> String = ::spoken, songs: Boolean = false): List<Line> {
        val text = decode(data).replace("\r", "")
        val out = ArrayList<Line>()
        if (name.lowercase().let { it.endsWith(".ass") || it.endsWith(".ssa") }) {
            var fields: List<String>? = null
            var events = false
            for (line in text.lines()) when {
                line.startsWith("[") -> events = line.trim().lowercase() == "[events]"
                line.startsWith("Format:") && events -> fields = line.substring(7).split(",").map { it.trim().lowercase() }
                line.startsWith("Dialogue:") -> {
                    val f = fields ?: continue
                    val row = f.zip(line.substring(9).split(",", limit = f.size)).toMap()
                    val style = row["style"].orEmpty()
                    val body = row["text"].orEmpty()
                    val sung = songs && lyric(style, body)
                    if (CHINESE_STYLE.containsMatchIn(style) || !sung && !dialogue(style, body)) continue
                    val said = (if (sung) "♪" else "") + body.replace(Regex("""\{[^}]*\}"""), "").replace(Regex("""\\[Nn]"""), "\n").replace("\\h", " ").trim()
                    val a = time(row["start"].orEmpty())
                    val b = time(row["end"].orEmpty())
                    if (said.isNotEmpty() && a != null && b != null) out += Line(a, b, said)
                }
            }
        } else for (block in text.split(Regex("""\n\s*\n"""))) {
            val m = ARROW.find(block) ?: continue
            val body = block.substring(m.range.last + 1).substringAfter('\n', "").trim().lines().joinToString("\n") { it.trim() }
                .replace(Regex("""<[^>]+>|\{[^}]*\}"""), "").trim()
            val g = m.groupValues
            if (body.isNotEmpty()) out += Line(secs(g[1], g[2], g[3], g[4]), secs(g[5], g[6], g[7], g[8]), body)
        }
        val seen = HashSet<Line>()
        return out.sortedBy { it.start }.mapNotNull { l ->
            val sung = "♪" in l.text
            if (sung && !(songs && KANA.containsMatchIn(l.text))) return@mapNotNull null
            val t = said(l.text).let { if (sung && it.isNotEmpty()) SONG + it else it }
            Line(Math.round(l.start * 1000) / 1000.0, Math.round(l.end * 1000) / 1000.0, t).takeIf { t.isNotEmpty() && seen.add(it) }
        }
    }

    private const val SONG = "♪ "
    private val SONG_STYLE by lazy { Regex("""\bop\d*\b|\bed\d*\b|opening|ending|song|karaoke|lyric|insert|\bin\b""", RegexOption.IGNORE_CASE) }
    private val NOT_LYRICS by lazy { Regex("""sign|\brom|romaji|title|typeset|\bts\b|stars|eyecatch|logo|card|kfx|staff|credit""", RegexOption.IGNORE_CASE) }

    private fun lyric(style: String, body: String): Boolean = style.replace(Regex("[-_]"), " ").let { SONG_STYLE.containsMatchIn(it) && !NOT_LYRICS.containsMatchIn(it) } &&
        !Regex("""\\(k[fo]?\d|p[1-9]|pos|move)""").containsMatchIn(body)

    private fun dialogue(style: String, body: String): Boolean {
        if (SONG_OR_SIGN.containsMatchIn(style) || Regex("""\\(k[fo]?\d|p[1-9])""").containsMatchIn(body)) return false
        return !Regex("""\\(pos|move)""").containsMatchIn(body) ||
            Regex("default|main|dialog|alt|italic|top|flash|overlap", RegexOption.IGNORE_CASE).containsMatchIn(style)
    }

    fun spoken(text: String): String {
        val rows = text.lines().filter { it.isNotBlank() }
        val t = (if (rows.any { KANA.containsMatchIn(it) }) rows.filter { KANA.containsMatchIn(it) || JAPANESE.findAll(it).count() < 5 } else rows)
            .joinToString(" ").replace(Regex("""\([^)]*\)"""), "").replace(Regex("""（[^）]*）|［[^］]*］|\[[^\]]*\]|[♪♬～〜]"""), "").trim()
        val said = JAPANESE.containsMatchIn(t) || (Regex("[0-9０-９]").containsMatchIn(t) && !Regex("[A-Za-zＡ-Ｚａ-ｚ]").containsMatchIn(t))
        return if (said) t.replace(Regex("""\s+"""), " ") else ""
    }

    fun plain(text: String): String = text.replace(Regex("""\s+"""), " ").trim()

    private fun time(s: String): Double? = Regex("""\s*(\d+):(\d+):(\d+)\.(\d+)""").find(s)?.groupValues?.let { secs(it[1], it[2], it[3], it[4]) }
    private fun secs(h: String, m: String, s: String, frac: String) = (h.toIntOrNull() ?: 0) * 3600 + m.toInt() * 60 + s.toInt() + frac.toInt() / Math.pow(10.0, frac.length.toDouble())

    private fun decode(data: ByteArray): String {
        if (data.size >= 2 && ((data[0] == 0xFF.toByte() && data[1] == 0xFE.toByte()) || (data[0] == 0xFE.toByte() && data[1] == 0xFF.toByte()))) return BodyText.text(ByteArrayInputStream(data), Int.MAX_VALUE, Charsets.UTF_16)
        val utf8 = BodyText.text(ByteArrayInputStream(data), Int.MAX_VALUE).removePrefix("\uFEFF")
        return if ('\uFFFD' in utf8) BodyText.text(ByteArrayInputStream(data), Int.MAX_VALUE, charset("windows-31j")) else unmangle(utf8)
    }

    fun unmangle(text: String): String {
        if (!MANGLED.containsMatchIn(text)) return text
        val cp1252 = charset("windows-1252")
        return text.lines().joinToString("\n") { line ->
            if (!MANGLED.containsMatchIn(line)) return@joinToString line
            val bytes = java.io.ByteArrayOutputStream()
            for (c in line) when {
                c.code < 0x80 || c.code in 0xA0..0xFF || c.code in listOf(0x81, 0x8D, 0x8F, 0x90, 0x9D) -> bytes.write(c.code)
                cp1252.newEncoder().canEncode(c) -> bytes.write(c.toString().toByteArray(cp1252))
                else -> return@joinToString line
            }
            String(bytes.toByteArray(), Charsets.UTF_8).takeIf { '\uFFFD' !in it } ?: line
        }
    }
    private val MANGLED by lazy { Regex("[\u00C2\u00C3\u00E2][\u0080-\u00BF\u0152\u0153\u0160\u0161\u0178\u017D\u017E\u0192\u02C6\u02DC\u2013\u2014\u2018-\u201E\u2020-\u2022\u2026\u2030\u2039\u203A\u20AC\u2122]") }

    private fun unzip(data: ByteArray, wanted: (String) -> Boolean): List<Pair<String, ByteArray>> =
        try { unzip(data, Charsets.UTF_8, wanted) } catch (_: IllegalArgumentException) { unzip(data, charset("Shift_JIS"), wanted) }

    private fun unzip(data: ByteArray, names: java.nio.charset.Charset, wanted: (String) -> Boolean): List<Pair<String, ByteArray>> = ZipInputStream(ByteArrayInputStream(data), names).use { z ->
        generateSequence { z.nextEntry }.filter { !it.isDirectory }.map { it.name.substringAfterLast('/') }.filter(wanted)
            .map { it to BodyText.bytes(z, BodyText.big) }.toList()
    }

    private suspend fun anilist(show: String, season: Int?): Pair<Int, List<String>>? = withContext(Dispatchers.IO) {
        val body = JSONObject().put("query", "query(\$s:String){Page(perPage:8){media(search:\$s,type:ANIME){id title{romaji english native}}}}")
            .put("variables", JSONObject().put("s", show)).toString().toByteArray()
        val c = (URL("https://graphql.anilist.co").openConnection() as HttpURLConnection).apply {
            requestMethod = "POST"; doOutput = true; connectTimeout = 15_000; readTimeout = 30_000
            setRequestProperty("Content-Type", "application/json"); setRequestProperty("User-Agent", AGENT)
        }
        try {
            c.outputStream.use { it.write(body) }
            val found = JSONObject(c.inputStream.use { BodyText.text(it) }).getJSONObject("data").getJSONObject("Page").getJSONArray("media")
            val all = (0 until found.length()).map { found.getJSONObject(it) }
            val word = season?.takeIf { it > 1 }?.let { Regex("""\b(?:$it(?:st|nd|rd|th) Season|Season $it)\b|第${it}期""", RegexOption.IGNORE_CASE) }
            val pick = all.firstOrNull { m -> word != null && m.getJSONObject("title").let { t -> t.keys().asSequence().any { k -> word.containsMatchIn(t.optString(k)) } } }
                ?: all.firstOrNull() ?: return@withContext null
            pick.getInt("id") to pick.getJSONObject("title").let { t -> listOf("romaji", "english", "native").map(t::optString).filter { it.isNotBlank() && it != "null" } }
        } finally { c.disconnect() }
    }

    private suspend fun get(url: String, key: String): ByteArray = withContext(Dispatchers.IO) {
        repeat(4) { attempt ->
            val c = (URL(url).openConnection() as HttpURLConnection).apply {
                connectTimeout = 15_000; readTimeout = 60_000
                setRequestProperty("User-Agent", AGENT); setRequestProperty("Authorization", key)
            }
            try {
                when (val code = c.responseCode) {
                    in 200..299 -> return@withContext c.inputStream.use { BodyText.bytes(it, BodyText.big) }
                    429 -> if (attempt < 3) { delay(((c.getHeaderField("x-ratelimit-reset-after")?.toDoubleOrNull() ?: 5.0) * 1000).toLong() + 500); return@repeat }
                    401 -> error("Jimaku refused the API key: check it in Settings")
                    else -> error("jimaku.cc: HTTP $code")
                }
            } finally { c.disconnect() }
        }
        error("jimaku.cc: too many requests, try again in a minute")
    }

    private fun enc(s: String) = URLEncoder.encode(s, "UTF-8")
}
