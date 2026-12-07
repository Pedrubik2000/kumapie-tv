package io.github.pedrubik2000.kumapie.mobile

import android.content.ContentProvider
import android.content.ContentValues
import android.database.Cursor
import android.database.MatrixCursor
import android.net.Uri
import java.io.File
import java.security.MessageDigest
import io.github.pedrubik2000.kumapie.data.Settings
import io.github.pedrubik2000.kumapie.data.Word
import io.github.pedrubik2000.kumapie.lang.CardIndex
import io.github.pedrubik2000.kumapie.lang.Japanese
import io.github.pedrubik2000.kumapie.lang.KnownWords
import io.github.pedrubik2000.kumapie.lang.WordSync
import io.github.pedrubik2000.kumapie.lang.YomitanDictionaries
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking

class WordColours : ContentProvider() {
    private val background = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val japanese by lazy {
        val ctx = context!!.applicationContext
        Japanese(ctx, Settings(ctx), YomitanDictionaries.get(ctx), background).also { ja ->
            if (!Settings(ctx).plainWords) wordListRead = true
            background.launch { ja.known.refresh() }
        }
    }
    @Volatile private var cardsAt = System.currentTimeMillis()
    @Volatile private var wordListRead = false

    private fun fresh(known: KnownWords) {
        known.reloadLists()
        if (System.currentTimeMillis() - cardsAt < 60_000 && WordSync.changedAt <= cardsAt) return
        cardsAt = System.currentTimeMillis()
        runBlocking { known.reloadCards() }
    }

    override fun onCreate() = true

    override fun query(uri: Uri, projection: Array<out String>?, selection: String?, args: Array<out String>?, sort: String?): Cursor {
        if (uri.lastPathSegment == "settings") {
            val plain = if (Settings(context!!).plainWords) 1 else 0
            return MatrixCursor(arrayOf("plain_words")).apply { addRow(arrayOf<Any>(plain)) }
        }
        val out = MatrixCursor(arrayOf("start", "length", "state"))
        val text = args?.firstOrNull() ?: return out
        if (uri.lastPathSegment == "faces") return faces(text, args.getOrNull(1))
        if (uri.lastPathSegment != "colours" || !japanese.model.isReady) return out
        if (Settings(context!!).plainWords) return out
        val known = japanese.known
        if (!known.ready && !wordListRead) {
            wordListRead = true
            background.launch { known.refresh() }
        }
        fresh(known)
        background.launch { known.refreshDue() }
        for (t in words(text)) {
            val w = known.paint(t.base, Word(status = known.status(t.base) ?: "u", meaning = "", forms = mapOf(t.surface to ""),
                marked = t.base in known.markedWords))
            out.addRow(arrayOf<Any>(t.begin, t.surface.length, w.shownFor(t.surface)))
        }
        return out
    }

    private class Split(val begin: Int, val surface: String, val base: String)

    private fun faceFile(name: String, work: String?): File? = "$name\n${work.orEmpty()}".also {
        ReadingCharacters.note(context!!, work)
    }.let { key ->
        faceFiles.getOrPut(key) {
            val f = File(File(context!!.cacheDir, "faces").apply { mkdirs() }, "${key.hashCode().toUInt()}.jpg")
            java.util.Optional.ofNullable(japanese.yomitan.characterPortrait(japanese.lang, name, work)?.let { f.writeBytes(it); f })
        }.orElse(null)
    }

    private fun faces(text: String, work: String?): Cursor {
        val out = MatrixCursor(arrayOf("start", "length", "name"))
        if (!japanese.model.isReady) return out
        val ws = words(text)
        var i = 0
        while (i < ws.size) {
            val first = ws[i]
            var hit = 1
            if (first.surface.firstOrNull() !in 'ぁ'..'ゖ') for (n in minOf(5, ws.size - i) downTo 1) {
                val last = ws[i + n - 1]
                val t = text.substring(first.begin, last.begin + last.surface.length)
                if (t.length != (i until i + n).sumOf { ws[it].surface.length }) continue
                val name = if (n > 1) japanese.yomitan.characterName(japanese.lang, t)
                    else first.base.takeIf { japanese.yomitan.isCharacter(japanese.lang, it) && japanese.autoKnown(it) }
                if (name != null && faceFile(name, work) != null) { out.addRow(arrayOf<Any>(first.begin, t.length, name)); hit = n; break }
            }
            i += hit
        }
        return out
    }

