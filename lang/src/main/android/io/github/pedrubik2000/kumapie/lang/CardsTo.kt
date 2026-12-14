package io.github.pedrubik2000.kumapie.lang

import android.content.Context
import android.content.SharedPreferences
import io.github.pedrubik2000.kumapie.data.AnkiSource
import io.github.pedrubik2000.kumapie.data.Lang
import io.github.pedrubik2000.kumapie.i18n.tr
import kumahub.srs.Srs

object CardsTo {
    const val KEY = "cards_to_device"
    private const val COPIED = "cards_copied_to_anki"
    private val MEDIA = Regex("""(?:src="|\[audio:)([^"\]]+)""")

    @Volatile var tv = false

    fun seen(context: Context) { if (context.packageName.removeSuffix(".debug") == "io.github.pedrubik2000.kumapie") tv = true }

    fun anki(prefs: SharedPreferences) = prefs.getString(KEY, null) == "anki"

    fun set(prefs: SharedPreferences, anki: Boolean) = prefs.edit().putString(KEY, if (anki) "anki" else "kumapie").apply()

    fun hub(prefs: SharedPreferences) = tv && anki(prefs)

    fun app(anki: Boolean, source: String, installed: Collection<String>, ownStore: Boolean, allowed: (String) -> Boolean): String? =
        (if (anki && !tv) AnkiSource.appFor(source.takeIf { it != AnkiSource.NONE } ?: AnkiSource.ANY, installed)?.takeIf(allowed) else null)
            ?: SrsCards.PKG.takeIf { ownStore }

    fun copied(prefs: SharedPreferences) = prefs.getBoolean(COPIED, false)

    private fun own(context: Context) = Cards.get(context).srs.notes(SrsCards.PKG, "\"deck:${Lang.JAPANESE.deck}\"").filterNot { Srs.DELETED in it.tags }

    fun ownCount(context: Context) = own(context).size

    class Copied(val sent: Int, val failed: Int, val first: String?)

    fun copyAll(context: Context, prefs: SharedPreferences, pkg: String): Copied {
        val cards = Cards.get(context)
        val ja = Lang.JAPANESE
        val (mid, names) = cards.noteType(pkg, ja.noteTypes) ?: cards.addBundledNoteType(pkg, ja) ?: error(tr("The Japanese note type isn't in Anki."))
        val deck = cards.deck(pkg, ja.deck)
        val have = cards.notes(pkg, "\"deck:${ja.deck}\"").mapNotNull { it.fields["Word"] }.toMutableSet()
        var sent = 0
        var failed = 0
        var first: String? = null
        own(context).filter { it.fields["Word"] !in have }.forEach { n ->
            runCatching {
                val fields = names.map { f -> n.fields[f].orEmpty().let { v -> MEDIA.replace(v) { m -> upload(context, cards, pkg, m) } } }
                cards.addNote(pkg, mid, fields, n.tags.toList(), deck)
            }.onSuccess { sent++; have += n.fields["Word"].orEmpty() }.onFailure { failed++; first = first ?: it.message }
        }
        if (failed == 0) prefs.edit().putBoolean(COPIED, true).apply()
        return Copied(sent, failed, first)
    }

    private fun upload(context: Context, cards: Cards, pkg: String, m: MatchResult): String {
        val name = m.groupValues[1]
        val file = CardMedia.file(context, name) ?: return m.value
        return m.value.removeSuffix(name) + cards.addMedia(pkg, file, name)
    }
}
