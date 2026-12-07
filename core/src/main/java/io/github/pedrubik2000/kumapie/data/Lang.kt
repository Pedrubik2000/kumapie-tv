package io.github.pedrubik2000.kumapie.data

import io.github.pedrubik2000.kumapie.i18n.tr
import java.util.Locale

data class Lang(
    val code: String,
    val name: String,
    val locale: Locale,
    val noteTypes: List<String>,
    val deck: String,
    val tagPrefix: String,
) {
    fun tag(name: String) = "$tagPrefix::$name"

    val translation: String get() = speaker
    val translationName: String get() = if (speaker == "es") "Spanish" else "English"

    val displayName: String get() = tr(name)
    val translationDisplayName: String get() = tr(translationName)

    companion object {
        val JAPANESE = Lang("ja", "Japanese", Locale.JAPAN, listOf("🐻 Japanese", "🇯🇵 MvJ+"), "Japanese Mined", "_ja")
        val ALL = listOf(JAPANESE)
        val SHOWN = listOf(JAPANESE)

        @Volatile var speaker: String = "en"

        fun of(code: String?): Lang = ALL.firstOrNull { it.code == code } ?: JAPANESE
    }
}
