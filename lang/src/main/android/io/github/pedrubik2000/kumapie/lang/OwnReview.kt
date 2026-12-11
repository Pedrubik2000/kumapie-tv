package io.github.pedrubik2000.kumapie.lang

import io.github.pedrubik2000.kumapie.data.Lang
import io.github.pedrubik2000.kumapie.data.SrsCard
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.withContext

class ReviewSource(val due: suspend () -> List<SrsCard>, val rate: suspend (SrsCard, Int) -> Unit, val audioUrl: (String) -> String = { it },
                   val details: suspend (SrsCard) -> SrsCard = { it })

fun ownReview(context: android.content.Context, lang: String, reviewedOnly: Boolean = false): ReviewSource {
    val srs by lazy { Cards.get(context).srs.store(Lang.of(lang)) }
    return ReviewSource(
        due = {
            withContext(Dispatchers.IO) {
                val now = System.currentTimeMillis()
                srs?.cards().orEmpty().filter { (it.due ?: 0L) <= now && (!reviewedOnly || it.due != null) }
                    .sortedWith(compareBy({ it.due == null }, { it.due ?: it.created }))
                    .mapNotNull { reviewCard(context, it) }
            }
        },
        rate = { c, r -> withContext(Dispatchers.IO) { requireNotNull(srs).rate(c.id, r) } },
        details = { c -> withContext(Dispatchers.IO) { pitches(YomitanDictionaries.get(context), c.word, c.reading).takeIf { it.isNotEmpty() }?.let { c.copy(pitches = it) } ?: c } },
    )
}

fun reviewCard(context: android.content.Context, c: kumahub.srs.Srs.Card): SrsCard? {
    val (audio, image) = media(context, c.fields) ?: return null
    val word = plain(c.word)
    val reading = FURIGANA.find(c.word)?.groupValues?.get(2).orEmpty().ifEmpty { word.takeIf(JapaneseLookup::kana).orEmpty() }
    return SrsCard(word, plain(c.sentence), "", plain(c.meaning),
        if (c.due == null) "new" else "review", audio, c.id, image, reading, listOfNotNull(SAVED_PITCH.find(c.word)?.groupValues?.get(1)?.toIntOrNull()),
        runCatching { org.json.JSONObject(c.fields).optString(SrsCards.SENSE) }.getOrDefault(""), senses(c.meaning))
}

suspend fun noteCard(context: android.content.Context, note: Long): SrsCard? = withContext(Dispatchers.IO) {
    Cards.get(context).srs.store(Lang.JAPANESE)?.cards(listOf(note))?.firstOrNull()?.let { reviewCard(context, it) }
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

fun pitches(y: YomitanDictionaries, word: String, reading: String): List<Int> = runCatching {
    y.query(Lang.JAPANESE, word).filter { it.expression == word && (reading.isEmpty() || JapaneseLookup.hiragana(it.reading.ifEmpty { it.expression }) == JapaneseLookup.hiragana(reading)) }
        .flatMap { t -> t.pitches.flatMap { it.second } }.distinct().take(2)
}.getOrDefault(emptyList())

fun senses(html: String): List<String> = html.replace(STYLE, "").replace(RUBY_TEXT, "").replace(CELL_END, " ").replace(LINE_END, "\n").replace(TAG, "")
    .replace(NUMERIC) { m -> runCatching { String(Character.toChars(m.groupValues[2].toInt(if (m.groupValues[1].isEmpty()) 10 else 16))) }.getOrDefault(m.value) }
    .replace("&nbsp;", " ").replace("&quot;", "\"").replace("&lt;", "<").replace("&gt;", ">").replace("&amp;", "&")
    .lines().map { it.trim() }.filter { it.isNotEmpty() }.distinct()

private val SAVED_PITCH = Regex(""":(\d+)-$""")
private val STYLE = Regex("(?is)<style.*?</style>")
private val LINE_END = Regex("""(?i)<br\b[^>]*>|</?li[^>]*>|</div>|</p>|</?ol[^>]*>|</?ul[^>]*>|</?tr[^>]*>""")
private val CELL_END = Regex("""(?i)</t[dh]>""")
private val RUBY_TEXT = Regex("""(?is)<rt\b[^>]*>.*?</rt>|<rp\b[^>]*>.*?</rp>""")
private val NUMERIC = Regex("""&#([xX]?)([0-9a-fA-F]+);""")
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
