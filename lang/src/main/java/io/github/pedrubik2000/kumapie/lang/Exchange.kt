package io.github.pedrubik2000.kumapie.lang

import android.content.Context
import io.github.pedrubik2000.kumapie.lang.DeviceFile.objects
import org.json.JSONObject
import java.io.File

class Exchange(private val side: Side, private val bookmark: File, private val send: (ByteArray) -> JSONObject) {
    interface Side {
        val device: String
        fun hasEvents(): Boolean
        fun parts(): JSONObject
        fun carded(): JSONObject?
        fun payload(): JSONObject
        fun plan(answer: JSONObject): DeviceFile.Plan
        fun apply(plan: DeviceFile.Plan, answer: JSONObject)
        fun settle(answer: JSONObject) {}
    }

    class Result(val plan: DeviceFile.Plan, val answer: JSONObject, val sent: Int, val all: Int)

    private val parts by lazy { side.parts() }
    private val carded by lazy { side.carded() }

    private fun holds(part: String): Boolean = part.substringAfter(':').let { d ->
        when { part.startsWith("p:") -> parts.has(d); part.startsWith("c:") -> carded?.has(d) == true; else -> true }
    }

    fun run(hub: String): Result {
        val saved = runCatching { JSONObject(bookmark.readText()) }.getOrNull()
        val since = DeviceSince.sinceFor(saved, hub, side.hasEvents(), ::holds)
        val built = DeviceSince.idAt(System.currentTimeMillis() - DeviceSince.UPLOAD_MARGIN_MS)
        val pay = side.payload()
        val all = pay.getJSONArray("events")
        val sent = DeviceSince.eventsToSend(all, saved, since)
        val me = side.device
        since?.optJSONObject("parts")?.let { have ->
            pay.put("progress", DeviceSince.onlyNew(pay.optJSONObject("progress"), "p", have, me))
                .put("carded", DeviceSince.onlyNew(pay.optJSONObject("carded"), "c", have, me))
        }
        val digests = DeviceSince.digests(pay, me)
        val dropped = since != null && DeviceSince.dropSame(pay, me, digests, saved?.optJSONObject("sent"))
        val answer = send(pay.put("events", sent).apply { since?.let { put("since", it) } }.toString().toByteArray())
        val plan = side.plan(answer).also { side.apply(it, answer) }
        side.settle(answer)
        val whole = (sent === all && !dropped) || answer.optJSONObject("seq")?.optString("epoch") == since?.optString("epoch")
        val upto = if (whole) built to DeviceSince.older(DeviceFile.union(all, answer.optJSONArray("events").objects()), built) else null
        DeviceSince.sinceSaved(answer, hub, upto)?.apply { if (whole) put("sent", digests) }?.let { bookmark.replaceText(it.toString()) } ?: bookmark.delete()
        return Result(plan, answer, sent.length(), all.length())
    }
}

internal class FilesSide(private val context: Context) : Exchange.Side {
    private val files = DeviceSync.files(context)
    private val progress = Progress.of(context)
    override val device: String get() = progress.device
    override fun hasEvents() = runCatching { DeviceCache.text(File(context.filesDir, "devices/events.json"))?.array != null }.getOrDefault(false)
    override fun parts(): JSONObject = progress.parts()
    override fun carded(): JSONObject? = runCatching { files.carded() }.getOrNull()
    override fun payload(): JSONObject = files.payload()
    override fun plan(answer: JSONObject): DeviceFile.Plan = files.plan(answer)
    override fun apply(plan: DeviceFile.Plan, answer: JSONObject) { files.apply(plan, answer, files.isNew(plan.from)) }
    override fun settle(answer: JSONObject) { files.takeFsrs(answer.optJSONObject("fsrs")); files.share() }
}
