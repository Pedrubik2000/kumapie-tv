package io.github.pedrubik2000.kumapie

import io.github.pedrubik2000.kumapie.data.Jimaku
import io.github.pedrubik2000.kumapie.player.JimakuFix
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class JimakuFixTest {
    @Test fun failureSaysItsMessage() = assertEquals("HTTP 401", JimakuFix.reason("X", 3, Result.failure(RuntimeException("HTTP 401"))))

    @Test fun emptySaysWhyForTheEpisode() = assertEquals("Jimaku has no Japanese subtitles for X episode 3", JimakuFix.reason("X", 3, Result.success(emptyList())))

    @Test fun linesNeedNoReason() = assertNull(JimakuFix.reason("X", 3, Result.success(listOf(Jimaku.Line(0.0, 1.0, "a")))))
}
