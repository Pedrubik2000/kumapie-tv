package io.github.pedrubik2000.kumapie

import android.util.Base64
import io.github.pedrubik2000.kumapie.data.Lang
import io.github.pedrubik2000.kumapie.lang.AppAnkiConnect
import io.github.pedrubik2000.kumapie.lang.Cards
import io.github.pedrubik2000.kumapie.lang.SrsCards
import org.json.JSONArray
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class AppAnkiConnectTest {
    private val defBi = io.github.pedrubik2000.kumapie.lang.KnownWords.DEF_BI
    private val ctx = RuntimeEnvironment.getApplication()
    private var browsed: Long? = null
    private var added: Long? = null
    private val ac = AppAnkiConnect(ctx, { id, _ -> added = id }) { browsed = it }
    private fun call(action: String, params: JSONObject = JSONObject()) = ac.answer(JSONObject().put("action", action).put("params", params))
    private fun note(word: String) = JSONObject().put("deckName", Lang.JAPANESE.deck).put("modelName", Lang.JAPANESE.noteTypes.first())
        .put("fields", JSONObject().put("Word", word).put("Sentence", "${word}がいる").put("Sentence Audio", "[sound:a.mp3]")).put("tags", JSONArray(listOf("hachidori")))

    @Test fun minesIntoTheOwnStoreAndRefusesADuplicate() {
        val store = requireNotNull(Cards.get(ctx).srs.store(Lang.JAPANESE))
        try { mineAndCheck() } finally { store.db.exec("DELETE FROM cards", emptyArray()) }
    }

    private fun mineAndCheck() {
        assertEquals(6, call("version").getInt("result"))
        call("modelFieldNames", JSONObject().put("modelName", Lang.JAPANESE.noteTypes.first())).getJSONArray("result").let { assertEquals(SrsCards.fieldNames().size, it.length()); assertEquals("Word", it.getString(0)) }
        assertEquals(true, call("canAddNotes", JSONObject().put("notes", JSONArray().put(note("鯨")))).getJSONArray("result").getBoolean(0))

        val id = call("addNote", JSONObject().put("note", note("鯨"))).getLong("result")
        val again = call("canAddNotesWithErrorDetail", JSONObject().put("notes", JSONArray().put(note("鯨")))).getJSONArray("result").getJSONObject(0)
        assertEquals(false, again.getBoolean("canAdd"))
        assertTrue(call("addNote", JSONObject().put("note", note("鯨"))).getString("error").isNotEmpty())

        assertEquals(listOf(id), call("findNotes", JSONObject().put("query", "\"deck:${Lang.JAPANESE.deck}\" \"Word:鯨\"")).getJSONArray("result").let { a -> (0 until a.length()).map { a.getLong(it) } })
        assertEquals(0, call("findNotes", JSONObject().put("query", "\"deck:${Lang.JAPANESE.deck}\" \"Word:蛸\"")).getJSONArray("result").length())
        val info = call("notesInfo", JSONObject().put("notes", JSONArray().put(id))).getJSONArray("result").getJSONObject(0)
        assertEquals("鯨がいる", info.getJSONObject("fields").getJSONObject("Sentence").getString("value"))
        assertEquals("[audio:a.mp3]", info.getJSONObject("fields").getJSONObject("Sentence Audio").getString("value"))
        assertEquals("the scene is cut for the saved card", id, added)
        call("guiBrowse", JSONObject().put("query", "nid:$id"))
        assertEquals("the green button opens the card", id, browsed)
        assertEquals(1, call("findCards", JSONObject().put("query", "nid:$id")).getJSONArray("result").length())

        call("updateNoteFields", JSONObject().put("note", JSONObject().put("id", id).put("fields", JSONObject().put("Sentence", "鯨が寝る"))))
        assertEquals("鯨が寝る", call("notesInfo", JSONObject().put("notes", JSONArray().put(id))).getJSONArray("result").getJSONObject(0)
            .getJSONObject("fields").getJSONObject("Sentence").getString("value"))

        val multi = call("multi", JSONObject().put("actions", JSONArray().put(JSONObject().put("action", "version")).put(JSONObject().put("action", "nope"))))
            .getJSONArray("result")
        assertEquals(6, multi.getJSONObject(0).getInt("result"))
        assertTrue(multi.getJSONObject(1).getString("error").startsWith("unsupported action"))

        val stored = call("storeMediaFile", JSONObject().put("filename", "hachidori_ab12.png").put("data", Base64.encodeToString(byteArrayOf(1, 2, 3), Base64.NO_WRAP)))
        assertEquals(stored.toString(), "hachidori_ab12.png", stored.getString("result"))

        fun ids(q: String) = call("findNotes", JSONObject().put("query", q)).getJSONArray("result").let { a -> (0 until a.length()).map { a.getLong(it) } }
        val model = Lang.JAPANESE.noteTypes.first()
        assertEquals("a lookup of several words finds each", listOf(id), ids("""("note:$model" ("Word:蛸" or "Word:鯨"))"""))
        assertEquals("dupe search", listOf(id), ids(""""dupe:1,鯨""""))
        assertEquals("a bare word is the Word field", listOf(id), ids(""""鯨""""))
        assertEquals("a new card is not mature", emptyList<Long>(), ids("""("note:$model" "Word:鯨") is:review -is:learn prop:ivl>=21"""))
        assertTrue(call("addNote", JSONObject().put("note", note(""))).getString("error").contains("empty"))
        assertEquals("cannot create note because it is a duplicate", call("addNote", JSONObject().put("note", note("鯨"))).getString("error"))

        val withAudio = note("海老").put("audio", JSONArray().put(JSONObject().put("filename", "hachidori_cd34.mp3")
            .put("data", Base64.encodeToString(byteArrayOf(4, 5), Base64.NO_WRAP)).put("fields", JSONArray().put("Sentence Audio"))))
        withAudio.getJSONObject("fields").put("Sentence Audio", "").put(defBi, "<img src=\"g.png\">shrimp")
        val shrimp = call("addNote", JSONObject().put("note", withAudio)).getLong("result")
        val f = call("notesInfo", JSONObject().put("notes", JSONArray().put(shrimp))).getJSONArray("result").getJSONObject(0).getJSONObject("fields")
        assertEquals("[audio:hachidori_cd34.mp3]", f.getJSONObject("Sentence Audio").getString("value"))
        assertEquals("shrimp", f.getJSONObject(defBi).getString("value"))
    }
}
