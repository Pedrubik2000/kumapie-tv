package io.github.pedrubik2000.kumapie.lang

import io.github.pedrubik2000.kumapie.data.Lang
import kotlin.math.roundToInt

object CardFrequency {
    const val RANK = "Frequency"
    const val BY = "FrequencyBy"
    const val FOLLOW = "hachidori"
    const val MINED = "mined"
    private val NUMBER = Regex("""\d+""")

    fun order(prefs: android.content.SharedPreferences): String = prefs.getString(SettingsSync.NEW_ORDER, null) ?: FOLLOW

    fun rank(byDict: Map<String, Int>, order: String, follow: String? = null): Int? = when {
        byDict.isEmpty() || order == MINED -> null
        order.startsWith("dict:") -> byDict[order.removePrefix("dict:")]
        order == "harmonic" -> (byDict.size / byDict.values.sumOf { 1.0 / it }).roundToInt()
        order == "average" -> byDict.values.average().roundToInt()
        else -> follow?.let(byDict::get) ?: byDict.values.first()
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
        else mapOf(BY to order) + (rank(ranks(runCatching { y.query(Lang.JAPANESE, word) }.getOrDefault(emptyList()), word, reading), order, HdSync.sortDictionary())?.let { mapOf(RANK to "$it") } ?: emptyMap())
}
