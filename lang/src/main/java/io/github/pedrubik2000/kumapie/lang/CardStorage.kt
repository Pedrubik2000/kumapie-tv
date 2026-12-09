package io.github.pedrubik2000.kumapie.lang

import android.content.Context
import io.github.pedrubik2000.kumapie.data.Lang
import io.github.pedrubik2000.kumapie.data.Settings
import kumahub.srs.Srs
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONObject

object CardStorage {
    const val REMOVED = "kumapie::removed"
    private const val SWEPT = "card_media_swept"
    private const val DAY_MS = 86_400_000L
    private const val FRESH_MS = 3_600_000L
    private val NAME = Regex("""<img[^>]*src=\\?"([^"\\]+)\\?"|\[(?:sound|audio):([^\]]+)]""", RegexOption.IGNORE_CASE)

    data class Sizes(val cards: Int, val known: Int, val mediaBytes: Long, val unusedBytes: Long)

    fun names(text: String): Set<String> = NAME.findAll(text).map { m -> m.groupValues[1].ifEmpty { m.groupValues[2] } }.toSet()

    fun withoutMedia(fields: String): String = JSONObject(fields).apply { SrsCards.MEDIA_FIELDS.forEach { remove(it) } }.toString()

    fun used(stores: List<Srs>): Set<String> = stores.flatMapTo(HashSet()) { s ->
        s.db.query("SELECT fields FROM cards WHERE (' ' || tags || ' ') NOT LIKE '% ${Srs.DELETED} %'", emptyArray()) { it.string(0) }.flatMap(::names)
    }

    private fun stores(context: Context): List<Srs> = listOfNotNull(Cards.get(context).srs.store(Lang.JAPANESE))

    private fun local(context: Context) = Settings(context).server.isEmpty()

    fun drop(context: Context, names: Set<String>) {
        if (names.isEmpty() || !local(context)) return
        val used = used(stores(context))
        val now = System.currentTimeMillis()
        (names - used).forEach { n -> CardMedia.file(context, n)?.takeIf { now - it.lastModified() > FRESH_MS }?.delete() }
    }

    fun sweep(context: Context, now: Long = System.currentTimeMillis()): Long {
        if (!local(context)) return 0
        val used = used(stores(context))
        val gone = CardMedia.dir(context).listFiles().orEmpty().filter { it.isFile && it.name !in used && now - it.lastModified() > FRESH_MS }
        return gone.sumOf { f -> f.length().takeIf { f.delete() } ?: 0L }.also { Settings(context).prefs.edit().putLong(SWEPT, now).apply() }
    }

    fun sweepDaily(context: Context) {
        if (System.currentTimeMillis() - Settings(context).prefs.getLong(SWEPT, 0) > DAY_MS) sweep(context)
    }

    fun sizes(context: Context, known: KnownWords): Sizes {
        val s = Cards.get(context).srs.store(Lang.JAPANESE)
        val cards = s?.cards().orEmpty()
        val used = used(listOfNotNull(s))
        val files = CardMedia.dir(context).listFiles().orEmpty().filter { it.isFile }
        val (inUse, unused) = files.partition { it.name in used }
        return Sizes(cards.size, knownCards(cards, known).size, inUse.sumOf { it.length() }, unused.sumOf { it.length() })
    }

    private fun knownCards(cards: List<Srs.Card>, known: KnownWords): List<Srs.Card> {
        val forms = known.cardIndex.snapshot().first
        val marked = known.markedWords
        return cards.filter { c -> forms[c.note].orEmpty().ifEmpty { listOf(CardIndex.form(c.word)) }.any { it in marked } }
    }

    suspend fun remove(context: Context, known: KnownWords, onlyKnown: Boolean, only: (Srs.Card) -> Boolean = { true }): Result<Int> {
        val since = System.currentTimeMillis()
        val line = DeviceSync.syncNow(context)
        if (line.isNotEmpty() && DeviceSync.lastOk(context) < since) return Result.failure(IllegalStateException(line))
        val s = Cards.get(context).srs.store(Lang.JAPANESE) ?: return Result.success(0)
        val n = runCatching { withContext(Dispatchers.IO) {
            val cards = s.cards().let { if (onlyKnown) knownCards(it, known) else it }.filter(only)
            val forms = known.cardIndex.snapshot().first
            known.cardIndex.remember(cards.flatMap { c ->
                forms[c.note].orEmpty().ifEmpty { listOf(CardIndex.form(c.word)) }.map { f -> f.lowercase() to if (c.stability == null) "b" else "k" }
            }.toMap())
            s.db.tx { for (c in cards) s.updateCard(c.id, c.word, c.sentence, c.meaning, withoutMedia(c.fields), "${c.tags} $REMOVED ${Srs.DELETED}".trim()) }
            runCatching { sweep(context) }
            cards.size
        } }.getOrElse { return Result.failure(it) }
        known.reloadCards()
        return Result.success(n)
    }

    fun lineless(c: Srs.Card) = "hachidori" in c.tags.split(' ') && ("[audio:" !in c.fields || "<img" !in c.fields)

    fun linelessCount(context: Context): Int = Cards.get(context).srs.store(Lang.JAPANESE)?.cards()?.count(::lineless) ?: 0

    fun revive(s: Srs, word: String): Srs.Card? =
        s.db.query("SELECT id FROM cards WHERE word = ? AND (' ' || tags || ' ') LIKE '% $REMOVED %' ORDER BY id LIMIT 1", arrayOf(word)) { it.long(0) }
            .firstOrNull()?.let(s::card)
}

fun CardStorage.Sizes.line(): String = io.github.pedrubik2000.kumapie.i18n.tr("%1\$s · media %2\$s · unused %3\$s", cardCount(cards), mb(mediaBytes), mb(unusedBytes))

fun cardCount(n: Int): String = if (n == 1) io.github.pedrubik2000.kumapie.i18n.tr("1 card") else io.github.pedrubik2000.kumapie.i18n.tr("%d cards", n)

private fun mb(bytes: Long) = "%.1f MB".format(java.util.Locale.ROOT, bytes / 1_048_576.0)
