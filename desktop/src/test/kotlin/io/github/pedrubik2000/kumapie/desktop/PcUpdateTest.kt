package io.github.pedrubik2000.kumapie.desktop

import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlin.test.Test

class PcUpdateTest {
    @Test fun versionsCompareNumerically() {
        assertTrue(PcUpdate.isNewer("desktop-1.0.61", "1.0.60"))
        assertTrue(PcUpdate.isNewer("desktop-1.0.100", "1.0.99"))
        assertTrue(PcUpdate.isNewer("1.1", "1.0.60"))
        assertFalse(PcUpdate.isNewer("desktop-1.0.60", "1.0.60"))
        assertFalse(PcUpdate.isNewer("desktop-1.0.59", "1.0.60"))
    }

    @Test fun picksTheHighestDesktopTagAndIgnoresOthers() {
        val tags = listOf("v0.99.0", "desktop-1.0.9", "desktop-1.0.61", "desktop-1.0.60", "mobile-9.0.0")
        assertEquals("desktop-1.0.61", PcUpdate.newest(tags, "1.0.60"))
        assertNull(PcUpdate.newest(tags, "1.0.61"))
        assertNull(PcUpdate.newest(listOf("v2.0.0"), "1.0.0"))
    }
}
