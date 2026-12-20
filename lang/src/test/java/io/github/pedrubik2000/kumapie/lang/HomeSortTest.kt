package io.github.pedrubik2000.kumapie.lang

import io.github.pedrubik2000.kumapie.data.HomeSort
import io.github.pedrubik2000.kumapie.data.HomeSort.Sort
import io.github.pedrubik2000.kumapie.data.Mine
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Test

class HomeSortTest {
    private fun mine(id: Int, episodes: Int? = 12, progress: Int = 0, average: Int = 0, start: Int = 0, updated: Long = 0, added: Long = 0, nextEp: Int = 0) =
        Mine(id, "$id", "", "", "", "", "TV", episodes, "CURRENT", progress, 0.0, average, emptyList(), start / 10000,
            nextEp = nextEp, updatedAt = updated, addedAt = added, start = start)

    private fun ids(list: List<Mine>) = list.map { it.anilistId }

    @Test fun mostRecentAndRecentlyAddedPutTheNewestFirst() {
        val list = listOf(mine(1, updated = 10, added = 300), mine(2, updated = 30, added = 100), mine(3, updated = 20, added = 200))
        assertEquals(listOf(2, 3, 1), ids(HomeSort.sort(list, Sort.RECENT)))
        assertEquals(listOf(1, 3, 2), ids(HomeSort.sort(list, Sort.ADDED)))
    }

    @Test fun fewestToCatchUpCountsAiredEpisodesAndPutsUnknownLast() {
        val airing = mine(1, episodes = 24, progress = 3, nextEp = 6)
        val done = mine(2, episodes = 12, progress = 2)
        val unknown = mine(3, episodes = null, progress = 4)
        assertEquals(listOf(1, 2, 3), ids(HomeSort.sort(listOf(unknown, done, airing), Sort.CATCH_UP)))
        assertEquals(2, HomeSort.left(airing))
    }

    @Test fun bestRatedUsesTheAverageScoreAndPutsUnratedLast() {
        val list = listOf(mine(1, average = 0), mine(2, average = 85), mine(3, average = 90))
        assertEquals(listOf(3, 2, 1), ids(HomeSort.sort(list, Sort.RATED)))
    }

    @Test fun releaseSortsUseTheFullStartDateAndPutUndatedLast() {
        val list = listOf(mine(1, start = 0), mine(2, start = 20200110), mine(3, start = 20200105), mine(4, start = 20180401))
        assertEquals(listOf(2, 3, 4, 1), ids(HomeSort.sort(list, Sort.NEWEST)))
        assertEquals(listOf(4, 3, 2, 1), ids(HomeSort.sort(list, Sort.OLDEST)))
    }

    @Test fun shortestFirstPutsUnknownLengthLast() {
        val list = listOf(mine(1, episodes = null), mine(2, episodes = 24), mine(3, episodes = 1))
        assertEquals(listOf(3, 2, 1), ids(HomeSort.sort(list, Sort.SHORTEST)))
    }

    @Test fun tiesKeepTheOrderTheyCameIn() {
        val list = listOf(mine(5, average = 80), mine(6, average = 80), mine(7, average = 80))
        assertEquals(listOf(5, 6, 7), ids(HomeSort.sort(list, Sort.RATED)))
    }

    @Test fun thePosterLineFollowsTheSort() {
        val m = mine(1, episodes = 12, progress = 4, average = 88, start = 20230715)
        assertEquals("★ 88", HomeSort.line(m, Sort.RATED))
        assertEquals("2023", HomeSort.line(m, Sort.NEWEST))
        assertEquals("8 left", HomeSort.line(m, Sort.CATCH_UP))
        assertEquals("12 ep", HomeSort.line(m, Sort.SHORTEST))
        assertEquals(null, HomeSort.line(m, Sort.RECENT))
        assertEquals(null, HomeSort.line(mine(2), Sort.RATED))
    }

    @Test fun bestForYouKeepsTodaysRankingAndIsThePlanningStart() {
        val ranked = listOf(mine(3), mine(1), mine(2))
        assertEquals(listOf(3, 1, 2), ids(HomeSort.sort(ranked, Sort.BEST)))
        assertEquals(Sort.BEST, HomeSort.planning(SetupBundleTest.Prefs()))
        assertEquals(null, HomeSort.line(mine(1, average = 90), Sort.BEST))
    }

    @Test fun anUnknownOrForeignChoiceFallsBackToTheRowsStart() {
        val prefs = SetupBundleTest.Prefs()
        assertEquals(Sort.RECENT, HomeSort.watching(prefs))
        HomeSort.choose(prefs, watching = false, Sort.SHORTEST)
        assertEquals(Sort.SHORTEST, HomeSort.planning(prefs))
        prefs.edit().putString(HomeSort.WATCHING_KEY, "shortest").apply()
        assertEquals(Sort.RECENT, HomeSort.watching(prefs))
    }

    @Test fun bothChoicesTravelWithTheSyncedSettings() {
        assertNotNull(SettingsSync.name(HomeSort.WATCHING_KEY))
        assertNotNull(SettingsSync.name(HomeSort.PLANNING_KEY))
    }

    @Test fun anOldCacheWithoutTheNewFieldsStillReads() {
        assertEquals(0, JSONObject("{}").optInt("start"))
    }
}
