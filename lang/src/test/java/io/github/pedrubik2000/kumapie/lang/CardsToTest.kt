package io.github.pedrubik2000.kumapie.lang

import org.junit.Assert.assertEquals
import org.junit.Test

class CardsToTest {
    private val kuma3 = "io.github.pedrubik2000.kuma3"

    @Test fun ankiPicksAnInstalledApp() = assertEquals(kuma3, CardsTo.app(true, listOf("com.ichi2.anki", kuma3), true))

    @Test fun ankiWithoutAppIsNull() = assertEquals(null, CardsTo.app(true, emptyList(), true))

    @Test fun kumapieIsTheOwnStore() = assertEquals(SrsCards.PKG, CardsTo.app(false, listOf(kuma3), true))

    @Test fun kumapieWithoutStoreIsNull() = assertEquals(null, CardsTo.app(false, listOf(kuma3), false))
}
