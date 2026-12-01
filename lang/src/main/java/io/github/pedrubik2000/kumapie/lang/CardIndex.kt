package io.github.pedrubik2000.kumapie.lang

/**
 * Each word form -> its own word cards in kuma3 (kumapie_anki_review_plan.md): notes with a Word field (Core 1000,
 * mined words), matched by the exact form ("gehst" is not gehen's card), and which of them kuma3 shows today.
 */
class CardIndex(private val lang: String = "") {
    @Volatile private var byForm: Map<String, List<AnkiCards.Card>> = emptyMap()
    @Volatile private var manualForms: Set<String> = emptySet()
    @Volatile private var manualNotes: Set<Long> = emptySet()
    /** Card id -> "new" | "learn" | "review": kuma3's queue today; null = not known (an Anki without `kuma3/due`). */
    @Volatile var due: Map<Long, String>? = null
        private set

    /** From the notes and cards [KnownWords] read: the word notes' cards under each of their [keys] ([Language.cardKeys]). */
    fun build(notes: List<AnkiCards.Note>, cards: List<AnkiCards.Card>, due: Map<Long, String>?,
              keys: (AnkiCards.Note) -> List<String> = ::spacedKeys) {
        val keysOf = notes.associate { it.id to keys(it) }.filterValues { it.isNotEmpty() }
        byForm = cards.filter { it.noteId in keysOf }.flatMap { c -> keysOf[c.noteId]!!.map { it to c } }
            .groupBy({ it.first }, { it.second })
        val manual = notes.filter { it.id in keysOf && it.hasTag(KnownWords.KNOWN_MANUALLY) }
        manualNotes = manual.map { it.id }.toSet()
        manualForms = manual.flatMap { keysOf.getValue(it.id) }.toSet()
        this.due = due ?: this.due
    }

    @Volatile var changes = 0
        private set

    fun manualNotes(): Set<Long> = manualNotes

    /** A note just mined joins the index (not due: a new card isn't), without the whole read [build] needs. */
    fun add(notes: List<AnkiCards.Note>, cards: List<AnkiCards.Card>, keys: (AnkiCards.Note) -> List<String> = ::spacedKeys) {
        val keysOf = notes.associate { it.id to keys(it) }
        changes++
        val ids = cards.map { it.id }.toSet()
        val more = cards.flatMap { c -> keysOf[c.noteId].orEmpty().map { it to c } }.groupBy({ it.first }, { it.second })
        byForm = byForm + more.mapValues { (k, cs) -> byForm[k].orEmpty().filter { it.id !in ids } + cs }
    }

    /** Cards read again (after a rating or Undo; none: only the queue) and kuma3's queue now. */
    fun update(fresh: List<AnkiCards.Card>, due: Map<Long, String>?) {
        changes++
        val byId = fresh.associateBy { it.id }
        byForm = byForm.mapValues { (_, cs) -> cs.map { byId[it.id] ?: it } }
        // A read that failed (null) keeps the last queue: null here drew every mined and due word red (2026-10-25).
        this.due = due ?: this.due
    }

    /**
     * [io.github.pedrubik2000.kumapie.data.Word.card] of a form: "d" an own card is due today (review or learning),
     * "b" mined and never reviewed (blue, user 2026-10-11), "k" studied and not due (learning ones too, user
     * 2026-10-21; a learning step not yet reached too, 2026-11-08), "u" no card of its own; null when kuma3's queue isn't known.
     */
    fun state(form: String, nowSecs: Long = System.currentTimeMillis() / 1000): String? {
        val due = due ?: return null
        val there = WordSync.state(lang, form.lowercase())
        val own = byForm[form.lowercase()] ?: return there ?: "u"
        return WordSync.max(there, when {
            // A learning step later today (due in epoch seconds, not a day number) isn't green yet: Again kept it green (user, 2026-11-08).
            own.any { due[it.id] == "review" || due[it.id] == "learn" && (it.due < 1_000_000_000 || it.due <= nowSecs) } -> "d"
            own.all { it.type == 0 } -> if (form.lowercase() in manualForms) "k" else "b"
            else -> "k"
        })
    }

    fun rateable(form: String): String? = form.lowercase().let { f -> if (f !in byForm && WordSync.words[lang]?.get(f)?.shared == true) null else state(form) }

    /** Every form with a card of its own. */
    fun forms(): Set<String> = byForm.keys

    fun byCard(word: String, marked: Set<String>, extra: (String) -> Boolean, status: (String) -> String?): String? =
        if (word in marked) "k" else when (state(word)) {
            null -> status(word)
            "k", "d" -> "k"
            "u" -> if (extra(word)) "k" else null
            else -> null
        }

