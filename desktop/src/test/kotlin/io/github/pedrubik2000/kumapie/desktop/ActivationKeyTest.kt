package io.github.pedrubik2000.kumapie.desktop

import java.awt.event.KeyEvent
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class ActivationKeyTest {
    @Test
    fun everyHachidoriKeyNameMapsToItsAwtKey() {
        val expected = mapOf(
            "Shift" to KeyEvent.VK_SHIFT, "Control" to KeyEvent.VK_CONTROL, "Alt" to KeyEvent.VK_ALT, "Meta" to KeyEvent.VK_WINDOWS,
            "Space" to KeyEvent.VK_SPACE, "Enter" to KeyEvent.VK_ENTER, "Escape" to KeyEvent.VK_ESCAPE, "Backspace" to KeyEvent.VK_BACK_SPACE,
            "Delete" to KeyEvent.VK_DELETE, "Tab" to KeyEvent.VK_TAB, "ArrowUp" to KeyEvent.VK_UP, "ArrowLeft" to KeyEvent.VK_LEFT,
            "Home" to KeyEvent.VK_HOME, "End" to KeyEvent.VK_END, "PageUp" to KeyEvent.VK_PAGE_UP, "PageDown" to KeyEvent.VK_PAGE_DOWN,
            "Insert" to KeyEvent.VK_INSERT, "A" to KeyEvent.VK_A, "7" to KeyEvent.VK_7, "F5" to KeyEvent.VK_F5, "F24" to KeyEvent.VK_F24,
            "-" to KeyEvent.VK_MINUS, "\\" to KeyEvent.VK_BACK_SLASH, "/" to KeyEvent.VK_SLASH, "," to KeyEvent.VK_COMMA,
        )
        expected.forEach { (name, code) -> assertEquals(code, keyCodeOf(name), name) }
        assertNull(keyCodeOf("MouseRight"))
    }
}
