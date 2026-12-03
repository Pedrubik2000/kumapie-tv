package io.github.pedrubik2000.kumapie.ui

import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontVariation
import androidx.compose.ui.text.font.FontWeight
import io.github.pedrubik2000.kumapie.core.R

object LookFonts {
    private fun variable(res: Int, weight: FontWeight) =
        Font(res, weight, FontStyle.Normal, variationSettings = FontVariation.Settings(weight, FontStyle.Normal))

    val ui = FontFamily(variable(R.font.inter, FontWeight.Normal), variable(R.font.inter, FontWeight.Medium), variable(R.font.inter, FontWeight.SemiBold),
        variable(R.font.inter, FontWeight.Bold))
    val caps = FontFamily(variable(R.font.oswald, FontWeight.Normal), variable(R.font.oswald, FontWeight.Medium), variable(R.font.oswald, FontWeight.SemiBold),
        variable(R.font.oswald, FontWeight.Bold))
    val mono = FontFamily(Font(R.font.plexmono_medium, FontWeight.Normal), Font(R.font.plexmono_medium, FontWeight.Medium), Font(R.font.plexmono_medium, FontWeight.Bold))
    val jpBig = FontFamily(Font(R.font.notoserifjp_400, FontWeight.Normal), Font(R.font.notoserifjp_400, FontWeight.Medium),
        Font(R.font.notoserifjp_700, FontWeight.Bold))
}
