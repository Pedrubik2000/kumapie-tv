package io.github.pedrubik2000.kumapie.lang

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

class WordLogTest {
    private fun word(w: String) = LoggedWord(w, "$w sentence", "meaning", "alone:k:1:2", "Show", "Ep 2", 61.5, 0L, 0, false)

    private fun log() = WordLog(File.createTempFile("wordlog", ".json").also { it.delete() })

    @Test fun lookingUpCountsAndTheNewestComesFirst() {
        val l = log()
        l.look(word("a")); Thread.sleep(3); l.look(word("b")); Thread.sleep(3); l.look(word("a"))
        assertEquals(listOf("a", "b"), l.words().sortedFor(WordSort.RECENT).map { it.word })
        assertEquals(listOf("a" to 2, "b" to 1), l.words().sortedFor(WordSort.MOST).map { it.word to it.looks })
    }

    @Test fun addingMarksTheWordAndSplitsTheFilters() {
        val l = log()
        l.look(word("a")); l.look(word("b")); l.add(word("b")); l.look(word("b"))
        assertEquals(listOf("b"), l.words().sortedFor(WordSort.ADDED).map { it.word })
        assertEquals(listOf("a"), l.words().sortedFor(WordSort.NOT_ADDED).map { it.word })
        assertEquals(2, l.words().first { it.word == "b" }.looks)
    }

    @Test fun itSurvivesARestartWithTheLineItWasHeardAt() {
        val f = File.createTempFile("wordlog", ".json").also { it.delete() }
        WordLog(f).look(word("a"))
        val back = WordLog(f).words().single()
        assertEquals(Triple("a sentence", "alone:k:1:2", 61.5), Triple(back.sentence, back.episode, back.at))
        assertTrue(back.last > 0)
    }

    @Test fun thePlayableQueryIsKeptPerEpisodeAndAHalfWrittenPartFileChangesNothing() {
        val f = File.createTempFile("wordlog", ".json").also { it.delete() }
        val q = mapOf("url" to "https://x/y.mkv", "file" to "y.mkv", "type" to "series", "show" to "S", "title" to "S 2")
        WordLog(f).apply { look(word("a"), q); look(word("b").copy(episode = "alone:k:1:3"), null) }
        File(f.path + ".part").writeText("{\"words\":[")
        val back = WordLog(f)
        assertEquals(q, back.query("alone:k:1:2"))
        assertEquals(null, back.query("alone:k:1:3"))
        assertEquals(2, back.words().size)
        back.look(word("c"))
        assertEquals(3, WordLog(f).words().size)
    }
}
