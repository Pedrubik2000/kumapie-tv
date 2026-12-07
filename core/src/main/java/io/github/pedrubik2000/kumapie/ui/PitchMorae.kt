package io.github.pedrubik2000.kumapie.ui

import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.text.BasicText
import androidx.compose.ui.text.TextStyle
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.sp

private fun high(i: Int, n: Int) = when (n) { 0 -> i > 0; 1 -> i == 0; else -> i in 1 until n }

@Composable
fun PitchMorae(morae: List<String>, downstep: Int?, font: FontFamily?, modifier: Modifier = Modifier, size: TextUnit = 16.sp, ink: Color = Colors.text) {
    Row(modifier) {
        morae.forEachIndexed { i, m ->
            val up = downstep != null && high(i, downstep)
            val drop = downstep != null && downstep > 0 && i == downstep - 1
            BasicText(m, style = TextStyle(color = ink, fontSize = size, fontWeight = FontWeight.Medium, fontFamily = font), modifier = Modifier.drawBehind {
                if (up) drawLine(ink, Offset(0f, 0f), Offset(this.size.width, 0f), 3f)
                if (drop) drawLine(ink, Offset(this.size.width, 0f), Offset(this.size.width, this.size.height * 0.45f), 3f)
            })
        }
    }
}
