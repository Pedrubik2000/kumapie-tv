package io.github.pedrubik2000.kumapie.lang

import io.github.pedrubik2000.kumapie.i18n.tr
import kumahub.srs.SyncProtocol

/** The newest reading place of a title across the devices' progress parts, as one dim line for its page (read-only: never written back). */
object ReadPlaceLine {
    /** [keys]: the item keys to try in order (`SyncProtocol.itemKey`); null when no device has a place for any of them. */
    fun of(progress: org.json.JSONObject, keys: List<String>, now: Long = System.currentTimeMillis(), labels: org.json.JSONObject? = null): String? {
        val m = SyncProtocol.merged(progress)
        val (n, manga) = keys.firstNotNullOfOrNull { k -> (m.read[k] ?: m.books[k])?.let { it to (k in m.read) } } ?: return null
        val p = n.place
        val where = if (manga) {
            val v = p.optDouble("vol").takeUnless { it.isNaN() } ?: return null // a place without a volume says nothing
            val vol = if (v == Math.rint(v)) v.toInt().toString() else v.toString()
            val pages = p.optInt("pages").takeIf { it > 0 }
            listOf(tr("vol %s", vol), if (pages != null) tr("p %1\$d / %2\$d", p.optInt("page") + 1, pages) else tr("p %d", p.optInt("page") + 1)).joinToString(", ")
        } else p.optLong("len").takeIf { it > 0 }?.let { "${p.optLong("pos") * 100 / it}%" } ?: tr("%d characters in", p.optLong("pos"))
        val at = p.optLong("at")
        val ago = (now - SyncProtocol.toMs(at)) / 60_000
        val whenText = when { at <= 0 -> null; ago < 1 -> tr("just now"); ago < 120 -> tr("%d min ago", ago); ago < 2880 -> tr("%d h ago", ago / 60); else -> tr("%d days ago", ago / 1440) }
        val app = n.device.substringBefore(' ').takeIf { it == SyncProtocol.KUMAHON || it == SyncProtocol.HOSHI }
        val model = if (app != null) n.device.removePrefix(app).trim() else n.device
        val shown = labels?.optString(n.device)?.ifBlank { null } ?: NAMES[model] ?: model.ifBlank { null }
        return listOfNotNull(if (app != null) tr("Read in %s", app) else tr("Read"), where, shown, whenText).joinToString(" · ")
    }

    /** Model codes in device names ("kumahon SM-T970") as people say them. */
    private val NAMES = mapOf("SM-T970" to "Tab S7+", "sdk_gphone64_x86_64" to "emulator")
}
