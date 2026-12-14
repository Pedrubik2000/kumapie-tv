package io.github.pedrubik2000.kumapie.lang

class CardIndex(private val lang: String = "", private val removedFile: java.io.File? = null) {
    @Volatile private var removed: Map<String, String> = removedFile?.takeIf { it.exists() }?.readLines().orEmpty()
        .filter { '\t' in it }.associate { it.substringBeforeLast('\t') to it.substringAfterLast('\t') }

    @Synchronized fun remember(states: Map<String, String>) {
        removed = removed + states
        removedFile?.writeText(removed.entries.joinToString("\n") { "${it.key}\t${it.value}" })
    }

    @Volatile private var byForm: Map<String, List<AnkiCards.Card>> = emptyMap()
    @Volatile private var manualForms: Set<String> = emptySet()
    @Volatile private var manualNotes: Set<Long> = emptySet()
    @Volatile var due: Map<Long, String>? = null
        private set

    fun build(notes: List<AnkiCards.Note>, cards: List<AnkiCards.Card>, due: Map<Long, String>?,
              keys: (AnkiCards.Note) -> List<String> = ::spacedKeys) {
        val keysOf = notes.associate { it.id to keys(it) }.filterValues { it.isNotEmpty() }
        byForm = cards.filter { it.noteId in keysOf }.flatMap { c -> keysOf[c.noteId]!!.map { it to c } }
            .groupBy({ it.first }, { it.second })
        val manual = notes.filter { it.id in keysOf && it.hasTag(KnownWords.KNOWN_MANUALLY) }
        manualNotes = manual.map { it.id }.toSet()
        manualForms = manual.flatMap { keysOf.getValue(it.id) }.toSet()
        version++
        this.due = due ?: this.due
    }

    @Volatile var version = 0
        private set

    @Volatile var changes = 0
        private set

    fun manualNotes(): Set<Long> = manualNotes

    fun add(notes: List<AnkiCards.Note>, cards: List<AnkiCards.Card>, keys: (AnkiCards.Note) -> List<String> = ::spacedKeys) {
        val keysOf = notes.associate { it.id to keys(it) }
        version++
        changes++
        val ids = cards.map { it.id }.toSet()
        val more = cards.flatMap { c -> keysOf[c.noteId].orEmpty().map { it to c } }.groupBy({ it.first }, { it.second })
        byForm = byForm + more.mapValues { (k, cs) -> byForm[k].orEmpty().filter { it.id !in ids } + cs }
    }

    fun update(fresh: List<AnkiCards.Card>, due: Map<Long, String>?) {
        changes++
        version++
        val byId = fresh.associateBy { it.id }
        byForm = byForm.mapValues { (_, cs) -> cs.map { byId[it.id] ?: it } }
        this.due = due ?: this.due
    }

    fun state(form: String, nowSecs: Long = System.currentTimeMillis() / 1000): String? {
        val due = due ?: return null
        val there = WordSync.state(lang, form.lowercase())
        val own = byForm[form.lowercase()] ?: return there ?: "u"
        return WordSync.max(there, when {
            own.any { due[it.id] == "review" || due[it.id] == "learn" && (it.due < 1_000_000_000 || it.due <= nowSecs) } -> "d"
            own.all { it.type == 0 } -> if (form.lowercase() in manualForms) "k" else "b"
            else -> "k"
        })
    }

    fun removedKnown(form: String) = removed[form.lowercase()] == "k"

    fun colour(form: String): String? = state(form).let { s -> if (s == null || s == "u") removed[form.lowercase()] ?: s else s }

    fun rateable(form: String): String? = form.lowercase().let { f -> if (f !in byForm && WordSync.words[lang]?.get(f)?.shared == true) null else state(form) }

    fun forms(): Set<String> = byForm.keys

    fun byCard(word: String, marked: Set<String>, extra: (String) -> Boolean, status: (String) -> String?): String? =
        if (word in marked) "k" else when (colour(word)) {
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

    fun snapshot(): Pair<Map<Long, List<String>>, List<AnkiCards.Card>> {
        val forms = HashMap<Long, MutableSet<String>>()
        val cards = LinkedHashMap<Long, AnkiCards.Card>()
        for ((form, cs) in byForm) for (c in cs) { forms.getOrPut(c.noteId) { LinkedHashSet() } += form; cards[c.id] = c }
        return forms.mapValues { it.value.toList() } to cards.values.toList()
    }

    fun cards(form: String): List<AnkiCards.Card> = byForm[form.lowercase()].orEmpty()

    fun toAnswer(form: String): List<AnkiCards.Card> {
        val own = cards(form)
        return own.filter { due?.containsKey(it.id) == true }.ifEmpty { own.take(1) }
    }

    companion object {
        fun form(field: String): String = plain(field).substringBefore('[').trim().lowercase()

        fun spacedKeys(note: AnkiCards.Note): List<String> = listOfNotNull(note.fields["Word"]?.let(::form)?.takeIf { it.isNotEmpty() })

        fun japaneseKeys(note: AnkiCards.Note): List<String> {
            val field = note.fields["Word"]?.let { moved(it) ?: it } ?: return emptyList()
            val s = plain(field).replace(PITCH, "").replace(MARKS, "")
            val spelling = s.replace(RUBY, "$1").replace(SPACE, "")
            if (spelling.isEmpty()) return emptyList()
            val reading = note.fields["Reading"]?.let(::plain)?.trim()?.takeIf { it.isNotEmpty() }
                ?: s.replace(RUBY, "$2").replace(SPACE, "")
            return listOf(japaneseKey(spelling, reading), spelling)
        }

        fun moved(word: String): String? = MOVED.entries.firstOrNull { word.startsWith(it.key) }?.let { it.value + word.substring(it.key.length) }
        val MOVED = mapOf("私[わたくし]" to "私[わたし]")
        private val PITCH = Regex(""":[0-9A-Za-z\-]*""")
        private val MARKS = Regex("""[/*\\-]""")
        private val RUBY = Regex("""([^\s\[\]]+)\[([^\]]*)]""")
        private val SPACE = Regex("""\s""")
        private val TAG = Regex("<[^>]*>")
        private val ENTITY = Regex("&#(\\d+);")

        fun japaneseKey(written: String, reading: String): String = JapaneseLookup.japaneseKey(written, reading)

        private fun plain(field: String): String = field.replace(TAG, "")
            .replace(ENTITY) { it.groupValues[1].toInt().toChar().toString() }
            .replace("&nbsp;", " ").replace("&quot;", "\"").replace("&lt;", "<").replace("&gt;", ">").replace("&amp;", "&")
    }
}
