package io.github.pedrubik2000.kumapie.data

object Playable {
    val device = setOf("avc", "hevc10", "av1", "avc10", "4k")
    const val narrow = false
    fun missing(name: String, has: Set<String> = device): List<String> = emptyList()
    fun weight(name: String, narrow: Boolean = false): Int = 0
}
