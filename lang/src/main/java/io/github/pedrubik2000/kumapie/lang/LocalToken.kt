package io.github.pedrubik2000.kumapie.lang

import java.io.File
import java.security.MessageDigest
import java.security.SecureRandom

object LocalToken {
    fun read(file: File): String = synchronized(this) {
        file.takeIf { it.isFile }?.readText()?.trim()?.takeIf { it.length == 64 }
            ?: ByteArray(32).also { SecureRandom().nextBytes(it) }.joinToString("") { "%02x".format(it) }.also { file.parentFile?.mkdirs(); file.writeText(it) }
    }

    fun ok(token: String, given: String?): Boolean = given != null && MessageDigest.isEqual(token.toByteArray(), given.trim().toByteArray())
}
