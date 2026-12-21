package io.github.pedrubik2000.kumapie.desktop

import io.github.pedrubik2000.kumapie.data.AnimeLink
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class SingleLinkTest {
    private fun wait(done: () -> Boolean) { repeat(100) { if (done()) return; Thread.sleep(50) } }

    @Test fun aSecondStartHandsItsLinkToTheRunningOne() {
        assertTrue(Single.first(7))
        assertEquals(7, AnimeLink.asked)
        AnimeLink.asked = null
        assertFalse(Single.first(154587))
        wait { AnimeLink.asked != null }
        assertEquals(154587, AnimeLink.asked)
        val before = Single.asked
        AnimeLink.asked = null
        assertFalse(Single.first())
        wait { Single.asked > before }
        assertEquals(before + 1, Single.asked)
        assertEquals(null, AnimeLink.asked)
    }

    @Test fun theSchemeCommandQuotesThePathAndTheLink() =
        assertEquals("\"C:\\a b\\kumapie.exe\" \"%1\"", LinkScheme.command("C:\\a b\\kumapie.exe"))
}
