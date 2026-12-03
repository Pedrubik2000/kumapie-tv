package io.github.pedrubik2000.kumapie.ui

import androidx.compose.ui.graphics.Color

object DifficultyColours {
    val blue = Color(0xFF3F7FD6)
    val green = Color(0xFF2E9E5B)
    val lime = Color(0xFF6E9A1C)
    val orange = Color(0xFFD9741A)
    val red = Color(0xFFD33B3B)
    val purple = Color(0xFF8A47C9)
}

fun bandColour(band: Int): Color = when (band) {
    0 -> DifficultyColours.blue
    1 -> DifficultyColours.green
    2 -> DifficultyColours.lime
    3 -> DifficultyColours.orange
    4 -> DifficultyColours.red
    else -> DifficultyColours.purple
}
