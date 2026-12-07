package io.github.pedrubik2000.kumapie.data

interface Backend {
    suspend fun progress(episode: String, pos: Double, watched: Double, ranges: List<Span> = emptyList(), done: Boolean = false)

    suspend fun lookup(word: String, scene: String): Int

    suspend fun markKnown(word: String, known: Boolean, scene: String = ""): String

    fun wordAudio(surface: String, lang: String = "ja"): String

    fun speak(text: String) {}

    fun definitionAudio(scene: String, line: Int, word: String): String
}
