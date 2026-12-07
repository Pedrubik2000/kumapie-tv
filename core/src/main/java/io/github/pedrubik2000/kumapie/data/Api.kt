package io.github.pedrubik2000.kumapie.data

import io.github.pedrubik2000.kumapie.i18n.tr
import android.util.Log
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL

class Api(private val base: String, private val person: String = "") : Backend, Discovery {
    private val whose get() = if (person.isEmpty()) "" else "?person=$person"

    fun url(path: String): String = if (path.startsWith("http")) path else base + path

    suspend fun info(): ServerInfo = JSONObject(get("/api/tv")).let {
        ServerInfo(api = it.getInt("api"), language = it.optString("language"),
            translation = it.optString("translation"), episodes = it.optInt("episodes"))
    }

    suspend fun shows(): List<Show> = parseShows(showsJson())

    suspend fun showsJson(): String = get("/api/tv/shows$whose")

    fun parseShows(json: String): List<Show> {
        val shows = JSONObject(json).getJSONArray("shows")
        return shows.objects().filter { it.optString("kind") != "visual_novels" }.map { s ->
            Show(
                id = s.getString("id"), title = s.getString("title"), kind = s.optString("kind"),
                poster = url(s.getString("poster")), lang = s.optString("lang", "de"),
                description = s.optString("description"), year = s.optIntOrNull("year"),
                episodes = s.getJSONArray("episodes").objects().map { e ->
                    Episode(
                        id = e.getString("id"), title = episodeTitle(e.getString("title")),
                        season = e.optIntOrNull("season"), number = e.optIntOrNull("episode"),
                        duration = e.optDouble("duration", 0.0), thumb = url(e.getString("thumb")),
                        scenes = e.optInt("scenes"), seen = e.optInt("seen"), easy = e.optInt("easy"),
                        resume = if (e.isNull("resume")) null else e.getDouble("resume"),
                        episodeTitle = e.optString("episode_title").takeIf { it != "null" }.orEmpty(),
                        resumedAt = e.optLong("resumed_at"), watchedFlag = e.optBoolean("watched", e.optInt("scenes") > 0 && e.optInt("seen") >= e.optInt("scenes")),
                    )
                },
            )
        }
    }

    suspend fun episode(id: String): EpisodeDetail = withContext(Dispatchers.Default) { parseEpisode(episodeJson(id)) }

    fun videoUrl(id: String): String = (lan ?: base) + "/api/tv/video/$id"

    @Volatile private var lan: String? = null

    suspend fun findLan() = withContext(Dispatchers.IO) {
        lan = runCatching {
            JSONObject(get("/api/tv")).optString("lan").takeIf { it.isNotEmpty() }?.takeIf {
                val conn = URL("$it/api/tv/video/-").openConnection() as HttpURLConnection
                conn.connectTimeout = 1_500
                conn.readTimeout = 1_500
                try { conn.responseCode == 404 } finally { conn.disconnect() }
            }
        }.getOrNull()
        Log.i("kumapie", "video from ${lan ?: base}")
    }

    suspend fun episodeJson(id: String): String = get("/api/tv/episode/$id$whose")

