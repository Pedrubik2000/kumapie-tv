package io.github.pedrubik2000.kumapie.lang

import kumahub.setup.SetupCopy
import kumahub.setup.SiblingPull
import kumahub.srs.PeerSync
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

class SettingsPullTest {
    @get:Rule val tmp = TemporaryFolder()

    @Test fun aKnownSiblingPullsTheSharedSettingsOnceSealed() {
        val prefs = SetupBundleTest.Prefs(mapOf("rd_token" to "t0k", "jimaku_key" to "jk", "not_synced" to "x"))
        val secret = "ab".repeat(32)
        val sibling = "Tab kumahon"
        SettingsPull.keep(prefs, sibling, secret)
        val mine = SetupCopy.ephemeral()
        val saved = """{"shared.rd_token":{"v":"t0k","t":42,"by":"Tab"}}"""
        val state = tmp.newFile("settings.json").apply { writeText(saved) }
        val pulled = java.io.File(tmp.root, "pulled.txt")
        fun ask(who: String = sibling, key: String = secret): kumahub.srs.hub.HubServer.Reply {
            val body = SiblingPull({ "Tab" }).request(who, mine)
            return SettingsPull.answer(prefs, state, pulled, "Tab", who, PeerSync.sign(key, PeerSync.routeBytes(SiblingPull.PATH, body)), body)
        }
        assertEquals(403, ask(key = "cd".repeat(32)).status)
        assertEquals(403, ask(who = "Stranger").status)
        val r = ask()
        assertEquals(200, r.status)
        val part = JSONObject(String(SetupCopy.open(secret, mine, r.body))).getJSONObject(SettingsSync.PART)
        assertEquals("t0k", part.getJSONObject("shared.rd_token").getString("v"))
        assertEquals("jk", part.getJSONObject("kumapie.jimaku_key").getString("v"))
        assertTrue(part.keys().asSequence().none { it.contains("not_synced") })
        assertEquals(42L, part.getJSONObject("shared.rd_token").getLong("t"))
        assertEquals(410, ask().status)
        assertEquals("a pull never writes the sync state", saved, state.readText())
    }
}
