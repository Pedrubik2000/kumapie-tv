package io.github.pedrubik2000.kumapie.desktop

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.setValue
import io.github.pedrubik2000.kumapie.data.AnimeLink
import java.io.File
import java.net.InetAddress
import java.net.ServerSocket
import java.net.Socket
import java.nio.channels.FileChannel
import java.nio.file.StandardOpenOption
import java.util.UUID

object Single {
    var asked by mutableIntStateOf(0)
        private set
    private const val LINK_MAX = 10
    private var held: java.nio.channels.FileLock? = null
    private val door = File(android.content.Context.dataDir, "instance.door")

    fun first(link: Int? = null): Boolean {
        val file = File(android.content.Context.dataDir, "instance.lock").apply { parentFile.mkdirs() }
        val lock = runCatching { FileChannel.open(file.toPath(), StandardOpenOption.CREATE, StandardOpenOption.WRITE).tryLock() }.getOrNull()
        if (lock == null) {
            runCatching {
                val (port, token) = door.readText().split(' ', limit = 2)
                com.sun.jna.Function.getFunction("user32", "AllowSetForegroundWindow").invokeInt(arrayOf(-1))
                Socket(InetAddress.getLoopbackAddress(), port.toInt()).use { it.getOutputStream().write((token + (link ?: "")).toByteArray()) }
            }
            return false
        }
        held = lock
        AnimeLink.asked = link
        val token = UUID.randomUUID().toString()
        val server = runCatching { ServerSocket(0, 5, InetAddress.getLoopbackAddress()) }
            .onFailure { android.util.Log.w("kumapie", "second-launch listener: $it") }.getOrNull() ?: return true
        door.writeText("${server.localPort} $token")
        Thread {
            server.use { s ->
                while (true) runCatching {
                    s.accept().use { c ->
                        c.soTimeout = 1_000
                        val said = String(c.getInputStream().readNBytes(token.length + LINK_MAX))
                        if (said.startsWith(token)) javax.swing.SwingUtilities.invokeLater {
                            said.removePrefix(token).toIntOrNull()?.let { AnimeLink.asked = it }
                            asked++
                        }
                    }
                }
            }
        }.apply { isDaemon = true }.start()
        return true
    }
}