    fun parseEpisode(json: String): EpisodeDetail {
        val e = JSONObject(json)
        val words = e.getJSONObject("words").let { w ->
            w.keys().asSequence().associateWith { k ->
                w.getJSONObject(k).let {
                    Word(status = it.optString("s", "u"), meaning = it.optString("g"), lemma = it.optString("lemma"), reading = it.optString("r"),
                        stability = if (it.isNull("d")) null else it.optDouble("d"), lookups = it.optInt("n"),
                        marked = it.optBoolean("m"), card = it.optString("c").ifEmpty { null })
                }
            }
        }
        val scenes = e.getJSONArray("scenes").objects().map { s ->
            Scene(
                id = s.getString("id"), index = s.getInt("i"), start = s.getDouble("start"), end = s.getDouble("end"),
                target = s.optBoolean("german"), level = s.optIntOrNull("level"), seen = s.optBoolean("seen"),
                cues = s.getJSONArray("cues").objects().map { c ->
                    val seg = c.getJSONArray("seg")
                    Cue(c.getDouble("start"), c.getDouble("end"), (0 until seg.length()).map { i ->
                        seg.getJSONArray(i).let { Segment(it.getString(0), if (it.isNull(1)) null else it.getString(1)) }
                    })
                },
                english = s.getJSONArray("english").let { en ->
                    (0 until en.length()).map { i -> en.getJSONArray(i).let { Line(it.getDouble(0), it.getDouble(1), it.getString(2)) } }
                },
                meanings = s.getJSONObject("g").let { g -> g.keys().asSequence().associateWith { g.getString(it) } },
                defs = s.optJSONObject("defs")?.let { d ->
                    d.keys().asSequence().associateWith { k ->
                        d.getJSONObject(k).let {
                            val de = it.getJSONArray("de")
                            LineDef(
                                lemma = it.optString("lemma"), english = it.optString("en"), grammar = it.optString("gr"),
                                target = (0 until de.length()).map { i ->
                                    de.getJSONArray(i).let { a -> Segment(a.getString(0), if (a.isNull(1)) null else a.getString(1)) }
                                },
                            )
                        }
                    }
                } ?: emptyMap(),
            )
        }
        return EpisodeDetail(
            id = e.getString("id"), show = e.getString("show"), title = episodeTitle(e.getString("title")), lang = e.optString("lang", "de"),
            duration = e.optDouble("duration", 0.0), video = url(e.getString("video")),
            resume = if (e.isNull("resume")) null else e.getDouble("resume"),
            scenes = lines(scenes, Ranges.parse(e.optJSONArray("ranges"))), words = words,
            work = e.optString("work"), srs = e.optBoolean("srs"),
            ranges = Ranges.parse(e.optJSONArray("ranges")),
            marked = e.optJSONArray("marked")?.let { a -> (0 until a.length()).map(a::getString).toSet() }.orEmpty(),
        )
    }

    override suspend fun progress(episode: String, pos: Double, watched: Double, ranges: List<Span>, done: Boolean) {
        val body = who(JSONObject().put("episode", episode).put("pos", pos).put("watched", watched)
            .put("ranges", Ranges.json(ranges)))
        post("/api/tv/progress", body.toString())
    }

    suspend fun history(): String = get("/api/tv/history$whose")

    suspend fun stats(): Stats {
        val o = JSONObject(get("/api/tv/stats$whose"))
        val days = o.getJSONObject("days").let { d -> d.keys().asSequence().associateWith { d.getDouble(it) } }
        return Stats(
            days = days, today = o.optDouble("today"), week = o.optDouble("week"), total = o.optDouble("total"),
            streak = o.optInt("streak"), scenesSeen = o.optInt("scenes_seen"), scenesTotal = o.optInt("scenes_total"),
            lookups = o.optInt("lookups"), wordsLookedUp = o.optInt("words_looked_up"),
            topLookups = o.getJSONArray("top_lookups").let { a ->
                (0 until a.length()).map { i -> a.getJSONArray(i).let { TopLookup(it.getString(0), it.getInt(1), it.optString(2)) } }
            },
            markedKnown = o.optInt("marked_known"),
            shows = o.getJSONArray("shows").objects().map { ShowProgress(it.getString("title"), it.getInt("seen"), it.getInt("scenes")) },
            langs = o.optJSONObject("langs")?.let { l -> l.keys().asSequence().associateWith { k -> l.getJSONObject(k).let {
                LangTotal(it.optDouble("today"), it.optDouble("week"), it.optDouble("total"), it.optInt("known")) } } }.orEmpty(),
        )
    }

