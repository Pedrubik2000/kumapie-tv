package io.github.pedrubik2000.kumapie.lang

import android.content.SharedPreferences
import io.github.pedrubik2000.kumapie.data.Addons
import io.github.pedrubik2000.kumapie.data.SeenMarks
import io.github.pedrubik2000.kumapie.data.StreamKeys
import org.json.JSONArray
import org.json.JSONObject

object StreamsMerge {
    const val SAVED = StreamKeys.SAVED
    const val SEEN = StreamKeys.SEEN
    const val DONE = StreamKeys.DONE
    const val LAST = StreamKeys.LAST
    const val MARKS = SeenMarks.KEY

    fun mine(prefs: SharedPreferences): Map<String, Any?> = prefs.all.filterKeys { it.startsWith(StreamKeys.PREFIX) && it != DONE && !local(it) }

    fun local(key: String) = key.endsWith("|nudge") || key.endsWith("|hand")

    fun json(streams: Map<String, Any?>): JSONObject = JSONObject().apply { streams.forEach { (k, v) -> put(k, if (v is Set<*>) JSONArray(v) else v) } }

    fun write(prefs: SharedPreferences, merged: Map<String, Any>) {
        prefs.edit().apply {
            merged.forEach { (k, v) ->
                @Suppress("UNCHECKED_CAST")
                when (v) { is Boolean -> putBoolean(k, v); is Float -> putFloat(k, v); is Set<*> -> putStringSet(k, v as Set<String>); else -> putString(k, v.toString()) }
            }
        }.apply()
    }

    fun streams(mine: Map<String, Any?>, theirs: JSONObject): Map<String, Any> {
        val out = HashMap<String, Any>()
        fun at(v: Any?) = (v as? String)?.let { runCatching { JSONObject(it).optLong("at") }.getOrNull() } ?: -1L
        val newer = theirs.keys().asSequence().filter { it.startsWith(LAST) && at(theirs.get(it)) > at(mine[it]) }.toList()
        newer.forEach { out[it] = theirs.getString(it) }
        val titles = newer.map { it.removePrefix(LAST) }.toSet()
        for (k in theirs.keys()) {
            val v = theirs.get(k)
            when {
                k.startsWith(LAST) || k == DONE || k == MARKS || local(k) -> Unit
                k == SAVED -> {
                    val had = objects(JSONArray((mine[k] as? String) ?: "[]"))
                    val ids = had.map { it.optString("id") }.toSet()
                    val add = objects(JSONArray(v.toString())).filter { it.optString("id") !in ids }
                    if (add.isNotEmpty()) out[k] = JSONArray(had + add).toString()
                }
                k == SEEN -> {
                    val had = (mine[k] as? Set<*>).orEmpty().map { it.toString() }.toSet()
                    val all = had + strings(v as? JSONArray)
                    if (all != had) out[k] = all
                }
                else -> {
                    val value: Any = when (v) { is Boolean -> v; is Number -> v.toFloat(); is JSONArray -> strings(v).toSet(); else -> v.toString() }
                    val place = k.startsWith("alone_pos_") || k.startsWith("alone_len_")
                    if (mine[k] == null || (place && Addons.titleOf(k.drop(10)) in titles && mine[k] != value)) out[k] = value
                }
            }
        }
        unmark(mine, theirs, out)
        return out
    }

    private fun unmark(mine: Map<String, Any?>, theirs: JSONObject, out: MutableMap<String, Any>) {
        val had = SeenMarks.read(mine[MARKS] as? String)
        val all = SeenMarks.merge(had, SeenMarks.read(theirs.optString(MARKS)))
        if (all.isEmpty()) return
        if (!SeenMarks.same(all, had)) out[MARKS] = SeenMarks.write(all)
        val seen = (mine[SEEN] as? Set<*>).orEmpty().map { it.toString() }.toSet()
        val merged = (out[SEEN] as? Set<*>)?.map { it.toString() }?.toSet() ?: seen
        val now = SeenMarks.apply(merged, all)
        if (now != seen) out[SEEN] = now else out.remove(SEEN)
    }

    private fun objects(a: JSONArray) = List(a.length()) { a.getJSONObject(it) }

    private fun strings(a: JSONArray?) = if (a == null) emptyList() else List(a.length()) { a.getString(it) }
}
