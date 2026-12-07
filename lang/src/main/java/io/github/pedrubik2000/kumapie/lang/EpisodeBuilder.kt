package io.github.pedrubik2000.kumapie.lang

import org.json.JSONArray
import org.json.JSONObject
import java.security.MessageDigest

object EpisodeBuilder {
    data class Cue(val start: Double, val end: Double, val text: String)

    private const val SAME = 0.05

    fun build(id: String, show: String, title: String, duration: Double, video: String,
              cues: List<Cue>, english: List<Cue>, words: List<List<JapaneseModel.Token>>): JSONObject {
        val (kept, once) = unsplit(cues)
        val toks = kept.map { words.getOrElse(it) { emptyList() } }.iterator()
        val lines = ArrayList<MutableList<Cue>>()
        for (c in once) if (lines.isNotEmpty() && kotlin.math.abs(c.start - lines.last()[0].start) < SAME &&
            c.text.startsWith("♪") == lines.last()[0].text.startsWith("♪")) lines.last() += c else lines += mutableListOf(c)
        val spans = lines.map { it[0].start to it.last().end }
        val owner = english.map { e -> io.github.pedrubik2000.kumapie.data.Jimaku.owner(spans, e.start, e.end) }
        val all = JSONObject()
        val scenes = JSONArray()
        lines.forEachIndexed { i, p ->
            val start = round3(p[0].start)
            val end = round3(p.maxOf { it.end })
            val en = JSONArray()
            english.forEachIndexed { k, e -> if (owner[k] == i) en.put(JSONArray().put(e.start).put(e.end).put(io.github.pedrubik2000.kumapie.data.Jimaku.notes(e.text))) }
            val sceneCues = JSONArray()
            for (c in p) {
                val t = toks.next()
                for (w in t) if (w.isWord && !all.has(w.base)) all.put(w.base, JSONObject().put("s", "u").put("g", ""))
                sceneCues.put(JSONObject().put("start", c.start).put("end", c.end).put("seg", segments(c.text, t)))
            }
            scenes.put(JSONObject().put("id", sha1("$id|${"%.3f".format(java.util.Locale.ROOT, start)}|${"%.3f".format(java.util.Locale.ROOT, end)}").take(12))
                .put("i", i).put("start", start).put("end", end).put("german", true).put("level", JSONObject.NULL).put("seen", false)
                .put("cues", sceneCues).put("english", en).put("g", JSONObject()).put("defs", JSONObject()))
        }
        return JSONObject().put("id", id).put("show", show).put("title", title).put("lang", "ja").put("duration", duration)
            .put("video", video).put("resume", JSONObject.NULL).put("scenes", scenes).put("words", all)
    }

    fun unsplit(cues: List<Cue>): Pair<List<Int>, List<Cue>> {
        val kept = ArrayList<Int>()
        val out = ArrayList<Cue>()
        val last = HashMap<String, Int>()
        cues.forEachIndexed { i, c ->
            val j = last[c.text]
            if (j != null && kotlin.math.abs(c.start - out[j].end) <= 0.001) { out[j] = out[j].copy(end = c.end); return@forEachIndexed }
            last[c.text] = out.size
            kept += i
            out += c
        }
        return kept to out
    }

    fun segments(text: String, tokens: List<JapaneseModel.Token>): JSONArray {
        val out = JSONArray()
        var pos = 0
        for (t in tokens.filter { it.isWord }.sortedBy { it.begin }) {
            if (t.begin < pos) continue
            if (t.begin > pos) out.put(JSONArray().put(text.substring(pos, t.begin)).put(JSONObject.NULL))
            val end = (t.begin + t.surface.length).coerceAtMost(text.length)
            out.put(JSONArray().put(text.substring(t.begin, end)).put(t.base))
            pos = end
        }
        if (pos < text.length) out.put(JSONArray().put(text.substring(pos)).put(JSONObject.NULL))
        return out
    }

    suspend fun fromLines(context: android.content.Context, id: String, show: String, title: String, video: String, duration: Double,
                          lines: List<Triple<Double, Double, String>>, offset: Double, resume: Double,
                          english: List<io.github.pedrubik2000.kumapie.data.Jimaku.Line> = emptyList()): io.github.pedrubik2000.kumapie.data.EpisodeDetail? =
        kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
            val model = JapaneseModel(context)
            if (!model.isReady) { model.download(); return@withContext null }
            val cues = lines.map { Cue(it.first + offset, it.second + offset, it.third) }
            val json = build(id, show, title, duration, video, cues, english.map { Cue(it.start, it.end, it.text) }, model.words(cues.map { it.text }))
            io.github.pedrubik2000.kumapie.data.Api("").parseEpisode(json.put("resume", resume).toString())
        }

    private fun round3(x: Double) = Math.round(x * 1000) / 1000.0
    private fun sha1(s: String) = MessageDigest.getInstance("SHA-1").digest(s.toByteArray()).joinToString("") { "%02x".format(it) }
}
