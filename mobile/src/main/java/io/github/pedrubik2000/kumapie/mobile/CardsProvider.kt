package io.github.pedrubik2000.kumapie.mobile

import android.content.ContentProvider
import android.content.ContentValues
import android.database.Cursor
import android.database.MatrixCursor
import android.net.Uri
import android.os.ParcelFileDescriptor
import android.util.Log
import io.github.pedrubik2000.kumapie.data.Lang
import io.github.pedrubik2000.kumapie.lang.CardMedia
import io.github.pedrubik2000.kumapie.lang.Cards
import io.github.pedrubik2000.kumapie.lang.OwnCards
import kumahub.srs.CardWire
import kumahub.srs.PeerSync
import kumahub.srs.Srs
import kumahub.srs.cardByKey
import kumahub.srs.hub.HubServer
import org.json.JSONObject
import java.io.File
import java.io.FileNotFoundException
import kotlin.concurrent.thread

class CardsProvider : ContentProvider() {
    companion object {
        val COLUMNS = arrayOf("key", "id", "word", "sentence", "meaning", "fields", "tags", "show", "episode", "scene", "created", "modified", "due", "stability", "difficulty", "lastReview")

        fun row(c: Srs.Card): Array<Any?> =
            arrayOf(PeerSync.keyOf(c), c.id, c.word, c.sentence, c.meaning, c.fields, c.tags, c.show, c.episode, c.scene, c.created, c.modified, c.due, c.stability, c.difficulty, c.lastReview)
    }

    private val own: OwnCards get() = Cards.get(requireNotNull(context)).srs.own(Lang.JAPANESE)

    private fun api() = io.github.pedrubik2000.kumapie.lang.CardApi(own, { CardMedia.dir(requireNotNull(context)) })

    private fun allowed() = DictRows.requireAllowedCaller(requireNotNull(context))

    override fun call(method: String, arg: String?, extras: android.os.Bundle?): android.os.Bundle? {
        if (method != "hub" && method != "sibling" && method != "settings-pull" && method != "undo" && method != "settings-sync") return super.call(method, arg, extras)
        allowed()
        val ctx = requireNotNull(context)
        if (method == "settings-sync") return android.os.Bundle().apply { putBoolean("asked", io.github.pedrubik2000.kumapie.lang.QuickSync.front(ctx)) }
        if (method == "undo") return android.os.Bundle().apply {
            runCatching { api().undo(extras?.getString("device").orEmpty()) }
                .onSuccess { c -> putBoolean("undone", c != null); c?.let { putString("card", it.toString()); putString("key", it.optString("key")); putString("word", it.optString("word")) } }
                .onFailure { putString("error", it.message ?: it.toString()) }
        }
        if (method == "settings-pull") {
            val devices = java.io.File(ctx.filesDir, "devices")
            val r = runCatching {
                io.github.pedrubik2000.kumapie.lang.SettingsPull.answer(io.github.pedrubik2000.kumapie.data.Settings(ctx).prefs, java.io.File(devices, "settings.json"),
                    java.io.File(devices, "sibling-pulled.txt"), io.github.pedrubik2000.kumapie.lang.Progress.of(ctx).device, (extras?.getString("device") ?: extras?.getString("sibling")).orEmpty(), extras?.getString("sig"), extras?.getByteArray("body") ?: ByteArray(0))
            }.getOrElse { kumahub.srs.hub.HubServer.Reply(400, (it.message ?: it.toString()).toByteArray()) }
            return android.os.Bundle().apply { putInt("status", r.status); putByteArray("body", r.body); putString("sig", r.sig) }
        }
        if (method == "sibling") return android.os.Bundle().apply {
            runCatching { io.github.pedrubik2000.kumapie.lang.DeviceSync.sibling(ctx, extras?.getString("secret").orEmpty()) }
                .onSuccess { (hub, name) -> putString("hub", hub); putString("name", name); putString("hubApp", kumahub.srs.SyncProtocol.KUMAPIE); putString("hubName", io.github.pedrubik2000.kumapie.lang.DeviceSync.mainHub(io.github.pedrubik2000.kumapie.data.Settings(ctx), io.github.pedrubik2000.kumapie.lang.Progress.of(ctx).device, io.github.pedrubik2000.kumapie.lang.KumapieHub.current?.localPort)?.second) }
                .onFailure { putString("error", it.message ?: it.toString()) }
        }
        val hub = io.github.pedrubik2000.kumapie.lang.DeviceSync.mainHub(io.github.pedrubik2000.kumapie.data.Settings(ctx), io.github.pedrubik2000.kumapie.lang.Progress.of(ctx).device, io.github.pedrubik2000.kumapie.lang.KumapieHub.current?.localPort)
        return android.os.Bundle().apply { putString("hub", hub?.first); putString("hubName", hub?.second); putString("hubApp", hub?.let { kumahub.srs.SyncProtocol.KUMAPIE }) }
    }

