package io.github.pedrubik2000.kumapie

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import io.github.pedrubik2000.kumapie.data.Backdrops
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** A hero picture is the addon's background, else Kitsu's cover, asked once (Pedro 2026-12-04: backdrop first). */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class BackdropsTest {
    private val context: Context = ApplicationProvider.getApplicationContext()
    private val calls = ArrayList<String>()

    private fun hero(id: String, kitsu: String = "K", meta: String = "M", kitsuFails: Boolean = false, metaFails: Boolean = false) = runBlocking {
        Backdrops.get(context, id, { n -> calls += "kitsu$n"; if (kitsuFails) error("offline") else kitsu }, { calls += "meta"; if (metaFails) error("offline") else meta })
    }

    @Test fun backdropFirst() { assertEquals("M", hero("kitsu:1")); assertEquals(listOf("meta"), calls) }

    @Test fun otherIdsUseMeta() { assertEquals("M", hero("tt123")); assertEquals(listOf("meta"), calls) }

    @Test fun skipListNeverAsksKitsu() { assertNull(hero("kitsu:50021", meta = "")); assertEquals(listOf("meta"), calls) }

    @Test fun noBackdropFallsToTheKitsuCover() { assertEquals("K", hero("kitsu:2", meta = "")); assertEquals(listOf("meta", "kitsu2"), calls) }

    @Test fun nothingAtAllIsNull() = assertNull(hero("kitsu:3", kitsu = "", meta = ""))

    @Test fun failedAskIsNotKept() {
        assertEquals("K", hero("kitsu:4", metaFails = true))
        assertNull(Backdrops.saved(context, "kitsu:4"))
        assertEquals("M", hero("kitsu:4"))
        assertEquals("M", Backdrops.saved(context, "kitsu:4"))
    }

    @Test fun failedEverythingIsNotKept() {
        assertNull(hero("kitsu:5", kitsuFails = true, metaFails = true))
        assertEquals("M", hero("kitsu:5"))
    }

    @Test fun keptAnswerMakesNoCall() {
        hero("kitsu:6"); calls.clear()
        assertEquals("M", hero("kitsu:6"))
        assertEquals(emptyList<String>(), calls)
    }

    @Test fun aPickStaysAndAutomaticAsksAgain() {
        Backdrops.choose(context, "kitsu:7", "P")
        assertEquals("P", hero("kitsu:7"))
        Backdrops.choose(context, "kitsu:7", null)
        assertEquals("M", hero("kitsu:7"))
    }

    @Test fun oldKitsuCoversAreDroppedOncePicksStay() {
        val raw = context.getSharedPreferences("backdrops_kitsu", 0)
        raw.edit().clear().putString("kitsu:8", "K").putString("kitsu:9", "P").putBoolean(" chosen kitsu:9", true).putString(" hero", "H").commit()
        assertNull(Backdrops.saved(context, "kitsu:8"))
        assertEquals("P", Backdrops.saved(context, "kitsu:9"))
        assertEquals("H", Backdrops.lastHero(context))
        Backdrops.choose(context, "kitsu:8", null)
        hero("kitsu:8")
        assertEquals("M", Backdrops.saved(context, "kitsu:8"))
    }
}
