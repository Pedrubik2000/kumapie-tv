package io.github.pedrubik2000.kumapie.desktop

import io.github.pedrubik2000.kumapie.i18n.tr
import io.github.pedrubik2000.kumapie.data.AnkiSource
import io.github.pedrubik2000.kumapie.data.Lang
import io.github.pedrubik2000.kumapie.data.Settings
import io.github.pedrubik2000.kumapie.lang.Jiten
import kumahub.srs.WordKey
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.net.HttpURLConnection
import java.net.URL

object KnownSources {
    const val ANKI_ON = "pc_anki_connect"
    const val ANKI_URL = "http://127.0.0.1:8765"
    const val JITEN_KEY = "jiten_choice_ja"
    private const val RETRY_MS = 10 * 60_000L
    private const val ELSEWHERE_MS = 30_000L
    private val dir = File(android.content.Context.dataDir, "known-ja")
    private val listFile = File(dir, "imported.txt")
    private val ankiFile = File(dir, "anki-known.txt")
    private val jitenFile = File(dir, "jiten.txt")
    private val jitenFrom = File(dir, "jiten.from")
    private val fetching = java.util.concurrent.atomic.AtomicBoolean()
    @Volatile private var lastTry = 0L

    @Volatile var imported: Set<String> = read(listFile)
        private set
    @Volatile var anki: Set<String> = read(ankiFile)
        private set

    @Volatile var jiten: Set<String> = read(jitenFile)
        private set
    @Volatile var jitenProblem = ""
        private set

    fun has(word: String) = word in imported || word in anki || word in jiten || word in elsewhereAnki()

    @Volatile private var elsewhereAt = 0L
    @Volatile private var elsewhere: Set<String> = emptySet()

    fun elsewhereAnki(now: Long = System.currentTimeMillis()): Set<String> {
        if (now - elsewhereAt > ELSEWHERE_MS) {
            elsewhere = runCatching {
                Store.srs.db.query("SELECT body FROM carded_devices") { it.string(0) }
                    .flatMapTo(HashSet()) { b -> JSONObject(b).optJSONArray("anki")?.let { a -> List(a.length()) { a.getString(it) } }.orEmpty() }
            }.getOrDefault(elsewhere)
            elsewhereAt = now
        }
        return elsewhere
    }

    fun ankiAge() = System.currentTimeMillis() - ankiFile.lastModified()

    fun jitenChoice(settings: Settings) = Jiten.choice(settings.prefs.getString(JITEN_KEY, null))

    fun chooseJiten(settings: Settings, choice: Pair<Int, Set<String>>?) =
        settings.prefs.edit().putString(JITEN_KEY, choice?.let { Jiten.encode(it.first, it.second) }).apply()

    private fun jitenStale(settings: Settings): Boolean {
        val want = jitenChoice(settings) ?: return jiten.isNotEmpty()
        return runCatching { jitenFrom.readText() }.getOrNull() != Jiten.encode(want.first, want.second) || jiten.isEmpty()
    }

    @Synchronized
    fun followJiten(settings: Settings, fetch: (Int, Set<String>) -> Set<String> = { n, s -> Jiten.words(n, s) }) {
        val want = jitenChoice(settings)
        jitenProblem = ""
        if (want == null) {
            jiten = save(jitenFile, emptySet())
            jitenFrom.delete()
        } else if (jitenStale(settings)) {
            runCatching { fetch(want.first, want.second) }
                .onSuccess { jiten = save(jitenFile, it); jitenFrom.writeText(Jiten.encode(want.first, want.second)) }
                .onFailure { jitenProblem = it.message ?: "$it" }
        }
    }

    fun followJitenInBackground(settings: Settings) {
        if (!jitenStale(settings) || System.currentTimeMillis() - lastTry < RETRY_MS || !fetching.compareAndSet(false, true)) return
        lastTry = System.currentTimeMillis()
        Thread { try { followJiten(settings) } finally { fetching.set(false) } }.apply { isDaemon = true }.start()
    }

    fun importFile(file: File): Int = parse(file.readLines().asSequence()).also { imported = save(listFile, it) }.size

    fun clearImported() { imported = save(listFile, emptySet()) }

    internal fun ankiFields(url: String = ANKI_URL): Map<String, List<String>> {
        fun names(action: String, params: JSONObject): List<String> {
            val result = call(action, params, url) as JSONArray
            return List(result.length(), result::getString)
        }
        return names("modelNames", JSONObject()).associateWith { model ->
            names("modelFieldNames", JSONObject().put("modelName", model))
        }
    }

    fun readAnki(settings: Settings, url: String = ANKI_URL, extra: String? = null): Int {
        val lang = Lang.JAPANESE
        val ids = call("findNotes", JSONObject().put("query", AnkiSource.knownSearch((settings.ankiDecks(lang) + listOfNotNull(extra)).distinct(), settings.ankiKnownDays)), url) as JSONArray
        val notes = if (ids.length() == 0) JSONArray() else call("notesInfo", JSONObject().put("notes", ids), url) as JSONArray
        return ankiWords(notes, settings.ankiWordField(lang), settings.ankiReadingField(lang)).also { anki = save(ankiFile, it) }.size
    }

    fun clearAnki() { anki = save(ankiFile, emptySet()) }

    fun parse(lines: Sequence<String>): Set<String> = lines.map { it.removePrefix("\uFEFF").split(',', '\t') }
        .filterNot { it.size > 1 && it.last().trim().toIntOrNull() == null }
        .map { it.first().trim().trim('"') }.filter { it.isNotEmpty() && !it.startsWith("#") }.toSet()

    fun ankiWords(notes: JSONArray, wordField: String, readingField: String): Set<String> = HashSet<String>().also { out ->
        for (i in 0 until notes.length()) {
            val fields = notes.getJSONObject(i).getJSONObject("fields")
            val word = fields.optJSONObject(wordField)?.optString("value") ?: continue
            WordKey.japaneseKeys(word, fields.optJSONObject(readingField)?.optString("value")).mapTo(out) { it.substringBefore('\t') }
        }
    }

    fun call(action: String, params: JSONObject, url: String = ANKI_URL): Any {
        val body = JSONObject().put("action", action).put("version", 6).put("params", params).toString()
        val reply = try {
            val c = (URL(url).openConnection() as HttpURLConnection).apply { connectTimeout = 3_000; readTimeout = 120_000; doOutput = true; requestMethod = "POST" }
            c.outputStream.use { it.write(body.toByteArray()) }
            JSONObject(c.inputStream.bufferedReader().readText())
        } catch (e: java.io.IOException) {
            error(tr("Anki isn't running, or AnkiConnect isn't installed in it."))
        }
        if (!reply.isNull("error")) error("AnkiConnect: ${reply.getString("error")}")
        return reply.get("result")
    }

    private fun read(f: File) = runCatching { f.readLines().filter(String::isNotEmpty).toSet() }.getOrDefault(emptySet())

    private fun save(f: File, words: Set<String>): Set<String> {
        dir.mkdirs()
        if (words.isEmpty()) f.delete() else f.writeText(words.sorted().joinToString("\n"))
        return words
    }
}
