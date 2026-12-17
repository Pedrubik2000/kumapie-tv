package io.github.pedrubik2000.kumapie.desktop

import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlin.test.Test

class FirstStartTest {
    @Test fun jcefProgressLinesAreRead() {
        assertEquals("DOWNLOADING" to 37f, HdPrep.parse("DOWNLOADING |> 37.0"))
        assertEquals("INSTALL" to null, HdPrep.parse("INSTALL |> In progress..."))
        assertNull(HdPrep.parse("something else"))
    }

    @Test fun theWindowFitsASmallScreenAndKeepsItsSizeOnABigOne() {
        assertEquals(1600f, fitted(1920f, 1040f).width.value)
        assertEquals(900f, fitted(1920f, 1040f).height.value)
        val small = fitted(1280f, 752f)
        assertTrue(small.width.value <= 1280f && small.height.value <= 752f)
    }

    @Test fun theUiShrinksOnlyWhenTheWindowIsSmall() {
        assertEquals(1f, uiScale(1584f, 861f))
        assertEquals(1.2f, uiScale(1920f, 1017f), 0.001f)
        val s = uiScale(1187f, 670f)
        assertTrue(s < 0.8f && s > 0.7f, "$s")
        assertTrue(670f / s >= 820f - 0.5f)
    }

    @Test fun onlyAnActiveAllowRuleNamedKumapieHubCounts() {
        val ours = "v2.33|Action=Allow|Active=TRUE|Dir=In|Protocol=6|Profile=Private|LPort=47823|Name=kumapie hub|"
        assertTrue(Firewall.ruled(listOf("v2.10|Action=Allow|Active=TRUE|Dir=In|Name=kumapie.exe|", ours)))
        assertFalse(Firewall.ruled(listOf(ours.replace("Active=TRUE", "Active=FALSE"))))
        assertFalse(Firewall.ruled(listOf(ours.replace("Action=Allow", "Action=Block"), 5)))
    }
}
