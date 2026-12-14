package io.github.pedrubik2000.kumapie.lang

import io.github.pedrubik2000.kumapie.data.Episode
import io.github.pedrubik2000.kumapie.data.Show
import io.github.pedrubik2000.kumapie.data.continueRow
import org.junit.Assert.assertEquals
import org.junit.Test

class ContinueRowTest {
    private fun ep(id: String, resume: Double?, at: Long) = Episode(id, id, 1, null, 1380.0, "", 100, 0, 0, resume, resumedAt = at)
    private fun show(id: String, vararg eps: Episode) = Show(id, id, "anime", "", eps.toList())

    @Test fun oneCardPerShowNewestFirst() {
        val bofuri = show("bofuri", ep("e4", 1320.0, 10), ep("e5", 1000.0, 20), ep("e6", 500.0, 40), ep("e7", 100.0, 30))
        val lucky = show("lucky", ep("l1", 300.0, 35))
        assertEquals(listOf("e6", "l1"), continueRow(listOf(bofuri, lucky)).map { it.second.id })
    }

    @Test fun nearlyDoneIsLeftOut() {
        assertEquals(emptyList<String>(), continueRow(listOf(show("s", ep("x", 1320.0, 5)))).map { it.second.id })
    }

    @Test fun finishedSuggestsTheNext() {
        val s = show("s", ep("e1", 600.0, 10), ep("e2", 1370.0, 50), ep("e3", null, 0))
        val (_, e) = continueRow(listOf(s)).single()
        assertEquals("e3" to null, e.id to e.resume)
        assertEquals(50L, e.resumedAt)
    }

    @Test fun streamsMergeByTime() {
        val stream = show("k", ep("k:2", null, 60)).let { it to it.episodes[0] }
        assertEquals(listOf("k:2", "l1"), continueRow(listOf(show("lucky", ep("l1", 300.0, 35))), listOf(stream)).map { it.second.id })
    }

    @Test fun aWatchedEpisodeIsNotInContinue() {
        val marked = ep("e1", 600.0, 10).copy(watchedFlag = true)
        assertEquals(emptyList<String>(), continueRow(listOf(show("s", marked))).map { it.second.id })
    }

    private fun mine(status: String, progress: Int) = io.github.pedrubik2000.kumapie.data.Mine(1, "7", "", "", "", "", "TV", 24, status, progress, 0.0, 0, emptyList(), 2016)

    @Test fun aCompletedShowIsNotInContinueButARewatchIs() {
        val stream = show("kitsu:7", ep("k:24", 600.0, 60)).let { it to it.episodes[0] }
        val row = { m: io.github.pedrubik2000.kumapie.data.Mine -> io.github.pedrubik2000.kumapie.data.ContinueHidden.row(emptyList(), listOf(stream), emptyMap(), listOf(m), 0).size }
        assertEquals(0, row(mine("COMPLETED", 24)))
        assertEquals(0, row(mine("CURRENT", 24)))
        assertEquals(1, row(mine("REPEATING", 24)))
        assertEquals(1, row(mine("CURRENT", 10)))
    }

    @Test fun aShowWhoseLastEpisodeIsWatchedIsLeftOut() {
        val s = show("s", ep("e1", null, 10).copy(watchedFlag = true), ep("e2", null, 5).copy(watchedFlag = true))
        assertEquals(emptyList<String>(), continueRow(listOf(s)).map { it.second.id })
    }

    @Test fun anEarlierPartwayEpisodeStaysAfterTheFinale() {
        val s = show("s", ep("e1", 600.0, 10), ep("e2", null, 5).copy(watchedFlag = true))
        assertEquals(listOf("e1"), continueRow(listOf(s)).map { it.second.id })
    }
}
