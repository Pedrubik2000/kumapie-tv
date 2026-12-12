package io.github.pedrubik2000.kumapie.lang

import kumahub.srs.Srs
import kumahub.srs.setRank
import java.util.concurrent.atomic.AtomicBoolean

class CardRanks(
    private val srs: Srs,
    private val order: () -> String,
    private val ready: () -> Boolean,
    private val terms: (String) -> List<YomitanDictionaries.Term>,
) {
    private val busy = AtomicBoolean()
    private val tried = HashSet<Long>()

    fun fill(): Int {
        if (!busy.compareAndSet(false, true)) return 0
        try {
            val o = order()
            if (o == CardFrequency.MINED || !ready()) return 0
            val follow = if (o == CardFrequency.FOLLOW) HdSync.sortSetting().getOrElse { return 0 } else null
            val stamp = if (o == CardFrequency.FOLLOW) "$o:${follow.orEmpty()}" else o
            if (srs.meta(ORDER) != stamp) {
                srs.db.tx { srs.db.exec("DELETE FROM card_rank"); srs.db.exec("INSERT OR REPLACE INTO meta (key, value) VALUES (?, ?)", arrayOf(ORDER, stamp)) }
                tried.clear()
            }
            val ranked = srs.db.query("SELECT card FROM card_rank") { it.long(0) }.toSet()
            var n = 0
            for (c in srs.cards()) {
                if (c.id in ranked || !tried.add(c.id)) continue
                val m = FURIGANA.find(c.word)
                val word = m?.groupValues?.get(1) ?: c.word.substringBefore(':')
                CardFrequency.rank(CardFrequency.ranks(runCatching { terms(word) }.getOrDefault(emptyList()), word, m?.groupValues?.get(2)), o, follow)
                    ?.let { srs.setRank(c.id, it); n++ }
            }
            return n
        } finally { busy.set(false) }
    }

    companion object {
        const val ORDER = "rank_order"
        private val FURIGANA = Regex("""^(.+?)\[([^\]]*)]""")
    }
}
