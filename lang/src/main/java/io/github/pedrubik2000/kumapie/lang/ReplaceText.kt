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
