package io.github.pedrubik2000.kumapie.ui

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.Color

object Colors {
    var background = Color(0xFF1D1B26)
    var surface = Color(0xFF2A2734)
    var accent by mutableStateOf(Color(0xFFC98A4B))
    var picked: Color? = null
    var pickedSoft = false
    var text = Color(0xFFF2F0F7)
    var dim = Color(0xFFA9A4B8)
    val learning = Color(0xFFFFAA4D)
    val unknown = Color(0xFFFF6B6B)
    val due = Color(0xFF7CC47F)
    val mined = Color(0xFF6FA8FF)
    val levelZero = Color(0xFF7CC47F)
    var levelOne = Color(0xFFE6C463)
    val ratingHard = Color(0xFFB9B5C6)
}

fun block(percent: Int): Color = Colors.text.copy(alpha = percent / 100f)

class AccentPreset(val key: String, val name: String, val color: Color)

val AccentPresets = listOf(
    AccentPreset("orange", "Signal orange", Color(0xFFFF7A1A)),
    AccentPreset("paper", "Paper", Color(0xFFEDE5D3)),
    AccentPreset("pink", "Signal pink", Color(0xFFFF4FA0)),
    AccentPreset("amber", "Amber", Color(0xFFFFB020)),
)

fun accentPreset(key: String) = AccentPresets.firstOrNull { it.key == key } ?: AccentPresets.first()

fun wordColor(state: String?, known: Color = Colors.text): Color = when (state) {
    "u", "l" -> Colors.unknown
    "d" -> Colors.due
    "b" -> Colors.mined
    else -> known
}

fun heat(seconds: Double): Color {
    val m = seconds / 60
    return when {
        m < 1 -> Colors.surface
        m < 5 -> Colors.accent.copy(alpha = 0.3f)
        m < 15 -> Colors.accent.copy(alpha = 0.5f)
        m < 30 -> Colors.accent.copy(alpha = 0.7f)
        m < 60 -> Colors.accent.copy(alpha = 0.85f)
        else -> Colors.accent
    }
}

fun pickedStyle(color: Color) = if (Colors.pickedSoft) androidx.compose.ui.text.SpanStyle(color = color, background = Color.White.copy(alpha = 0.22f))
    else androidx.compose.ui.text.SpanStyle(color = Color.Black, background = Colors.picked ?: color)
