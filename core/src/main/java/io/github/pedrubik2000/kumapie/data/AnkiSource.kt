package io.github.pedrubik2000.kumapie.data

object AnkiSource {
    const val NONE = "none"
    const val DEVICE = "device"
    const val DEFAULT_WORD = "Word"
    const val DEFAULT_READING = "Reading"
    val CHOICES = listOf(NONE, DEVICE)
    val DAY_CHOICES = kumahub.srs.AnkiKnown.DAY_CHOICES

    private const val SEP = "\u001f"
    private val APPS = listOf("com.ichi2.anki", "io.github.pedrubik2000.kuma3", "com.ichi2.anki.debug")

    fun appFor(choice: String, installed: Collection<String>): String? = if (choice == DEVICE) APPS.firstOrNull { it in installed } else null

    fun stored(value: String?): String = if (value == null || value == NONE) NONE else DEVICE

    fun decks(stored: String?, lang: Lang): List<String> = stored.orEmpty().split(SEP).filter { it.isNotBlank() }.ifEmpty { listOf(lang.deck) }

    fun encode(decks: List<String>): String = decks.joinToString(SEP)

    fun search(decks: List<String>): String {
        val terms = decks.map { "\"deck:${it.replace("\"", "")}\"" }
        return if (terms.size == 1) terms.first() else terms.joinToString(" or ", "(", ")")
    }

    fun knownSearch(decks: List<String>, days: Int): String = search(decks) + " " + kumahub.words.AnkiKnown.clause(days)
}
