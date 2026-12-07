package io.github.pedrubik2000.kumapie.lang

import io.github.pedrubik2000.kumapie.data.Lang
import io.github.pedrubik2000.kumapie.data.SrsCard
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.withContext

class ReviewSource(val due: suspend () -> List<SrsCard>, val rate: suspend (SrsCard, Int) -> Unit, val audioUrl: (String) -> String = { it })

fun ownReview(context: android.content.Context, lang: String, reviewedOnly: Boolean = false): ReviewSource {
    val srs by lazy { Cards.get(context).srs.store(Lang.of(lang)) }
    return ReviewSource(
        due = {
            withContext(Dispatchers.IO) {
                val now = System.currentTimeMillis()
                srs?.cards().orEmpty().filter { (it.due ?: 0L) <= now && (!reviewedOnly || it.due != null) }
                    .sortedWith(compareBy({ it.due == null }, { it.due ?: it.created }))
                    .mapNotNull { c ->
                        val (audio, image) = media(context, c.fields) ?: return@mapNotNull null
                        val reading = FURIGANA.find(c.word)?.groupValues?.get(2).orEmpty()
                        SrsCard(plain(c.word), plain(c.sentence), "", listOf(reading, plain(c.meaning)).filter { it.isNotBlank() }.joinToString(" · "),
                            if (c.due == null) "new" else "review", audio, c.id, image)
                    }
            }
        },
        rate = { c, r -> withContext(Dispatchers.IO) { requireNotNull(srs).rate(c.id, r) } },
    )
}

private fun media(context: android.content.Context, fields: String): Pair<String, String>? {
    if ("[audio:" !in fields || "<img" !in fields) return null
    val (audio, image) = CardMedia.names(org.json.JSONObject(fields).let { o -> o.keys().asSequence().map { o.getString(it) }.toList() })
    val a = audio?.let { CardMedia.file(context, it) } ?: return null
    val i = image?.let { CardMedia.file(context, it) } ?: return null
    return android.net.Uri.fromFile(a).toString() to android.net.Uri.fromFile(i).toString()
}

suspend fun ownDueCount(context: android.content.Context, lang: String, reviewedOnly: Boolean = false): Int {
    val srs = Cards.get(context).srs
    val counts = dueInFlight.compute(lang) { _, old ->
        old?.takeIf { it.isActive } ?: srs.background.async { srs.store(Lang.of(lang))?.dueCounts(System.currentTimeMillis(), withMedia = true) ?: kumahub.srs.DueCounts(0, 0) }
    }!!.await()
    return if (reviewedOnly) counts.reviewed else counts.all
}

private val dueInFlight = java.util.concurrent.ConcurrentHashMap<String, kotlinx.coroutines.Deferred<kumahub.srs.DueCounts>>()

private val FURIGANA = Regex(""" ?(\S+?)\[([^\]]*)\]""")
private val BREAK = Regex("""<br\s*/?>""")
private val TAG = Regex("<[^>]+>")

private fun plain(s: String) = s.replace(BREAK, " ").replace(TAG, "").replace(FURIGANA, "$1").trim()

fun wordRanges(sentence: String, word: String): List<IntRange> {
    if (word.isEmpty()) return emptyList()
    val spaced = word.any { it.isLetter() && it.code < 0x3000 }
    if (spaced) return Regex("(?i)(?<![\\p{L}'])" + Regex.escape(word) + "(?![\\p{L}])").findAll(sentence).map { it.range }.toList()
    val kana = 'ぁ'..'ゟ'
    var w = word
    while (true) {
        val found = Regex(Regex.escape(w)).findAll(sentence).map { it.range }.toList()
        if (found.isNotEmpty() || w.last() !in kana || w.dropLast(1).all { it in kana }) return found
        w = w.dropLast(1)
    }
}
