package io.github.pedrubik2000.kumapie.lang

import io.github.pedrubik2000.kumapie.data.Lang
import io.github.pedrubik2000.kumapie.i18n.tr
import io.github.pedrubik2000.kumapie.player.SceneController

object WordCard {
    suspend fun choices(language: Language, yomitan: YomitanDictionaries, ctl: SceneController, line: Int, surface: String, key: String): WordChoices.Choices {
        val scene = ctl.scene
        val word = ctl.words[key]
        val def = scene.def(line, key)
        val lemma = def?.lemma?.takeIf { it.isNotBlank() } ?: word?.lemma?.takeIf { it.isNotBlank() }
        val own = (def?.english?.takeIf { it.isNotBlank() } ?: (scene.meanings[key] ?: word?.meaning)?.substringAfter(" = "))
            ?.takeIf { it.isNotBlank() }
        val list = mutableListOf<WordChoices.Choice>()
        own?.let { list += WordChoices.Choice("kumapie: $it", it, null) }
        val all = language.entries(Tap(surface, 0, surface.length, key, lemma))
        val isMono = { e: DictEntry -> yomitan.groupOf(ctl.lang, e.dict) == "Monolingual" }
        val entries = all.filterNot(isMono).ifEmpty { all }
        val monos = all.filter(isMono).flatMap { e -> e.senses.take(3).map { WordChoices.Choice("${e.word} (${e.pos}): ${it.gloss}", it.gloss, null) } }
            .distinctBy { it.gloss }.take(8)
        val fits = SensePick.best(entries, SensePick.english(scene, line))
        var fitting = -1
        val seen = HashMap<String, Int>()
        entries.forEachIndexed { i, e ->
            e.senses.forEachIndexed { j, s ->
                seen[e.pos + "\u0000" + s.gloss]?.let { if (fits == i to j) fitting = it; return@forEachIndexed }
                seen[e.pos + "\u0000" + s.gloss] = list.size
                if (fits == i to j) fitting = list.size
                list += WordChoices.Choice("${e.word} (${e.pos}): ${s.gloss}" + if (fits == i to j) tr("  · fits this line") else "", s.gloss,
                    s.examples.firstOrNull())
            }
        }
        return WordChoices.Choices(list, WordChoices.pick(fitting), monos, fitting >= 0)
    }

    suspend fun auto(language: Language, yomitan: YomitanDictionaries, ctl: SceneController, line: Int, surface: String, key: String): Miner.Word {
        val c = choices(language, yomitan, ctl, line, surface, key)
        val pick = c.choices.getOrNull(c.chosen)
        val def = ctl.scene.def(line, key)
        val lemma = def?.lemma?.takeIf { it.isNotBlank() } ?: ctl.words[key]?.lemma?.takeIf { it.isNotBlank() }
        return Miner.Word(surface, key, lemma, pick?.gloss.orEmpty(), pick?.example, def, mono = c.monos.firstOrNull()?.gloss)
    }

    suspend fun japaneseHeadwords(japanese: Japanese, text: String, offset: Int, written: String, word: String, reading: String, face: Boolean = false): List<Headword> {
        val name = if (!face) null else listOf(written, word).filter { it == written || (written.length > it.length && written.startsWith(it)) }
            .firstNotNullOfOrNull { w -> japanese.yomitan.characterTerms(Lang.JAPANESE, w, japanese.series).takeIf { it.isNotEmpty() }?.let { w to it } }
        if (name != null) {
            val (w, chars) = name
            val terms = japanese.yomitan.query(Lang.JAPANESE, w).filter { it.expression == w } + chars
            return listOf(Headword(w, terms.first().reading, terms))
        }
        val forms = if (japanese.model.isReady) runCatching { japanese.forms(text, offset) }.getOrDefault(emptyList()) else emptyList()
        val first = WordChoices.headword(forms, reading, written, word) { japanese.yomitan.query(Lang.JAPANESE, it) } ?: return emptyList()
        return (listOf(first) + forms.mapNotNull { it.head }).distinctBy { it.expression to it.reading }
    }

    suspend fun japaneseWord(japanese: Japanese, text: String, offset: Int, surface: String, key: String, word: String, reading: String, english: String?): Miner.Word =
        japaneseHeadwords(japanese, text, offset, surface, word, reading).firstOrNull()?.let { japanese(japanese.yomitan, it, surface, key, null, null, english) }
            ?: Miner.Word(surface, key, word, "")

    fun japaneseAlternative(japanese: Japanese, expression: String, reading: String, surface: String, key: String, english: String?): Miner.Word? {
        val terms = japanese.yomitan.query(Lang.JAPANESE, expression).filter { it.expression == expression && JapaneseLookup.hiragana(it.reading) == reading }
        return terms.takeIf { it.isNotEmpty() }?.let { japanese(japanese.yomitan, Headword(expression, reading, it), surface, key, null, null, english) }
    }

    suspend fun popup(language: Language, tap: Tap, inLine: Boolean, reading: String): List<Headword> =
        if (inLine && language is Japanese) japaneseHeadwords(language, tap.text, tap.offset, tap.word, tap.lemma ?: tap.key ?: tap.word, reading)
        else language.lookup(tap)

    fun japanese(yomitan: YomitanDictionaries, hw: Headword?, surface: String, key: String?, written: String?, reading: String?,
                 english: String?): Miner.Word {
        val c = WordChoices.japaneseChoices(yomitan, hw, english)
        val pick = c.choices.getOrNull(c.chosen)
        val asWritten = written ?: hw?.expression
        val own = asWritten == hw?.expression
        return Miner.Word(surface, key, asWritten, pick?.gloss.orEmpty(), reading = (reading ?: hw?.reading)?.takeIf { it.isNotBlank() },
            pitch = if (own) hw?.pitches?.flatMap { it.second }?.firstOrNull() else null, mono = c.monos.firstOrNull()?.gloss,
            formOf = hw?.expression?.takeIf { !own })
    }
}
