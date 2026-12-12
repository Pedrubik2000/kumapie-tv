package io.github.pedrubik2000.kumapie.lang

import java.io.File
import java.nio.file.Files
import java.nio.file.StandardCopyOption
import java.security.MessageDigest
import java.security.SecureRandom

object LocalToken {
    private val HEX = Regex("[0-9a-f]{64}")

    private fun valid(raw: String): String? = raw.removePrefix("﻿").trim().lowercase().takeIf(HEX::matches)

    fun read(file: File, log: (String) -> Unit = {}): String = synchronized(this) {
        if (file.isFile) {
            val raw = file.readText()
            valid(raw)?.let { if (it != raw) log("local-token: extra characters around the token ignored"); return it }
            log("local-token: not a 64-hex token, made a new one")
        }
        val t = ByteArray(32).also { SecureRandom().nextBytes(it) }.joinToString("") { "%02x".format(it) }
        val tmp = File.createTempFile(".local-token.", ".part", file.absoluteFile.parentFile.apply { mkdirs() })
        try {
            tmp.writeText(t)
            Files.move(tmp.toPath(), file.toPath(), StandardCopyOption.ATOMIC_MOVE, StandardCopyOption.REPLACE_EXISTING)
        } finally { tmp.delete() }
        t
    }

    fun ok(token: String, given: String?): Boolean = given != null && MessageDigest.isEqual(token.toByteArray(), given.trim().lowercase().toByteArray())
}
