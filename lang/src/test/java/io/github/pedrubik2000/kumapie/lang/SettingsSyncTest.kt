package io.github.pedrubik2000.kumapie.lang

import io.github.pedrubik2000.kumapie.lang.SetupBundleTest.Prefs
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.nio.file.Files

class SettingsSyncTest {
    private fun state() = Files.createTempDirectory("ss").toFile().resolve("settings.json")

    private fun hub(vararg sides: JSONObject): JSONObject = JSONObject().also { out ->
        for (s in sides) for (n in s.keys()) {
            val e = s.getJSONObject(n)
            val o = out.optJSONObject(n)
            if (o == null || e.getLong("t") > o.getLong("t") || (e.getLong("t") == o.getLong("t") && e.getString("by") > o.getString("by"))) out.put(n, e)
        }
    }

    @Test fun onlyALocalChangeIsPendingNeverAValueThatWasSentOrTaken() {
        val tab = Prefs(mapOf("seek_step" to 5, "popup_height" to 300))
        val ts = state()
        assertTrue(SettingsSync.pending(tab, ts, "seek_step"))
        assertFalse(SettingsSync.pending(tab, ts, "popup_height"))
        val sent = SettingsSync.outgoing(tab, ts, "tab", 1000)
        assertFalse(SettingsSync.pending(tab, ts, "seek_step"))
        tab.map["seek_step"] = 10
        assertTrue(SettingsSync.pending(tab, ts, "seek_step"))

        val pc = Prefs(mapOf("seek_step" to 3))
        val ps = state()
        SettingsSync.outgoing(pc, ps, "pc", 500)
        assertEquals(setOf("seek_step"), SettingsSync.incoming(pc, ps, hub(sent)))
        assertEquals(5, pc.map["seek_step"])
        assertFalse(SettingsSync.pending(pc, ps, "seek_step"))
        assertTrue(SettingsSync.took("seek_step"))
        assertFalse(SettingsSync.took("seek_step"))
    }

    @Test fun publicSettingsRoundTripThroughQuickSyncTracking() {
        val values = mapOf("anki_known_days" to 7, "home_sort_watching" to "recent", "home_sort_planning" to "added",
            "dict_removed_example" to "100", "continue_removed_show" to "200")
        val out = SettingsSync.outgoing(Prefs(values), state(), "pc", 1)
        assertEquals(values.keys.map { "kumapie.$it" }.toSet(), out.keys().asSequence().toSet())
        val prefs = Prefs()
        val local = state()
        assertEquals(values.keys, SettingsSync.incoming(prefs, local, out))
        assertEquals(values, prefs.all)
        for (key in values.keys) {
            assertTrue(SettingsSync.took(key))
            assertFalse(SettingsSync.pending(prefs, local, key))
            prefs.map.remove(key)
            assertTrue(SettingsSync.pending(prefs, local, key))
        }
    }

    @Test fun onlyAboutYouSettingsTravel() {
        val p = Prefs(mapOf("rd_token" to "RD", "seek_step" to 5, "learning" to setOf("ja"), "anki_decks_ja" to "Core", "popup_height" to 300, "popup_width" to 500, "server" to "x", "alone_saved" to "[]"))
        val out = SettingsSync.outgoing(p, state(), "tab", 1000)
        assertEquals(setOf("shared.rd_token", "kumapie.seek_step", "kumapie.learning", "kumapie.anki_decks_ja"), out.keys().asSequence().toSet())
        assertEquals(-1L, out.getJSONObject("shared.rd_token").getLong("t"))
    }

    @Test fun freshDeviceTakesTheOldOnesValues() {
        val tab = Prefs(mapOf("rd_token" to "RD", "seek_step" to 5, "learning" to setOf("ja")))
        val ts = state()
        SettingsSync.outgoing(tab, ts, "tab", 1000)
        val tabLater = SettingsSync.outgoing(tab.also { it.map["seek_step"] = 10 }, ts, "tab", 2000)
        val pc = Prefs(mapOf("rd_token" to "OLD"))
        val ps = state()
        val pcOut = SettingsSync.outgoing(pc, ps, "pc", 3000)
        val changed = SettingsSync.incoming(pc, ps, hub(tabLater, pcOut))
        assertEquals(setOf("seek_step", "learning", "rd_token"), changed)
        assertEquals(10, pc.map["seek_step"])
        assertEquals(setOf("ja"), pc.map["learning"])
        assertEquals("RD", pc.map["rd_token"])
    }

