package io.github.pedrubik2000.kumapie.data

import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue

data class SubtitleStyle(
    val size: Int = 100,
    val bold: Boolean? = null,
    val color: Int = 0,
    val border: Int? = null,
    val shadow: Int = 0,
    val position: Int = 0,
    val spacing: Int = 1,
    val box: Int? = null,
    val english: Int = DEFAULT_ENGLISH,
) {
    fun boldOn(tv: Boolean) = bold ?: tv

    fun borderDp(tv: Boolean) = border ?: if (tv) 3 else 0

    fun boxIndex(tv: Boolean) = box ?: if (tv) 0 else 2

    fun summary(font: String) = "$font · $size%"

    fun encode() = listOf(size, bold?.let { if (it) 1 else 0 } ?: "-", color, border ?: "-", shadow, position, spacing, box ?: "-", english).joinToString(",")

    companion object {
        const val DEFAULT_ENGLISH = 72
        val SIZES = (70..150 step 10).toList()
        val BORDERS = listOf(0, 1, 2, 3, 4, 6)
        val ENGLISH = listOf(60, 70, DEFAULT_ENGLISH, 80, 90, 100, 110, 120)
        val SPACING = listOf(0.9f, 1f, 1.2f)
        val LIFT = listOf(0f, 0.15f, 0.3f)

        fun decode(text: String?): SubtitleStyle {
            val p = text.orEmpty().split(',')
            val base = SubtitleStyle()
            if (p.size != 9) return base
            fun int(i: Int) = p[i].toIntOrNull()
            return SubtitleStyle(
                size = int(0)?.takeIf { it in SIZES } ?: base.size,
                bold = int(1)?.let { it == 1 },
                color = int(2)?.takeIf { it in 0..2 } ?: 0,
                border = int(3)?.takeIf { it in BORDERS },
                shadow = int(4)?.takeIf { it in 0..2 } ?: 0,
                position = int(5)?.takeIf { it in 0..2 } ?: 0,
                spacing = int(6)?.takeIf { it in 0..2 } ?: 1,
                box = int(7)?.takeIf { it in 0..2 },
                english = int(8)?.takeIf { it in ENGLISH } ?: DEFAULT_ENGLISH,
            )
        }

        fun pick(count: Int, index: Int, by: Int, wrap: Boolean) = if (wrap) (index + by).mod(count) else (index + by).coerceIn(0, count - 1)
    }
}

object SubtitleStyleChanges {
    var tick by androidx.compose.runtime.mutableIntStateOf(0)
}
