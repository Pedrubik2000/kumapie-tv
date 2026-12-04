package io.github.pedrubik2000.kumapie.ui

import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.intl.LocaleList
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.googlefonts.Font
import androidx.compose.ui.text.googlefonts.GoogleFont
import io.github.pedrubik2000.kumapie.core.R

/**
 * Fonts for Japanese subtitles (user, 2026-10-16), from Google Fonts: Play services downloads one the first time it is
 * drawn and keeps it, so the APK stays small and it works offline after. Until it is there, the system font shows.
 */
object JapaneseFonts {
    /** "" = the built-in Noto Serif JP (DESIGN.md default), SYSTEM = the system's; then gothic, rounded, mincho, handwriting, playful, pixel. */
    val NAMES = listOf(
        "", SYSTEM, "Noto Sans JP", "Zen Kaku Gothic New", "M PLUS Rounded 1c", "Zen Maru Gothic", "Kosugi Maru",
        "Shippori Mincho", "Sawarabi Mincho", "Klee One", "Kiwi Maru", "Yomogi",
        "Hachi Maru Pop", "Dela Gothic One", "DotGothic16",
    )

    /** A line to see a font by. */
    const val SAMPLE = "日本語の字幕：がんばろう！"

    val provider = GoogleFont.Provider(
        providerAuthority = "com.google.android.gms.fonts",
        providerPackage = "com.google.android.gms",
        certificates = R.array.com_google_android_gms_fonts_certs,
    )
    private val families = HashMap<String, FontFamily>()

    /** [name]'s family (regular and bold): the built-in Mincho for "", null for [SYSTEM]. */
    fun family(name: String): FontFamily? = when (name) {
        "" -> LookFonts.jpBig
        SYSTEM -> null
        else -> families.getOrPut(name) { FontFamily(Font(GoogleFont(name), provider), Font(GoogleFont(name), provider, FontWeight.Bold)) }
    }

    const val SYSTEM = "system"

    /** What Settings shows for [name]. */
    fun label(name: String): String = when (name) {
        "" -> io.github.pedrubik2000.kumapie.i18n.tr("Mincho (default)")
        SYSTEM -> io.github.pedrubik2000.kumapie.i18n.tr("System font")
        else -> name
    }

    /** Kanji in their Japanese shapes: Android picks them by the text's locale, so a TV not set to Japanese draws Chinese ones. */
    val LOCALE = LocaleList("ja-JP")
}

/** [content]'s text in Japanese glyphs when [on] (a Japanese episode): see [JapaneseFonts.LOCALE]. */
@Composable
fun JapaneseText(on: Boolean, content: @Composable () -> Unit) =
    if (on) CompositionLocalProvider(LocalTextLocale provides JapaneseFonts.LOCALE, content = content) else content()
