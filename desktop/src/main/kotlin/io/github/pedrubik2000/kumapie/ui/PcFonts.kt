package io.github.pedrubik2000.kumapie.ui

import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.platform.Font

object LookFonts {
    private fun f(name: String, weight: FontWeight) = Font("font/$name.ttf", weight)
    private fun all(name: String) = FontFamily(listOf(FontWeight.Normal, FontWeight.Medium, FontWeight.SemiBold, FontWeight.Bold).map { f(name, it) })

    val ui = all("inter")
    val caps = all("oswald")
    val mono = FontFamily(f("plexmono_medium", FontWeight.Normal), f("plexmono_medium", FontWeight.Medium), f("plexmono_medium", FontWeight.Bold))
    val jpBig = FontFamily(f("notoserifjp_400", FontWeight.Normal), f("notoserifjp_400", FontWeight.Medium), f("notoserifjp_700", FontWeight.Bold))
}
