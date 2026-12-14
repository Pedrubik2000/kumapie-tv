package io.github.pedrubik2000.kumapie.lang

import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Test

class StreamsMergeTest {
    @Test fun sendsAllAloneKeysButNotTheCleanFlagAndWritesThemBackWithTheirTypes() {
        val mine = SetupBundleTest.Prefs(mapOf("alone_pos_a:1" to 5f, "alone_seen" to setOf("a:1"), "alone_off_clean" to true, "rd_token" to "x"))
        val sent = StreamsMerge.json(StreamsMerge.mine(mine))
        assertEquals(setOf("alone_pos_a:1", "alone_seen"), sent.keys().asSequence().toSet())
        assertEquals("a:1", sent.getJSONArray("alone_seen").getString(0))

        val theirs = JSONObject().put("alone_pos_b:2", 7).put("alone_seen", org.json.JSONArray(listOf("b:2"))).put("alone_flag", true)
        val other = SetupBundleTest.Prefs()
        StreamsMerge.write(other, StreamsMerge.streams(StreamsMerge.mine(other), theirs))
        assertEquals(7f, other.map["alone_pos_b:2"])
        assertEquals(setOf("b:2"), other.map["alone_seen"])
        assertEquals(true, other.map["alone_flag"])
    }

    @Test fun timingNudgesStayOnTheirDevice() {
        val pc = JSONObject().put("alone_off_k:1:24|ep.mkv", 5.0).put("alone_off_k:1:24|ep.mkv|nudge", 1.0).put("alone_off_k:1:24|ep.mkv|hand", false)
        val got = StreamsMerge.streams(emptyMap(), pc)
        assertEquals(setOf("alone_off_k:1:24|ep.mkv"), got.keys)
    }
}
