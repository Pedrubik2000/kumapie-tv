package io.github.pedrubik2000.kumapie

import android.content.Context
import android.content.SharedPreferences
import android.os.SystemClock
import io.github.pedrubik2000.kumapie.data.Episode
import io.github.pedrubik2000.kumapie.data.fileUsed

private const val BUSY_MS = 2_000L
private var startedAt = -BUSY_MS

internal fun playOrOpen(context: Context, prefs: SharedPreferences, e: Episode, open: () -> Unit) {
    val now = SystemClock.uptimeMillis()
    if (now - startedAt < BUSY_MS) return
    val query = prefs.fileUsed(e.id) ?: return open()
    startedAt = now
    context.startActivity(StreamActivity.intent(context, query))
}

internal fun streamStart(query: Map<String, String>, prefs: SharedPreferences, replayAt: Double?): io.github.pedrubik2000.kumapie.data.StreamStart {
    val url = query["url"].orEmpty()
    return if (replayAt != null && url.isNotEmpty()) io.github.pedrubik2000.kumapie.data.StreamStart.Alone(url, replayAt)
    else io.github.pedrubik2000.kumapie.data.StreamStart.of(query, prefs)
}
