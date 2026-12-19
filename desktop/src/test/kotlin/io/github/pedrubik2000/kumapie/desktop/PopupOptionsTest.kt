package io.github.pedrubik2000.kumapie.desktop

import io.github.pedrubik2000.kumapie.lang.HdSync
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue
import org.json.JSONArray
import org.json.JSONObject

class PopupOptionsTest {
    @Test fun sizesFollowTheActiveProfileAndWinAgainstAnOlderWriteInTheSameMillisecond() {
        val file = JSONObject().put(HdSync.ACTIVE, JSONObject().put("v", "anime"))
            .put("hd.p.anime.popupWidthPx", JSONObject().put("v", 400).put("t", 42L))
        val change = popupChange(file, "popupWidthPx", 42L) { 510 }
        assertEquals(1, change.length())
        val width = change.getJSONObject("hd.p.anime.popupWidthPx")
        assertEquals(510, width.getInt("v"))
        assertEquals(43L, width.getLong("t"))
        assertTrue(popupChange(JSONObject(), "popupHeightPx", 1L) { 650 }.has("hd.p.ja.popupHeightPx"))
    }

    @Test fun defaultPackRestartsWithoutReplacingAnIndependentSourceList() {
        assertTrue(usesAppAudio(null))
        assertTrue(usesAppAudio(popupSources("", null, 5050)))
        assertFalse(usesAppAudio(JSONArray().put(JSONObject().put("id", "custom-recordings"))))
        assertFalse(usesAppAudio(JSONArray()))
    }

    @Test fun sourceChangesKeepCustomRecordingsAndTheSelectedVoice() {
        val previous = JSONArray().put(JSONObject().put("id", "custom-recordings"))
            .put(JSONObject().put("id", "default-tts").put("voice", "selected"))
        val first = popupSources("jpod,-voicevox,hub,pack", previous, 5050)
        val next = popupSources("jpod,-voicevox,hub,pack", first, 5050)
        assertEquals(4, next.length())
        assertEquals("kumapie-jpod", next.getJSONObject(0).getString("id"))
        assertFalse(next.getJSONObject(1).getBoolean("enabled"))
        assertEquals("selected", next.getJSONObject(1).getString("voice"))
        assertEquals("app-word-audio", next.getJSONObject(2).getString("id"))
        assertTrue(next.getJSONObject(2).getBoolean("enabled"))
        assertEquals("custom-recordings", next.getJSONObject(3).getString("id"))
        assertFalse(popupSources("pack", previous, null).getJSONObject(0).getBoolean("enabled"))
    }
}
