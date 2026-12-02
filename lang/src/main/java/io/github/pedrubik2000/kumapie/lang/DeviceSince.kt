package io.github.pedrubik2000.kumapie.lang

import io.github.pedrubik2000.kumapie.lang.DeviceFile.objects
import org.json.JSONArray
import org.json.JSONObject

/** A kumapie client's `since` with its hub ([DeviceSync.exchange]): what it asks for (newer events and parts) and what it uploads (newer events, parts the hub lacks). */
internal object DeviceSince {
    /**
     * The `since` to send [hub]: the `seq` and part versions of its last fully applied answer (saved by [sinceSaved]), so it answers
     * only newer events and parts. None without our events.json: a client keeps every event it got there (not only its own keys'),
     * which is what makes a partial answer enough; a lost events.json must get everything again. The part versions only while we
     * still [hold] every part they list ("p:<device>" / "c:<device>"): a part lost here (back from the PC, an unreadable file) would
     * otherwise never be sent again, so then no versions (every part comes again).
     */
    internal fun sinceFor(saved: JSONObject?, hub: String, haveEvents: Boolean, hold: (String) -> Boolean = { true }): JSONObject? =
        saved?.takeIf { haveEvents && it.optString("hub") == hub && it.has("epoch") }?.let { s ->
            JSONObject().put("epoch", s.getString("epoch")).put("seq", s.getLong("seq"))
                .apply { s.optJSONObject("parts")?.takeIf { p -> p.keys().asSequence().all(hold) }?.let { put("parts", it) } }
        }

    /** [upto] = (cut, [older] of the events the hub surely holds): it holds every event older than cut, see [eventsToSend]. */
    internal fun sinceSaved(answer: JSONObject, hub: String, upto: Pair<Long, String>? = null): JSONObject? = answer.optJSONObject("seq")?.let { q ->
        JSONObject().put("hub", hub).put("epoch", q.getString("epoch")).put("seq", q.getLong("top")).put("parts", answer.optJSONObject("parts") ?: JSONObject())
            .apply { upto?.let { (cut, n) -> put("upto", cut).put("older", n) } }
    }

    /** The events in [all] older than [cut] (an event's id comes from its review time: [idAt]) as "count:sum of ids": one appearing or going changes it. */
    internal fun older(all: JSONArray, cut: Long): String = (0 until all.length()).map { all.getJSONObject(it).getLong("id") }.filter { it < cut }.let { "${it.size}:${it.sum()}" }

    /**
     * The events to upload: from [saved]'s `upto` on only, while the hub holds every older one: [since] is sent (same hub and epoch)
     * and no older event appeared here since (an import with old ids, a deleted card): else all of them, as before.
     */
    internal fun eventsToSend(all: JSONArray, saved: JSONObject?, since: JSONObject?): JSONArray {
        val cut = saved?.optLong("upto", 0L)?.takeIf { it > 0 && since != null && older(all, it) == saved.optString("older") } ?: return all
        return JSONArray(all.objects().filter { it.getLong("id") >= cut })
    }

    /** [all]'s parts the hub doesn't list in [have] ("<tag>:<device>"), plus [own]: a new map, the parts themselves untouched. */
    internal fun onlyNew(all: JSONObject?, tag: String, have: JSONObject, own: String): JSONObject = JSONObject().apply {
        all?.keys()?.forEach { k -> if (k == own || !have.has("$tag:$k")) put(k, all.get(k)) }
    }

    /** The smallest event id made at [ms]: ids are ms * 1000 + a random 0-999 (kumahub Srs.newId). */
    fun idAt(ms: Long): Long = kumahub.srs.Srs.newId(ms) / 1000 * 1000

    /** An upload's cut is this long before the payload is built: a review saved while it was read is sent again next time (union by id). */
    const val UPLOAD_MARGIN_MS = 10 * 60_000L

    /** What an upload leaves out while it is the same as in the last fully applied sync (the hub keeps the last it got; missing = unchanged). */
    private val SAME = listOf("known", "personal", "streams", "fsrs")

    /** A digest of each of [pay]'s [SAME] values and of our own progress part ("p") and carded entry ("c"). */
    fun digests(pay: JSONObject, me: String): JSONObject = JSONObject().apply {
        SAME.forEach { k -> pay.opt(k)?.let { put(k, digest(it)) } }
        pay.optJSONObject("progress")?.opt(me)?.let { put("p", digest(it)) }
        pay.optJSONObject("carded")?.opt(me)?.let { put("c", digest(it)) }
    }

    /** Leaves out of [pay] each value whose digest in [now] is the one in [old]; true when something was left out. Its progress / carded maps must be its own. */
    fun dropSame(pay: JSONObject, me: String, now: JSONObject, old: JSONObject?): Boolean {
        if (old == null) return false
        val same = now.keys().asSequence().filter { now.getString(it) == old.optString(it, "") }.toList()
        same.forEach { k -> when (k) { "p" -> pay.optJSONObject("progress")?.remove(me); "c" -> pay.optJSONObject("carded")?.remove(me); else -> pay.remove(k) } }
        return same.isNotEmpty()
    }

    private fun digest(v: Any): String = java.security.MessageDigest.getInstance("SHA-1").digest(v.toString().toByteArray()).joinToString("") { "%02x".format(it) }
}
