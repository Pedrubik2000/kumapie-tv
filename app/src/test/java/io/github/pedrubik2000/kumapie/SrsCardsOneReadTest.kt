package io.github.pedrubik2000.kumapie

import io.github.pedrubik2000.kumapie.data.Lang
import io.github.pedrubik2000.kumapie.lang.Cards
import io.github.pedrubik2000.kumapie.lang.SrsCards
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

/** The cached card list never goes stale: an added or rated card is seen at once. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class SrsCardsOneReadTest {
    @Test fun unchangedStoreIsReadOnceAndAChangeIsSeenAtOnce() {
        val ctx = RuntimeEnvironment.getApplication()
        val srs = Cards.get(ctx).srs
        val store = requireNotNull(srs.store(Lang.JAPANESE))
        val deck = "\"deck:${Lang.JAPANESE.deck}\""
        val a = store.addCard("猫", "猫がいる", "cat", null, null, null)
        assertEquals(1, srs.notes(SrsCards.PKG, deck).size)
        assertEquals("unchanged store, same answer", 1, srs.notes(SrsCards.PKG, deck).size)
        val due0 = srs.due(SrsCards.PKG)
        store.addCard("犬", "犬がいる", "dog", null, null, null, now = a.created + 1)
        assertEquals("added card seen at once", 2, srs.notes(SrsCards.PKG, deck).size)
        store.rate(a.id, 3)
        assertEquals("new before rating", "new", due0[a.id])
        assertEquals("rated card no longer new", null, srs.due(SrsCards.PKG)[a.id]?.takeIf { it == "new" })
    }
}
