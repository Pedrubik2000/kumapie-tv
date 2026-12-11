package io.github.pedrubik2000.kumapie.lang

import io.github.pedrubik2000.kumapie.data.Cue
import io.github.pedrubik2000.kumapie.data.Line
import io.github.pedrubik2000.kumapie.data.Scene
import io.github.pedrubik2000.kumapie.data.Segment
import kumahub.srs.JdbcSqlDb
import kumahub.srs.Srs
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import java.nio.file.Files

class MinedCardTest {
    private fun scene(text: String, english: String, meanings: Map<String, String> = emptyMap()) =
        Scene("s", 3, 787.0, 790.0, true, null, false, listOf(Cue(787.0, 789.0, listOf(Segment(text, null)))),
            listOf(Line(787.0, 789.0, english)), meanings)

    private fun fields(scene: Scene, key: String?, expression: String, surface: String, reading: String?, pitch: Int?, mono: String?, formOf: String? = null) =
        MinedCard.sceneWord("Yani Neko", "Yani Neko 1", scene, 0, key, expression, surface, reading, pitch, "<ol><li>def</li></ol>", mono, formOf)

    @Test fun kanjiWordGetsItsReadingInBoldAndWord() = assertEquals(mapOf(
        MinedCard.SENSE to "to eat",
        "Word" to "食べる[たべる]:2-",
        MinedCard.DEF_BI to "<ol><li>def</li></ol>",
        "Sentence" to "パンを<b>食べる[たべる]</b>？",
        "Notes" to "Eat the bread?",
        "Context" to "Mined in kumapie: Yani Neko · Yani Neko 1, at 13:07.",
    ), fields(scene("パンを食べる？", "Eat the bread?", mapOf("食べる" to "食べる = to eat")), "食べる", "食べる", "食べる", "たべる", 2, null))

    @Test fun inflectedSurfaceIsBoldWithoutReadingOnItsOwnLine() = assertEquals(mapOf(
        "Word" to "食べる[たべる]",
        MinedCard.DEF_BI to "<ol><li>def</li></ol>",
        "Sentence" to "－パンを<b>食べた</b>",
        "Notes" to "It&#39;s &quot;good&quot; &amp; fine<br>form of 食う",
        "Context" to "Mined in kumapie: Yani Neko · Yani Neko 1, at 13:07.",
    ), fields(scene("－ええ\n－パンを食べた", "It's \"good\" & fine"), null, "食べる", "食べた", "たべる", null, null, "食う"))

    @Test fun kanaWordHasNoReadingAndKeepsMono() = assertEquals(mapOf(
        "Word" to "すごい",
        MinedCard.DEF_BI to "<ol><li>def</li></ol>",
        MinedCard.DEF_MONO to "great &lt;3",
        "Sentence" to "<b>すごい</b>&lt;3",
        "Notes" to "Wow",
        "Context" to "Mined in kumapie: Yani Neko · Yani Neko 1, at 13:07.",
    ), fields(scene("すごい<3", "Wow"), "すごい", "すごい", "すごい", "すごい", null, "great <3"))

    @Test fun ownCardsAddDueRateUndoCount() {
        val own = OwnCards(Srs(JdbcSqlDb(File(Files.createTempDirectory("own").toFile(), "ja.db")), "t"))
        val f = HashMap(fields(scene("パンを食べる？", "Eat", mapOf("食べる" to "食べる = to eat")), "食べる", "食べる", "食べる", "たべる", 2, null))
        f["Sentence Audio"] = "[audio:a.ogg]"
        val id = own.add(f, "yani_neko kumapie ja::word")
        val c = own.srs.card(id)!!
        assertEquals("食べる[たべる]:2-", c.word)
        assertEquals("パンを<b>食べる[たべる]</b>？", c.sentence)
        assertEquals("Yani Neko", c.show)
        assertEquals(787_000, c.scene)
        assertEquals(setOf(MinedCard.SENSE, "Notes", "Context", "Sentence Audio"), JSONObject(c.fields).keys().asSequence().toSet())
        assertEquals(id, own.existing(f))
        own.add(mapOf("Word" to "猫[ねこ]", "Sentence" to "猫", MinedCard.DEF_BI to "cat"), "")
        assertEquals(listOf(c.id), own.due().map { it.id }.take(1))
        assertEquals(2, own.counts().due)
        own.rate(id, 3)
        assertEquals(OwnCards.Counts(2, 1, 1), own.counts())
        assertTrue(own.undo())
        assertFalse(own.undo())
        assertEquals(2, own.counts().due)
    }
}
