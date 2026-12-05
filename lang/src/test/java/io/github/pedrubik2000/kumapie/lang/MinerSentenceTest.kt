package io.github.pedrubik2000.kumapie.lang

import io.github.pedrubik2000.kumapie.data.Cue
import io.github.pedrubik2000.kumapie.data.Scene
import io.github.pedrubik2000.kumapie.data.Segment
import org.junit.Assert.assertEquals
import org.junit.Test

class MinerSentenceTest {
    private fun scene(text: String) =
        Scene("s", 0, 0.0, 1.0, true, null, false, listOf(Cue(0.0, 1.0, listOf(Segment(text, null)))), emptyList(), emptyMap())

    @Test fun twoLinesKeepTheWordsLine() =
        assertEquals("－今のうちに逃げよう", Miner.sentence(scene("－オカルン後ろ！\n－今のうちに逃げよう"), 0, "逃げよう").first)

    @Test fun oneLineStaysWhole() = assertEquals("今のうちに逃げよう", Miner.sentence(scene("今のうちに逃げよう"), 0, "逃げよう").first)

    @Test fun noSurfaceKeepsBoth() = assertEquals("a\nb", Miner.sentence(scene("a\nb"), 0).first)
}
