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
    private val ctx = RuntimeEnvironment.getApplication()
    private val ac = AppAnkiConnect(ctx)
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
        assertEquals(1, call("findCards", JSONObject().put("query", "nid:$id")).getJSONArray("result").length())

        call("updateNoteFields", JSONObject().put("note", JSONObject().put("id", id).put("fields", JSONObject().put("Sentence", "鯨が寝る"))))
        assertEquals("鯨が寝る", call("notesInfo", JSONObject().put("notes", JSONArray().put(id))).getJSONArray("result").getJSONObject(0)
            .getJSONObject("fields").getJSONObject("Sentence").getString("value"))

        val multi = call("multi", JSONObject().put("actions", JSONArray().put(JSONObject().put("action", "version")).put(JSONObject().put("action", "nope"))))
            .getJSONArray("result")
        assertEquals(6, multi.getJSONObject(0).getInt("result"))
        assertTrue(multi.getJSONObject(1).getString("error").startsWith("unsupported action"))

        val stored = call("storeMediaFile", JSONObject().put("filename", "w.png").put("data", Base64.encodeToString(byteArrayOf(1, 2, 3), Base64.NO_WRAP)))
        assertTrue(stored.toString(), stored.getString("result").isNotEmpty())
    }
}
