package io.github.pedrubik2000.kumapie.lang

import io.github.pedrubik2000.kumapie.lang.SetupBundleTest.Prefs
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.nio.file.Files

class SyncPartsTest {
    private val dir = Files.createTempDirectory("parts").toFile()
    private val prefs = Prefs(mapOf("seek_step" to 5, "popup_height" to 300, "alone_saved" to "[]", "alone_seen" to setOf("a"), "alone_off_clean" to true))
    private val parts = SyncParts(prefs, Progress(dir, null), dir.resolve("settings.json"), { "pc" }, { 1000L })

    private fun same(golden: String, actual: Any?) = assertEquals(JSONObject(golden).toString(), actual.toString())

    @Test fun theWholeListGoesOutAsTheOldPayloadDid() {
        val req = parts.putAll(JSONObject())
        assertEquals(setOf("settings", "streams", "progress"), req.keys().asSequence().toSet())
        same("""{"kumapie.seek_step":{"v":5,"t":-1,"by":"pc"}}""", req.get("settings"))
        same("""{"alone_saved":"[]","alone_seen":["a"]}""", req.get("streams"))
        assertEquals(setOf("test"), req.getJSONObject("progress").keys().asSequence().toSet())
    }

    @Test fun thePcSendsOnlyItsOwnProgressAndTheSamePartsOtherwise() {
        val own = parts.putAll(JSONObject(), own = true)
        assertEquals(parts.putAll(JSONObject()).get("streams").toString(), own.get("streams").toString())
        assertEquals(setOf("test"), own.getJSONObject("progress").keys().asSequence().toSet())
    }

    @Test fun theAnswerMergesEveryPartBack() {
        val answer = JSONObject()
            .put("settings", JSONObject().put("kumapie.seek_step", JSONObject().put("v", 10).put("t", 5000).put("by", "tab")))
            .put("streams", JSONObject().put("alone_seen", org.json.JSONArray(listOf("b"))))
            .put("progress", JSONObject().put("tab", JSONObject().put("pos", JSONObject().put("ep", org.json.JSONArray().put(30.0).put(2000)))))
        val changed = parts.takeAll(answer)
        assertEquals(setOf("seek_step"), changed)
        assertEquals(10, prefs.map["seek_step"])
        assertEquals(setOf("a", "b"), prefs.map["alone_seen"])
        assertTrue(Progress(dir, null).parts().has("tab"))
    }

    @Test fun anOlderCopyOfAnotherDeviceDoesNotReplaceANewerOne() {
        val mine = JSONObject().put("tab", JSONObject().put("done", JSONObject().put("x", 9_000_000_000_000L)))
        val old = JSONObject().put("tab", JSONObject().put("done", JSONObject().put("x", 1_000_000_000_000L)))
        assertEquals(mine.getJSONObject("tab").toString(), SyncParts.others(mine, "pc", old).getJSONObject("tab").toString())
    }

    @Test fun personalEntriesTravelBothWays() {
        val mine = PersonalDictionary(dir.resolve("personal.json"))
        val withPersonal = SyncParts(prefs, Progress(dir, null), dir.resolve("settings.json"), { "pc" }, { 1000L }, mine)
        mine.save(PersonalDictionary.Entry("ja", "壬氏", meaning = "Jinshi"))
        assertEquals("壬氏", withPersonal.putAll(JSONObject()).getJSONArray("personal").getJSONObject(0).getString("text"))
        val theirs = PersonalDictionary.toJson(listOf(PersonalDictionary.Entry("ja", "可可阿", target = "カカオ", time = 5), PersonalDictionary.Entry("ja", "壬氏", meaning = "old", time = 1)))
        withPersonal.takeAll(JSONObject().put("personal", theirs))
        assertEquals("カカオ", mine.entry("ja", "可可阿")?.target)
        assertEquals("Jinshi", mine.entry("ja", "壬氏")?.meaning)
        assertEquals(setOf("settings", "streams", "progress"), parts.putAll(JSONObject()).keys().asSequence().toSet())
    }
}
