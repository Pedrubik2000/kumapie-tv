package io.github.pedrubik2000.kumapie.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.unit.dp

private val CREAM = Color(0xFFF5E9C8)
private val PALE_YELLOW = Color(0xFFFFF3A8)
private val BOXES = listOf(Color.Transparent, Color(0x66000000), Color(0xB3000000))

internal fun plainColor(index: Int): Color = when (index) {
    1 -> CREAM
    2 -> PALE_YELLOW
    else -> Colors.text
}

internal fun textShadow(index: Int): Shadow? = when (index) {
    1 -> Shadow(Color(0xCC000000), Offset(0f, 3f), 8f)
    2 -> Shadow(Color.Black, Offset(4f, 4f), 6f)
    else -> null
}

internal fun styleBox(index: Int): Modifier = if (index == 0) Modifier else Modifier.background(BOXES[index], RoundedCornerShape(12.dp))
