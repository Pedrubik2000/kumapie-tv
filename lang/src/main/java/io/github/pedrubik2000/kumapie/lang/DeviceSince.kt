package io.github.pedrubik2000.kumapie.lang

import io.github.pedrubik2000.kumapie.lang.DeviceFile.objects
import org.json.JSONArray
import org.json.JSONObject

internal object DeviceSince {
    internal fun sinceFor(saved: JSONObject?, hub: String, haveEvents: Boolean, hold: (String) -> Boolean = { true }): JSONObject? =
        saved?.takeIf { haveEvents && it.optString("hub") == hub && it.has("epoch") }?.let { s ->
            JSONObject().put("epoch", s.getString("epoch")).put("seq", s.getLong("seq"))
                .apply { s.optJSONObject("parts")?.takeIf { p -> p.keys().asSequence().all(hold) }?.let { put("parts", it) } }
        }

    internal fun sinceSaved(answer: JSONObject, hub: String, upto: Pair<Long, String>? = null): JSONObject? = answer.optJSONObject("seq")?.let { q ->
        JSONObject().put("hub", hub).put("epoch", q.getString("epoch")).put("seq", q.getLong("top")).put("parts", answer.optJSONObject("parts") ?: JSONObject())
            .apply { upto?.let { (cut, n) -> put("upto", cut).put("older", n) } }
    }

    internal fun older(all: JSONArray, cut: Long): String = (0 until all.length()).map { all.getJSONObject(it).getLong("id") }.filter { it < cut }.let { "${it.size}:${it.sum()}" }

    internal fun eventsToSend(all: JSONArray, saved: JSONObject?, since: JSONObject?): JSONArray {
        val cut = saved?.optLong("upto", 0L)?.takeIf { it > 0 && since != null && older(all, it) == saved.optString("older") } ?: return all
        return JSONArray(all.objects().filter { it.getLong("id") >= cut })
    }

    internal fun onlyNew(all: JSONObject?, tag: String, have: JSONObject, own: String): JSONObject = JSONObject().apply {
        all?.keys()?.forEach { k -> if (k == own || !have.has("$tag:$k")) put(k, all.get(k)) }
    }

    fun idAt(ms: Long): Long = kumahub.srs.Srs.newId(ms) / 1000 * 1000

    const val UPLOAD_MARGIN_MS = 10 * 60_000L

    private val SAME = listOf("known", "personal", "streams", "fsrs")

    fun digests(pay: JSONObject, me: String): JSONObject = JSONObject().apply {
        SAME.forEach { k -> pay.opt(k)?.let { put(k, digest(it)) } }
        pay.optJSONObject("progress")?.opt(me)?.let { put("p", digest(it)) }
        pay.optJSONObject("carded")?.opt(me)?.let { put("c", digest(it)) }
    }

    fun dropSame(pay: JSONObject, me: String, now: JSONObject, old: JSONObject?): Boolean {
        if (old == null) return false
        val same = now.keys().asSequence().filter { now.getString(it) == old.optString(it, "") }.toList()
        same.forEach { k -> when (k) { "p" -> pay.optJSONObject("progress")?.remove(me); "c" -> pay.optJSONObject("carded")?.remove(me); else -> pay.remove(k) } }
        return same.isNotEmpty()
    }

    private fun digest(v: Any): String = java.security.MessageDigest.getInstance("SHA-1").digest(v.toString().toByteArray()).joinToString("") { "%02x".format(it) }
}
