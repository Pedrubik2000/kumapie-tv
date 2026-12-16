package io.github.pedrubik2000.kumapie.mobile.ui

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class ArtFocusTest {
    private val sky = 0xFF3060C0.toInt()
    private val skin = 0xFFF8D8C0.toInt()
    private val ink = 0xFF202020.toInt()

    private fun art(w: Int, h: Int, cx: Int, cy: Int): IntArray = IntArray(w * h) { i ->
        val x = i % w
        val y = i / w
        val dx = x - cx
        val dy = y - cy
        when {
            dx * dx + dy * dy > 100 -> sky
            (x + y) % 4 == 0 -> ink
            else -> skin
        }
    }

    @Test
    fun wideArtMovesToTheFace() {
        val right = ArtFocus.bias(art(128, 32, 110, 16), 128, 32, 1.6f, true)
        val left = ArtFocus.bias(art(128, 32, 16, 16), 128, 32, 1.6f, true)
        assertTrue(right.x > 0.8f)
        assertTrue(left.x < 0.2f)
    }

    @Test
    fun tallArtMovesToTheFace() {
        val top = ArtFocus.bias(art(128, 256, 64, 30), 128, 256, 1.6f, true)
        assertTrue(top.y < 0.2f)
    }

    @Test
    fun noFaceKeepsTheUpperMiddle() {
        val none = ArtFocus.bias(IntArray(128 * 40) { sky }, 128, 40, 1.6f, true)
        assertEquals(0.5f, none.x)
        assertEquals(0.3f, none.y)
    }

    @Test
    fun barFillsByTheUsualTimeAndNeverEnds() {
        assertEquals(0.45f, WaitClock.fill(5_000, 10_000), 0.001f)
        assertTrue(WaitClock.fill(60_000, 10_000) < 1f)
    }
}
