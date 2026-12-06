package io.github.pedrubik2000.kumapie.ui

import io.github.pedrubik2000.kumapie.data.Episode
import io.github.pedrubik2000.kumapie.data.Found
import io.github.pedrubik2000.kumapie.data.Show
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class LibraryLocalTest {
    private fun f(id: String) = Found(id, "series", id, "", "2024", nameJa = "ja $id")
    private fun next(show: String, n: Int) = Episode("$show:$n", "Episode $n", 1, n, 0.0, "", 0, 0, 0, null).let { Show(show, "t $show", "stream", "", listOf(it)) to it }

    @Test fun playedWithANextEpisodeIsWatchingFinishedIsCompletedNeverPlayedIsPlanning() {
        val all = localMine(listOf(f("kitsu:1"), f("kitsu:2"), f("kitsu:3"), f("tt99")), listOf(next("kitsu:1", 5)),
            mapOf("kitsu:1" to 20L, "kitsu:2" to 30L), { if (it == "kitsu:2") 12 else null })
        assertEquals(listOf("2", "1", "3"), all.map { it.kitsuId })
        assertEquals(listOf("COMPLETED", "CURRENT", "PLANNING"), all.map { it.status })
        assertEquals(listOf(12, 4, 0), all.map { it.progress })
        assertEquals("ja kitsu:1", all[1].native)
        assertTrue("ids never look like AniList ids", all.all { it.anilistId < 0 })
    }

    @Test fun anEpisodePastTheLastIsCompletedAndAPlayedTitleNotSavedStillShows() {
        val all = localMine(emptyList(), listOf(next("kitsu:4", 13)), mapOf("kitsu:4" to 5L), { 12 })
        assertEquals(listOf("COMPLETED"), all.map { it.status })
        assertEquals("t kitsu:4", all[0].romaji)
    }
}
