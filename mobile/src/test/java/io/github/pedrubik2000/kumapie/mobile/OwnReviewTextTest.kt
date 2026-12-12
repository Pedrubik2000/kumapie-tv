package io.github.pedrubik2000.kumapie.mobile

import android.content.Context
import io.github.pedrubik2000.kumapie.data.Lang
import io.github.pedrubik2000.kumapie.lang.Cards
import io.github.pedrubik2000.kumapie.lang.ownDueCount
import io.github.pedrubik2000.kumapie.lang.ownReview
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class OwnReviewTextTest {
    private val ctx: Context get() = RuntimeEnvironment.getApplication()

    @Test fun cardsWithoutMediaOrWithFilesNotHereYetAreReviewedAsText() = runBlocking {
        val srs = Cards.get(ctx).srs.own(Lang.JAPANESE).srs
        val bare = srs.addCard("鳥[とり]", "鳥がいる", "bird", null, null, null, now = 1_000)
        val waiting = srs.addCard("魚[さかな]", "魚だ", "fish", null, null, null, """{"Sentence Audio":"[audio:later.m4a]","Image":"<img src=\"later.webp\">"}""", now = 2_000)
        val due = ownReview(ctx, "ja").due()
        val byId = due.associateBy { it.id }
        assertTrue(bare.id in byId && waiting.id in byId)
        assertEquals("" to "", byId.getValue(waiting.id).let { it.audio to it.image })
        assertEquals("鳥", byId.getValue(bare.id).word)
        assertEquals(due.size, ownDueCount(ctx, "ja"))
    }
}
