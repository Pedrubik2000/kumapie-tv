package io.github.pedrubik2000.kumapie.lang

import kumahub.srs.Srs

import android.content.Context
import android.util.Log
import io.github.pedrubik2000.kumapie.data.Api
import io.github.pedrubik2000.kumapie.data.Lang
import io.github.pedrubik2000.kumapie.data.Settings
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import org.json.JSONObject
import java.io.File

/**
 * Where a person's word cards live (kumapie_plan.md "kumapie's own Anki", step 4d): kuma3 ([AnkiCards], through its
 * provider) or kumapie's own store ([SrsCards]). Every call names its app id (`pkg`, from [KnownWords.ankiApp]):
 * [SrsCards.PKG] for a person whose store came from the PC, a kuma3 app id otherwise (the parents, until step 7).
 */
interface Cards {
    fun installed(): List<String>
    fun permission(pkg: String): String
    fun hasPermission(pkg: String): Boolean
    fun notes(pkg: String, search: String): List<AnkiCards.Note>
    fun cards(pkg: String, search: String): List<AnkiCards.Card>
    fun due(pkg: String): Map<Long, String>?
    /** [watch]: where it was rated (kumapie's revlog keeps it; kuma3 doesn't). */
    fun answer(pkg: String, noteId: Long, ord: Int, ease: Int, ms: Long, watch: Srs.Watch? = null)
    fun undoLabel(pkg: String): String
    fun undo(pkg: String)
    fun sync(pkg: String): Boolean
    fun lastSync(pkg: String): Long?
    fun noteType(pkg: String, names: List<String>): Pair<Long, List<String>>?
    fun deck(pkg: String, name: String): Long
    fun addMedia(pkg: String, file: File, preferredName: String): String
    fun addNote(pkg: String, mid: Long, fields: List<String>, tags: List<String>, deck: Long): Long
    fun updateNote(pkg: String, nid: Long, tags: Set<String>, fields: List<String>?)
    fun addBundledNoteType(pkg: String, lang: Lang): Pair<Long, List<String>>?
    fun flag(pkg: String, nid: Long, ord: Int, flag: Int)

    companion object {
        @Volatile private var router: Router? = null

        /** The one router of this app: each call to kumapie's store or to kuma3 by its `pkg`. */
        fun get(context: Context): Router = router ?: synchronized(this) {
            router ?: Router(AnkiCards(context.applicationContext), SrsCards(context.applicationContext)).also { router = it }
        }
    }

    class Router(val anki: AnkiCards, val srs: SrsCards) : Cards {
        private fun of(pkg: String): Cards = if (pkg == SrsCards.PKG) srs else anki
        override fun installed() = anki.installed()
        override fun permission(pkg: String) = of(pkg).permission(pkg)
        override fun hasPermission(pkg: String) = of(pkg).hasPermission(pkg)
        override fun notes(pkg: String, search: String) = of(pkg).notes(pkg, search)
        override fun cards(pkg: String, search: String) = of(pkg).cards(pkg, search)
        override fun due(pkg: String) = of(pkg).due(pkg)
        override fun answer(pkg: String, noteId: Long, ord: Int, ease: Int, ms: Long, watch: Srs.Watch?) = of(pkg).answer(pkg, noteId, ord, ease, ms, watch)
        override fun undoLabel(pkg: String) = of(pkg).undoLabel(pkg)
        override fun undo(pkg: String) = of(pkg).undo(pkg)
        override fun sync(pkg: String) = of(pkg).sync(pkg)
        override fun lastSync(pkg: String) = of(pkg).lastSync(pkg)
        override fun noteType(pkg: String, names: List<String>) = of(pkg).noteType(pkg, names)
        override fun deck(pkg: String, name: String) = of(pkg).deck(pkg, name)
        override fun addMedia(pkg: String, file: File, preferredName: String) = of(pkg).addMedia(pkg, file, preferredName)
        override fun addNote(pkg: String, mid: Long, fields: List<String>, tags: List<String>, deck: Long) = of(pkg).addNote(pkg, mid, fields, tags, deck)
        override fun updateNote(pkg: String, nid: Long, tags: Set<String>, fields: List<String>?) = of(pkg).updateNote(pkg, nid, tags, fields)
        override fun addBundledNoteType(pkg: String, lang: Lang) = of(pkg).addBundledNoteType(pkg, lang)
        override fun flag(pkg: String, nid: Long, ord: Int, flag: Int) = of(pkg).flag(pkg, nid, ord, flag)
    }
}

