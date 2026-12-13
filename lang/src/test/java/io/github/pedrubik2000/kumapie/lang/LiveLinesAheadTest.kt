package io.github.pedrubik2000.kumapie.lang

import io.github.pedrubik2000.kumapie.player.LineFit
import io.github.pedrubik2000.kumapie.player.LiveLines
import org.junit.Assert.assertEquals
import org.junit.Test
import java.util.concurrent.ConcurrentLinkedQueue

class LiveLinesAheadTest {
    @Test fun aheadRefsAreHeardRefsAndAPlayerCueAtTheSameMsIsTheSameRef() {
        val q = ConcurrentLinkedQueue(listOf(4_070L, 7_930L, 4_070L, 10_560L))
        val refs = ArrayList<Double>()
        val heard = HashSet<Long>()
        assertEquals(3, LiveLines.feed(q, refs, heard, true))
        assertEquals(listOf(4.07, 7.93, 10.56), refs)
        assertEquals(false, LiveLines.addRef(refs, heard, 7_930L, 7.93))
        assertEquals(true, q.isEmpty())
    }

    @Test fun afterTheFitTheQueueIsDrainedAndKept() {
        val q = ConcurrentLinkedQueue(listOf(1_000L, 2_000L))
        val refs = ArrayList<Double>()
        assertEquals(0, LiveLines.feed(q, refs, HashSet(), false))
        assertEquals(emptyList<Double>(), refs)
        assertEquals(true, q.isEmpty())
    }

    @Test fun twelveRefsFitTheNetflixFileOneAndAHalfSecondsApart() {
        val own = listOf(4.07, 7.93, 10.56, 11.40, 13.96, 18.07, 20.83, 23.02, 28.44, 30.39, 31.84, 122.30)
        val jimaku = own.map { it + 1.1 } + listOf(50.0, 61.2, 75.5, 90.1)
        assertEquals(null, LineFit.fit(own.take(5), jimaku))
        assertEquals(-1.1, LineFit.fit(own, jimaku)!!, 0.001)
    }

    @Test fun theWaitRule() {
        assertEquals(0L, AloneStream.fitWait(own = true, borrowed = false, reading = true))
        assertEquals(6_000L, AloneStream.fitWait(own = false, borrowed = true, reading = true))
        assertEquals(20_000L, AloneStream.fitWait(own = false, borrowed = false, reading = true))
        assertEquals(0L, AloneStream.fitWait(own = false, borrowed = false, reading = false))
    }

    @Test fun aLoneForcedTrackIsDialogueOnlyWhenEveryTrackSaysForced() {
        fun t(n: Long, type: Long, forced: Boolean) = MkvIndex.Track(n, type, if (type == 17L) "S_TEXT/ASS" else "V", "", "eng", forced)
        assertEquals(3L, MkvIndex.dialogue(listOf(t(1, 1, true), t(2, 2, true), t(3, 17, true)))?.number)
        assertEquals(null, MkvIndex.dialogue(listOf(t(1, 1, false), t(2, 2, false), t(3, 17, true))))
        assertEquals(3L, MkvIndex.dialogue(listOf(t(1, 1, false), t(3, 17, false)))?.number)
    }

    @Test fun pictureSubtitlesBeforeTextOnesDoNotHideTheTextTrack() {
        fun s(n: Long, codec: String, name: String) = MkvIndex.Track(n, 17, codec, name, "eng", false)
        val tracks = listOf(s(4, "S_HDMV/PGS", "Signs and Songs"), s(5, "S_HDMV/PGS", "Full Subs"), s(6, "S_TEXT/ASS", "Signs and Songs(FFF)"), s(7, "S_TEXT/ASS", "Full Subs (FFF)"))
        assertEquals(7L, MkvIndex.dialogue(tracks)?.number)
    }
}
