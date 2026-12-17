package io.github.pedrubik2000.kumapie.lang

import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Test

class CardsToTest {
    private val kuma3 = "io.github.pedrubik2000.kuma3"
    private val droid = "com.ichi2.anki"

    @After fun reset() { CardsTo.tv = false }

    @Test fun ankiPicksAnkiDroidFirst() = assertEquals(droid, CardsTo.app(true, listOf(kuma3, droid), true) { true })

    @Test fun ankiTakesKuma3WhenAlone() = assertEquals(kuma3, CardsTo.app(true, listOf(kuma3), true) { true })

    @Test fun ankiWithoutAppStaysInKumapie() = assertEquals(SrsCards.PKG, CardsTo.app(true, emptyList(), true) { true })

    @Test fun refusedPermissionStaysInKumapie() = assertEquals(SrsCards.PKG, CardsTo.app(true, listOf(kuma3), true) { false })

    @Test fun kumapieIsTheOwnStore() = assertEquals(SrsCards.PKG, CardsTo.app(false, listOf(kuma3), true) { true })

    @Test fun noStoreIsNull() = assertEquals(null, CardsTo.app(false, listOf(kuma3), false) { true })

    @Test fun tvNeverLeavesTheStore() {
        CardsTo.tv = true
        assertEquals(SrsCards.PKG, CardsTo.app(true, listOf(kuma3), true) { true })
    }
}
