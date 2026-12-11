package io.github.pedrubik2000.kumapie.lang

import org.json.JSONArray
import org.json.JSONObject

object DictOrder {
    const val KEY = "dict_order"

    fun of(list: List<YomitanDictionaries.Dict>): String =
        JSONArray(list.filterNot { it.hidden }.map { JSONObject().put("t", it.title).put("l", it.lang).put("on", it.enabled) }).toString()

    fun apply(list: List<YomitanDictionaries.Dict>, order: String?): List<YomitanDictionaries.Dict> {
        val wanted = runCatching { JSONArray(order) }.getOrNull() ?: return list
        val rank = HashMap<Pair<String, String>, Pair<Int, Boolean>>()
        for (i in 0 until wanted.length()) wanted.optJSONObject(i)?.let { o -> rank.putIfAbsent(base(o.optString("t")) to o.optString("l"), i to o.optBoolean("on", true)) }
        fun keyOf(d: YomitanDictionaries.Dict) = base(d.title) to d.lang
        val slots = list.indices.filter { !list[it].hidden && keyOf(list[it]) in rank }
        val sorted = slots.map { list[it] }.sortedBy { rank.getValue(keyOf(it)).first }
        val out = list.toMutableList()
        slots.forEachIndexed { k, at -> out[at] = sorted[k].let { d -> d.copy(enabled = rank.getValue(keyOf(d)).second) } }
        return out
    }

    private val VERSION = Regex("""\s*\[[^\]]*\]\s*$""")

    fun base(title: String) = title.replace(VERSION, "")
}
