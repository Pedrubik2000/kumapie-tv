package io.github.pedrubik2000.kumapie.lang

import io.github.pedrubik2000.kumapie.player.AudioJump
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

/** [AudioJump]: a forward leap of the audio seeks back once per spot; small or backward ones, and a repeat, play on. */
class AudioJumpTest {
    private fun jump() = AudioJump {}

    @Test fun firstLeapSeeksBackThenTheSameSpotPlaysOn() {
        val j = jump()
        assertEquals(474_660L, j.back(474_660, 198_020))
        assertNull(j.back(474_700, 198_020))
        assertEquals(900_000L, j.back(900_000, 30_000))
    }

    @Test fun smallOrBackwardLeapsPlayOn() {
        val j = jump()
        assertNull(j.back(10_000, 300))
        assertNull(j.back(10_000, -60_000))
    }
}
