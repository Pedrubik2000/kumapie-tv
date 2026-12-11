package io.github.pedrubik2000.kumapie.lang

import org.json.JSONArray
import org.json.JSONObject

object DictOrder {
    const val KEY = "dict_order"

    fun of(list: List<YomitanDictionaries.Dict>): String =
        JSONArray(list.filterNot { it.hidden }.map { JSONObject().put("t", it.title).put("l", it.lang).put("on", it.enabled) }).toString()

    fun outgoing(recorded: String?, list: List<YomitanDictionaries.Dict>): String {
        val old = runCatching { JSONArray(recorded) }.getOrNull() ?: return of(list)
        val entries = (0 until old.length()).mapNotNull { old.optJSONObject(it) }
        fun keyOf(o: JSONObject) = base(o.optString("t")) to o.optString("l")
        fun json(d: YomitanDictionaries.Dict) = JSONObject().put("t", d.title).put("l", d.lang).put("on", d.enabled)
        val mine = list.filterNot { it.hidden }.distinctBy { base(it.title) to it.lang }
        val keys = mine.map { base(it.title) to it.lang }.toSet()
        val slots = entries.indices.filter { keyOf(entries[it]) in keys }.distinctBy { keyOf(entries[it]) }
        val placed = slots.map { keyOf(entries[it]) }.toSet()
        val inOrder = mine.filter { (base(it.title) to it.lang) in placed }
        val out = entries.toMutableList()
        slots.forEachIndexed { k, at -> out[at] = json(inOrder[k]) }
        mine.filter { (base(it.title) to it.lang) !in placed }.forEach { out += json(it) }
        fun same(a: JSONObject, b: JSONObject) = keyOf(a) == keyOf(b) && a.optBoolean("on", true) == b.optBoolean("on", true)
        return if (out.size == entries.size && out.indices.all { same(out[it], entries[it]) }) recorded!! else JSONArray(out).toString()
    }

    fun apply(list: List<YomitanDictionaries.Dict>, order: String?): List<YomitanDictionaries.Dict> {
        val wanted = runCatching { JSONArray(order) }.getOrNull() ?: return list
        val rank = HashMap<Pair<String, String>, Pair<Int, Boolean>>()
        for (i in 0 until wanted.length()) wanted.optJSONObject(i)?.let { o -> rank.putIfAbsent(base(o.optString("t")) to o.optString("l"), i to o.optBoolean("on", true)) }
        fun keyOf(d: YomitanDictionaries.Dict) = base(d.title) to d.lang
        val slots = list.indices.filter { !list[it].hidden && keyOf(list[it]) in rank }
        val sorted = slots.map { list[it] }.sortedBy { rank.getValue(keyOf(it)).first }
        val out = list.toMutableList()
        val switched = HashSet<Pair<String, String>>()
        slots.forEachIndexed { k, at -> out[at] = sorted[k].let { d -> if (switched.add(keyOf(d))) d.copy(enabled = rank.getValue(keyOf(d)).second) else d } }
        return out
    }

    private val VERSION = Regex("""\s*\[[^\]]*\]\s*$""")

    fun base(title: String) = title.replace(VERSION, "")
}
