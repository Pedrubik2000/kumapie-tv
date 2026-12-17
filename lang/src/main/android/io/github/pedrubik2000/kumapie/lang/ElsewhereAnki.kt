package io.github.pedrubik2000.kumapie.lang

import org.json.JSONObject
import java.io.File

class ElsewhereAnki(private val carded: File, private val device: () -> String) {
    @Volatile private var at = -1L
    @Volatile private var cached: Set<String> = emptySet()

    val words: Set<String> get() {
        val now = carded.lastModified()
        if (now != at) {
            cached = WordSync.anki(runCatching { JSONObject(carded.readText()) }.getOrNull(), device())
            at = now
        }
        return cached
    }
}