    private fun words(text: String): List<Split> = synchronized(this) {
        val split = { japanese.model.words(listOf(text)).first().filter { it.isWord }.map { Split(it.begin, it.surface, it.base) } }
        if (text.length < CACHED) return split()
        val model = japanese.model
        val stamp = (listOf(model.dic) + model.splitterFiles).joinToString(",") { it.lastModified().toString() }
        val key = MessageDigest.getInstance("SHA-1").digest("$stamp\n$text".toByteArray()).joinToString("") { "%02x".format(it) }
        val file = File(File(context!!.cacheDir, "word-splits").apply { mkdirs() }, key)
        val started = System.currentTimeMillis()
        val cached = file.exists()
        val words = if (cached) file.readLines().map { it.split('\t').let { (b, s, w) -> Split(b.toInt(), s, w) } }
        else split().also { words -> file.writeText(words.joinToString("") { "${it.begin}\t${it.surface}\t${it.base}\n" }) }
        android.util.Log.i("kumapie", "word colours: ${text.length} chars ${if (cached) "from cache" else "split"} in ${System.currentTimeMillis() - started} ms")
        return words
    }

    override fun call(method: String, arg: String?, extras: android.os.Bundle?): android.os.Bundle {
        val ctx = context!!
        ctx.enforceCallingPermission("${ctx.packageName}.permission.READ_WORDS", "kumapie word colours")
        if (method == "split") {
            extras?.getString("text")?.takeIf { japanese.model.isReady }?.let(::words)
            return android.os.Bundle()
        }
        if (method == "sense") {
            val s = Settings(ctx)
            val json = runCatching {
                check(s.server.isNotEmpty())
                runBlocking {
                    io.github.pedrubik2000.kumapie.data.Api(s.server, s.owner).sense(extras?.getString("word").orEmpty(),
                        extras?.getString("reading").orEmpty(), extras?.getString("sentence").orEmpty(), extras?.getBoolean("check") == true)
                }.toString()
            }.getOrDefault("{\"error\": true}")
            return android.os.Bundle().apply { putString("json", json) }
        }
        if (method == "mine" || method == "update") return mine(ctx, method, extras)
        val known = japanese.known
        val out = android.os.Bundle()
        runBlocking {
            if (known.lastReading == null && !Settings(ctx).plainWords) known.refresh()
            if (method == "state") fresh(known)
            if (method == "mark") known.reloadLists()
            if (method == "rate" || method == "undo") {
                val pkg = known.ankiApp() ?: return@runBlocking
                if (pkg != io.github.pedrubik2000.kumapie.lang.SrsCards.PKG) ctx.enforceCallingPermission(known.permission(pkg), "rating kuma3 cards")
            }
            val word = extras?.getString("word").orEmpty()
            val key = CardIndex.japaneseKey(word, extras?.getString("reading").orEmpty())
            val forms = { listOfNotNull(word.ifEmpty { null }, pageWord(extras?.getString("text").orEmpty())).distinct() }
            when (method) {
                "state" -> {
                    known.cardIndex.state(key)?.let { out.putString("state", it) }
                    out.putBoolean("marked", forms().any { it in known.markedWords })
                }
                "mark" -> {
                    val markKnown = extras!!.getBoolean("known")
                    val progress = io.github.pedrubik2000.kumapie.lang.Progress.of(ctx)
                    for (f in forms()) {
                        progress.mark(japanese.markKey(f), markKnown)
                        known.mark(f, markKnown)
                    }
                    out.putBoolean("marked", forms().any { it in known.markedWords })
                }
                "reload" -> known.reloadCards()
                "rate" -> known.rate(key, extras!!.getInt("ease"), extras.getLong("ms"))?.let {
                    out.putLongArray("notes", it.notes.toLongArray()); out.putInt("cards", it.cards); out.putString("undo", it.undoLabel)
                }
                "undo" -> out.putBoolean("undone", known.undo(KnownWords.Rated(
                    extras!!.getLongArray("notes")!!.toList(), extras.getInt("cards"), extras.getString("undo").orEmpty())))
            }
        }
        return out
    }

