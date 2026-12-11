package io.github.pedrubik2000.kumapie.lang

import io.github.pedrubik2000.kumapie.data.Lang
import kumahub.srs.Srs
import org.json.JSONObject
import kotlin.math.roundToInt

object CardFrequency {
    const val RANK = "Frequency"
    const val BY = "FrequencyBy"
    const val FOLLOW = "hachidori"
    const val MINED = "mined"
    private val NUMBER = Regex("""\d+""")
    private val FURIGANA = Regex("""^(.+?)\[([^\]]*)]""")

    fun order(prefs: android.content.SharedPreferences): String = prefs.getString(SettingsSync.NEW_ORDER, null) ?: FOLLOW

    fun rank(byDict: Map<String, Int>, order: String): Int? = when {
        byDict.isEmpty() || order == MINED -> null
        order.startsWith("dict:") -> byDict[order.removePrefix("dict:")]
        order == "harmonic" -> (byDict.size / byDict.values.sumOf { 1.0 / it }).roundToInt()
        order == "average" -> byDict.values.average().roundToInt()
        else -> byDict.values.first()
    }

    fun ranks(terms: List<YomitanDictionaries.Term>, word: String, reading: String?): Map<String, Int> {
        val kanji = word.any { it in '一'..'鿿' }
        val out = LinkedHashMap<String, Int>()
        terms.filter { it.expression == word && (reading.isNullOrEmpty() || JapaneseLookup.hiragana(it.reading.ifEmpty { it.expression }) == JapaneseLookup.hiragana(reading)) }
            .flatMap { it.frequencies }
            .forEach { (dict, value) ->
                value.split(", ").filter { !kanji || '㋕' !in it }.mapNotNull { NUMBER.find(it)?.value?.toIntOrNull() }.filter { it > 0 }.minOrNull()
                    ?.let { r -> out.merge(dict, r, ::minOf) }
            }
        return out
    }

    fun fields(y: YomitanDictionaries, word: String, reading: String?, order: String): Map<String, String> =
        if (order == MINED) emptyMap()
        else mapOf(BY to order) + (rank(ranks(runCatching { y.query(Lang.JAPANESE, word) }.getOrDefault(emptyList()), word, reading), order)?.let { mapOf(RANK to "$it") } ?: emptyMap())

    fun fill(srs: Srs, y: YomitanDictionaries, order: String): Int {
        if (order == MINED || y.all.value.none { it.enabled && it.freq > 0 }) return 0
        var n = 0
        for (c in srs.cards()) {
            val f = runCatching { JSONObject(c.fields) }.getOrNull() ?: continue
            if (f.optString(BY) == order) continue
            val m = FURIGANA.find(c.word)
            val got = fields(y, m?.groupValues?.get(1) ?: c.word.substringBefore(':'), m?.groupValues?.get(2), order)
            f.remove(RANK)
            got.forEach { (k, v) -> f.put(k, v) }
            srs.updateCard(c.id, c.word, c.sentence, c.meaning, f.toString(), c.tags)
            n++
        }
        return n
    }
}
