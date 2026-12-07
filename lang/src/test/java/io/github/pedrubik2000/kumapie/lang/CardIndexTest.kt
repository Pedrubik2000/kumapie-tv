package io.github.pedrubik2000.kumapie.lang

import org.junit.Assert.assertEquals
import org.junit.Test

class CardIndexTest {
    private fun note(id: Long, word: String) = AnkiCards.Note(id, mapOf("Word" to word, "Sentence" to ""), emptySet())
    private fun card(id: Long, nid: Long, type: Int, ord: Int = 0) = AnkiCards.Card(id, nid, type != 0, null, 0, ord = ord, type = type)

    @Test fun states() {
        assertEquals("ist", CardIndex.form("<b>ist</b>[→ sein]"))
        assertEquals("rufe an", CardIndex.form("rufe an"))
        assertEquals("wenn's", CardIndex.form("Wenn&#39;s[→ wenn]"))
        val index = CardIndex()
        index.build(
            listOf(note(1, "gehen[geht, ging, ist gegangen]"), note(2, "Tante"), note(3, "schlägt[→ schlagen]"), note(4, ""), note(5, "Hausnummer")),
            listOf(card(10, 1, 2), card(20, 2, 2), card(21, 2, 2, ord = 1), card(30, 3, 1), card(40, 4, 2), card(50, 5, 0)),
            due = mapOf(20L to "review", 30L to "learn", 50L to "new"),
        )
        assertEquals("k", index.state("gehen"))
        assertEquals("u", index.state("gehst"))
        assertEquals("d", index.state("Tante"))
        assertEquals("d", index.state("schlägt"))
        assertEquals("b", index.state("Hausnummer"))
        assertEquals(listOf(20L), index.toAnswer("tante").map { it.id })
        assertEquals(listOf(10L), index.toAnswer("gehen").map { it.id })
        index.update(emptyList(), mapOf(20L to "review"))
        assertEquals("k", index.state("schlägt"))
        index.update(emptyList(), null)
        assertEquals("b", index.state("Hausnummer"))
        assertEquals(null, CardIndex().state("gehen"))

        val again = CardIndex()
        again.build(listOf(note(1, "Tante")), listOf(AnkiCards.Card(10, 1, true, null, 1_800_000_600, type = 3)), mapOf(10L to "learn"))
        assertEquals("k", again.state("Tante", nowSecs = 1_800_000_000))
        assertEquals("d", again.state("Tante", nowSecs = 1_800_000_600))
    }

    @Test fun snapshotRebuildsTheSameIndex() {
        val index = CardIndex()
        index.build(listOf(note(1, "Tante"), note(2, "gehen"), note(3, "Hausnummer")),
            listOf(card(10, 1, 2), card(20, 2, 2), card(30, 3, 0)), due = mapOf(10L to "review", 30L to "new"))
        index.update(listOf(card(10, 1, 2)), mapOf(30L to "new"))
        val (keys, cards) = index.snapshot()
        val again = CardIndex()
        again.build(keys.keys.map { AnkiCards.Note(it, emptyMap(), emptySet()) }, cards, index.due) { keys[it.id].orEmpty() }
        for (form in listOf("tante", "gehen", "hausnummer", "nothing")) assertEquals(form, index.state(form), again.state(form))
        assertEquals("k", again.state("Tante"))
    }

    @Test fun minedNoteJoins() {
        val index = CardIndex()
        index.build(listOf(note(1, "Tante")), listOf(card(10, 1, 2)), emptyMap())
        assertEquals(emptyList<AnkiCards.Card>(), index.toAnswer("onkel"))
        index.add(listOf(note(2, "Onkel")), listOf(card(20, 2, 0)))
        assertEquals(listOf(20L), index.toAnswer("onkel").map { it.id })
        assertEquals("b", index.state("onkel"))
        assertEquals(listOf(10L), index.toAnswer("tante").map { it.id })
    }

    @Test fun japanese() {
        fun keys(word: String, reading: String? = null) = CardIndex.japaneseKeys(AnkiCards.Note(1,
            mapOf("Word" to word) + (reading?.let { mapOf("Reading" to it) } ?: emptyMap()), emptySet()))
        assertEquals(listOf("私\tわたし", "私"), keys("私[わたし]:0-"))
        assertEquals(listOf("日本語\tにほんご", "日本語"), keys("日本[にほん] 語[ご]:0-"))
        assertEquals(listOf("人\tひと", "人"), keys("人[*ひと]:2-"))
        assertEquals(listOf("告白\tこくはく", "告白"), keys("告[こ*く] 白[はく]:0-"))
        assertEquals(listOf("拾う\tひろう", "拾う"), keys("拾[ひろ]\\う:0"))
        assertEquals(listOf("新しい\tあたらしい", "新しい"), keys("新[あたら]し\\い:k4"))
        assertEquals(listOf("気に入る\tきにいる", "気に入る"), keys("気[き]:0 に / 入[い]る:0"))
        assertEquals(listOf("ほぼ\tほぼ", "ほぼ"), keys("ほぼ:1 / -"))
        assertEquals(listOf("届く\tとどく", "届く"), keys("届く[とどく]:0-"))
        assertEquals(listOf("気にしない\tきにしない", "気にしない"), keys("気にしない[きにしない]"))
        assertEquals(listOf("テレビ\tてれび", "テレビ"), keys("テレビ"))
        assertEquals(listOf("船\tふね", "船"), keys("船", "ふね"))
        assertEquals(emptyList<String>(), keys(""))
        assertEquals(listOf("紅娘\t紅娘", "紅娘"), keys("紅娘[ほんgにあんg]"))
        assertEquals("", JapaneseLookup.cleanReading("ほんgにあんgさま"))
        assertEquals("シーディー", JapaneseLookup.cleanReading("シーディー"))

        val index = CardIndex()
        index.build(listOf(AnkiCards.Note(1, mapOf("Word" to "上手[じょうず]"), emptySet()), AnkiCards.Note(2, mapOf("Word" to "上手[うわて]"), emptySet())),
            listOf(card(10, 1, 2), card(20, 2, 0)), due = mapOf(10L to "review"), keys = CardIndex::japaneseKeys)
        assertEquals("d", index.state("上手\tじょうず"))
        assertEquals("b", index.state("上手\tうわて"))
        assertEquals(listOf(20L), index.toAnswer("上手\tうわて").map { it.id })
        assertEquals("d", index.state("上手"))
        assertEquals("u", index.state(CardIndex.japaneseKey("上手い", "うまい")))
    }
}