    suspend fun sense(word: String, reading: String, sentence: String, check: Boolean): JSONObject =
        JSONObject(post("/api/sense", JSONObject().put("word", word).put("reading", reading).put("sentence", sentence)
            .put("check", check).toString(), readTimeout = 30_000))

    override suspend fun lookup(word: String, scene: String): Int =
        JSONObject(post("/api/tv/lookup", who(JSONObject().put("word", word).put("scene", scene)).toString())).optInt("n")

    override suspend fun markKnown(word: String, known: Boolean, scene: String): String =
        JSONObject(post("/api/tv/known", who(JSONObject().put("word", word).put("known", known)
            .apply { if (scene.isNotEmpty()) put("scene", scene) }).toString())).optString("s", "u")


    suspend fun srsAdd(scene: String, line: Int, word: String, meaning: String): String =
        JSONObject(post("/api/tv/srs/add", who(JSONObject().put("scene", scene).put("line", line).put("word", word)
            .put("meaning", meaning)).toString())).optString("c", "b")

    suspend fun srsRate(word: String, rating: Int, scene: String? = null, lang: String? = null): String =
        JSONObject(post("/api/tv/srs/rate", srsWho(scene, lang).put("word", word).put("rating", rating).toString())).optString("c", "k")

    suspend fun srsUndo(scene: String? = null, lang: String? = null): Pair<String, String> =
        JSONObject(post("/api/tv/srs/undo", srsWho(scene, lang).toString())).let { it.getString("word") to it.optString("c", "d") }

    suspend fun srsDue(lang: String): SrsDue = JSONObject(get("/api/tv/srs/due?person=${android.net.Uri.encode(person)}&lang=$lang")).let { o ->
        SrsDue(o.optInt("due"), o.optInt("new"), o.optInt("today"), o.optJSONArray("cards")?.objects().orEmpty().map {
            SrsCard(it.getString("word"), it.optString("sentence"), it.optString("translation"), it.optString("meaning"),
                it.optString("c"), it.optString("audio"))
        })
    }

    private fun srsWho(scene: String?, lang: String?) =
        if (scene != null) who(JSONObject().put("scene", scene)) else JSONObject().put("person", person).put("lang", lang)

    private fun who(o: JSONObject) = o.apply { if (person.isNotEmpty()) put("person", person) }

    suspend fun knownWords(lang: String, words: List<String>) {
        post("/api/tv/known_words", JSONObject().put("person", person).put("lang", lang).put("device", android.os.Build.MODEL)
            .put("words", org.json.JSONArray(words)).toString())
    }

    suspend fun knownLists(lang: String, body: JSONObject): JSONObject =
        JSONObject(post("/api/tv/known_lists", body.put("person", person).put("lang", lang).toString()))

    suspend fun devicesProgress(device: String, data: JSONObject): JSONObject =
        JSONObject(post("/api/tv/devices_progress", JSONObject().put("person", person).put("device", device).put("data", data).toString(),
            readTimeout = 60_000)).getJSONObject("devices")

    suspend fun srsSync(lang: String, body: JSONObject): JSONObject =
        JSONObject(post("/api/tv/srs/sync", body.put("person", person).put("lang", lang).toString(), readTimeout = 120_000))

    suspend fun personalDictionary(entries: String): String =
        post("/api/tv/personal", JSONObject().put("person", person).put("entries", org.json.JSONArray(entries)).toString())

    suspend fun deviceSeen(unwatched: Map<String, Long>, ranges: Map<String, List<Span>>) {
        post("/api/tv/device_seen", JSONObject().put("person", person)
            .put("ranges", JSONObject().also { o -> ranges.forEach { (e, r) -> o.put(e, Ranges.json(r)) } })
            .put("unwatched", JSONObject(unwatched)).toString())
    }

    suspend fun deviceWatch(watch: Map<String, Map<String, Double>>) {
        post("/api/tv/device_watch", JSONObject().put("person", person).put("watch", JSONObject(watch.mapValues { JSONObject(it.value) })).toString())
    }

