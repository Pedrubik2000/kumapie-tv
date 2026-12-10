package io.github.pedrubik2000.kumapie.lang

object SeriesCharacterIds {
    const val TITLE = "kumapie series characters · al:"
    const val ANY = 0

    fun idOf(title: String) = title.takeIf { it.startsWith(TITLE) }?.removePrefix(TITLE)?.substringBefore(' ')?.toIntOrNull()
}
