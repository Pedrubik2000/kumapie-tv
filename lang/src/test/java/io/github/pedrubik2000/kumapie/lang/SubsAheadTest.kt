package io.github.pedrubik2000.kumapie.lang

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class SubsAheadTest {
    private fun meta(id: String, show: String) = SavedEpisodes.Meta(id, "kitsu:1", show, id.substringAfterLast(':').toInt(), 1L, 1L, "mkv")

    private val one = meta("kitsu:anime:1:1", "Ore")
    private val two = meta("kitsu:anime:1:2", "Ore")
    private val other = meta("kitsu:anime:9:1", "Frieren")

    @Test fun readyAndRecentlyTriedEpisodesAreNotDue() {
        val now = 100L * 24 * 60 * 60_000L
        val prefs = SetupBundleTest.Prefs(mapOf("subs_ready|${one.id}" to true, "subs_tried|${two.id}" to now - 60_000L))
        assertEquals(listOf(other), SubsAhead.due(prefs, listOf(one, two, other), now))
        assertEquals(listOf(two, other), SubsAhead.due(prefs, listOf(one, two, other), now + 25L * 60 * 60_000L))
        assertEquals(setOf(one.id), SubsAhead.ready(prefs))
    }

    @Test fun aPickRedoesTheShowsOtherEpisodesAndKeepsThePlayedOne() {
        val prefs = SetupBundleTest.Prefs(mapOf(
            "subs_ready|${one.id}" to true, "subs_ready|${two.id}" to true, "subs_ready|${other.id}" to true,
            FitKeys.offKey(two.id) to 1.5f, FitKeys.offKey(two.id) + "|fit" to true,
        ))
        SubsAhead.redo(prefs, listOf(one, two, other), "Ore", one.id, songs = true)
        assertEquals(setOf(one.id, other.id), SubsAhead.ready(prefs))
        assertFalse(prefs.contains(FitKeys.offKey(two.id)))
        assertFalse(prefs.contains(FitKeys.offKey(two.id) + "|fit"))
        assertTrue(SubsAhead.due(prefs, listOf(one, two, other), 100L * 24 * 60 * 60_000L).contains(two))
    }
}