    suspend fun setMeta(show: String, kind: String, source: String, id: String) {
        post("/api/tv/meta", JSONObject().put("show", show).put("kind", kind).put("source", source).put("id", id).toString())
    }

    override fun definitionAudio(scene: String, line: Int, word: String): String =
        url("/api/tts?d=" + java.net.URLEncoder.encode("$scene|$line|$word", "UTF-8"))

    override fun wordAudio(surface: String, lang: String): String =
        url("/api/tts?w=" + java.net.URLEncoder.encode(surface.lowercase(), "UTF-8") + "&lang=$lang")

    suspend fun makeOnPc(lang: String, job: JSONObject) = post("/api/aniworld", job.put("person", person).put("lang", lang).toString())

    suspend fun stream(lang: String, title: String, subs: String, english: String?): String =
        JSONObject(post("/api/tv/stream", JSONObject().put("person", person).put("lang", lang).put("title", title)
            .put("subs", subs).put("english", english.orEmpty()).toString(), readTimeout = 180_000)).getString("id")

    suspend fun prepare(query: Map<String, String>): JSONObject =
        JSONObject(post("/api/tv/prepare", JSONObject(query).toString(), readTimeout = 120_000))

    override suspend fun discover(q: String): List<Found> = JSONArray(get("/api/discover/catalog?q=" + java.net.URLEncoder.encode(q, "UTF-8"))).found()

    override suspend fun saved(): List<Found> = JSONArray(get("/api/discover/saved?person=" + java.net.URLEncoder.encode(person, "UTF-8"))).found()

    override suspend fun going(): List<Pair<Show, Episode>> = JSONArray(get("/api/discover/going?lang=ja&person=" + java.net.URLEncoder.encode(person, "UTF-8")))
        .objects().map { g ->
            val t = g.getJSONObject("title")
            val n = if (g.isNull("number")) null else g.getInt("number")
            val e = Episode(g.getString("id"), n?.let { tr("Episode %d", it) } ?: t.getString("name"), 1, n, g.optDouble("duration", 0.0), "",
                0, 0, 0, if (g.isNull("resume")) null else g.getDouble("resume"), resumedAt = g.optLong("resumed_at"), ready = g.optBoolean("ready"))
            Show(t.getString("id"), t.getString("name"), "stream", t.optString("poster"), listOf(e), "ja", titleJa = t.optString("name_ja")) to e
        }

    override suspend fun save(title: Found, on: Boolean): List<Found> = JSONArray(post("/api/discover/saved", JSONObject().put("person", person)
        .put("id", title.id).put("type", title.type).put("name", title.name).put("poster", title.poster).put("year", title.year)
        .put("on", on).toString())).found()

    override suspend fun seen(id: String, on: Boolean) {
        post("/api/discover/seen", JSONObject().put("person", person).put("lang", "ja").put("id", id).put("on", on).toString())
    }

    private fun JSONArray.found() = objects().map { found(it) }

    suspend fun discoverSubs(type: String, id: String, file: String): List<Triple<Double, Double, String>> =
        JSONObject(get("/api/discover/subs/$type/$id?file=" + java.net.URLEncoder.encode(file, "UTF-8"), readTimeout = 60_000))
            .getJSONArray("cues").let { a -> (0 until a.length()).map { a.getJSONArray(it).let { c -> Triple(c.getDouble(0), c.getDouble(1), c.getString(2)) } } }

    override suspend fun board(): List<Pair<String, List<Found>>> =
        JSONArray(get("/api/discover/board?person=" + java.net.URLEncoder.encode(person, "UTF-8"), readTimeout = 60_000))
            .objects().map { it.optString("name") to it.getJSONArray("items").found() }

    override suspend fun discoverMeta(type: String, id: String) =
        JSONObject(get("/api/discover/meta/$type/$id?lang=ja&person=" + java.net.URLEncoder.encode(person, "UTF-8")))

