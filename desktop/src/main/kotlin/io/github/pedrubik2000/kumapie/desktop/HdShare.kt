package io.github.pedrubik2000.kumapie.desktop

import io.github.pedrubik2000.kumapie.lang.HdSync
import org.json.JSONArray
import org.json.JSONObject

internal object HdShare {
    const val ANDROID_MARK = "kumapie::android"
    private val PER_DEVICE = Regex("""hd\.d\..*|hd\.p\.[^.]+\.(audioSources|audioAutoplay)""")
    private val ANKI = Regex("""hd\.p\.[^.]+\.anki""")

    fun wire(exchange: (JSONObject) -> JSONObject) {
        HdSync.local = exchange
        HdSync.store = { theirs -> given(exchange(taken(theirs))) }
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
