package io.github.pedrubik2000.kumapie.lang

import io.github.pedrubik2000.kumapie.data.Lang
import io.github.pedrubik2000.kumapie.i18n.tr

data class Headword(val expression: String, val reading: String, val terms: List<YomitanDictionaries.Term>) {
    val frequencies get() = terms.flatMap { it.frequencies }.distinctBy { it.first }
    val pitches get() = terms.flatMap { it.pitches }.distinctBy { it.first }
}

object WordChoices {
    data class Choice(val label: String, val gloss: String, val example: Pair<String, String>?)

    class Choices(val choices: List<Choice>, val chosen: Int, val monos: List<Choice>, val fits: Boolean = false)

    fun shortDictName(dict: String): String {
        val word = Regex("^[A-Za-z]+").find(dict)?.value ?: return dict.take(24)
        val name = if (word.any { it.isUpperCase() }) word else word.replaceFirstChar { it.uppercase() }
        val lang = Regex("""\b(es|en)-j[ap]\b|\((Spanish|English)\)""").find(dict)?.let { m ->
            m.groupValues[1].ifEmpty { if (m.groupValues[2] == "Spanish") "es" else "en" }.uppercase() }
        return if (lang != null) "$name $lang" else name
    }

    fun pick(fitting: Int): Int = if (fitting >= 0) fitting else 0

    fun headword(forms: List<JapaneseLookup.Form>, reading: String, written: String, word: String, query: (String) -> List<YomitanDictionaries.Term>): Headword? {
        forms.firstNotNullOfOrNull { it.head }?.let { return it }
        val terms = JapaneseLookup.whole(written, word, query) ?: if (JapaneseLookup.piece(word, written)) emptyList() else query(word)
        val first = terms.firstOrNull { reading.isNotBlank() && JapaneseLookup.hiragana(it.reading) == reading }
            ?: terms.firstOrNull { t -> t.glossaries.any { "⭐" in it.tags || "★" in it.tags } } ?: terms.firstOrNull() ?: return null
        return Headword(first.expression, JapaneseLookup.hiragana(first.reading), terms.filter { it.expression == first.expression && it.reading == first.reading })
    }

    fun japaneseChoices(yomitan: YomitanDictionaries, hw: Headword?, english: String?): Choices {
        val ja = Lang.JAPANESE
        val glossaries = hw?.terms?.flatMap { it.glossaries }.orEmpty()
        fun group(dict: String) = yomitan.groupOf(ja, dict)
        val isMono = { g: YomitanDictionaries.Glossary -> group(g.dict).contains("mono", ignoreCase = true) }
        val isBilingual = { g: YomitanDictionaries.Glossary -> group(g.dict).contains("bilingual", ignoreCase = true) }
        val meaningDicts = glossaries.filter(isBilingual).ifEmpty {
            glossaries.filterNot { isMono(it) || group(it.dict).contains("form", ignoreCase = true) || it.dict.contains("form", ignoreCase = true) }
        }
        fun choice(g: YomitanDictionaries.Glossary, m: String) = Choice("${shortDictName(g.dict)}: $m", m, null)
        var choices = meaningDicts.flatMap { g ->
            (if (g.dict == PersonalDictionary.TITLE) g.senses
            else g.senses.flatMap { JapaneseLookup.bilingualMeanings(it) }).distinct().take(12).map { choice(g, it) }
        }.distinctBy { it.gloss }.take(40)
        var chosen = 0
        var fits = false
        english?.let { SensePick.bestMeaning(choices.map { c -> c.gloss }, it) }?.let { i ->
            fits = true
            choices = choices.mapIndexed { k, c -> if (k == i) c.copy(label = c.label + tr("  · fits this line")) else c }
            chosen = i
        }
        val encyclopedia = Regex("pixiv|wiki|ニコ|百科", RegexOption.IGNORE_CASE)
        val monos = glossaries.filter(isMono).sortedBy { if (encyclopedia.containsMatchIn(it.dict)) 1 else 0 }
            .mapNotNull { g -> g.senses.firstNotNullOfOrNull { JapaneseLookup.monolingualDefinition(it) }?.let { choice(g, it) } }
            .distinctBy { it.gloss }.take(8)
        return Choices(choices, chosen, monos, fits)
    }
}
