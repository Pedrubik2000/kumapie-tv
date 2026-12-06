package io.github.pedrubik2000.kumapie.lang

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject
import java.io.File

data class LoggedWord(
    val word: String,
    val sentence: String,
    val meaning: String,
    val episode: String,
    val show: String,
    val title: String,
    val at: Double,
    val last: Long,
    val looks: Int,
    val added: Boolean,
)

enum class WordSort { RECENT, MOST, ADDED, NOT_ADDED }

fun List<LoggedWord>.sortedFor(sort: WordSort): List<LoggedWord> = when (sort) {
    WordSort.RECENT -> sortedByDescending { it.last }
    WordSort.MOST -> sortedWith(compareBy({ -it.looks }, { -it.last }))
    WordSort.ADDED -> filter { it.added }.sortedByDescending { it.last }
    WordSort.NOT_ADDED -> filter { !it.added }.sortedByDescending { it.last }
}

class WordLog internal constructor(private val file: File) {
    @Volatile private var all: List<LoggedWord> = emptyList()
    @Volatile private var queries: Map<String, Map<String, String>> = emptyMap()

    init {
        runCatching { JSONObject(file.readText()) }.onSuccess { o ->
            all = parse(o.getJSONArray("words"))
            queries = o.optJSONObject("queries")?.let { q -> q.keys().asSequence().associateWith { k -> q.getJSONObject(k).let { j -> j.keys().asSequence().associateWith(j::getString) } } }.orEmpty()
        }
    }

    fun words(): List<LoggedWord> = all

    fun query(episode: String): Map<String, String>? = queries[episode]

    fun look(w: LoggedWord, query: Map<String, String>? = null) = put(w, false, query)

    fun add(w: LoggedWord, query: Map<String, String>? = null) = put(w, true, query)

    private fun put(w: LoggedWord, added: Boolean, query: Map<String, String>?) = synchronized(this) {
        val old = all.firstOrNull { it.word == w.word }
        val now = w.copy(looks = (old?.looks ?: 0) + if (added) 0 else 1, added = added || old?.added == true, last = System.currentTimeMillis())
        all = (listOf(now) + all.filter { it.word != w.word }).take(CAP)
        if (query != null && query["url"].orEmpty().isNotEmpty()) queries = queries + (w.episode to query)
        queries = queries.filterKeys { k -> all.any { it.episode == k } }
        runCatching {
            val part = File(file.path + ".part")
            part.writeText(JSONObject().put("words", JSONArray(all.map(::json))).put("queries", JSONObject(queries.mapValues { JSONObject(it.value) })).toString())
            java.nio.file.Files.move(part.toPath(), file.toPath(), java.nio.file.StandardCopyOption.REPLACE_EXISTING)
        }.onFailure { android.util.Log.w("kumapie", "word log: not saved: $it") }
    }

    companion object {
        private const val CAP = 600
        @Volatile private var one: WordLog? = null

        fun of(context: Context): WordLog = one ?: synchronized(this) {
            one ?: WordLog(File(context.applicationContext.filesDir, "wordlog.json")).also { one = it }
        }

        private fun json(w: LoggedWord) = JSONObject().put("w", w.word).put("s", w.sentence).put("m", w.meaning).put("e", w.episode)
            .put("sh", w.show).put("t", w.title).put("at", w.at).put("l", w.last).put("n", w.looks).put("a", w.added)

        internal fun parse(a: JSONArray) = (0 until a.length()).map { a.getJSONObject(it) }.map {
            LoggedWord(it.getString("w"), it.optString("s"), it.optString("m"), it.optString("e"), it.optString("sh"), it.optString("t"),
                it.optDouble("at"), it.optLong("l"), it.optInt("n"), it.optBoolean("a"))
        }
    }
}