    @Test fun aHubValueNewerThanOneJustTakenStillComes() {
        val tab = Prefs(mapOf(SettingsSync.MAX_PER_DAY to 200))
        val pc = Prefs(mapOf(SettingsSync.MAX_PER_DAY to 200))
        val ts = state(); val ps = state()
        var hub = hub(SettingsSync.outgoing(tab, ts, "SM-T970", 1000), SettingsSync.outgoing(pc, ps, "kumapie DESKTOP", 1000))
        pc.map[SettingsSync.MAX_PER_DAY] = 201
        hub = hub(hub, SettingsSync.outgoing(pc, ps, "kumapie DESKTOP", 2000))
        repeat(3) { hub = hub(hub, SettingsSync.outgoing(tab, ts, "SM-T970", 3000L + it)); SettingsSync.incoming(tab, ts, hub) }
        assertEquals(201, tab.map[SettingsSync.MAX_PER_DAY])
        pc.map[SettingsSync.MAX_PER_DAY] = 200
        hub = hub(hub, SettingsSync.outgoing(pc, ps, "kumapie DESKTOP", 4000))
        hub = hub(hub, SettingsSync.outgoing(tab, ts, "SM-T970", 5000))
        SettingsSync.incoming(tab, ts, hub)
        assertEquals(200, tab.map[SettingsSync.MAX_PER_DAY])
    }

    @Test fun newestChangeWinsAndDeletesTravel() {
        val a = Prefs(mapOf("jimaku_key" to "J1", "slow" to true))
        val b = Prefs(mapOf("jimaku_key" to "J1", "slow" to true))
        val sa = state(); val sb = state()
        SettingsSync.outgoing(a, sa, "a", 1); SettingsSync.outgoing(b, sb, "b", 1)
        a.map["jimaku_key"] = "J2"
        b.map.remove("slow")
        val merged = hub(SettingsSync.outgoing(a, sa, "a", 500), SettingsSync.outgoing(b, sb, "b", 600))
        SettingsSync.incoming(a, sa, merged)
        SettingsSync.incoming(b, sb, merged)
        assertEquals("J2", b.map["jimaku_key"])
        assertFalse(a.map.containsKey("slow"))
        assertTrue(SettingsSync.incoming(a, sa, merged).isEmpty())
        assertEquals(JSONObject.NULL, SettingsSync.outgoing(a, sa, "a", 700).getJSONObject("kumapie.slow").get("v"))
    }

    @Test fun reinstalledBlankNeverBeatsARealValue() {
        val fresh = Prefs(mapOf("rd_token" to ""))
        val s = state()
        SettingsSync.outgoing(fresh, s, "zz", 1)
        val theirs = JSONObject().put("shared.rd_token", JSONObject().put("v", "RD").put("t", -1).put("by", "a"))
        assertEquals(setOf("rd_token"), SettingsSync.incoming(fresh, s, theirs))
        assertEquals("RD", fresh.map["rd_token"])
    }

    @Test fun dictionaryOrderAndProfilesStayOnTheDevice() {
        val p = Prefs(mapOf(DictOrder.KEY to "[]", DictProfiles.KEY to """[{"id":"main","name":"Main","order":[]}]"""))
        val out = SettingsSync.outgoing(p, state(), "zz", 1)
        assertTrue(!out.has("shared.dict_order") && !out.has("shared.dict_profiles"))
        val theirs = JSONObject().put("shared.dict_order", JSONObject().put("v", "[1]").put("t", 9).put("by", "a"))
        assertEquals(emptySet<String>(), SettingsSync.incoming(p, state(), theirs))
        assertEquals("[]", p.map[DictOrder.KEY])
    }

    @Test fun wrongTypeIsNotWritten() {
        val p = Prefs(mapOf("seek_step" to 5))
        val s = state()
        SettingsSync.outgoing(p, s, "pc", 1)
        val bad = JSONObject().put("kumapie.seek_step", JSONObject().put("v", "ten").put("t", 9).put("by", "x"))
            .put("kumapie.server", JSONObject().put("v", "evil").put("t", 9).put("by", "x"))
        assertTrue(SettingsSync.incoming(p, s, bad).isEmpty())
        assertEquals(5, p.map["seek_step"])
        assertNull(p.map["server"])
    }

    @Test fun aBlankTokenIsNeverSentAsNew() {
        val p = Prefs(mapOf("rd_token" to "RD", "anilist_token" to "AL"))
        val s = state()
        val first = SettingsSync.outgoing(p, s, "tab", 1000)
        p.map["rd_token"] = ""
        p.map.remove("anilist_token")
        val out = SettingsSync.outgoing(p, s, "tab", 2000)
        assertEquals(first.getJSONObject("shared.rd_token").toString(), out.getJSONObject("shared.rd_token").toString())
        assertEquals(first.getJSONObject("shared.anilist_token").toString(), out.getJSONObject("shared.anilist_token").toString())
        assertFalse("rd_token" in SettingsSync.timed(p, s, 3000))
    }

    @Test fun aSavedBlankOrDeletedTokenStaysOld() {
        val s = state()
        s.writeText("""{"shared.rd_token":{"v":"","t":5,"by":"pc"},"shared.anilist_token":{"t":6,"by":"pc"}}""")
        val out = SettingsSync.outgoing(Prefs(mapOf("seek_step" to 5)), s, "tab", 2000)
        assertEquals(5L, out.getJSONObject("shared.rd_token").getLong("t"))
        assertEquals(6L, out.getJSONObject("shared.anilist_token").getLong("t"))
    }
}
