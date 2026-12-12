package io.github.pedrubik2000.kumapie.lang

import kumahub.srs.JdbcSqlDb
import kumahub.srs.Srs
import kumahub.srs.queue
import org.junit.Assert.assertEquals
import org.junit.Test
import java.io.File
import java.nio.file.Files

class CardRanksTest {
    private fun term(word: String, reading: String, vararg f: Pair<String, String>) = YomitanDictionaries.Term(word, reading, emptyList(), f.toList(), emptyList())

    @Test fun fillRanksEveryCardLocallyWithoutTouchingTheCards() {
        val srs = Srs(JdbcSqlDb(File(Files.createTempDirectory("ranks").toFile(), "ja.db")), "t")
        val rare = srs.addCard("猫[ねこ]", "猫", "cat", null, null, null, now = 1_000)
        val common = srs.addCard("犬[いぬ]", "犬", "dog", null, null, null, now = 2_000)
        val terms = mapOf("猫" to listOf(term("猫", "ねこ", "A" to "900", "B" to "100")), "犬" to listOf(term("犬", "いぬ", "A" to "50", "B" to "3000")))
        var order = CardFrequency.FOLLOW
        val ranks = CardRanks(srs, { order }, { true }) { terms[it].orEmpty() }
        val before = srs.cards().map { it.id to it.modified }
        val outbox = srs.db.query("SELECT COUNT(*) FROM outbox") { it.int(0) }.first()
        assertEquals(2, ranks.fill())
        assertEquals(0, ranks.fill())
        assertEquals(before, srs.cards().map { it.id to it.modified })
        assertEquals(outbox, srs.db.query("SELECT COUNT(*) FROM outbox") { it.int(0) }.first())
        assertEquals(listOf(common.id, rare.id), srs.queue(10_000).map { it.id })
        order = "dict:B"
        assertEquals(2, ranks.fill())
        assertEquals(listOf(rare.id, common.id), srs.queue(10_000).map { it.id })
    }

    @Test fun aFailedSettingsReadKeepsTheRanksOfFollowHachidori() {
        val srs = Srs(JdbcSqlDb(File(Files.createTempDirectory("ranks").toFile(), "ja.db")), "t")
        srs.addCard("猫[ねこ]", "猫", "cat", null, null, null, now = 1_000)
        srs.addCard("犬[いぬ]", "犬", "dog", null, null, null, now = 2_000)
        val terms = mapOf("猫" to listOf(term("猫", "ねこ", "A" to "900", "B" to "100")), "犬" to listOf(term("犬", "いぬ", "A" to "50", "B" to "3000")))
        var broken = false
        val file = org.json.JSONObject().put(HdSync.SORT, org.json.JSONObject().put("v", "B").put("t", 1L).put("by", "x"))
        try {
            HdSync.store = { if (broken) throw java.io.IOException("store busy") else file }
            val ranks = CardRanks(srs, { CardFrequency.FOLLOW }, { true }) { terms[it].orEmpty() }
            assertEquals(2, ranks.fill())
            val stamp = srs.meta(CardRanks.ORDER)
            broken = true
            HdSync.store = HdSync.store
            assertEquals(true, HdSync.sortSetting().isFailure)
            assertEquals(0, ranks.fill())
            assertEquals(stamp, srs.meta(CardRanks.ORDER))
            assertEquals(2, srs.db.query("SELECT COUNT(*) FROM card_rank") { it.int(0) }.first())
            broken = false
            assertEquals(0, ranks.fill())
            assertEquals(stamp, srs.meta(CardRanks.ORDER))
        } finally { HdSync.store = null }
    }
}
