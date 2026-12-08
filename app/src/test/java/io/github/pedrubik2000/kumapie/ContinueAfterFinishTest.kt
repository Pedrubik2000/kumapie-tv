package io.github.pedrubik2000.kumapie

import io.github.pedrubik2000.kumapie.data.Addons
import io.github.pedrubik2000.kumapie.data.Settings
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class ContinueAfterFinishTest {
    private val prefs = Settings(RuntimeEnvironment.getApplication()).prefs
    private val addons = Addons(emptyList(), prefs)

    private fun saveSeries() {
        prefs.edit().putString("alone_saved", """[{"id":"kitsu:7","type":"series","name":"Show","poster":"","year":""}]""").apply()
    }

    @Test fun finishingEpisodeShowsTheNextFromTheStart() {
        saveSeries()
        addons.played("kitsu:7:3", 0.0, 1400.0)
        addons.done("kitsu:7:3", "series")
        val e = addons.goingNow().single().second
        assertEquals("kitsu:7:4", e.id)
        assertEquals(null, e.resume)
    }

    @Test fun leavingMidEpisodeKeepsItsPlace() {
        saveSeries()
        addons.played("kitsu:7:3", 750.0, 1400.0)
        val e = addons.goingNow().single().second
        assertEquals("kitsu:7:3", e.id)
        assertEquals(750.0, e.resume!!, 0.5)
    }

    @Test fun theLastEpisodeDropsTheSeries() {
        saveSeries()
        addons.played("kitsu:7:12", 0.0, 1400.0)
        addons.finished("kitsu:7:12", "series")
        assertTrue(addons.goingNow().isEmpty())
    }

    @Test fun backingOutInTheEndingCreditsOfTheLastEpisodeDropsTheSeries() {
        saveSeries()
        addons.lastOfSeries("kitsu:7:12")
        addons.played("kitsu:7:12", 0.0, 1400.0)
        addons.left("kitsu:7:12", "series", 1_350_000, 1_400_000)
        assertTrue(addons.goingNow().isEmpty())
    }

    @Test fun rewatchingTheLastEpisodeKeepsItsPlace() {
        saveSeries()
        addons.played("kitsu:7:12", 0.0, 1400.0)
        addons.finished("kitsu:7:12", "series")
        addons.played("kitsu:7:12", 600.0, 1400.0)
        val e = addons.goingNow().single().second
        assertEquals("kitsu:7:12", e.id)
        assertEquals(600.0, e.resume!!, 0.5)
    }
}
