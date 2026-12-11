package io.github.pedrubik2000.kumapie.lang

import io.github.pedrubik2000.kumapie.data.Found
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.delay
import kotlinx.coroutines.runBlocking
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import java.io.IOException

class CopyQueueTest {
    private val title = Found("kitsu:7", "series", "Show", "", "")
    private val eps = (1..5).map { JSONObject().put("id", "kitsu:7:$it").put("number", it) }
    private fun meta(id: String) = SavedEpisodes.Meta(id, "kitsu:7", "Show", id.substringAfterLast(':').toInt(), 9, 1L, "mp4")

    @Test fun planRunsFromTheNextEpisodeSkipsSavedOnesAndTakesThePeerWhenItHasIt() {
        val plan = SeriesDownload.plan(eps, "kitsu:7:2", setOf("kitsu:7:3"), mapOf("kitsu:7:4" to meta("kitsu:7:4")))
        assertEquals(listOf("kitsu:7:2", "kitsu:7:4", "kitsu:7:5"), plan.map { it.id })
        assertEquals(listOf(2, 4, 5), plan.map { it.number })
        assertEquals(listOf(null, "kitsu:7:4", null), plan.map { it.peer?.id })
        assertEquals(emptyList<String>(), SeriesDownload.plan(eps, null, emptySet(), emptyMap()).map { it.id })
    }

    @Test fun queueAddsInEpisodeOrderFromThePeerOrRealDebridAndSkipsWhatHasNoLink() {
        val plan = SeriesDownload.plan(eps, "kitsu:7:1", emptySet(), mapOf("kitsu:7:2" to meta("kitsu:7:2")))
        val asked = mutableListOf<Int>()
        val added = mutableListOf<Pair<SavedEpisodes.Meta, String?>>()
        val n = runBlocking {
            SeriesDownload.queue(title, plan, { id, n ->
                asked += n
                when (n) {
                    3 -> throw IOException("down")
                    4 -> mapOf("url" to "magnet:x")
                    else -> mapOf("url" to "https://rd/$id", "file" to "Show $n.MP4")
                }
            }) { m, url -> added += m to url }
        }
        assertEquals(3, n)
        assertEquals(listOf(1, 3, 4, 5), asked)
        assertEquals(listOf("kitsu:7:1" to "https://rd/kitsu:7:1", "kitsu:7:2" to null, "kitsu:7:5" to "https://rd/kitsu:7:5"), added.map { it.first.id to it.second })
        assertEquals("mp4", added[0].first.ext)
        assertEquals(listOf(0L, 9L, 0L), added.map { it.first.size })
    }

    @Test fun fiveNetworkFailuresGiveUpAndSpacePausesDoNotCount() {
        assertEquals(CopyQueue.Done, CopyQueue.attempt(4) {})
        assertEquals(CopyQueue.NoSpace, CopyQueue.attempt(4) { throw NotEnoughSpace() })
        var fails = 0
        val ends = (1..5).map { CopyQueue.attempt(fails) { throw IOException("x") }.also { if (it is CopyQueue.Again) fails = it.fails } }
        assertEquals(listOf(CopyQueue.Again(1), CopyQueue.Again(2), CopyQueue.Again(3), CopyQueue.Again(4), CopyQueue.Failed), ends)
    }

    @Test fun oneCopyAtATimeInQueueOrderAndOncePerEpisode() {
        val queue = CopyQueue(waitMs = 5)
        val turns = (1..4).map { queue.add("kitsu:7:$it")!! }
        assertNull(queue.add("kitsu:7:2"))
        val ran = mutableListOf<Int>()
        var running = 0
        runBlocking {
            turns.reversed().mapIndexed { i, t -> async { queue.inTurn(t) { running++; assertEquals(1, running); delay(10); ran += 4 - i; running-- } } }.awaitAll()
        }
        assertEquals(listOf(1, 2, 3, 4), ran)
        queue.drop("kitsu:7:2")
        assertEquals(true, queue.add("kitsu:7:2") != null)
    }
}
