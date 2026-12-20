package io.github.pedrubik2000.kumapie.i18n

import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import java.util.Locale

object Tr {
    var spanish: Boolean by androidx.compose.runtime.mutableStateOf(false)
        private set

    fun use(choice: String) {
        spanish = when (choice) {
            "es" -> true
            "en" -> false
            else -> Locale.getDefault().language == "es"
        }
    }

    private val es: Map<String, String> by lazy {
        esCore + esHome + esPlayer + esSettings + esAdd + esOther + esTv + esNav + esHomeSort + esColour + esOnboarding +
            esOnbPhone + esOnbTv + esOnbSetup + esDesktop + esAllow + esCrash + esTorrent + esSettingsRows + esLibrary + esWords + esFinish
    }

    fun of(english: String): String = if (spanish) es[english] ?: english else english

    val locale: java.util.Locale get() = if (spanish) java.util.Locale("es") else java.util.Locale.ENGLISH
}

fun tr(english: String, vararg args: Any?): String {
    val t = Tr.of(english)
    return if (args.isEmpty()) t else String.format(t, *args)
}
