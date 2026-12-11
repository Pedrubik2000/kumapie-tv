package io.github.pedrubik2000.kumapie.desktop

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.setValue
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
    private var held: java.nio.channels.FileLock? = null
    private val door = File(android.content.Context.dataDir, "instance.door")

    fun first(): Boolean {
        val file = File(android.content.Context.dataDir, "instance.lock").apply { parentFile.mkdirs() }
        val lock = runCatching { FileChannel.open(file.toPath(), StandardOpenOption.CREATE, StandardOpenOption.WRITE).tryLock() }.getOrNull()
        if (lock == null) {
            runCatching {
                val (port, token) = door.readText().split(' ', limit = 2)
                Socket(InetAddress.getLoopbackAddress(), port.toInt()).use { it.getOutputStream().write(token.toByteArray()) }
            }
            return false
        }
        held = lock
        val token = UUID.randomUUID().toString()
        val server = runCatching { ServerSocket(0, 5, InetAddress.getLoopbackAddress()) }
            .onFailure { android.util.Log.w("kumapie", "second-launch listener: $it") }.getOrNull() ?: return true
        door.writeText("${server.localPort} $token")
        Thread {
            server.use { s ->
                while (true) runCatching {
                    s.accept().use { c ->
                        c.soTimeout = 1_000
                        if (String(c.getInputStream().readNBytes(token.length)) == token) javax.swing.SwingUtilities.invokeLater { asked++ }
                    }
                }
            }
        }.apply { isDaemon = true }.start()
        return true
    }
}
