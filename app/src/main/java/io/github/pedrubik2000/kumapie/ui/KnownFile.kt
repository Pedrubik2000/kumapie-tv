package io.github.pedrubik2000.kumapie.ui

import io.github.pedrubik2000.kumapie.data.Multipart

internal fun knownFileWords(body: ByteArray, type: String): Set<String> {
    val (name, bytes) = Multipart.file(body, type) ?: return emptySet()
    if (!name.endsWith(".csv", true) && !name.endsWith(".txt", true)) return emptySet()
    val text = runCatching { bytes.decodeToString(throwOnInvalidSequence = true) }.getOrNull() ?: return emptySet()
    if ('\u0000' in text) return emptySet()
    return text.lineSequence().map { it.removePrefix("\uFEFF").split(',', '\t') }
        .filterNot { it.size > 1 && it.last().trim().toIntOrNull() == null }
        .map { it.first().trim().trim('"') }.filter { it.isNotEmpty() && !it.startsWith("#") }.toSet()
}
