package io.github.pedrubik2000.kumapie.lang

import android.content.Context
import android.database.Cursor
import android.database.sqlite.SQLiteConstraintException
import android.database.sqlite.SQLiteDatabase
import kumahub.srs.SqlConstraintException
import kumahub.srs.SqlDb
import kumahub.srs.SqlRow
import kumahub.srs.Srs
import java.io.File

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

fun openSrs(context: Context, person: String): Srs {
    val app = context.applicationContext
    val dir = File(app.filesDir, "srs/$person").apply { mkdirs() }
    return Srs(AndroidSqlDb(SQLiteDatabase.openOrCreateDatabase(File(dir, "${Srs.LANG}.db"), null)), android.os.Build.MODEL).apply {
        onRated = { runCatching { DeviceSync.rated(app) } }
        moveWords()
    }
}

fun Srs.moveWords() {
    for (from in CardIndex.MOVED.keys)
        db.query("SELECT id, word, sentence, meaning, fields, tags FROM cards WHERE word >= ? AND word < ?", arrayOf(from, "$from￿")) { c ->
            listOf<Any>(c.long(0), c.string(1), c.string(2), c.string(3), c.string(4), c.string(5))
        }.forEach { r -> CardIndex.moved(r[1] as String)?.let { updateCard(r[0] as Long, it, r[2] as String, r[3] as String, r[4] as String, r[5] as String) } }
}