    override suspend fun discoverStreams(type: String, id: String) = JSONArray(get("/api/discover/streams/$type/$id", readTimeout = 90_000))

    suspend fun watch(query: Map<String, String>): JSONObject =
        JSONObject(post("/api/tv/watch", JSONObject(query).put("person", person).toString()))

    suspend fun mark(episodes: List<String>, watched: Boolean) {
        post("/api/tv/mark", who(JSONObject().put("episodes", JSONArray(episodes)).put("watched", watched)).toString())
    }

    suspend fun aniworldJobs() = JSONArray(get("/api/aniworld"))

    suspend fun upload(id: String, name: String, size: Long, input: java.io.InputStream, shown: suspend (Float) -> Unit): String =
        withContext(Dispatchers.IO) {
            val path = "/api/aniworld/upload/$id/" + java.net.URLEncoder.encode(name, "UTF-8").replace("+", "%20")
            fun put(offset: Long, buf: ByteArray, n: Int): Long {
                val conn = open("$path?offset=$offset&total=$size")
                conn.connectTimeout = 8_000
                conn.readTimeout = 60_000
                conn.requestMethod = "PUT"
                conn.doOutput = true
                conn.setFixedLengthStreamingMode(n)
                try {
                    conn.outputStream.use { it.write(buf, 0, n) }
                    val code = conn.responseCode
                    if (code != 200 && code != 409) throw IOException(tr("HTTP %1\$d for %2\$s", code, path))
                    return JSONObject((if (code == 200) conn.inputStream else conn.errorStream).bufferedReader().use { it.readText() }).getLong("size")
                } finally {
                    conn.disconnect()
                }
            }
            val buf = ByteArray(CHUNK)
            var offset = put(0, buf, 0)
            input.use {
                var skip = offset
                while (skip > 0) skip -= it.skip(skip).takeIf { s -> s > 0 } ?: throw IOException("can't skip in $name")
                while (offset < size) {
                    shown(offset.toFloat() / size)
                    var n = 0
                    while (n < buf.size) { val r = it.read(buf, n, buf.size - n); if (r < 0) break; n += r }
                    if (n == 0) throw IOException("$name ended at $offset of $size bytes")
                    val got = put(offset, buf, n)
                    if (got != offset + n) throw IOException("the PC has $got bytes of $name, not ${offset + n}")
                    offset = got
                }
            }
            "$id/$name"
        }

    private fun open(path: String) = if (base.isEmpty() && !path.startsWith("http")) throw NoPc(path) else URL(url(path)).openConnection() as HttpURLConnection
    private suspend fun post(path: String, body: String, readTimeout: Int = 20_000): String = withContext(Dispatchers.IO) {
        val conn = open(path)
        conn.connectTimeout = 8_000
        conn.readTimeout = readTimeout
        conn.setRequestProperty("Connection", "close")
        conn.requestMethod = "POST"
        conn.doOutput = true
        conn.setRequestProperty("Content-Type", "application/json")
        try {
            conn.outputStream.use { it.write(body.toByteArray()) }
            if (conn.responseCode != 200) throw IOException(tr("HTTP %1\$d for %2\$s", conn.responseCode, path))
            conn.inputStream.bufferedReader().use { it.readText() }
        } finally {
            conn.disconnect()
        }
    }

    private suspend fun get(path: String, readTimeout: Int = 20_000): String =
        try { getOnce(path, readTimeout) }
        catch (e: IOException) { if (e is java.net.SocketTimeoutException || e.message?.startsWith("HTTP ") == true) throw e else getOnce(path, readTimeout) }

