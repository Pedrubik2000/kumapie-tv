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
        fun outgoing(pay: JSONObject) {}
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
        val answer = send(pay.put("events", sent).apply { since?.let { put("since", it) } }.also(side::outgoing).toString().toByteArray())
        val plan = side.plan(answer).also { side.apply(it, answer) }
        side.settle(answer)
        val whole = (sent === all && !dropped) || answer.optJSONObject("seq")?.optString("epoch") == since?.optString("epoch")
        val upto = if (whole) built to DeviceSince.older(DeviceFile.union(all, answer.optJSONArray("events").objects()), built) else null
        DeviceSince.sinceSaved(answer, hub, upto)?.apply { if (whole) put("sent", digests) }?.let { bookmark.replaceText(it.toString()) } ?: bookmark.delete()
        return Result(plan, answer, sent.length(), all.length())
    }
}

internal class FilesSide(private val context: Context, hub: String? = null) : Exchange.Side {
    val cards = hub?.let { CardSide(context, it) }
    private val files = DeviceSync.files(context)
    private val progress = Progress.of(context)
    override val device: String get() = progress.device
    override fun hasEvents() = runCatching { DeviceCache.text(File(context.filesDir, "devices/events.json"))?.array != null }.getOrDefault(false)
    override fun parts(): JSONObject = progress.parts()
    override fun carded(): JSONObject? = runCatching { files.carded() }.getOrNull()
    private val settings = io.github.pedrubik2000.kumapie.data.Settings(context)
    override fun payload(): JSONObject = files.payload().put(SettingsSync.PART, files.parts.settings.out(false))
    override fun plan(answer: JSONObject): DeviceFile.Plan = files.plan(answer)
    override fun outgoing(pay: JSONObject) { cards?.put(pay) }
    override fun apply(plan: DeviceFile.Plan, answer: JSONObject) { cards?.take(answer); files.apply(plan, answer, files.isNew(plan.from)) }
    override fun settle(answer: JSONObject) {
        files.takeFsrs(answer.optJSONObject("fsrs"))
        val changed = files.parts.settings.take(answer.optJSONObject(SettingsSync.PART))
        if ("ui_lang" in changed) io.github.pedrubik2000.kumapie.i18n.Tr.use(settings.menuLanguage)
        if ("speaks" in changed || "ui_lang" in changed) io.github.pedrubik2000.kumapie.data.Lang.speaker = settings.speaks
        files.share()
    }
}
