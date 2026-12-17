package io.github.pedrubik2000.kumapie.lang

import kumahub.srs.CardWire
import kumahub.srs.JdbcSqlDb
import kumahub.srs.Srs
import kumahub.srs.putCard
import org.json.JSONArray
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import java.nio.file.Files

class CardApiTest {
    private val dir = Files.createTempDirectory("cardapi").toFile()
    private val media = File(dir, "media")
    private val own = OwnCards(Srs(JdbcSqlDb(File(dir, "ja.db")), "PC"))
    private val api = CardApi(own, { media })

    private fun wire(word: String, modified: Long = 1_000, fields: String = "{}") =
        CardWire.json(CardWire.of(Srs.Card(0, 0, 0, word, "s", "m", fields, "", null, null, null, 1_000, modified, null, null, null, null))!!)

    @Test fun tokenIsMadeOnceAndChecked() {
        val f = File(dir, "local-token")
        val t = LocalToken.read(f)
        assertEquals(64, t.length)
        assertEquals(t, LocalToken.read(f))
        assertTrue(LocalToken.ok(t, t))
        assertFalse(LocalToken.ok(t, null))
        assertFalse(LocalToken.ok(t, "0".repeat(64)))
    }

    @Test fun aReadableTokenIsKeptAndABadOneIsReplaced() {
        val f = File(dir, "local-token").apply { writeText("﻿ ${"ab".repeat(32)}\r\n") }
        assertEquals("ab".repeat(32), LocalToken.read(f))
        assertEquals("﻿ ${"ab".repeat(32)}\r\n", f.readText())
        f.writeText("short")
        val t = LocalToken.read(f)
        assertEquals(t, f.readText())
        assertEquals(64, t.length)
    }

    @Test fun onlyLocalAudioPictureOrVideoFilesAreCopied() {
        assertEquals("x.exe" to "refused: not audio, picture or video", api.copy(File(dir, "x.exe").apply { writeBytes(ByteArray(1)) }.path))
        assertEquals("a.png" to "refused: network path", api.copy("\\\\server\\share\\a.png"))
        assertEquals("a.png" to "refused: network path", api.copy("//server/share/a.png"))
        assertEquals("a.png" to "refused: not an absolute path", api.copy("a.png"))
        assertTrue(runCatching { api.media(JSONArray(List(51) { File(dir, "f$it.png").path })) }.exceptionOrNull() is IllegalArgumentException)
        assertFalse(File(media, "x.exe").exists())
    }

    @Test fun filesOutsideTheAllowedFoldersAreRefused() {
        val inside = Files.createTempDirectory("cardapi-in").toFile()
        val fenced = CardApi(own, { media }, roots = listOf(inside.path))
        assertEquals("b.png" to "refused: outside your user and temp folders", fenced.copy(File(dir, "b.png").apply { writeBytes(ByteArray(1)) }.path))
        assertEquals("c.png" to "added", fenced.copy(File(inside, "c.png").apply { writeBytes(ByteArray(1)) }.path))
    }

    @Test fun answerTwiceWithTheSameIdRatesOnce() {
        val w = api.put(wire("猫[ねこ]"))
        val c = api.find(w.key, w.word)!!
        val fresh = api.queue(1_700_000_000_000L).getJSONObject(0)
        assertTrue(fresh.isNull("stability") && fresh.isNull("difficulty") && fresh.isNull("lastReview"))
        api.rate(c, 3, 1_700_000_000_000_123L, 1_700_000_000_000L)
        val card = api.card(own.srs.card(c.id)!!)!!
        assertTrue(card.getDouble("stability") > 0 && card.getDouble("difficulty") > 0)
        assertEquals(1_700_000_000_000L, card.getLong("lastReview"))
        assertEquals(1_700_000_000_000L, api.state("猫", "ねこ").getLong("lastReview"))
        api.rate(c, 3, 1_700_000_000_000_123L, 1_700_000_000_000L)
        assertEquals(1, own.srs.db.query("SELECT COUNT(*) FROM revlog WHERE card = ?", arrayOf(c.id)) { it.int(0) }.first())
        own.srs.updateCard(c.id, c.word, c.sentence, c.meaning, c.fields, "suspended")
        assertTrue(runCatching { api.rate(own.srs.card(c.id)!!, 3, 1_700_000_000_000_456L) }.exceptionOrNull() is IllegalStateException)
    }

