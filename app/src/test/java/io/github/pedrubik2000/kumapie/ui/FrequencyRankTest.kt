package io.github.pedrubik2000.kumapie.ui

import org.junit.Assert.assertEquals
import org.junit.Test

class FrequencyRankTest {
    @Test fun ranksParseOnlyPlainRankNumbers() {
        assertEquals(9412L, frequencyRank("9412"))
        assertEquals(9412L, frequencyRank("9,412"))
        assertEquals(12050L, frequencyRank("12050㋕"))
        assertEquals(1234L, frequencyRank("#1234 (rare)"))
        assertEquals(null, frequencyRank("☆3"))
        assertEquals(null, frequencyRank("1.5"))
        assertEquals(null, frequencyRank(""))
        assertEquals(null, frequencyRank("0"))
    }

    @Test fun aKanjiWordSkipsTheKanaReadingsRank() {
        assertEquals(800L, frequencyRank("800㋕, 20000"))
        assertEquals(20000L, frequencyRank("800㋕, 20000", kanji = true))
    }

    @Test fun blocksFollowTheBestRank() {
        assertEquals(5, frequencyBlocks(1000))
        assertEquals(4, frequencyBlocks(5000))
        assertEquals(3, frequencyBlocks(9412))
        assertEquals(2, frequencyBlocks(20000))
        assertEquals(1, frequencyBlocks(20001))
    }
}
