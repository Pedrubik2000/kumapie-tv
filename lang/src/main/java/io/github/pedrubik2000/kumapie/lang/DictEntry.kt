package io.github.pedrubik2000.kumapie.lang

data class DictEntry(
    val word: String,
    val pos: String,
    val head: String,
    val ipa: String,
    val senses: List<Sense>,
    val online: Boolean = false,
    val dict: String = "",
)

data class Sense(val gloss: String, val tags: String, val examples: List<Pair<String, String>>)
