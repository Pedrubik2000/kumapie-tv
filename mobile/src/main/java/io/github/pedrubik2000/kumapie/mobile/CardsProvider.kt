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
import kumahub.srs.ReviewLimits
import kumahub.srs.PeerSync
import kumahub.srs.Srs
import kumahub.srs.cardByKey
import kumahub.srs.putCard
import kumahub.srs.hub.HubServer
import org.json.JSONObject
import java.io.File
import java.io.FileNotFoundException
import kotlin.concurrent.thread

class CardsProvider : ContentProvider() {
    companion object {
        val COLUMNS = arrayOf("key", "id", "word", "sentence", "meaning", "fields", "tags", "show", "episode", "scene", "created", "modified", "due")

        fun row(c: Srs.Card): Array<Any?> =
            arrayOf(PeerSync.keyOf(c), c.id, c.word, c.sentence, c.meaning, c.fields, c.tags, c.show, c.episode, c.scene, c.created, c.modified, c.due)
    }

    private val own: OwnCards get() = Cards.get(requireNotNull(context)).srs.own(Lang.JAPANESE)

    private fun allowed() = DictRows.requireAllowedCaller(requireNotNull(context))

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
        if (uri.pathSegments != listOf("card")) return null
        val w = values?.getAsString("card")?.let { runCatching { CardWire.read(JSONObject(it)) }.getOrNull() } ?: throw IllegalArgumentException("card: CardWire JSON whose key matches its word")
        val srs = own.srs
        synchronized(srs.mineLock) { srs.putCard(w, relay = true) }
        return uri.buildUpon().clearQuery().appendQueryParameter("key", w.key).appendQueryParameter("word", w.word).build()
    }

    override fun update(uri: Uri, v: ContentValues?, s: String?, a: Array<out String>?): Int {
        allowed()
        if (uri.pathSegments != listOf("rate")) return 0
        val rating = v?.getAsInteger("rating")?.takeIf { it in 1..4 } ?: throw IllegalArgumentException("rating 1-4")
        val id = v.getAsLong("id")?.takeIf { it > 0 } ?: throw IllegalArgumentException("id: the review's own unique id")
        val c = card(uri) ?: return 0
        if (" ${c.tags} ".let { " ${Srs.DELETED} " in it || " ${ReviewLimits.SUSPENDED} " in it }) throw IllegalStateException("card deleted or suspended")
        val srs = own.srs
        synchronized(srs.mineLock) {
            if (srs.db.query("SELECT 1 FROM revlog WHERE id = ? AND card = ?", arrayOf(id, c.id)) { 1 }.isEmpty()) srs.rate(c.id, rating, revlogId = id)
        }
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

    override fun onCreate() = true
    override fun getType(uri: Uri): String? = null
    override fun delete(uri: Uri, s: String?, a: Array<out String>?) = 0
}
