package io.github.pedrubik2000.kumapie.desktop

import kotlin.test.Test
import kotlin.test.assertEquals

class EnglishLiftTest {
    @Test fun fullFrameClearsTheBottomFifth() = assertEquals(1080 * 0.22f - 40f, englishLift(1920f, 1080f, 1920, 1080, 1f, 0).value, 0.5f)

    @Test fun letterboxAddsTheBlackBar() = assertEquals(140f + 800 * 0.22f - 40f, englishLift(1920f, 1080f, 1920, 800, 1f, 0).value, 0.5f)

    @Test fun higherChosenPositionWins() = assertEquals(1080 * 0.3f, englishLift(1920f, 1080f, 1920, 1080, 1f, 2).value, 0.5f)

    @Test fun densityScales() = assertEquals(1080 * 0.22f / 2f - 40f, englishLift(1920f, 1080f, 1920, 1080, 2f, 0).value, 0.5f)

    @Test fun startFailureNamesTheRootCause() {
        assertEquals("UnsatisfiedLinkError: no jcef", startReason(ExceptionInInitializerError(UnsatisfiedLinkError("no jcef"))))
        assertEquals("NullPointerException", startReason(RuntimeException(NullPointerException())))
    }
}
