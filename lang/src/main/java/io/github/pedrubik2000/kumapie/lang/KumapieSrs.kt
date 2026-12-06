package io.github.pedrubik2000.kumapie.lang

import android.content.Context
import android.database.Cursor
import android.database.sqlite.SQLiteConstraintException
import android.database.sqlite.SQLiteDatabase
import android.util.Log
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kumahub.srs.SqlConstraintException
import kumahub.srs.SqlDb
import kumahub.srs.SqlRow
import kumahub.srs.Srs
import org.json.JSONArray
import org.json.JSONObject
import java.io.File

/** [SqlDb] over Android's SQLiteDatabase (kumahon's AndroidSqlDb). */
class AndroidSqlDb(private val db: SQLiteDatabase) : SqlDb {
    override fun exec(sql: String, args: Array<Any?>) {
        try { if (args.isEmpty()) db.execSQL(sql) else db.execSQL(sql, args) } catch (e: SQLiteConstraintException) { throw SqlConstraintException(e) }
    }

    override fun <T> query(sql: String, args: Array<Any?>, row: (SqlRow) -> T): List<T> =
        db.rawQuery(sql, Array(args.size) { args[it].toString() }).use { c ->
            val r = CursorRow(c)
            buildList { while (c.moveToNext()) add(row(r)) }
        }

    override fun <T> tx(block: () -> T): T {
        db.beginTransaction()
        try { return block().also { db.setTransactionSuccessful() } } finally { db.endTransaction() }
    }

    override fun close() = db.close()

    private class CursorRow(val c: Cursor) : SqlRow {
        override val columnCount get() = c.columnCount
        override fun name(i: Int) = c.getColumnName(i)
        override fun isNull(i: Int) = c.isNull(i)
        override fun long(i: Int) = c.getLong(i)
        override fun int(i: Int) = c.getInt(i)
        override fun double(i: Int) = c.getDouble(i)
        override fun string(i: Int): String = c.getString(i)
        override fun value(i: Int): Any? = when (c.getType(i)) {
            Cursor.FIELD_TYPE_NULL -> null
            Cursor.FIELD_TYPE_INTEGER -> c.getLong(i)
            Cursor.FIELD_TYPE_FLOAT -> c.getDouble(i)
            else -> c.getString(i)
        }
    }
}

/**
 * kumapie's own cards of [person]: the shared KumaHub store ([Srs]) over `filesDir/srs/<person>/ja.db`, where it has always
 * been (same file and tables, no migration). [Srs.onRated] schedules the device sync after a rating or an undo.
 * [moveWords] ran when a Japanese store opened and still does.
 */
fun openSrs(context: Context, person: String): Srs {
    val app = context.applicationContext
    val dir = File(app.filesDir, "srs/$person").apply { mkdirs() }
    return Srs(AndroidSqlDb(SQLiteDatabase.openOrCreateDatabase(File(dir, "${Srs.LANG}.db"), null)), android.os.Build.MODEL).apply {
        onRated = { runCatching { DeviceSync.rated(app) } } // schedule only: inside an outer tx this fires before the commit
        moveWords()
    }
}

/** Old words of this device's cards renamed once ([CardIndex.MOVED]), through [Srs.updateCard] (newest edit wins on sync). */
fun Srs.moveWords() {
    for (from in CardIndex.MOVED.keys)
        db.query("SELECT id, word, sentence, meaning, fields, tags FROM cards WHERE word >= ? AND word < ?", arrayOf(from, "$from￿")) { c -> // a range uses cards_word, LIKE read every card at each open
            listOf<Any>(c.long(0), c.string(1), c.string(2), c.string(3), c.string(4), c.string(5))
        }.forEach { r -> CardIndex.moved(r[1] as String)?.let { updateCard(r[0] as Long, it, r[2] as String, r[3] as String, r[4] as String, r[5] as String) } }
}

private val SYNCED = listOf("cards", "revlog", "exposures")
private val CACHE = setOf("stability", "difficulty", "last_review", "due")

/**
 * Sends this device's new rows (the outbox: kept while offline) and takes everyone else's from the PC
 * (`POST /api/tv/srs/sync`, [post] adds person and language). The first one downloads the whole store.
 * Answers how many rows came in.
 */
