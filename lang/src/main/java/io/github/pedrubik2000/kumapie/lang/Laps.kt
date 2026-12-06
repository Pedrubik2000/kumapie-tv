package io.github.pedrubik2000.kumapie.lang

/** Named lap times for one log line: `laps("sync") { … }` … `"$laps"` = "sync 120, notes 840 ms". */
class Laps {
    private val parts = StringBuilder()
    private var at = android.os.SystemClock.elapsedRealtime()

    inline operator fun <T> invoke(name: String, block: () -> T): T = block().also { mark(name) }

    fun mark(name: String) {
        val now = android.os.SystemClock.elapsedRealtime()
        parts.append(if (parts.isEmpty()) "" else ", ").append(name).append(' ').append(now - at)
        at = now
    }

    override fun toString() = "$parts ms"
}
