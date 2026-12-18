package io.github.pedrubik2000.kumapie.desktop

import java.io.File
import kotlin.test.Test
import kotlin.test.assertEquals

class CardsToTest {
    @Test
    fun mediaBecomesAnkiSoundAndIsStoredOnce() {
        val dir = kotlin.io.path.createTempDirectory().toFile()
        File(dir, "a.ogg").writeText("x")
        File(dir, "p.jpg").writeText("y")
        val stored = mutableListOf<String>()
        assertEquals("[sound:a.ogg]", CardsTo.anki("[audio:a.ogg]", dir) { stored += it.name })
        assertEquals("<img src=\"p.jpg\">", CardsTo.anki("<img src=\"p.jpg\">", dir) { stored += it.name })
        assertEquals("plain", CardsTo.anki("plain", dir) { stored += it.name })
        assertEquals("[sound:gone.ogg]", CardsTo.anki("[audio:gone.ogg]", dir) { stored += it.name })
        assertEquals(listOf("a.ogg", "p.jpg"), stored)
        dir.deleteRecursively()
    }

    @Test
    fun aMinedCardBecomesAnkiFields() {
        val w = kumahub.srs.CardWire.Wire("k", "清算[せいさん]", "ようせいさん", "settlement", """{"Reading":"せいさん","Image":"<img src=\"p.jpg\">"}""", "kumahon", null, null, null, 1, 1)
        assertEquals(mapOf("Word" to "清算[せいさん]", "Sentence" to "ようせいさん", io.github.pedrubik2000.kumapie.lang.MinedCard.DEF_BI to "settlement", "Reading" to "せいさん", "Image" to "<img src=\"p.jpg\">"), CardsTo.fields(w))
        assertEquals(setOf("Word", "Sentence", io.github.pedrubik2000.kumapie.lang.MinedCard.DEF_BI), CardsTo.fields(w.copy(fields = "")).keys)
    }

    @Test
    fun theDuplicateCheckSearchesTheWordFieldLiterally() {
        val q = CardsTo.wordQuery("a\"b*c_d\\e")
        kotlin.test.assertTrue(q.endsWith(" \"Word:a\\\"b\\*c\\_d\\\\e\""), q)
        kotlin.test.assertTrue(q.startsWith("\"deck:${CardsTo.deck}\" \"note:${CardsTo.model}\""), q)
    }

    @Test
    fun ownCardsFollowTheDeckChosenInHachidori() {
        val fixed = io.github.pedrubik2000.kumapie.data.Lang.JAPANESE.deck
        try {
            assertEquals(fixed, CardsTo.deck)
            CardsTo.chosenDeck = { "Kiku" }
            assertEquals("Kiku", CardsTo.deck)
            kotlin.test.assertTrue(CardsTo.wordQuery("猫").startsWith("\"deck:Kiku\" "))
            CardsTo.chosenDeck = { "" }
            assertEquals(fixed, CardsTo.deck)
        } finally { CardsTo.chosenDeck = { null } }
    }
}
