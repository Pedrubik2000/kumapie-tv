package io.github.pedrubik2000.kumapie.lang

import io.github.pedrubik2000.kumapie.player.LineFit
import io.github.pedrubik2000.kumapie.player.LiveLines
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class LiveLinesPiecesTest {
    private fun lines(n: Int) = java.util.Random(17).let { r -> (0 until n).runningFold(5.0) { t, _ -> t + 2.0 + r.nextInt(50) / 10.0 } }
    private val starts = lines(320)

    @Test fun aBlockInsertedAtMinuteTwelve() {
        val refs = starts.map { if (it < 720) it + 2.0 else it + 32.0 }
        val p = requireNotNull(LineFit.pieces(refs, starts))
        assertEquals(2, p.size)
        assertEquals(0.0 to 2.0, p[0])
        assertEquals(32.0, requireNotNull(p[1].second), 0.05)
        assertTrue("break ${p[1].first}", p[1].first in 720.0..755.0)
    }

    @Test fun aBlockRemoved() {
        val refs = starts.filter { it < 720 || it >= 780 }.map { if (it < 720) it + 2.0 else it - 58.0 }
        val p = requireNotNull(LineFit.pieces(refs, starts))
        assertEquals(listOf(2.0, -58.0), p.map { requireNotNull(it.second) })
        assertTrue("break ${p[1].first}", p[1].first in 715.0..728.0)
    }

    @Test fun oneOffsetStaysOnePiece() = assertEquals(listOf(0.0 to -1.1), LineFit.pieces(starts.map { it - 1.1 }, starts))

    @Test fun anotherCutIsNotPieces() {
        val long = lines(900)
        val refs = long.filter { it < 600 }.map { it + 12.4 } + long.filter { it >= 2580 && it < 3780 }.map { it - 1968.0 }
        assertNull(LineFit.pieces(refs, long))
    }

    @Test fun theStretchAfterTheLastFitIsNotFittedYet() {
        val refs = starts.filter { it < 600 }.map { it + 2.0 } + starts.filter { it in 600.0..840.0 }.map { it * 1.01 }
        val p = requireNotNull(LineFit.pieces(refs, starts))
        assertEquals(0.0 to 2.0, p.first())
        assertNull(p.last().second)
    }

    @Test fun anEnglishTrackOfMoreLinesFitsFromMidEpisode() {
        val mid = starts.filter { it in 900.0..1000.0 }
        val r = java.util.Random(3)
        val refs = mid.flatMap { listOf(it + 1.5, it + 2.3 + r.nextInt(8) / 10.0, it + 3.3 + r.nextInt(8) / 10.0) }
        assertEquals(1.5, requireNotNull(LineFit.fit(refs, starts)), 0.05)
    }

    @Test fun movesShiftTheLinesAfterEachNewBreak() {
        val calls = ArrayList<Pair<Double, Double>>()
        val done = AloneStream.moves(listOf(0.0 to 2.0, 500.0 to null), 1) { by, from -> calls += by to from }
        assertEquals(1, done)
        assertEquals(2, AloneStream.moves(listOf(0.0 to 2.0, 737.0 to 32.0), done) { by, from -> calls += by to from })
        assertEquals(listOf(30.0 to 707.0), calls)
    }

    private val monologue = (0 until 8).map { 300.0 + it * 6.1 + (it % 3) * 0.7 }
    private val file = lines(60).filter { it < 280 || it > 420 } + monologue.map { it - 71.3 }

    @Test fun eightLinesDoNotFitASeventyOneSecondShift() = assertNull(LineFit.fit(monologue, file))

    @Test fun aBigShiftFitsOnceManyLinesAgree() {
        val refs = starts.filter { it in 100.0..400.0 }.map { it + 71.3 }
        assertEquals(71.3, requireNotNull(LineFit.fit(refs, starts)), 0.11)
    }

    @Test fun aHandShiftIsNeverReplacedByTheFit() {
        assertTrue(LineFit.replaceable(false, 0.0, null))
        assertTrue(LineFit.replaceable(false, 3.0, 3.0))
        assertFalse(LineFit.replaceable(true, 0.0, null))
        assertFalse(LineFit.replaceable(true, 3.0, 3.0))
        assertFalse(LineFit.replaceable(false, 5.0, 3.0))
    }

    @Test fun aBigShiftNeedsTwoAndAHalfTimesTheRunnerUp() {
        val a = starts.take(30)
        val refs = a.map { it + 71.3 }
        assertEquals(71.3, requireNotNull(LineFit.fit(refs, a)), 0.11)
        assertNull("a second offset with half the hits", LineFit.fit(a.take(16).map { it + 71.3 } + a.drop(16).take(8).map { it + 40.0 }, a))
    }

    @Test fun onlyANudgeOverOneSecondIsAHandShift() {
        assertFalse(AloneStream.isHand(0.5))
        assertFalse(AloneStream.isHand(-1.0))
        assertTrue(AloneStream.isHand(-1.5))
        assertFalse(AloneStream.isHand((1..10).fold(0f) { s, _ -> (s + -0.1).toFloat() }.toDouble()))
        assertTrue(AloneStream.isHand(1.1))
    }

    @Test fun oldBigSavedOffsetsAreDroppedUnlessHandMade() {
        val all = mapOf("alone_off_k:1:1|a.mkv" to 71.3f, "alone_off_k:1:2|b.mkv" to 71.3f, "alone_off_k:1:2|b.mkv|hand" to true,
            "alone_off_k:1:3" to 2.4f, "alone_off_k:1:4" to -80.1f, "alone_file_x" to "a.mkv")
        assertEquals(listOf("alone_off_k:1:1|a.mkv", "alone_off_k:1:4").sorted(), AloneStream.staleOffsets(all).sorted())
    }
}
