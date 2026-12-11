package io.github.pedrubik2000.kumapie

import android.content.Context
import android.content.SharedPreferences
import android.os.SystemClock
import android.widget.Toast
import io.github.pedrubik2000.kumapie.data.Discovery
import io.github.pedrubik2000.kumapie.data.Episode
import io.github.pedrubik2000.kumapie.data.Show
import io.github.pedrubik2000.kumapie.data.fileUsed
import io.github.pedrubik2000.kumapie.data.streamFound
import io.github.pedrubik2000.kumapie.data.streamQuery
import io.github.pedrubik2000.kumapie.i18n.tr
import io.github.pedrubik2000.kumapie.lang.SharePeer
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch

private const val BUSY_MS = 2_000L
private var startedAt = -BUSY_MS
private var looking = false

internal fun playOrPick(context: Context, prefs: SharedPreferences, api: Discovery, s: Show, e: Episode, scope: CoroutineScope, open: () -> Unit) =
    playOrOpen(context, prefs, s, e, scope) {
        if (s.kind != "stream") return@playOrOpen open()
        if (looking) return@playOrOpen
        looking = true
        Toast.makeText(context, tr("Looking for a file…"), Toast.LENGTH_SHORT).show()
        scope.launch {
            val source = SharePeer.source(context, api)
            val query = source.lookup(streamFound(s, e), source.query(streamFound(s, e), e.id, streamQuery(s, e).getValue("title")))
            looking = false
            if (query != null) context.startActivity(StreamActivity.intent(context, query)) else open()
        }
    }

internal fun playOrOpen(context: Context, prefs: SharedPreferences, s: Show, e: Episode, scope: CoroutineScope, open: () -> Unit) {
    val now = SystemClock.uptimeMillis()
    if (now - startedAt < BUSY_MS) return
    startedAt = now
    scope.launch {
        val query = if (s.kind == "stream") SharePeer.source(context).let { it.nearby(it.query(streamFound(s, e), e.id, streamQuery(s, e).getValue("title"))) } else prefs.fileUsed(e.id)
        if (query == null) { startedAt = -BUSY_MS; open() } else context.startActivity(StreamActivity.intent(context, query))
    }
}

internal fun streamStart(query: Map<String, String>, prefs: SharedPreferences, replayAt: Double?): io.github.pedrubik2000.kumapie.data.StreamStart.Alone? {
    val url = query["url"].orEmpty()
    return if (replayAt != null && url.isNotEmpty()) io.github.pedrubik2000.kumapie.data.StreamStart.Alone(url, replayAt)
    else io.github.pedrubik2000.kumapie.data.StreamStart.of(query, prefs)
}
