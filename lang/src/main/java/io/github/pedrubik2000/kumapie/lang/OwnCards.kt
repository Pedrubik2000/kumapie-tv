package io.github.pedrubik2000.kumapie.lang

import kumahub.srs.ReviewLimits
import kumahub.srs.Srs
import kumahub.srs.queue
import org.json.JSONObject

class OwnCards(val srs: Srs, val limits: () -> ReviewLimits = { ReviewLimits() }, val ranks: CardRanks? = null) {
    data class Counts(val cards: Int, val due: Int, val reviewedToday: Int)

    private val rated = ArrayList<Long>()

    fun due(now: Long = System.currentTimeMillis(), reviewedOnly: Boolean = false): List<Srs.Card> {
        runCatching { ranks?.fill() }
        return srs.queue(now, limits()).filter { !reviewedOnly || it.due != null }
    }

    fun rate(id: Long, rating: Int) {
        srs.rate(id, rating)
        synchronized(rated) { rated += id; if (rated.size > 50) rated.removeAt(0) }
    }

    fun undo(): Boolean {
        val id = synchronized(rated) { rated.removeLastOrNull() } ?: return false
        srs.undo(id)
        return true
    }

    fun counts(now: Long = System.currentTimeMillis()): Counts {
        val dayStart = Srs.nextDay(now) - Srs.DAY
        val reviewed = srs.db.query("SELECT COUNT(*) FROM revlog WHERE rating > 0 AND time >= ?", arrayOf("$dayStart")) { it.int(0) }.first()
        val cards = srs.db.query("SELECT COUNT(*) FROM cards WHERE (' ' || tags || ' ') NOT LIKE '% ${Srs.DELETED} %'") { it.int(0) }.first()
        return Counts(cards, srs.dueCount(now), reviewed)
    }

    fun existing(f: Map<String, String>): Long? = srs.cardId(text(f["Word"]))

    fun add(f: Map<String, String>, tags: String): Long {
        val ctx = CONTEXT.find(f["Context"].orEmpty())
        return srs.addCard(text(f["Word"]), text(f["Sentence"]), text(f[MinedCard.DEF_BI]), ctx?.groupValues?.get(1)?.unescape(),
            ctx?.groupValues?.get(2)?.unescape(), ctx?.let(::place), rest(f), tags).id
    }

    fun revived(id: Long, f: Map<String, String>, tags: String) {
        val ctx = CONTEXT.find(f["Context"].orEmpty())
        srs.db.exec("UPDATE cards SET show = ?, episode = ?, scene = ? WHERE id = ?", arrayOf(ctx?.groupValues?.get(1)?.unescape(), ctx?.groupValues?.get(2)?.unescape(), ctx?.let(::place), id))
        srs.updateCard(id, text(f["Word"]), text(f["Sentence"]), text(f[MinedCard.DEF_BI]), rest(f), tags)
    }

    companion object {
        private val MEDIA = Regex("""<img[^>]*>|\[(?:sound|audio):[^\]]*\]""", RegexOption.IGNORE_CASE)
        val MEDIA_FIELDS = setOf("Sentence Audio", "Video", "Image")
        private val CONTEXT = Regex("""(?:Mined|Rated) in kumapie: (.*?) · (.*), (?:scene (\d+)|at (\d+):(\d\d))\.""")
        private val MAIN = setOf("Word", "Sentence", MinedCard.DEF_BI)

        fun placeOf(context: String): Int? = CONTEXT.find(context)?.let(::place)

        private fun place(ctx: MatchResult): Int? = ctx.groupValues[3].toIntOrNull()
            ?: ctx.groupValues[4].toIntOrNull()?.let { m -> (m * 60 + ctx.groupValues[5].toInt()) * 1000 }

        fun text(v: String?) = MEDIA.replace(v.orEmpty(), "").trim()

        fun fields(c: Srs.Card): Map<String, String> = JSONObject(c.fields).let { o ->
            mapOf("Word" to c.word, "Sentence" to c.sentence, MinedCard.DEF_BI to c.meaning) + o.keys().asSequence().associateWith { o.getString(it) }
        }

        fun rest(f: Map<String, String>): String = JSONObject().apply {
            for ((k, v) in f) if (k !in MAIN)
                (if (k in MEDIA_FIELDS) MEDIA.findAll(v).joinToString("") { it.value } else text(v)).takeIf { it.isNotEmpty() }?.let { put(k, it) }
        }.toString()

        private fun String.unescape() = replace("&quot;", "\"").replace("&#39;", "'").replace("&lt;", "<").replace("&gt;", ">").replace("&amp;", "&")

        fun fieldNames() =
            listOf("Sentence", "Sentence Audio", "Word", "Word Audio", MinedCard.DEF_BI, MinedCard.SENSE, MinedCard.DEF_MONO, "Definition Audio", "am-study-morphs", "Image", "Notes", "Context", CardFrequency.RANK, CardFrequency.BY)
    }
}
