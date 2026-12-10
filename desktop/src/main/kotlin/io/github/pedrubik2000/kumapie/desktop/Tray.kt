package io.github.pedrubik2000.kumapie.desktop

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.painter.Painter
import com.sun.jna.platform.win32.Advapi32Util
import com.sun.jna.platform.win32.WinReg

object Background {
    private const val KEY = "keep_syncing_closed"
    private const val RUN = """Software\Microsoft\Windows\CurrentVersion\Run"""
    private const val NAME = "kumapie"
    private val prefs = android.content.Context().getSharedPreferences("kumapie", 0)

    var on by mutableStateOf(prefs.getBoolean(KEY, false))
        private set

    fun flip() {
        on = !on
        prefs.edit().putBoolean(KEY, on).apply()
        runCatching { startWithWindows(on) }.onFailure { android.util.Log.w("kumapie", "start with Windows: $it") }
    }

    private fun startWithWindows(yes: Boolean) {
        val exe = ProcessHandle.current().info().command().orElse(null)?.takeIf { it.endsWith("kumapie.exe", ignoreCase = true) }
        if (yes && exe != null) Advapi32Util.registrySetStringValue(WinReg.HKEY_CURRENT_USER, RUN, NAME, "\"$exe\" --tray")
        else if (Advapi32Util.registryValueExists(WinReg.HKEY_CURRENT_USER, RUN, NAME)) Advapi32Util.registryDeleteValue(WinReg.HKEY_CURRENT_USER, RUN, NAME)
    }
}

object TrayIcon : Painter() {
    override val intrinsicSize = Size(32f, 32f)
    override fun DrawScope.onDraw() {
        drawRect(Look.accent)
        drawRect(androidx.compose.ui.graphics.Color.Black, topLeft = androidx.compose.ui.geometry.Offset(size.width * 0.3f, size.height * 0.2f),
            size = Size(size.width * 0.14f, size.height * 0.6f))
    }
}
