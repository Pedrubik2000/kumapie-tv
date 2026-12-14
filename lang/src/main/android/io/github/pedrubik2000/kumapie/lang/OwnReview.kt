package io.github.pedrubik2000.kumapie.lang

import io.github.pedrubik2000.kumapie.data.Lang
import io.github.pedrubik2000.kumapie.data.SrsCard
import kotlinx.coroutines.Dispatchers
import kumahub.srs.CardClient
import kotlinx.coroutines.async
import kotlinx.coroutines.withContext

class ReviewSource(val due: suspend () -> List<SrsCard>, val rate: suspend (SrsCard, Int) -> Unit, val audioUrl: (String) -> String = { it },
                   val details: suspend (SrsCard) -> SrsCard = { it }, val delete: (suspend (SrsCard) -> Unit)? = null)

fun ownReview(context: android.content.Context, lang: String, reviewedOnly: Boolean = false): ReviewSource {
    val own by lazy { Cards.get(context).srs.own(Lang.of(lang)) }
    return ReviewSource(
        due = { withContext(Dispatchers.IO) { own.due(reviewedOnly = reviewedOnly).map { reviewCard(context, it) } } },
        rate = { c, r -> withContext(Dispatchers.IO) { own.rate(c.id, r) } },
        delete = { c -> withContext(Dispatchers.IO) {
            kumahub.srs.CardDelete.delete(own.srs, c.id)
            DeviceSync.soon(context.applicationContext)
            LangKit.get(context, io.github.pedrubik2000.kumapie.data.Settings(context)).languages.of(lang).known.reloadCards()
        } },
        details = { c -> withContext(Dispatchers.IO) { pitches(YomitanDictionaries.get(context), c.word, c.reading).takeIf { it.isNotEmpty() }?.let { c.copy(pitches = it) } ?: c } },
    )
}

fun reviewCard(context: android.content.Context, c: kumahub.srs.Srs.Card): SrsCard {
    val (audio, image) = media(context, c.fields)
    val word = plain(c.word)
    val reading = FURIGANA.find(c.word)?.groupValues?.get(2).orEmpty().ifEmpty { word.takeIf(JapaneseLookup::kana).orEmpty() }
    return SrsCard(word, plain(c.sentence), "", plain(c.meaning),
        if (c.due == null) "new" else "review", audio, c.id, image, reading, listOfNotNull(SAVED_PITCH.find(c.word)?.groupValues?.get(1)?.toIntOrNull()),
        runCatching { org.json.JSONObject(c.fields).optString(SrsCards.SENSE) }.getOrDefault(""), senses(c.meaning))
}

suspend fun noteCard(context: android.content.Context, note: Long): SrsCard? = withContext(Dispatchers.IO) {
    Cards.get(context).srs.store(Lang.JAPANESE)?.cards(listOf(note))?.firstOrNull()?.let { reviewCard(context, it) }
}

private fun media(context: android.content.Context, fields: String): Pair<String, String> {
    val (audio, image) = runCatching { CardMedia.names(org.json.JSONObject(fields).let { o -> o.keys().asSequence().map { o.optString(it) }.toList() }) }.getOrDefault(null to null)
    fun uri(name: String?) = name?.let { CardMedia.file(context, it) }?.let { android.net.Uri.fromFile(it).toString() }.orEmpty()
    val streamed = audio?.takeIf { uri(it).isEmpty() && context.packageManager.hasSystemFeature(android.content.pm.PackageManager.FEATURE_LEANBACK) &&
        DeviceSync.with(io.github.pedrubik2000.kumapie.data.Settings(context)) != null }
    return (streamed?.let { HUB + it } ?: uri(audio)) to uri(image)
}

private const val HUB = "hub:"

fun hubMedia(context: android.content.Context, audio: String): Pair<String, Map<String, String>>? = audio.takeIf { it.startsWith(HUB) }?.let { name ->
    DeviceSync.with(io.github.pedrubik2000.kumapie.data.Settings(context))?.let { CardClient.mediaRequest(it.address, Progress.of(context).device, it.secret, name.removePrefix(HUB)) }
}

suspend fun ownDueCount(context: android.content.Context, lang: String, reviewedOnly: Boolean = false): Int {
    val srs = Cards.get(context).srs
    return dueInFlight.compute("$lang/$reviewedOnly") { _, old ->
        old?.takeIf { it.isActive } ?: srs.background.async { srs.own(Lang.of(lang)).due(reviewedOnly = reviewedOnly).size }
    }!!.await()
}

private val dueInFlight = java.util.concurrent.ConcurrentHashMap<String, kotlinx.coroutines.Deferred<Int>>()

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
