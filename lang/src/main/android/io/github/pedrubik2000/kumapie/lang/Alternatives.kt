package io.github.pedrubik2000.kumapie.lang

import io.github.pedrubik2000.kumapie.data.Lang
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

class Alts(val readings: List<Headword>, val shorter: List<Headword>, val words: List<Headword>, val longer: List<Headword> = emptyList()) {
    val none get() = readings.isEmpty() && shorter.isEmpty() && words.isEmpty() && longer.isEmpty()
}

private fun headwordsOf(terms: List<YomitanDictionaries.Term>) =
    terms.groupBy { it.expression to JapaneseLookup.hiragana(it.reading) }.map { (k, v) -> Headword(k.first, k.second, v) }

suspend fun alternatives(ja: Japanese, hw: Headword, surface: String, lemma: String): Alts = withContext(Dispatchers.Default) {
    fun query(s: String) = ja.yomitan.query(Lang.JAPANESE, s)
    val readings = ja.readings(hw.expression).filter { it != hw.reading }
        .mapNotNull { r -> headwordsOf(query(hw.expression).filter { it.expression == hw.expression }).firstOrNull { it.reading == r } }
    val shorter = if (!matchMayBeWrong(hw.expression, surface, lemma)) emptyList()
    else shorterPieces(surface).mapNotNull { p -> headwordsOf(query(p).filter { it.expression == p }).firstOrNull() }
    val words = if (!JapaneseLookup.kana(hw.expression) || hw.reading.isEmpty()) emptyList()
    else ja.lookup(Tap(hw.reading, 0, hw.reading.length)).filter { it.expression != hw.expression && !JapaneseLookup.kana(it.expression) && it.reading == hw.reading }
    Alts(readings, shorter, words)
}

suspend fun longer(ja: Japanese, text: String, offset: Int, surface: String, hw: Headword): List<Headword> = withContext(Dispatchers.Default) {
    longerThan(ja.yomitan.scan(Lang.JAPANESE, text.substring(offset.coerceIn(0, text.length))), surface, hw.expression)
}

fun longerThan(scanned: List<Pair<String, YomitanDictionaries.Term>>, surface: String, head: String): List<Headword> =
    headwordsOf(scanned.filter { it.first.length > surface.length && it.second.expression != head }.sortedByDescending { it.first.length }.map { it.second })

fun <T> folded(rows: List<T>, expanded: Boolean): Pair<List<T>, Int> =
    if (expanded || rows.size < 4) rows to 0 else rows.take(2) to rows.size - 2

fun shorterPieces(surface: String): List<String> = (surface.length - 1 downTo 1).map { surface.take(it) }

fun matchMayBeWrong(headword: String, surface: String, lemma: String) = headword != surface && headword != lemma