suspend fun Srs.sync(post: suspend (JSONObject) -> JSONObject): Int = withContext(Dispatchers.IO) {
    val out = db.query("SELECT kind, id FROM outbox") { it.string(0) to it.long(1) }
    val body = JSONObject().put("since", meta("sync_seq")?.toLong() ?: 0L)
    for (t in SYNCED) body.put(t, JSONArray(out.filter { it.first == t }.mapNotNull { row(t, it.second) }))
    val got = post(body)
    // The PC's store was made again (a new kuma3 import, before the switch): start over from it.
    val imported = got.optJSONObject("meta")?.optString("imported_from")?.takeIf { it.isNotEmpty() }
    val mine = meta("imported_from")
    if (imported != null && mine != null && imported != mine) {
        Log.w("kumapie", "srs ${Srs.LANG}: the PC's store is new ($mine -> $imported): downloading it again")
        db.tx {
            for (t in listOf("meta", "cards", "revlog", "exposures", "outbox")) db.exec("DROP TABLE $t")
            Srs.SCHEMA.forEach { db.exec(it) }
        }
        reloadFsrs()
        return@withContext sync(post)
    }
    val rated = HashSet<Long>()
    var n = 0
    db.tx {
        got.optJSONObject("meta")?.let { m -> m.keys().forEach { k -> put("meta", JSONObject().put("key", k).put("value", m.getString(k)), "OR REPLACE") } }
        for (o in got.optJSONArray("cards").objects()) {
            val old = db.query("SELECT modified FROM cards WHERE id = ?", arrayOf(o.getLong("id"))) { it.long(0) }.firstOrNull()
            when {
                old == null -> put("cards", o)
                o.getLong("modified") > old -> update("cards", o)
                else -> continue
            }
            n++
        }
        for (t in listOf("revlog", "exposures")) for (o in got.optJSONArray(t).objects()) {
            if (db.query("SELECT 1 FROM $t WHERE id = ?", arrayOf(o.getLong("id"))) { 1 }.isEmpty()) {
                put(t, o, "OR IGNORE") // as the old CONFLICT_IGNORE: a bad row is skipped, not the whole sync
                n++
                if (t == "revlog") rated += o.getLong("card")
            }
        }
        for ((kind, id) in out) db.exec("DELETE FROM outbox WHERE kind = ? AND id = ?", arrayOf(kind, id))
        put("meta", JSONObject().put("key", "sync_seq").put("value", "${got.getLong("seq")}"), "OR REPLACE")
    }
    reloadFsrs() // the PC may have sent new parameters
    if (got.optJSONObject("meta")?.has("params") == true && meta("replayed_params") != meta("params")) {
        replayAll() // new parameters: every card again
        put("meta", JSONObject().put("key", "replayed_params").put("value", meta("params")), "OR REPLACE")
    } else if (rated.isNotEmpty()) replayAll(rated)
    n
}

/** One row as the PC takes it (cards without the FSRS cache columns: every device replays its own). */
private fun Srs.row(table: String, id: Long): JSONObject? = db.query("SELECT * FROM $table WHERE id = ?", arrayOf(id)) { c ->
    JSONObject().apply { for (i in 0 until c.columnCount) put(c.name(i), c.value(i) ?: JSONObject.NULL) }
}.firstOrNull()?.apply { if (table == "cards") CACHE.forEach(::remove) }

/** A JSON row's values as SQL arguments: null, Long, Double or String. */
private fun args(o: JSONObject, keys: List<String>): Array<Any?> = Array(keys.size) {
    when (val v = o.get(keys[it])) {
        JSONObject.NULL -> null
        is Int -> v.toLong()
        is Long, is Double -> v
        is Number -> v.toDouble()
        else -> v.toString()
    }
}

private fun Srs.put(table: String, o: JSONObject, or: String = "") {
    val keys = o.keys().asSequence().toList()
    db.exec("INSERT $or INTO $table (${keys.joinToString()}) VALUES (${keys.joinToString { "?" }})", args(o, keys))
}

private fun Srs.update(table: String, o: JSONObject) {
    val keys = o.keys().asSequence().toList()
    db.exec("UPDATE $table SET ${keys.joinToString { "$it = ?" }} WHERE id = ?", args(o, keys) + o.getLong("id"))
}

private fun JSONArray?.objects(): List<JSONObject> = if (this == null) emptyList() else List(length()) { getJSONObject(it) }