    private suspend fun getOnce(path: String, readTimeout: Int): String = withContext(Dispatchers.IO) {
        val started = System.currentTimeMillis()
        val conn = open(path)
        conn.connectTimeout = 8_000
        conn.readTimeout = readTimeout
        conn.setRequestProperty("Connection", "close")
        try {
            if (conn.responseCode != 200) throw IOException(tr("HTTP %1\$d for %2\$s", conn.responseCode, path))
            conn.inputStream.bufferedReader().use { it.readText() }
                .also { Log.i("kumapie", "GET $path: ${it.length} chars in ${System.currentTimeMillis() - started} ms") }
        } finally {
            conn.disconnect()
        }
    }
}

private const val CHUNK = 8 shl 20

data class SrsDue(val due: Int, val new: Int, val today: Int, val cards: List<SrsCard>)

data class SrsCard(val word: String, val sentence: String, val translation: String, val meaning: String, val state: String, val audio: String, val id: Long = 0,
                   val image: String = "", val reading: String = "", val pitches: List<Int> = emptyList(), val sense: String = "", val senses: List<String> = emptyList())

data class Found(
    val id: String, val type: String, val name: String, val poster: String, val year: String,
    val background: String = "", val logo: String = "", val description: String = "", val genres: String = "",
    val rating: String = "", val runtime: String = "",
    val nameJa: String = "",
) {
    val shownName get() = nameJa.ifEmpty { name }

    val line get() = listOf(year, rating.takeIf { it.isNotEmpty() }?.let { "★ $it" }.orEmpty(), runtime, genres.split(',').map { it.trim() }.filter { it.isNotEmpty() }.take(3).joinToString(", ")).filter { it.isNotEmpty() }.joinToString(" · ")
}

data class ServerInfo(val api: Int, val language: String, val translation: String, val episodes: Int)

data class Show(val id: String, val title: String, val kind: String, val poster: String, val episodes: List<Episode>,
                val lang: String = "de",
                val description: String = "", val year: Int? = null,
                val titleJa: String = "")

data class Episode(
    val id: String,
    val title: String,
    val season: Int?,
    val number: Int?,
    val duration: Double,
    val thumb: String,
    val scenes: Int,
    val seen: Int,
    val easy: Int,
    val resume: Double?,
    val episodeTitle: String = "",
    val resumedAt: Long = 0,
    val ready: Boolean = false,
    val watchedFlag: Boolean = false,
) {
    val watched: Boolean get() = watchedFlag
}

data class Stats(
    val days: Map<String, Double>,
    val today: Double,
    val week: Double,
    val total: Double,
    val streak: Int,
    val scenesSeen: Int,
    val scenesTotal: Int,
    val lookups: Int,
    val wordsLookedUp: Int,
    val topLookups: List<TopLookup>,
    val markedKnown: Int,
    val shows: List<ShowProgress>,
    val langs: Map<String, LangTotal> = emptyMap(),
)

data class LangTotal(val today: Double, val week: Double, val total: Double, val known: Int)

data class TopLookup(val word: String, val times: Int, val meaning: String)

data class ShowProgress(val title: String, val seen: Int, val scenes: Int)

data class EpisodeDetail(
    val id: String,
    val show: String,
    val title: String,
    val lang: String = "de",
    val duration: Double,
    val video: String,
    val resume: Double?,
    val scenes: List<Scene>,
    val words: Map<String, Word>,
    val portraits: Map<String, androidx.compose.ui.graphics.ImageBitmap> = emptyMap(),
    val work: String = "",
    val srs: Boolean = false,
    val marked: Set<String> = emptySet(),
    val ranges: List<Span> = emptyList(),
)

