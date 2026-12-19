package io.github.pedrubik2000.kumapie

import io.github.pedrubik2000.kumapie.data.SubtitleStyle
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class SubtitleStyleTest {
    @Test
    fun defaultsAreTodaysLookOnEachScreen() {
        val s = SubtitleStyle()
        assertEquals(100, s.size)
        assertEquals(72, s.english)
        assertTrue(s.boldOn(tv = true))
        assertFalse(s.boldOn(tv = false))
        assertEquals(3, s.borderDp(tv = true))
        assertEquals(0, s.borderDp(tv = false))
        assertEquals(0, s.boxIndex(tv = true))
        assertEquals(2, s.boxIndex(tv = false))
        assertEquals(1f, SubtitleStyle.SPACING[s.spacing], 0f)
        assertEquals(0f, SubtitleStyle.LIFT[s.position], 0f)
    }

    @Test
    fun stepsClampOrWrap() {
        assertEquals(0, SubtitleStyle.pick(9, 0, -1, wrap = false))
        assertEquals(8, SubtitleStyle.pick(9, 8, 1, wrap = false))
        assertEquals(0, SubtitleStyle.pick(9, 8, 1, wrap = true))
        assertEquals(8, SubtitleStyle.pick(9, 0, -1, wrap = true))
    }

    @Test
    fun savedTextComesBackAndBadTextIsTheDefault() {
        val s = SubtitleStyle(size = 130, color = 2, border = 6, position = 2, box = 1)
        assertEquals(s, SubtitleStyle.decode(s.encode()))
        assertEquals(s, SubtitleStyle.decode(s.copy(bold = true, shadow = 1, spacing = 2, english = 90).encode()))
        assertEquals(SubtitleStyle(), SubtitleStyle.decode(SubtitleStyle().encode()))
        assertEquals(SubtitleStyle(), SubtitleStyle.decode("nonsense"))
        assertEquals(SubtitleStyle(), SubtitleStyle.decode(null))
        assertEquals(100, SubtitleStyle.decode("999,-,0,-,0,0,1,-,72").size)
    }

    @Test
    fun summaryNamesFontAndSize() {
        assertEquals("Shippori Mincho · 110%", SubtitleStyle(size = 110).summary("Shippori Mincho"))
    }
}
