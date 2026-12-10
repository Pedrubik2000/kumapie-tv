package io.github.pedrubik2000.kumapie.lang

interface Model {
    val label: String
    val name: String
    val about: String
    val downloadText: String
    val isReady: Boolean
    fun download()
    fun state(): kotlinx.coroutines.flow.Flow<String?>
}