    @Test fun undoTakesBackTheDevicesLastAnswerOnce() {
        val a = own.srs.card(api.find(api.put(wire("猫[ねこ]")).key, "猫[ねこ]")!!.id)!!
        val b = own.srs.card(api.find(api.put(wire("犬[いぬ]")).key, "犬[いぬ]")!!.id)!!
        api.rate(a, 3, 1_700_000_000_000_001L, 1_700_000_000_000L, "tablet kumahon")
        api.rate(b, 4, 1_700_000_000_100_001L, 1_700_000_000_100L, "PC kumahon")
        assertEquals("猫[ねこ]", api.undo("tablet kumahon")!!.getString("word"))
        assertTrue(api.card(own.srs.card(a.id)!!)!!.isNull("lastReview"))
        assertEquals(null, api.undo("tablet kumahon"))
        own.srs.rate(b.id, 1, now = 1_700_000_000_200L)
        assertEquals("a newer answer from kumapie itself is not undone", null, api.undo("PC kumahon"))
        assertEquals(1_700_000_000_200L, api.card(own.srs.card(b.id)!!)!!.getLong("lastReview"))
    }

    @Test fun mediaIsServedByNameOnly() {
        media.mkdirs()
        File(media, "a.mp3").writeBytes(ByteArray(3))
        assertEquals(3L, api.mediaFile("a.mp3")!!.length())
        assertEquals(null, api.mediaFile("../ja.db"))
        assertEquals(null, api.mediaFile("b.mp3"))
    }

    @Test fun mediaIsCopiedCreateOnly() {
        val a = File(dir, "a.png").apply { writeBytes(ByteArray(10)) }
        assertEquals("a.png" to "added", api.copy(a.path))
        assertEquals("a.png" to "same", api.copy(a.path))
        val other = File(File(dir, "x").apply { mkdirs() }, "a.png").apply { writeBytes(ByteArray(20)) }
        assertEquals("a.png" to "kept", api.copy(other.path))
        assertEquals(10L, File(media, "a.png").length())
        assertEquals(".a.png" to "refused: name", api.copy(File(dir, ".a.png").apply { writeBytes(ByteArray(1)) }.path))
    }

    @Test fun importCanRunAgainWithoutDoubles() {
        val a = File(dir, "b.webp").apply { writeBytes(ByteArray(5)) }
        val card = wire("犬[いぬ]", fields = """{"Image":"<img src=\"b.webp\">"}""")
        val o = JSONObject().put("cards", JSONArray().put(card)).put("media", JSONArray().put(a.path))
            .put("reviews", JSONArray().put(JSONObject().put("id", 1_700_000_000_000_001L).put("key", card.getString("key")).put("time", 1_700_000_000_000L).put("ease", 3)))
        assertEquals(1, api.import(o).getInt("reviews"))
        val again = api.import(o)
        assertEquals("same", again.getJSONObject("media").getString("b.webp"))
        assertEquals(1, own.srs.cards().size)
        assertEquals(1, own.srs.db.query("SELECT COUNT(*) FROM revlog") { it.int(0) }.first())
        assertTrue(api.state("犬", "いぬ").getBoolean("exists"))
        assertTrue(api.addContext(card.getString("key"), null, JSONObject().put("time", 5).put("title", "Frieren").put("sentence", "犬だ")))
        assertFalse(api.addContext(card.getString("key"), null, JSONObject().put("time", 5).put("title", "Frieren").put("sentence", "犬だ")))
    }

    @Test fun deleteGoesThroughTheRuleAndTheTagReachesAPeer() {
        val card = wire("犬[いぬ]")
        api.put(card)
        val key = card.getString("key")
        own.srs.db.exec("DELETE FROM outbox")
        assertEquals("犬[いぬ]", api.delete(key, "犬[いぬ]")!!.word)
        assertEquals(null, api.delete(key, "犬[いぬ]"))
        assertEquals(null, api.delete("nothing", "猫"))
        val gone = own.srs.db.query("SELECT id FROM cards") { it.long(0) }.first().let { own.srs.card(it)!! }
        assertTrue(gone.tags.split(' ').contains(Srs.DELETED))
        assertEquals(listOf(gone.id), own.srs.db.query("SELECT id FROM outbox WHERE kind = 'cards'") { it.long(0) })
        val peer = Srs(JdbcSqlDb(File(dir, "peer.db")), "TV")
        peer.putCard(CardWire.read(card)!!)
        assertEquals(1, peer.cards(null).size)
        peer.putCard(CardWire.read(api.card(gone)!!)!!)
        assertEquals(0, peer.cards(null).size)
    }
}
