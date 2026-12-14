package io.github.pedrubik2000.kumapie.desktop

import io.github.pedrubik2000.kumapie.i18n.tr
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.padding
import androidx.compose.ui.unit.dp
import io.github.pedrubik2000.kumapie.ui.block
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray

internal object PcUpdate {
    private const val REPO = "Pedrubik2000/kumapie-tv"
    private const val DAY = 24 * 3_600_000L
    private const val CHECKED = "pc_update_checked"
    private const val LATEST = "pc_update_latest"

    val running: String? = System.getProperty("jpackage.app-version")
    var tag by mutableStateOf<String?>(null)

    val page get() = tag?.let { "https://github.com/$REPO/releases/tag/$it" }

    fun parts(v: String) = v.removePrefix("desktop-").split('.').map { it.toIntOrNull() ?: 0 }

    fun isNewer(remote: String, local: String): Boolean {
        val r = parts(remote)
        val l = parts(local)
        for (i in 0 until maxOf(r.size, l.size)) {
            val a = r.getOrElse(i) { 0 }
            val b = l.getOrElse(i) { 0 }
            if (a != b) return a > b
        }
        return false
    }

    fun newest(tags: List<String>, local: String): String? =
        tags.filter { it.startsWith("desktop-") }.fold(null as String?) { best, t -> if (best == null || isNewer(t, best)) t else best }
            ?.takeIf { isNewer(it, local) }

    suspend fun check(prefs: android.content.SharedPreferences, now: Long = System.currentTimeMillis()) {
        val local = running ?: return
        tag = prefs.getString(LATEST, null)?.takeIf { isNewer(it, local) }
        if (now - prefs.getLong(CHECKED, 0) < DAY) return
        val tags = runCatching { withContext(Dispatchers.IO) { fetch() } }.getOrNull() ?: return
        prefs.edit().putLong(CHECKED, now).apply()
        tag = newest(tags, local)
        prefs.edit().putString(LATEST, tag.orEmpty()).apply()
    }

    private fun fetch(): List<String> {
        val c = java.net.URL("https://api.github.com/repos/$REPO/releases?per_page=100").openConnection() as java.net.HttpURLConnection
        c.setRequestProperty("Accept", "application/vnd.github+json")
        c.connectTimeout = 8_000
        c.readTimeout = 15_000
        try {
            if (c.responseCode != 200) error("GitHub answered ${c.responseCode}")
            val all = JSONArray(c.inputStream.bufferedReader().use { it.readText() })
            return (0 until all.length()).map { all.getJSONObject(it) }.filter { !it.optBoolean("draft") && !it.optBoolean("prerelease") }.map { it.getString("tag_name") }
        } finally { c.disconnect() }
    }
}

@androidx.compose.runtime.Composable
internal fun UpdateBanner(modifier: androidx.compose.ui.Modifier) {
    val t = PcUpdate.tag ?: return
    Line(tr("kumapie %s for Windows is out · open the page", t.removePrefix("desktop-")), Look.mono.copy(color = Look.ink),
        modifier.padding(20.dp).background(block(8)).clicks { PcUpdate.page?.let(::browse) }.padding(horizontal = 14.dp, vertical = 8.dp))
}
