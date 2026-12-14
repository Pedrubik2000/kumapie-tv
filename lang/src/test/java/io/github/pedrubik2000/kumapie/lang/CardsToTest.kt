package io.github.pedrubik2000.kumapie.lang

import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Test

class CardsToTest {
    private val kuma3 = "io.github.pedrubik2000.kuma3"
    private val droid = "com.ichi2.anki"

    @After fun reset() { CardsTo.tv = false }

    @Test fun ankiPicksAnInstalledApp() = assertEquals(kuma3, CardsTo.app(true, "any", listOf(droid, kuma3), true) { true })

    @Test fun ankiHonoursTheKnownWordsSource() = assertEquals(droid, CardsTo.app(true, "ankidroid", listOf(droid, kuma3), true) { true })

    @Test fun ankiWithoutAppStaysInKumapie() = assertEquals(SrsCards.PKG, CardsTo.app(true, "any", emptyList(), true) { true })

    @Test fun refusedPermissionStaysInKumapie() = assertEquals(SrsCards.PKG, CardsTo.app(true, "any", listOf(kuma3), true) { false })

    @Test fun kumapieIsTheOwnStore() = assertEquals(SrsCards.PKG, CardsTo.app(false, "any", listOf(kuma3), true) { true })

    @Test fun noStoreIsNull() = assertEquals(null, CardsTo.app(false, "any", listOf(kuma3), false) { true })

    @Test fun tvNeverLeavesTheStore() {
        CardsTo.tv = true
        assertEquals(SrsCards.PKG, CardsTo.app(true, "any", listOf(kuma3), true) { true })
    }
}