    fun known(words: Collection<String>, marked: Set<String>, extra: (String) -> Boolean, status: (String) -> String?): List<String> {
        val keys = HashSet(words)
        keys += byForm.keys
        keys += WordSync.words[lang]?.keys.orEmpty()
        keys += marked
        return keys.filter { '\t' !in it && byCard(it, marked, extra, status) == "k" }.sorted()
    }

    /** What [build] needs to make this index again (KnownWords' saved copy): each note's forms and the cards. */
    fun snapshot(): Pair<Map<Long, List<String>>, List<AnkiCards.Card>> {
        val forms = HashMap<Long, MutableSet<String>>()
        val cards = LinkedHashMap<Long, AnkiCards.Card>()
        for ((form, cs) in byForm) for (c in cs) { forms.getOrPut(c.noteId) { LinkedHashSet() } += form; cards[c.id] = c }
        return forms.mapValues { it.value.toList() } to cards.values.toList()
    }

    /** The form's own cards. */
    fun cards(form: String): List<AnkiCards.Card> = byForm[form.lowercase()].orEmpty()

    /** What one rating answers: every card of the form kuma3 shows today, else its first card (an early review). */
    fun toAnswer(form: String): List<AnkiCards.Card> {
        val own = cards(form)
        return own.filter { due?.containsKey(it.id) == true }.ifEmpty { own.take(1) }
    }

    companion object {
        /**
         * A Word field as its form: no HTML tags or entities (mined words are escaped: "Wenn&#39;s"), nothing from "[" on
         * ("ist[→ sein]", "haben[hat, hatte, …]"), lowercase.
         */
        fun form(field: String): String = plain(field).substringBefore('[').trim().lowercase()

        /** German, English: the Word field's form. */
        fun spacedKeys(note: AnkiCards.Note): List<String> = listOfNotNull(note.fields["Word"]?.let(::form)?.takeIf { it.isNotEmpty() })

        /**
         * Japanese: "spelling\treading" (上手/じょうず is not 上手/うわて), then the spelling alone (the subtitle colours:
         * episodes keep no readings). Word fields as Kaishi and kumapie write them (`日本[にほん] 語[ご]:0-`, `人[*ひと]:2-`,
         * `拾[ひろ]\う:0`, `気[き]:0 に / 入[い]る:0`, `みんな:3-`), or JPDB's Word + Reading fields.
         */
        fun japaneseKeys(note: AnkiCards.Note): List<String> {
            val field = note.fields["Word"]?.let { moved(it) ?: it } ?: return emptyList()
            // Anki furigana: "base[reading]", the base being the text since the last space.
            val s = plain(field).replace(PITCH, "").replace(MARKS, "")
            val spelling = s.replace(RUBY, "$1").replace(SPACE, "")
            if (spelling.isEmpty()) return emptyList()
            val reading = note.fields["Reading"]?.let(::plain)?.trim()?.takeIf { it.isNotEmpty() }
                ?: s.replace(RUBY, "$2").replace(SPACE, "")
            return listOf(japaneseKey(spelling, reading), spelling)
        }

        /**
         * Core plan 5b: a Word field mined while 私 read わたくし (Sudachi's reading, the rows' since step 5) as it is now,
         * "私[わたくし]:0-" -> "私[わたし]:0-" (same pitch); null when it didn't move. Its key moves with it here (kuma3's cards,
         * which kumapie doesn't edit) and [Srs.moveWords] rewrites its own cards once when a Japanese store opens (an edit
         * the PC and the other devices take on sync: newest wins), so no rating is lost: they stay the same card ids.
         */
        fun moved(word: String): String? = MOVED.entries.firstOrNull { word.startsWith(it.key) }?.let { it.value + word.substring(it.key.length) }
        val MOVED = mapOf("私[わたくし]" to "私[わたし]")
        private val PITCH = Regex(""":[0-9A-Za-z\-]*""")
        private val MARKS = Regex("""[/*\\-]""")
        private val RUBY = Regex("""([^\s\[\]]+)\[([^\]]*)]""")
        private val SPACE = Regex("""\s""")
        private val TAG = Regex("<[^>]*>")
        private val ENTITY = Regex("&#(\\d+);")

        /** A Japanese word's key: as written, tab, its reading in hiragana (kana-only words: the word itself). */
        fun japaneseKey(written: String, reading: String): String =
            written + "\t" + JapaneseLookup.hiragana(JapaneseLookup.cleanReading(reading).ifBlank { written })

        /** A field without HTML tags or entities. */
        private fun plain(field: String): String = field.replace(TAG, "")
            .replace(ENTITY) { it.groupValues[1].toInt().toChar().toString() }
            .replace("&nbsp;", " ").replace("&quot;", "\"").replace("&lt;", "<").replace("&gt;", ">").replace("&amp;", "&")
    }
}
