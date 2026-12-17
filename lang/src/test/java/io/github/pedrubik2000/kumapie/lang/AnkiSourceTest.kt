package io.github.pedrubik2000.kumapie.lang

import io.github.pedrubik2000.kumapie.data.AnkiSource
import io.github.pedrubik2000.kumapie.data.Lang
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Test

class AnkiSourceTest {
    private val kuma3 = "io.github.pedrubik2000.kuma3"
    private val droid = "com.ichi2.anki"

    @Test fun ankiDroidIsUsedFirstThenKuma3() {
        assertEquals(droid, AnkiSource.appFor(AnkiSource.DEVICE, listOf(kuma3, droid)))
        assertEquals(kuma3, AnkiSource.appFor(AnkiSource.DEVICE, listOf(kuma3)))
        assertNull(AnkiSource.appFor(AnkiSource.DEVICE, emptyList()))
        assertNull(AnkiSource.appFor(AnkiSource.NONE, listOf(kuma3, droid)))
    }

    @Test fun oldChoicesBecomeTheOneDeviceChoice() {
        listOf("any", "kuma3", "ankidroid", "device").forEach { assertEquals(AnkiSource.DEVICE, AnkiSource.stored(it)) }
        assertEquals(AnkiSource.NONE, AnkiSource.stored(null))
        assertEquals(AnkiSource.NONE, AnkiSource.stored("none"))
    }

    @Test fun theTvCountsEveryDevicesAnkiList() {
        val carded = org.json.JSONObject("{\"PC\":{\"made\":1,\"keys\":[],\"anki\":[\"猫\",\"犬\"]},\"tab\":{\"made\":2,\"keys\":[\"x\"]},\"PC2\":{\"anki\":[\"犬\",\"鳥\"]}}")
        assertEquals(setOf("猫", "犬", "鳥"), WordSync.anki(carded))
        assertEquals(emptySet<String>(), WordSync.anki(null))
        assertEquals("a device leaves out its own list", setOf("犬", "鳥"), WordSync.anki(carded, except = "PC"))
    }

    @Test fun defaultsAreTodaysBehaviour() {
        assertEquals("none", AnkiSource.NONE)
        assertEquals(listOf("Japanese Mined"), AnkiSource.decks(null, Lang.JAPANESE))
        assertEquals(listOf("Japanese Mined"), AnkiSource.decks("", Lang.JAPANESE))
        assertEquals("\"deck:Japanese Mined\"", AnkiSource.search(AnkiSource.decks(null, Lang.JAPANESE)))
        assertEquals("Word", AnkiSource.DEFAULT_WORD)
        assertEquals("Reading", AnkiSource.DEFAULT_READING)
    }

    @Test fun severalDecksAreOneSearch() {
        val decks = AnkiSource.decks(AnkiSource.encode(listOf("A b", "C")), Lang.JAPANESE)
        assertEquals(listOf("A b", "C"), decks)
        assertEquals("(\"deck:A b\" or \"deck:C\")", AnkiSource.search(decks))
    }

    private fun note(vararg f: Pair<String, String>) = AnkiCards.Note(1, mapOf(*f), emptySet())

    @Test fun defaultFieldsLeaveTheNoteAlone() {
        val n = note("Word" to "日本[にほん]語", "Reading" to "にほんご")
        assertSame(n, AnkiKnown.remap(n, "Word", "Reading"))
    }

    @Test fun chosenFieldsFeedTheCardKeys() {
        val n = note("Expression" to "上手", "Kana" to "じょうず", "Word" to "ignored")
        assertEquals(listOf("上手\tじょうず", "上手"), CardIndex.japaneseKeys(AnkiKnown.remap(n, "Expression", "Kana")))
        assertEquals(listOf("上手"), CardIndex.spacedKeys(AnkiKnown.remap(n, "Expression", "Kana")))
    }

    @Test fun theReadAsksForKnownNotesOnly() {
        assertEquals("\"deck:Japanese Mined\" (prop:ivl>=21 or \"tag:_card-status::i+0-manually\")", AnkiSource.knownSearch(AnkiSource.decks(null, Lang.JAPANESE), 21))
        assertEquals("(\"deck:A\" or \"deck:B\") (prop:ivl>=7 or \"tag:_card-status::i+0-manually\")", AnkiSource.knownSearch(listOf("A", "B"), 7))
    }

    @Test fun fieldNamesComeAsJsonOrSeparated() {
        assertEquals(listOf("Word", "Reading"), AnkiLookups.fieldNames("[\"Word\",\"Reading\"]"))
        assertEquals(listOf("Word", "Reading"), AnkiLookups.fieldNames("Word\u001fReading"))
        assertEquals(emptyList<String>(), AnkiLookups.fieldNames(""))
    }
}
