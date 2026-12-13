package io.github.pedrubik2000.kumapie.lang

import java.io.File
import java.nio.file.Files
import java.nio.file.StandardCopyOption

fun File.replaceText(text: String) {
    absoluteFile.parentFile?.mkdirs()
    val part = File("$path.part")
    java.io.FileOutputStream(part).use { it.write(text.toByteArray()); it.fd.sync() }
    Files.move(part.toPath(), toPath(), StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE)
}

fun <T> File.readParsed(tries: Int = 5, parse: (String) -> T): T? {
    if (!exists()) return null
    var last: Throwable? = null
    repeat(tries) { i ->
        runCatching { return parse(readText()) }.onFailure { last = it }
        if (i < tries - 1) Thread.sleep(100)
    }
    val keep = File("$path.unreadable-${System.currentTimeMillis()}")
    runCatching { copyTo(keep) }
    throw java.io.IOException("$name unreadable (copy kept as ${keep.name}): $last")
}