/**
 * kuma3's provider calls answered from kumapie's own store ([Srs], one per language of this device's person: the
 * phone's owner, the TV's profile). Cards come out as kuma3 notes with the text fields the import kept (no media);
 * mined ones go in text only. Undo is this run's ratings, last first.
 */
class SrsCards(private val context: Context) : Cards {
    private val settings = Settings(context)
    private val stores = HashMap<String, Srs>()
    /** This run's ratings, newest last: (language, card). */
    private val rated = ArrayList<Pair<String, Long>>()
    @Volatile private var synced = 0L
    private val last = HashMap<Srs, Pair<Pair<List<Triple<Long, Long, Long?>>, Int>, List<Srs.Card>>>()

    /**
     * Every live card, read again only when a card's id, modified or due changed ([Srs.stamps], 3 number columns) or a
     * review came in (a synced older rating can change stability with the same due): an episode start asked for all cards
     * 4 times (notes, cards, due, then due again), 1-5 s each on the Chromecast (2026-12-06).
     */
    private fun all(s: Srs): List<Srs.Card> {
        val now = s.stamps() to s.revlogIds().size
        synchronized(last) { last[s]?.takeIf { it.first == now }?.let { return it.second } }
        return s.cards().also { synchronized(last) { last[s] = now to it } }
    }

    /**
     * Whose cards: without a PC always the device's one person ([LOCAL]), even when a profile or owner is left from
     * when it had one (a TV switched to no PC reviewed Pedro's real cards, 2026-11-17); else the phone's owner, else the
     * TV's last profile.
     */
    fun person(): String = if (settings.server.isEmpty()) LOCAL
        else settings.owner.ifEmpty { settings.prefs.getString("profile", "").orEmpty() }

    fun store(lang: Lang): Srs? = person().takeIf { it.isNotEmpty() }?.let { p ->
        synchronized(stores) { stores.getOrPut("$p/${lang.code}") { openSrs(context, p) } }
    }

    /** The person's store came from the PC, or there is no PC (kumapie for other people: its own cards only). */
    fun active(lang: Lang): Boolean = store(lang)?.let { settings.server.isEmpty() || it.meta("sync_seq") != null } == true

    /** One language with the PC; false when the PC has no store for this person (they use kuma3) or is away. */
    suspend fun sync(lang: Lang): Boolean {
        val s = store(lang) ?: return false
        if (settings.server.isEmpty()) return false
        val api = Api(settings.server, person())
        return runCatching { s.sync { api.srsSync(lang.code, it) } }
            .onSuccess { Log.i("kumapie", "srs ${lang.code}: $it rows in") }
            .onFailure { Log.w("kumapie", "srs ${lang.code}: not synced: $it") }.isSuccess
    }

