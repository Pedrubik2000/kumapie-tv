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

    @Test fun onlyAboutYouSettingsTravel() {
        val p = Prefs(mapOf("rd_token" to "RD", "seek_step" to 5, "learning" to setOf("ja"), "anki_decks_ja" to "Core", "popup_height" to 300, "server" to "x", "alone_saved" to "[]"))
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

    @Test fun dictOrderIsSharedWithKumahon() {
        val p = Prefs(mapOf(DictOrder.KEY to "[]"))
        val s = state()
        assertTrue(SettingsSync.outgoing(p, s, "zz", 1).has("shared.dict_order"))
        val order = """[{"t":"JMdict","l":"ja","on":true}]"""
        val theirs = JSONObject().put("shared.dict_order", JSONObject().put("v", order).put("t", -1).put("by", "a"))
        assertEquals(setOf(DictOrder.KEY), SettingsSync.incoming(p, s, theirs))
        assertEquals(order, p.map[DictOrder.KEY])
    }

    @Test fun profilesFromTwoDevicesAreJoined() {
        fun p(id: String, name: String) = Prefs(mapOf(DictProfiles.KEY to """[{"id":"main","name":"Main","order":[]},{"id":"$id","name":"$name","order":[]}]"""))
        val tab = p("aaaaaaaaaaaa", "Novels")
        val phone = p("bbbbbbbbbbbb", "Anime")
        val ts = state()
        val ps = state()
        val tabOut = SettingsSync.outgoing(tab, ts, "tab", 1)
        assertEquals(setOf(DictProfiles.KEY), SettingsSync.incoming(phone, ps, hub(tabOut, SettingsSync.outgoing(phone, ps, "phone", 1))))
        val both = listOf("main", "aaaaaaaaaaaa", "bbbbbbbbbbbb")
        assertEquals(both, DictProfiles.live(phone.map[DictProfiles.KEY] as String).map { it.id })
        val phoneOut = SettingsSync.outgoing(phone, ps, "phone", 2)
        assertEquals(2L, phoneOut.getJSONObject("shared.dict_profiles").getLong("t"))
        SettingsSync.incoming(tab, ts, hub(tabOut, phoneOut))
        assertEquals(both, DictProfiles.live(tab.map[DictProfiles.KEY] as String).map { it.id })
        assertEquals(2L, SettingsSync.outgoing(tab, ts, "tab", 3).getJSONObject("shared.dict_profiles").getLong("t"))
    }

    @Test fun aProfileMadeDuringAnIncomingSyncIsKept() {
        val start = """[{"id":"main","name":"Main","order":[]}]"""
        val p = Prefs(mapOf(DictProfiles.KEY to start))
        val s = state()
        SettingsSync.outgoing(p, s, "tab", 1)
        val them = """[{"id":"main","name":"Main","order":[]},{"id":"aaaaaaaaaaaa","name":"Novels","order":[]}]"""
        var edit: Thread? = null
        val theirs = object : JSONObject() {
            override fun keys(): MutableIterator<String> {
                edit = Thread { DictProfiles.write(p) { DictProfiles.create(it, "cccccccccccc", "Anime", "[]") } }.apply { start(); join(300) }
                return super.keys()
            }
        }.put("shared.dict_profiles", JSONObject().put("v", them).put("t", 5).put("by", "phone"))
        SettingsSync.incoming(p, s, theirs)
        edit!!.join()
        assertEquals(listOf("main", "aaaaaaaaaaaa", "cccccccccccc"), DictProfiles.live(p.map[DictProfiles.KEY] as String).map { it.id })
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
}
