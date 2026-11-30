package io.github.pedrubik2000.kumapie.ui

import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontVariation
import androidx.compose.ui.text.font.FontWeight
import io.github.pedrubik2000.kumapie.core.R

object LookFonts {
    private fun grotesk(weight: FontWeight) =
        Font(R.font.spacegrotesk, weight, FontStyle.Normal, variationSettings = FontVariation.Settings(weight, FontStyle.Normal))

    val ui = FontFamily(grotesk(FontWeight.Normal), grotesk(FontWeight.Medium), grotesk(FontWeight.SemiBold), grotesk(FontWeight.Bold))
    val mono = FontFamily(Font(R.font.spacemono_regular, FontWeight.Normal), Font(R.font.spacemono_bold, FontWeight.Bold))
    val jp = FontFamily(Font(R.font.zenkaku_medium, FontWeight.Normal), Font(R.font.zenkaku_medium, FontWeight.Medium),
        Font(R.font.zenkaku_bold, FontWeight.Bold))
}