fun lines(scenes: List<Scene>, watched: List<Span>): List<Scene> {
    val all = scenes.flatMap { s -> s.cues.indices.map { s to it } }.sortedBy { (s, i) -> s.cues[i].start }
    val groups = ArrayList<MutableList<Pair<Scene, Int>>>()
    for (e in all) {
        val first = groups.lastOrNull()?.first()
        if (first != null && first.first === e.first && kotlin.math.abs(e.first.cues[e.second].start - first.first.cues[first.second].start) < SAME) groups.last() += e
        else groups += mutableListOf(e)
    }
    return groups.mapIndexed { n, g ->
        val (s, i) = g.first()
        val cues = g.map { (_, j) -> s.cues[j] }
        val start = cues.first().start
        val last = cues.maxOf { it.end }
        val next = groups.getOrNull(n + 1)?.first()?.let { (s2, j) -> s2.cues[j].start } ?: Double.MAX_VALUE
        s.copy(
            id = "${s.id}:$i", index = n, start = start, end = maxOf(last, minOf(last + 0.25, next)), level = null,
            cues = cues, english = s.english.filter { it.start < last && it.end > start },
            defs = g.withIndex().flatMap { (place, e) ->
                s.defs.filterKeys { it.startsWith("${e.second}|") }.map { "$place|" + it.key.substringAfter('|') to it.value }
            }.toMap(),
            source = s.id, sourceLine = i, sourceLines = g.map { it.second },
        ).let { l -> l.copy(seen = s.seen || watched.any { l.middle in it.start..it.end }) }
    }
}

const val SAME = 0.05

data class Scene(
    val id: String,
    val index: Int,
    val start: Double,
    val end: Double,
    val target: Boolean,
    val level: Int?,
    val seen: Boolean,
    val cues: List<Cue>,
    val english: List<Line>,
    val meanings: Map<String, String>,
    val defs: Map<String, LineDef> = emptyMap(),
    val source: String = id,
    val sourceLine: Int = 0,
    val sourceLines: List<Int> = emptyList(),
) {
    fun def(line: Int, word: String): LineDef? = defs["$line|$word"]

    fun sourceLineOf(line: Int): Int = sourceLines.getOrNull(line) ?: (sourceLine + line)

    val ms: Int get() = (start * 1000).toInt()

    val middle: Long get() = ((start + end) * 500).toLong()

    val song: Boolean = cues.isNotEmpty() && cues.all { it.segments.firstOrNull()?.text?.startsWith("♪") == true }

    val spoken: Boolean get() = target && !song
}

data class LineDef(val lemma: String, val english: String, val target: List<Segment>, val grammar: String) {
    val targetText: String get() = target.joinToString("") { it.text }
}

data class Cue(val start: Double, val end: Double, val segments: List<Segment>) {
    val text: String get() = segments.joinToString("") { it.text }
}

data class Segment(val text: String, val word: String?)

data class Line(val start: Double, val end: Double, val text: String)

data class Word(
    val status: String,
    val meaning: String,
    val lemma: String = "",
    val stability: Double? = null,
    val lookups: Int = 0,
    val marked: Boolean = false,
    val card: String? = null,
    val forms: Map<String, String>? = null,
    val reading: String = "",
) {
    val shown: String get() = if (marked) "k" else card ?: status

    fun formCard(text: String): String? =
        if (card != null && card != "u") null else forms?.get(text)?.takeIf { it.isNotEmpty() }

    fun shownFor(text: String): String =
        if (marked) "k" else formCard(text) ?: shown
}

fun levelOf(scene: Scene, words: Map<String, Word>): Int? = if (!scene.target) null else unknownIn(scene.cues, words)

fun unknownIn(cues: List<Cue>, words: Map<String, Word>): Int = cues.flatMap { it.segments }
    .mapNotNull { seg -> seg.word?.let { k -> words[k]?.takeIf { it.shownFor(seg.text).let { s -> s == "u" || s == "b" } }?.let { k } } }
    .toSet().size

fun JSONArray.objects(): List<JSONObject> = (0 until length()).map { getJSONObject(it) }

fun JSONObject.optIntOrNull(name: String): Int? = if (isNull(name)) null else optInt(name)

fun episodeTitle(t: String): String = Regex("""Episode (\d+)""").matchEntire(t)?.let { tr("Episode %d", it.groupValues[1].toInt()) } ?: t