    private fun pageWord(text: String): String? =
        if (text.isEmpty() || !japanese.model.isReady) null else words(text).firstOrNull()?.base

    private fun mine(ctx: android.content.Context, method: String, extras: android.os.Bundle?): android.os.Bundle {
        val out = android.os.Bundle()
        val lang = io.github.pedrubik2000.kumapie.data.Lang.ALL.firstOrNull { it.deck == extras?.getString("deck") } ?: return out
        val srs = io.github.pedrubik2000.kumapie.lang.Cards.get(ctx).srs
        if (!srs.active(lang)) return out
        val fields = org.json.JSONObject(extras!!.getString("fields") ?: "{}").let { o -> o.keys().asSequence().associateWith { o.getString(it) } }
        if (method == "update") {
            out.putBoolean("updated", srs.update(extras.getLong("note"), fields, extras.getString("tags")))
            return out
        }
        val nid = try { srs.mine(lang, fields, extras.getString("tags").orEmpty()) } catch (e: IllegalStateException) {
            out.putBoolean("exists", true); out.putString("message", e.message)
            srs.existing(lang, fields)?.let { out.putLong("note", it) }
            return out
        }
        if (lang == io.github.pedrubik2000.kumapie.data.Lang.JAPANESE) runBlocking { japanese.known.addNote(nid) }
        android.util.Log.i("kumapie", "mined from $callingPackage: ${fields["Word"]} into ${lang.deck}")
        out.putLong("note", nid)
        return out
    }

    companion object {
        private const val CACHED = 2000

        private val faceFiles = java.util.concurrent.ConcurrentHashMap<String, java.util.Optional<File>>()

        fun forgetFaces() = faceFiles.clear()
    }

    override fun openFile(uri: Uri, mode: String): android.os.ParcelFileDescriptor {
        val ctx = context!!
        val text = uri.getQueryParameter("text")
        if (uri.lastPathSegment == "face") {
            val face = uri.getQueryParameter("name")?.let { faceFile(it, uri.getQueryParameter("work")) }
                ?: throw java.io.FileNotFoundException(uri.toString())
            return android.os.ParcelFileDescriptor.open(face, android.os.ParcelFileDescriptor.MODE_READ_ONLY)
        }
        if (uri.lastPathSegment != "say" || text.isNullOrBlank()) throw java.io.FileNotFoundException(uri.toString())
        val f = File(File(ctx.cacheDir, "say").apply { mkdirs() }, "ja-${text.hashCode().toUInt()}.wav")
        if (!f.exists() && !runCatching { io.github.pedrubik2000.kumapie.mobile.local.NeuralVoices(ctx.applicationContext)
                .say(io.github.pedrubik2000.kumapie.data.Lang.JAPANESE, text, f) }.getOrDefault(false)) {
            f.delete()
            throw java.io.FileNotFoundException("ずんだもん isn't downloaded (kumapie Settings > Word audio)")
        }
        return android.os.ParcelFileDescriptor.open(f, android.os.ParcelFileDescriptor.MODE_READ_ONLY)
    }

    override fun getType(uri: Uri): String? = null
    override fun insert(uri: Uri, values: ContentValues?): Uri? = null
    override fun delete(uri: Uri, selection: String?, args: Array<out String>?) = 0
    override fun update(uri: Uri, values: ContentValues?, selection: String?, args: Array<out String>?) = 0
}
