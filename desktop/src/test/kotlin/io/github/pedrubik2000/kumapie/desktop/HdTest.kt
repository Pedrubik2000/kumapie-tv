package io.github.pedrubik2000.kumapie.desktop

import io.github.pedrubik2000.kumapie.lang.HdSync
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class HdTest {
    private fun until(ms: Long, ok: () -> Boolean): Boolean {
        val end = System.currentTimeMillis() + ms
        while (System.currentTimeMillis() < end) { if (ok()) return true; Thread.sleep(50) }
        return ok()
    }

    @Test
    fun startsAndShowsThePopup() {
        if (System.getenv("KUMAPIE_TEST_APPDATA").isNullOrBlank() || System.getProperty("kumapie.hdext") == null) return
        Hd.start()
        assertTrue(until(30_000) { Hd.ready || Hd.problem != null })
        assertEquals(null, Hd.problem)
        if (!Hd.on) Hd.flip()
        assertTrue(until(30_000) { Hd.show(listOf("ご飯を", "食べた"), 1, 0, 100, 100) })
        assertTrue(until(30_000) { Hd.showing })
        Hd.pc.hidePopup()
        assertTrue(until(5_000) { !Hd.showing })
        assertTrue(until(10_000) { HdSync.activeProfile() != null })
        HdSync.useProfile("main")
        assertEquals("main", HdSync.activeProfile())
        assertEquals("ja", HdSync.local!!(org.json.JSONObject()).getJSONObject(HdSync.ACTIVE).getString("v"))
        Hd.pc.dispose()
    }
}
