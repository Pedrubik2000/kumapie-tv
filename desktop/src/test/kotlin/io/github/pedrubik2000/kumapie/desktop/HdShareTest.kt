package io.github.pedrubik2000.kumapie.desktop

import io.github.pedrubik2000.kumapie.lang.HdSync
import org.json.JSONArray
import org.json.JSONObject
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class HdShareTest {
    private val file = JSONObject()

    private fun anki(deck: String, mark: String, t: Long, by: String) = JSONObject().put("t", t).put("by", by)
        .put("v", JSONObject().put("templates", JSONArray().put(JSONObject().put("deck", deck).put("model", "🐻 Japanese").put("tags", JSONArray(listOf("hachidori", mark))))))

    private fun deck(entry: JSONObject) = entry.getJSONObject("v").getJSONArray("templates").getJSONObject(0).getString("deck")

    private fun tags(entry: JSONObject) = entry.getJSONObject("v").getJSONArray("templates").getJSONObject(0).getJSONArray("tags").let { a -> List(a.length()) { a.getString(it) } }

    private fun wire() = HdShare.wire { theirs ->
        for (name in theirs.keys()) {
            val entry = theirs.getJSONObject(name)
            if (entry.optLong("t") > (file.optJSONObject(name)?.optLong("t") ?: -1L)) file.put(name, entry)
        }
        JSONObject(file.toString())
    }

    @AfterTest fun tearDown() { HdSync.store = null; HdSync.local = null; HdSync.changed = {}; HdShare.joined = { true }; HdShare.join = {} }

    @Test fun aDeckChosenOnThePcGoesOutToTheHubWithTheAndroidMark() {
        file.put("hd.p.ja.anki", anki("Kiku", CardRemoval.MARK, 20L, "pc:DESKTOP:kumapie"))
            .put("hd.p.ja.popupTheme", JSONObject().put("v", "bee").put("t", 5L).put("by", "pc:DESKTOP:kumapie"))
            .put("local.activeProfile", JSONObject().put("v", "ja").put("t", 1L).put("by", "kumapie"))
        wire()
        val out = JSONObject()
        HdSync.outgoing(out)
        assertEquals(setOf("shared.hd.p.ja.anki", "shared.hd.p.ja.popupTheme"), out.keys().asSequence().toSet())
        val sent = out.getJSONObject("shared.hd.p.ja.anki")
        assertEquals("Kiku", deck(sent))
        assertEquals(20L, sent.getLong("t"))
        assertEquals("pc:DESKTOP:kumapie", sent.getString("by"))
        assertEquals(listOf("hachidori", HdShare.ANDROID_MARK), tags(sent))
        assertEquals(listOf("hachidori", CardRemoval.MARK), tags(file.getJSONObject("hd.p.ja.anki")))
    }

    @Test fun aNewerDeckFromTheHubComesInWithThePcMark() {
        file.put("hd.p.ja.anki", anki("Japanese Mined", CardRemoval.MARK, 20L, "pc:DESKTOP:kumapie"))
        wire()
        var told = 0
        HdSync.changed = { told++ }
        HdSync.incoming(JSONObject().put("shared.hd.p.ja.anki", anki("Kiku", HdShare.ANDROID_MARK, 30L, "SM-T970:kumapie.mobile")).put("shared.rd_token", JSONObject().put("v", "x")))
        val now = file.getJSONObject("hd.p.ja.anki")
        assertEquals("Kiku", deck(now))
        assertEquals(30L, now.getLong("t"))
        assertEquals(listOf("hachidori", CardRemoval.MARK), tags(now))
        assertEquals(1, told)
    }

    @Test fun anOlderDeckFromTheHubDoesNotReplaceThePcOne() {
        file.put("hd.p.ja.anki", anki("Kiku", CardRemoval.MARK, 20L, "pc:DESKTOP:kumapie"))
        wire()
        HdSync.incoming(JSONObject().put("shared.hd.p.ja.anki", anki("Japanese Mined", HdShare.ANDROID_MARK, 10L, "SM-T970:kumapie.mobile")))
        assertEquals("Kiku", deck(file.getJSONObject("hd.p.ja.anki")))
    }

    private fun list(vararg ids: String) = JSONObject().put("dictionaries", JSONArray(ids.map { JSONObject().put("id", it).put("enabled", true) }))

    @Test fun audioSourcesStayOnEachSide() {
        wire()
        HdSync.incoming(JSONObject().put("shared.hd.p.ja.audioSources", JSONObject().put("v", JSONArray(listOf("http://127.0.0.1:5050"))).put("t", 99L).put("by", "SM-T970:app.kumahon"))
            .put("shared.hd.p.ja.popupOpacityPercent", JSONObject().put("v", 95).put("t", 9L).put("by", "SM-T970:app.kumahon")))
        assertFalse(file.has("hd.p.ja.audioSources"))
        assertEquals(95, file.getJSONObject("hd.p.ja.popupOpacityPercent").getInt("v"))
    }

    @Test fun theFirstTimeTheHubsDictionaryListWinsEvenWhenThePcsIsNewer() {
        var joined = false
        HdShare.joined = { joined }
        HdShare.join = { joined = true }
        file.put("hd.d.ja", JSONObject().put("v", list("pc-only")).put("t", 500L).put("by", "pc:DESKTOP:kumahon"))
        wire()
        val before = JSONObject()
        HdSync.outgoing(before)
        assertFalse(before.has("shared.hd.d.ja"))
        assertFalse(joined)
        HdSync.incoming(JSONObject().put("shared.hd.d.ja", JSONObject().put("v", list("tablet-1", "tablet-2")).put("t", 100L).put("by", "SM-T970:app.kumahon")))
        assertTrue(joined)
        assertEquals(list("tablet-1", "tablet-2").toString(), file.getJSONObject("hd.d.ja").getJSONObject("v").toString())
        assertEquals(501L, file.getJSONObject("hd.d.ja").getLong("t"))
        val after = JSONObject()
        HdSync.outgoing(after)
        assertEquals("SM-T970:app.kumahon", after.getJSONObject("shared.hd.d.ja").getString("by"))
    }

    @Test fun afterJoiningTheNewestDictionaryListWinsBothWays() {
        file.put("hd.d.ja", JSONObject().put("v", list("a", "b")).put("t", 500L).put("by", "pc:DESKTOP:kumapie"))
        wire()
        HdSync.incoming(JSONObject().put("shared.hd.d.ja", JSONObject().put("v", list("old")).put("t", 100L).put("by", "SM-T970:app.kumahon")))
        assertEquals(list("a", "b").toString(), file.getJSONObject("hd.d.ja").getJSONObject("v").toString())
        val out = JSONObject()
        HdSync.outgoing(out)
        assertEquals(500L, out.getJSONObject("shared.hd.d.ja").getLong("t"))
        HdSync.incoming(JSONObject().put("shared.hd.d.ja", JSONObject().put("v", list("b", "a", "c")).put("t", 900L).put("by", "Pixel 8a:kumapie")))
        assertEquals(list("b", "a", "c").toString(), file.getJSONObject("hd.d.ja").getJSONObject("v").toString())
    }

    @Test fun audioAutoplayIsOneChoiceAndThePcKeepsItsOwnLookupMode() {
        file.put("hd.p.ja.lookupMode", JSONObject().put("v", "hover").put("t", 50L).put("by", "pc:DESKTOP:kumapie"))
        wire()
        HdSync.incoming(JSONObject().put("shared.hd.p.ja.audioAutoplay", JSONObject().put("v", true).put("t", 3L).put("by", "SM-T970:app.kumahon"))
            .put("shared.hd.p.ja.lookupMode", JSONObject().put("v", "tap").put("t", 99L).put("by", "SM-T970:app.kumahon")))
        assertEquals(true, file.getJSONObject("hd.p.ja.audioAutoplay").getBoolean("v"))
        assertEquals("hover", file.getJSONObject("hd.p.ja.lookupMode").getString("v"))
        val out = JSONObject()
        HdSync.outgoing(out)
        assertEquals(setOf("shared.hd.p.ja.audioAutoplay"), out.keys().asSequence().toSet())
        assertEquals("SM-T970:app.kumahon", out.getJSONObject("shared.hd.p.ja.audioAutoplay").getString("by"))
    }

    @Test fun theActiveProfileStillReadsTheWholeFile() {
        file.put("local.activeProfile", JSONObject().put("v", "ja").put("t", 1L).put("by", "kumapie"))
        wire()
        assertEquals("main", HdSync.activeProfile())
    }
}
