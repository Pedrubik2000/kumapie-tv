package io.github.pedrubik2000.kumapie.desktop

import io.github.pedrubik2000.kumapie.i18n.tr
import io.github.pedrubik2000.kumapie.data.Lang
import io.github.pedrubik2000.kumapie.data.Settings
import io.github.pedrubik2000.kumapie.lang.JapaneseModel
import io.github.pedrubik2000.kumapie.lang.Noise
import io.github.pedrubik2000.kumapie.lang.WordFacts
import io.github.pedrubik2000.kumapie.lang.YomitanDictionaries
import kumahub.srs.Srs
import kumahub.srs.WordKey
import org.json.JSONArray

object WordColours {
    private class Known(val stamp: Any, val facts: Map<String, WordFacts>, val cards: Map<String, List<Srs.Card>>,
                        val elsewhere: Set<String>, val removed: Set<String>)
    @Volatile private var known: Known? = null
    private val names by lazy { YomitanDictionaries.get(Japanese.context) }
    private var morphCache = HashMap<String, Set<String>>()
    private var keyCache = HashMap<String, List<String>>()

    private fun known(srs: Srs, model: JapaneseModel): Known = synchronized(this) {
        val ready = model.splitterReady
        val stamp = listOf(srs, ready, srs.stamps(), srs.revlogIds().size)
        known?.takeIf { it.stamp == stamp }?.let { return it }
        val cards = srs.cards()
        val notes = cards.distinctBy { it.note }
        val morphOld = morphCache
        val keyOld = keyCache
        morphCache = HashMap()
        keyCache = HashMap()
        val morphs = notes.associate { c ->
            val text = "$ready|" + plain(c.word.ifBlank { c.sentence })
            c.note to morphCache.getOrPut(text) { morphOld[text] ?: WordFacts.japaneseKeys(model, listOf(text.substringAfter('|'))).first() }
        }
        val manual = cards.filter(::manual).map { it.note }.toSet()
        val facts = WordFacts.of(morphs, manual, cards.filter { it.stability != null }.map { it.note to it.stability })
        val byForm = cards.flatMap { c ->
            val key = "$ready|${c.word}\u0000${c.sentence}"
            keyCache.getOrPut(key) { keyOld[key] ?: keys(c, model) }.map { it to c }
        }.groupBy({ it.first }, { it.second })
        val elsewhere = srs.carded().flatMapTo(HashSet()) { (k, f) -> listOf(k, k.substringBefore('\t')) + f }
        val removed = srs.db.query("SELECT word FROM cards WHERE (' ' || tags || ' ') LIKE '% $REMOVED %' AND stability IS NOT NULL") { it.string(0) }
            .flatMapTo(HashSet()) { WordKey.japaneseKeys(it) }
        return Known(stamp, facts, byForm, elsewhere, removed).also { known = it }
    }

    private fun keys(c: Srs.Card, model: JapaneseModel): List<String> {
        val keys = WordKey.japaneseKeys(c.word)
        val (spelling, reading) = keys.firstOrNull()?.split('\t')?.takeIf { it.size == 2 } ?: return keys
        val other = runCatching { model.splitter()?.spellings(spelling, reading) }.getOrNull().orEmpty()
        val bold = BOLD.find(c.sentence)?.groupValues?.get(1)?.trim()?.takeIf { it.isNotEmpty() && it != spelling }
        return (keys + other + listOfNotNull(bold)).distinct()
    }

    private fun manual(c: Srs.Card) = WordFacts.hasTag(c.tags.split(' '), WordFacts.KNOWN_MANUALLY)

    fun rows(text: String, srs: Srs = Store.srs, model: JapaneseModel = Japanese.model, now: Long = System.currentTimeMillis()): JSONArray {
        check(model.isReady) { tr("the Japanese dictionary isn't downloaded yet") }
        KnownSources.followJitenInBackground(Settings(android.content.Context()))
        val k = known(srs, model)
        val marks = srs.myMarks()
        return JSONArray().apply {
            for (t in model.words(listOf(text)).first()) if (t.isWord) {
                val cards = k.cards[t.base].orEmpty().ifEmpty { k.cards[t.surface].orEmpty() }
                val elsewhere = t.base in k.elsewhere || t.surface in k.elsewhere
                val s = status(t.base, marks[t.base]?.first, cardState(cards, now), k.facts[t.base], elsewhere) {
                    it in k.removed || KnownSources.has(it) || Noise.isNoise(it, Lang.JAPANESE) || srs.isKnown(it, t.reading) || t.pos == "感動詞" || t.sub == "固有名詞" ||
                        runCatching { names.characterName(Lang.JAPANESE, it) != null }.getOrDefault(false)
                }
                put(JSONArray().put(t.begin).put(t.surface.length).put(s))
            }
        }
    }

    fun cardState(cards: List<Srs.Card>, now: Long): String? = when {
        cards.isEmpty() -> null
        cards.any { Srs.state(it.due, now) == "d" } -> "d"
        cards.all { it.due == null } -> if (cards.any(::manual)) "k" else "b"
        else -> "k"
    }

    fun status(word: String, mark: Boolean?, card: String?, facts: WordFacts?, elsewhere: Boolean, extra: (String) -> Boolean): String = when {
        mark == true -> "k"
        card != null -> card
        mark == false -> "u"
        facts != null && (facts.reviewed || facts.manual) -> "k"
        extra(word) -> "k"
        elsewhere -> "b"
        else -> "u"
    }

    private const val REMOVED = "kumapie::removed"
    private val BOLD = Regex("""<b>([^<\[]+)""")

    private fun plain(field: String) = field.replace(Regex("<[^>]*>"), "").replace(Regex("""\[[^\]]*]"""), "")
        .replace(Regex(""":[0-9A-Za-z\-,]*"""), "").replace(Regex("""\s+"""), "")
}
