package io.github.pedrubik2000.kumapie.desktop

import io.github.pedrubik2000.kumapie.lang.HdSync
import org.json.JSONArray
import org.json.JSONObject

internal object HdShare {
    const val ANDROID_MARK = "kumapie::android"
    private val PER_DEVICE = Regex("""hd\.p\.[^.]+\.(audioSources|lookupMode|popupWidthPx|popupHeightPx)""")
    private const val LISTS = "hd.d."
    @Volatile var joined: () -> Boolean = { true }
    @Volatile var join: () -> Unit = {}
    private val ANKI = Regex("""hd\.p\.[^.]+\.anki""")

    fun wire(exchange: (JSONObject) -> JSONObject) {
        HdSync.local = exchange
        HdSync.store = { theirs ->
            val first = !joined()
            val lists = first && theirs.keys().asSequence().any { it.startsWith(LISTS) }
            val file = exchange(taken(if (lists) winning(theirs, exchange(JSONObject())) else theirs))
            if (lists) join()
            given(file).also { out -> if (first && !lists) out.keys().asSequence().filter { it.startsWith(LISTS) }.toList().forEach(out::remove) }
        }
    }

    private fun winning(theirs: JSONObject, mine: JSONObject): JSONObject {
        val out = JSONObject(theirs.toString())
        for (name in theirs.keys()) {
            if (!name.startsWith(LISTS)) continue
            val entry = out.optJSONObject(name) ?: continue
            val have = mine.optJSONObject(name)?.optLong("t") ?: continue
            if (entry.optLong("t") <= have) entry.put("t", have + 1)
        }
        return out
    }

    fun given(file: JSONObject): JSONObject = shared(file, CardRemoval.MARK, ANDROID_MARK)

    fun taken(theirs: JSONObject): JSONObject = shared(theirs, ANDROID_MARK, CardRemoval.MARK)

    private fun shared(entries: JSONObject, from: String, to: String): JSONObject {
        val out = JSONObject()
        for (name in entries.keys()) {
            if (PER_DEVICE.matches(name)) continue
            val entry = entries.get(name)
            out.put(name, if (ANKI.matches(name) && entry is JSONObject) marked(entry, from, to) else entry)
        }
        return out
    }

    private fun marked(entry: JSONObject, from: String, to: String): JSONObject {
        val copy = JSONObject(entry.toString())
        val templates = copy.optJSONObject("v")?.optJSONArray("templates") ?: return copy
        for (i in 0 until templates.length()) {
            val template = templates.optJSONObject(i) ?: continue
            val tags = template.optJSONArray("tags") ?: continue
            template.put("tags", JSONArray(List(tags.length()) { tags.get(it).let { tag -> if (tag == from) to else tag } }))
        }
        return copy
    }
}