    private fun card(uri: Uri): Srs.Card? {
        val key = uri.getQueryParameter("key") ?: return null
        return own.srs.cardByKey(key, uri.getQueryParameter("word") ?: return null)
    }

    override fun query(uri: Uri, p: Array<out String>?, s: String?, a: Array<out String>?, o: String?): Cursor? {
        allowed()
        val cards = when (uri.pathSegments) {
            listOf("due") -> own.due()
            listOf("card") -> listOfNotNull(card(uri))
            else -> return null
        }
        return MatrixCursor(COLUMNS).apply { cards.forEach { addRow(row(it)) } }
    }

    override fun insert(uri: Uri, values: ContentValues?): Uri? {
        allowed()
        if (uri.pathSegments == listOf("context")) {
            val context = values?.getAsString("context")?.let { runCatching { JSONObject(it) }.getOrNull() } ?: throw IllegalArgumentException("context: JSON")
            require(!File(context.optString("image")).isAbsolute) { "image: write it to media/<name> first, then send the name" }
            val added = api().addContext(values.getAsString("key") ?: throw IllegalArgumentException("key"),
                values.getAsString("word")?.ifEmpty { null } ?: throw IllegalArgumentException("word"), context)
            return uri.buildUpon().appendQueryParameter("added", "$added").build()
        }
        if (uri.pathSegments != listOf("card")) return null
        val w = api().put(values?.getAsString("card")?.let { runCatching { JSONObject(it) }.getOrNull() } ?: throw IllegalArgumentException("card: CardWire JSON"))
        return uri.buildUpon().clearQuery().appendQueryParameter("key", w.key).appendQueryParameter("word", w.word).build()
    }

    override fun update(uri: Uri, v: ContentValues?, s: String?, a: Array<out String>?): Int {
        allowed()
        if (uri.pathSegments != listOf("rate")) return 0
        val c = card(uri) ?: return 0
        api().rate(c, v?.getAsInteger("rating") ?: 0, v?.getAsLong("id") ?: 0, device = v?.getAsString("device").orEmpty())
        return 1
    }

    private fun write(target: File): ParcelFileDescriptor {
        if (target.exists()) throw FileNotFoundException("${target.name} exists")
        val (read, write) = ParcelFileDescriptor.createReliablePipe()
        thread(name = "card-media-in", isDaemon = true) {
            var part: File? = null
            runCatching {
                val p = File.createTempFile(".${target.name}.", ".part", target.parentFile).also { part = it }
                java.io.FileInputStream(read.fileDescriptor).let { i ->
                    p.outputStream().use { o ->
                        val buf = ByteArray(1 shl 16)
                        var n = 0L
                        while (true) {
                            val k = i.read(buf)
                            if (k < 0) break
                            n += k
                            check(n <= HubServer.MAX_BODY) { "over 64 MB" }
                            o.write(buf, 0, k)
                        }
                    }
                }
                read.checkError()
                check(!target.exists() && p.renameTo(target)) { "${target.name} exists" }
            }.onFailure { part?.delete(); Log.w("kumapie", "card media ${target.name} not added: $it") }
            runCatching { read.close() }
        }
        return write
    }

    override fun openFile(uri: Uri, mode: String): ParcelFileDescriptor {
        allowed()
        val segments = uri.pathSegments
        val name = segments.getOrNull(1)?.takeIf { segments.size == 2 && segments[0] == "media" && CardWire.safe(it) } ?: throw FileNotFoundException(uri.toString())
        val file = File(CardMedia.dir(requireNotNull(context)), name)
        return when (mode) {
            "r" -> ParcelFileDescriptor.open(file.takeIf { it.isFile } ?: throw FileNotFoundException(uri.toString()), ParcelFileDescriptor.MODE_READ_ONLY)
            "w", "wt" -> write(file)
            else -> throw SecurityException("modes r, w, wt")
        }
    }

    override fun onCreate(): Boolean { HachidoriMode.wireSettings(requireNotNull(context)); return true }
    override fun getType(uri: Uri): String? = null
    override fun delete(uri: Uri, s: String?, a: Array<out String>?) = 0
}
