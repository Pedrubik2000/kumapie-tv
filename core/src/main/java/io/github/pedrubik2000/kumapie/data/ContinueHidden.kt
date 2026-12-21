package io.github.pedrubik2000.kumapie.data

import android.content.SharedPreferences
import org.json.JSONObject
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import io.github.pedrubik2000.kumapie.i18n.Tr
import java.util.Locale

object ContinueHidden {
    const val PREFIX = "continue_removed_"
    private const val OLD = "continue_hidden_"
    private const val WEEK_S = 7 * 86400L

    fun read(prefs: SharedPreferences): Map<String, Long> {
        moveOld(prefs)
        return prefs.all.mapNotNull { (k, v) -> if (k.startsWith(PREFIX)) (v as? String)?.toLongOrNull()?.let { k.removePrefix(PREFIX) to it } else null }.toMap()
    }

    fun hide(prefs: SharedPreferences, show: Show, episode: Episode, now: Long = System.currentTimeMillis() / 1000): Map<String, Long> {
        prefs.edit().putString(PREFIX + show.id, maxOf(now, episode.resumedAt).toString()).apply()
        return read(prefs)
    }

    fun unhide(prefs: SharedPreferences, id: String): Map<String, Long> {
        prefs.edit().remove(PREFIX + id).apply()
        return read(prefs)
    }

    fun shown(row: List<Pair<Show, Episode>>, hidden: Map<String, Long>): List<Pair<Show, Episode>> =
        if (hidden.isEmpty()) row else row.filter { (s, e) -> hidden[s.id]?.let { e.resumedAt > it } ?: true }

    private fun moveOld(prefs: SharedPreferences) {
        val text = prefs.getString(OLD, null) ?: return
        val old = runCatching { JSONObject(text).let { o -> o.keys().asSequence().associateWith { o.getLong(it) } } }.getOrDefault(emptyMap())
        val played = Addons.lastPlays(prefs.all)
        prefs.edit().apply {
            old.filter { (id, at) -> !prefs.contains(PREFIX + id) && (played[id] ?: 0L) <= at }.forEach { (id, at) -> putString(PREFIX + id, at.toString()) }
            remove(OLD)
        }.apply()
    }

    fun airsAt(mine: Mine?, s: Show, e: Episode, now: Long): Long? =
        if (s.kind != "stream") null else
        mine?.takeIf { it.nextEp > 0 && it.nextAt > now && (e.number ?: 0) >= it.nextEp }?.nextAt

    fun mineOf(byKitsu: Map<String, Mine>, s: Show): Mine? = s.id.takeIf { it.startsWith("kitsu:") }?.let { byKitsu[it.removePrefix("kitsu:")] }

    fun soonLast(row: List<Pair<Show, Episode>>, byKitsu: Map<String, Mine>, now: Long): List<Pair<Show, Episode>> =
        row.partition { (s, e) -> airsAt(mineOf(byKitsu, s), s, e, now) == null }.let { it.first + it.second }

    fun row(shows: List<Show>, streams: List<Pair<Show, Episode>>, hidden: Map<String, Long>, mines: List<Mine>,
            now: Long = System.currentTimeMillis() / 1000): List<Pair<Show, Episode>> =
        mines.associateBy { it.kitsuId }.let { byKitsu ->
            soonLast(shown(continueRow(shows, streams), hidden).filterNot { (s, _) -> mineOf(byKitsu, s)?.finished == true }, byKitsu, now)
        }

    fun airsText(at: Long, now: Long, zone: ZoneId = ZoneId.systemDefault(), locale: Locale = Tr.locale): String =
        DateTimeFormatter.ofPattern(if (at - now < WEEK_S) "EEE HH:mm" else "d MMM HH:mm", locale).format(Instant.ofEpochSecond(at).atZone(zone))
}
