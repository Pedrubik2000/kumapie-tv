package io.github.pedrubik2000.kumapie.desktop

import io.github.pedrubik2000.kumapie.data.Lang
import io.github.pedrubik2000.kumapie.lang.AnkiConnect
import io.github.pedrubik2000.kumapie.lang.OwnCards
import kumahub.srs.JdbcSqlDb
import kumahub.srs.Srs
import org.json.JSONArray
import org.json.JSONObject
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import kotlin.test.Test
import java.io.File
import java.nio.file.Files

class AnkiConnectTest {
    private val dir = Files.createTempDirectory("kp-anki").toFile()
    private val own = OwnCards(Srs(JdbcSqlDb(File(dir, "ja.db")), "PC"))
    private val media = File(dir, "media")
    private val ac = AnkiConnect(AnkiConnect.Own({ own }, media, dir))
    private fun call(action: String, params: JSONObject = JSONObject()) = ac.answer(JSONObject().put("action", action).put("params", params))
    private fun note(word: String) = JSONObject().put("deckName", Lang.JAPANESE.deck).put("modelName", Lang.JAPANESE.noteTypes.first())
        .put("fields", JSONObject().put("Word", word).put("Sentence", "${word}が<b>いる</b>&nbsp;よ"))
        .put("audio", JSONArray().put(JSONObject().put("filename", "line.ogg").put("data", java.util.Base64.getEncoder().encodeToString(byteArrayOf(1, 2, 3))).put("fields", JSONArray().put("Sentence Audio"))))
        .put("tags", JSONArray(listOf("hachidori")))

    @Test fun plainKeepsListLinesAndSurvivesBadEntities() {
        assertEquals("to eat\nto live on", AnkiConnect.plain("<ul>\n  <li>to eat</li>\n  <li>to live on</li>\n</ul>"))
        assertEquals("a…b",AnkiConnect.plain("a&hellip;b&#99999999999;&#x110000;"))
        assertEquals("x &foo; y", AnkiConnect.plain("x &foo; <b>y</b>"))
    }

    @Test fun minesIntoTheOwnStore() {
        try {
            assertEquals(true, call("canAddNotes", JSONObject().put("notes", JSONArray().put(note("鯨")))).getJSONArray("result").getBoolean(0))
            val id = call("addNote", JSONObject().put("note", note("鯨"))).getLong("result")
            val c = own.srs.cards(listOf(id)).single()
            assertEquals("鯨がいる よ", c.sentence)
            assertTrue(c.tags.contains("hachidori"))
            assertEquals("[audio:line.ogg]", OwnCards.fields(c)["Sentence Audio"])
            assertTrue(File(media, "line.ogg").readBytes().contentEquals(byteArrayOf(1, 2, 3)))
            assertEquals(AnkiConnect.DUPLICATE, call("addNote", JSONObject().put("note", note("鯨"))).getString("error"))
            assertEquals(id, call("findNotes", JSONObject().put("query", "\"deck:${Lang.JAPANESE.deck}\" Word:鯨")).getJSONArray("result").getLong(0))
            assertEquals("line.ogg", call("getMediaFilesNames", JSONObject().put("pattern", "line*")).getJSONArray("result").getString(0))
            call("updateNoteFields", JSONObject().put("note", JSONObject().put("id", id).put("fields", JSONObject().put("Notes", "a whale"))))
            val info = call("notesInfo", JSONObject().put("notes", JSONArray().put(id))).getJSONArray("result").getJSONObject(0)
            assertEquals("a whale", info.getJSONObject("fields").getJSONObject("Notes").getString("value"))
            assertEquals(1, info.getJSONArray("cards").length())
        } finally {
            dir.deleteRecursively()
        }
    }

    @Test fun withoutUrlsAMediaUrlIsNeverFetched() {
        val plain = AnkiConnect(AnkiConnect.Own({ own }, media, dir), urls = false)
        try {
            val r = plain.answer(JSONObject().put("action", "storeMediaFile").put("params", JSONObject().put("filename", "x.png").put("url", "https://127.0.0.1:1/x.png")))
            assertEquals("storeMediaFile needs data or an https url", r.getString("error"))
        } finally {
            dir.deleteRecursively()
        }
    }
}
