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

object Single {
    private const val PORT = 47824
    var asked by mutableIntStateOf(0)
        private set
    private var held: java.nio.channels.FileLock? = null

    fun first(): Boolean {
        val file = File(android.content.Context.dataDir, "instance.lock").apply { parentFile.mkdirs() }
        val lock = runCatching { FileChannel.open(file.toPath(), StandardOpenOption.CREATE, StandardOpenOption.WRITE).tryLock() }.getOrNull()
        if (lock == null) {
            runCatching { Socket(InetAddress.getLoopbackAddress(), PORT).use { it.getOutputStream().write(1) } }
            return false
        }
        held = lock
        Thread {
            runCatching {
                ServerSocket(PORT, 5, InetAddress.getLoopbackAddress()).use { s ->
                    while (true) s.accept().use { javax.swing.SwingUtilities.invokeLater { asked++ } }
                }
            }.onFailure { android.util.Log.w("kumapie", "second-launch listener: $it") }
        }.apply { isDaemon = true }.start()
        return true
    }
}
