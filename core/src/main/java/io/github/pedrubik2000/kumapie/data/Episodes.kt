package io.github.pedrubik2000.kumapie.data

import io.github.pedrubik2000.kumapie.i18n.tr
import org.json.JSONArray
import org.json.JSONObject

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
        duration = e.optDouble("duration", 0.0), video = e.getString("video"),
        resume = if (e.isNull("resume")) null else e.getDouble("resume"),
        scenes = lines(scenes, Ranges.parse(e.optJSONArray("ranges"))), words = words,
        work = e.optString("work"),
        ranges = Ranges.parse(e.optJSONArray("ranges")),
        marked = e.optJSONArray("marked")?.let { a -> (0 until a.length()).map(a::getString).toSet() }.orEmpty(),
    )
}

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