    /**
     * Leaving the PC (Settings > Use without the PC, phone/tablet and TV): [person]'s cards and reviews from it into
     * this device's own store ([LOCAL], the only one read without a PC: the tablet's first try filled Pedro's store,
     * which no-PC mode doesn't read, 2026-11-18), and each language's imported word lists. Throws at the first thing
     * the PC doesn't answer, so the caller switches nothing. Cards per language, after.
     */
    suspend fun takeFromPc(server: String, person: String, languages: List<Language>): Map<String, Int> {
        val api = Api(server, person)
        api.info()
        kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) { JapaneseModel(context).fetchSplitter(server) }
        return languages.associate { l ->
            val s = synchronized(stores) { stores.getOrPut("$LOCAL/${l.lang.code}") { openSrs(context, LOCAL) } }
            s.sync { api.srsSync(l.lang.code, it) }
            l.known.useLists(api.knownLists(l.lang.code, l.known.listsBody()))
            l.lang.code to kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) { s.cards().size }
        }
    }

    private fun stores(): List<Pair<Lang, Srs>> = Lang.ALL.filter(::active).mapNotNull { l -> store(l)?.let { l to it } }

    override fun installed() = listOf(PKG)
    override fun permission(pkg: String) = ""
    override fun hasPermission(pkg: String) = true

    override fun notes(pkg: String, search: String) = find(search).map { (_, c) -> note(c) }

    override fun cards(pkg: String, search: String): List<AnkiCards.Card> = find(search).groupBy({ it.first }, { it.second }).flatMap { (s, cs) ->
        val counts = s.counts(cs.map { it.id })
        cs.map { c ->
            val (reps, lapses) = counts[c.id] ?: (0 to 0)
            AnkiCards.Card(c.id, c.note, c.stability != null, c.stability, (c.due ?: 0) / 1000, reps, lapses, c.ord, if (c.stability == null) 0 else 2)
        }
    }

    /** `"deck:Deutsch Mined"` (a language's cards) or `nid:1,2` (notes), as [KnownWords] and [Miner] search. */
    private fun find(search: String): List<Pair<Srs, Srs.Card>> {
        val deck = Regex("deck:([^\"]+)").find(search)?.groupValues?.get(1)
        val nids = Regex("nid:([0-9,]+)").find(search)?.groupValues?.get(1)?.split(',')?.mapNotNull { it.toLongOrNull() }?.toSet()
        return stores().filter { (l, _) -> deck == null || l.deck == deck }.flatMap { (_, s) ->
            if (deck == null && nids == null) emptyList() else (if (nids == null) all(s) else s.cards(nids)).map { s to it }
        }
    }

    override fun due(pkg: String): Map<Long, String> = HashMap<Long, String>().apply {
        val now = System.currentTimeMillis()
        for ((_, s) in stores()) for (c in all(s)) when (Srs.state(c.due, now)) { "d" -> put(c.id, "review"); "b" -> put(c.id, "new") }
    }

    override fun answer(pkg: String, noteId: Long, ord: Int, ease: Int, ms: Long, watch: Srs.Watch?) {
        for ((l, s) in stores()) {
            val c = s.cards(listOf(noteId)).firstOrNull { it.ord == ord } ?: continue
            s.rate(c.id, ease, watch ?: Srs.Watch(), ms)
            synchronized(rated) { rated += l.code to c.id }
            return
        }
    }

    override fun undoLabel(pkg: String) = synchronized(rated) { rated.lastOrNull()?.let { "srs:${it.second}" }.orEmpty() }

    override fun undo(pkg: String) {
        val (code, id) = synchronized(rated) { rated.removeLastOrNull() } ?: return
        store(Lang.of(code))?.undo(id)
    }

    val background = kotlinx.coroutines.CoroutineScope(kotlinx.coroutines.SupervisorJob() + kotlinx.coroutines.Dispatchers.IO)

    /** [sync] in the background (right after a rating or a mined card; offline it waits in the outbox). */
    fun syncSoon(lang: Lang) { background.launch { sync(lang) } }

    /** Every language with the PC (after rating or mining); answers whether it went. */
    override fun sync(pkg: String): Boolean = runBlocking { Lang.ALL.filter(::active).map { sync(it) }.all { it } }
        .also { if (it) synced = System.currentTimeMillis() }

    override fun lastSync(pkg: String): Long = synced

    // ------------------------------------------------------------------ mining (text only)

    override fun noteType(pkg: String, names: List<String>): Pair<Long, List<String>>? =
        if (names.any { it in Lang.JAPANESE.noteTypes }) JAPANESE_ID to fields() else null

    override fun addBundledNoteType(pkg: String, lang: Lang) = JAPANESE_ID to fields()

    override fun deck(pkg: String, name: String): Long = JAPANESE_ID.also { require(name == Lang.JAPANESE.deck) { "no deck $name" } }

    /** The line's audio and picture, small, in [CardMedia] (this device or its USB drive); answers the name fields use. */
    override fun addMedia(pkg: String, file: File, preferredName: String) = CardMedia.put(context, file, preferredName)

    override fun addNote(pkg: String, mid: Long, fields: List<String>, tags: List<String>, deck: Long): Long =
        mine(Lang.JAPANESE, fields().zip(fields).toMap(), tags.joinToString(" "))

    /** The id of the card [mine] would refuse as a duplicate (same Word), else null: the provider answers it instead of throwing. */
    fun existing(lang: Lang, f: Map<String, String>): Long? = store(lang)?.cardId(text(f["Word"]))

    /** A card from the 🐻 note type's fields by name (kumapie's Miner, or Hoshi/chimahon through the provider); answers its id. */
    fun mine(lang: Lang, f: Map<String, String>, tags: String): Long {
        val ctx = CONTEXT.find(f["Context"].orEmpty())
        val s = requireNotNull(store(lang)) { "no person on this device" }
        // One card per word: the same word mined again made 37 duplicates (まひ three times; user, 2026-11-17).
        check(existing(lang, f) == null) { io.github.pedrubik2000.kumapie.i18n.tr("Already in your reviews") }
        WordSync.refusal(lang.code, DeviceFile.wordKey(lang.code, text(f["Word"]), rest(f)))?.let { error(it) }
        return s.addCard(text(f["Word"]), text(f["Sentence"]), text(f[KnownWords.DEF_BI]), ctx?.groupValues?.get(1)?.unescape(),
            ctx?.groupValues?.get(2)?.unescape(), ctx?.let(::place), rest(f), tags).id.also { syncSoon(lang) }
    }

    override fun updateNote(pkg: String, nid: Long, tags: Set<String>, fields: List<String>?) {
        val c = stores().firstNotNullOfOrNull { (_, s) -> s.cards().firstOrNull { it.note == nid } } ?: return
        update(nid, fields?.let { names(c).zip(it).toMap() } ?: note(c).fields, tags.joinToString(" "))
    }

    /** A card's fields replaced by name (the others kept; [tags] null = kept); false when no card has that note id. */
    fun update(nid: Long, fields: Map<String, String>, tags: String?): Boolean {
        for ((_, s) in stores()) {
            val c = s.cards().firstOrNull { it.note == nid } ?: continue
            val f = note(c).fields + fields
            s.updateCard(c.id, text(f["Word"]), text(f["Sentence"]), text(f[KnownWords.DEF_BI]), rest(f), tags ?: c.tags)
            syncSoon(Lang.JAPANESE)
            return true
        }
        return false
    }

    override fun flag(pkg: String, nid: Long, ord: Int, flag: Int) = Unit

    /** A card as kuma3 would give its note: Word, Sentence, the bilingual definition, then the other kept fields. */
    private fun note(c: Srs.Card) = AnkiCards.Note(c.note, names(c).zip(values(c)).toMap(), c.tags.split(' ').filter { it.isNotEmpty() }.toSet())

    private fun names(c: Srs.Card) = listOf("Word", "Sentence", KnownWords.DEF_BI) + JSONObject(c.fields).keys().asSequence().toList()
    private fun values(c: Srs.Card) = JSONObject(c.fields).let { o -> listOf(c.word, c.sentence, c.meaning) + o.keys().asSequence().map { o.getString(it) }.toList() }

    /**
     * The fields that aren't Word, Sentence or the bilingual definition, without media but the line's own ([MEDIA_FIELDS]:
     * its audio and picture, [CardMedia]); empty ones left out.
     */
    private fun rest(f: Map<String, String>) = JSONObject().apply {
        for ((k, v) in f) if (k !in setOf("Word", "Sentence", KnownWords.DEF_BI))
            (if (k in MEDIA_FIELDS) MEDIA.findAll(v).joinToString("") { it.value } else text(v)).takeIf { it.isNotEmpty() }?.let { put(k, it) }
    }.toString()

    companion object {
        /** The `pkg` of kumapie's own store. */
        const val PKG = "kumapie"
        /** The one person of a device without a PC (no profiles there). */
        const val LOCAL = "me"
        private val MEDIA = Regex("""<img[^>]*>|\[(?:sound|audio):[^\]]*\]""", RegexOption.IGNORE_CASE)
        /** The fields that keep their media: the line's audio and picture ([CardMedia]); word and definition audio stay out. */
        val MEDIA_FIELDS = setOf("Sentence Audio", "Video", "Image")
        /** "Mined in kumapie: <show> · <episode>, scene N." as Miner writes it (and tools\srs\import_kuma3.py reads it). */
        private val CONTEXT = Regex("""(?:Mined|Rated) in kumapie: (.*?) · (.*), (?:scene (\d+)|at (\d+):(\d\d))\.""")

        /** The place in the episode a Context gives: ", at 13:07." as ms; ", scene 12." (until 2026-11-17) as it was. */
        fun placeOf(context: String): Int? = CONTEXT.find(context)?.let(::place)

        internal fun place(ctx: MatchResult): Int? = ctx.groupValues[3].toIntOrNull()
            ?: ctx.groupValues[4].toIntOrNull()?.let { m -> (m * 60 + ctx.groupValues[5].toInt()) * 1000 }

        private fun text(v: String?) = MEDIA.replace(v.orEmpty(), "").trim()
        private fun String.unescape() = replace("&quot;", "\"").replace("&#39;", "'").replace("&lt;", "<").replace("&gt;", ">").replace("&amp;", "&")

        /** Pedro's note types' fields (Miner checks them); German / English got an Image too (own cards: a picture, no clip). */
        /** The note type and deck ids kuma3-style callers got when German was first and Japanese second: kept. */
        private const val JAPANESE_ID = 1L
        private fun fields() =
            listOf("Sentence", "Sentence Audio", "Word", "Word Audio", KnownWords.DEF_BI, KnownWords.DEF_MONO, "Definition Audio", "am-study-morphs", "Image", "Notes", "Context")
    }
}
