package io.github.pedrubik2000.kumapie.ui

import org.junit.Assert.assertEquals
import org.junit.Test

class StatsBarsTest {
    @Test fun underAMinuteEverywhereDrawsNoBar() {
        assertEquals(List(3) { 0.0 }, barShares(listOf(0.0, 0.0, 0.08)))
        assertEquals(emptyList<Double>(), barShares(emptyList()))
    }

    @Test fun theLongestDayIsFullAndAMinuteSharesScale() {
        assertEquals(listOf(0.0, 0.25, 1.0, 0.0), barShares(listOf(0.5, 10.0, 40.0, 0.0)))
    }
}
