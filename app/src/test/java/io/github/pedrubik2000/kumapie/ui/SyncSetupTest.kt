package io.github.pedrubik2000.kumapie.ui

import org.junit.Assert.assertEquals
import org.junit.Test

class SyncSetupTest {
    @Test fun theStatusLineFollowsTheSearch() {
        assertEquals("Looking on the Wi-Fi…", setupStatus(0, true))
        assertEquals("Found 2 on this Wi-Fi · still looking", setupStatus(2, true))
        assertEquals("Found 2 on this Wi-Fi", setupStatus(2, false))
        assertEquals("No other kumapie found on this Wi-Fi", setupStatus(0, false))
    }

    @Test fun lookAgainIsTheFirstRowUntilSomethingIsFound() {
        assertEquals(true, lookAgainShown(0))
        assertEquals(false, lookAgainShown(1))
    }
}
