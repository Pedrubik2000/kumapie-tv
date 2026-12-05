package io.github.pedrubik2000.kumapie.lang

import android.content.Context
import io.github.pedrubik2000.kumapie.i18n.tr
import android.net.Uri
import android.util.Log
import io.github.pedrubik2000.kumapie.data.Lang
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.io.IOException

/**
 * hoshidicts (bee-san/hoshidicts, GPL-3.0) through JNI: tools/hoshidicts/build.sh builds libhoshidicts_jni.so from
 * tools/hoshidicts/jni. Results come back as JSON.
 */
internal object Hoshidicts {
    val loadError: String? = try { System.loadLibrary("hoshidicts_jni"); null } catch (e: Throwable) { e.message ?: e.toString() }
    @JvmStatic external fun nativeImport(source: String, outDir: String): String
    @JvmStatic external fun nativeOpen(): Long
    @JvmStatic external fun nativeClose(handle: Long)
    /** kind: 0 term, 1 frequency, 2 pitch, 3 kanji. */
    @JvmStatic external fun nativeAdd(handle: Long, path: String, kind: Int): Boolean
    @JvmStatic external fun nativeQuery(handle: Long, word: String): String
    @JvmStatic external fun nativeLookup(handle: Long, text: String, max: Int): String
    @JvmStatic external fun nativeStyles(handle: Long): String
    @JvmStatic external fun nativeMedia(handle: Long, dict: String, path: String): ByteArray?
}

/**
 * The Yomitan dictionaries imported into kumapie (kumapie_languages_plan.md "Yomitan dictionaries"), per language,
 * in the user's order: what they hold (term / frequency / pitch / kanji), on or off. Each lives in its own folder
 * under the app's external files; the list is a small JSON file next to them.
 */
class YomitanDictionaries private constructor(private val context: Context) {
    val base = File(context.getExternalFilesDir(null) ?: context.filesDir, "yomitan").apply { mkdirs() }
    private val listFile = File(base, "dictionaries.json")
    private val handles = HashMap<String, Long>()
    /** Goes up with every change of the list: answers kept about words (faces, names) are stale then. */
    @Volatile var version = 0; private set
    /** One import, download or update at a time (they share the temporary import folder). */
    private val work = kotlinx.coroutines.sync.Mutex()

    data class Dict(
        val folder: String, val title: String, val lang: String, val revision: String,
        val terms: Long, val freq: Long, val pitch: Long, val kanji: Long, val enabled: Boolean = true,
        val updatable: Boolean = false, val indexUrl: String? = null, val downloadUrl: String? = null,
        /** The popup's chip: "Bilingual", "Monolingual", "Freq"... (from a "[Group] name.zip" file name), or "". */
        val group: String = "",
    ) {
        val kinds: String get() = listOfNotNull("meanings".takeIf { terms > 0 }, "frequency".takeIf { freq > 0 },
            "pitch".takeIf { pitch > 0 }, "kanji".takeIf { kanji > 0 }).joinToString(" · ")
        /** A series' own characters ([SeriesCharacters]): out of the lists and the popup, still in faces and names. */
        val hidden get() = title.startsWith(SeriesCharacters.TITLE)
    }

    private val _all = MutableStateFlow(load())
    private val _shown = MutableStateFlow(_all.value.filterNot { it.hidden })
    /** The dictionaries the user sees (lists, settings, backups): every one but the hidden series' characters. */
    val all: StateFlow<List<Dict>> = _shown
    val series get() = _all.value.filter { it.hidden }

    fun of(lang: Lang): List<Dict> = _shown.value.filter { it.lang == lang.code }

    /** A series' characters' zip ([SeriesCharacters]), imported hidden (then deleted). */
    suspend fun importSeries(zip: File) = work.withLock { withContext(Dispatchers.IO) { importFile(zip, Lang.JAPANESE, null) } }

    /** Every .zip under a folder the user picked (subfolders too), sorted by folder and name: for [import]. */
    fun zipsIn(tree: Uri): List<Uri> {
        val out = ArrayList<Pair<String, Uri>>()
        fun walk(docId: String, path: String) {
            val children = android.provider.DocumentsContract.buildChildDocumentsUriUsingTree(tree, docId)
            context.contentResolver.query(children, arrayOf(android.provider.DocumentsContract.Document.COLUMN_DOCUMENT_ID,
                android.provider.DocumentsContract.Document.COLUMN_DISPLAY_NAME, android.provider.DocumentsContract.Document.COLUMN_MIME_TYPE),
                null, null, null)?.use { c ->
                while (c.moveToNext()) {
                    val id = c.getString(0)
                    val name = c.getString(1)
                    if (c.getString(2) == android.provider.DocumentsContract.Document.MIME_TYPE_DIR) walk(id, "$path$name/")
                    else if (name.endsWith(".zip", true)) out += "$path$name" to android.provider.DocumentsContract.buildDocumentUriUsingTree(tree, id)
                }
            }
        }
        walk(android.provider.DocumentsContract.getTreeDocumentId(tree), "")
        return out.sortedBy { it.first }.map { it.second }
    }

    /** The Japanese dictionaries the PC offers (`/api/models/ja-dicts`: zip names, "[Bilingual] JMdict….zip"). Blocking. */
    fun pcJapanese(server: String): List<String> =
        JSONArray(java.net.URL("$server/api/models/ja-dicts").readText()).let { a -> (0 until a.length()).map(a::getString) }

    /**
     * One of [pcJapanese] downloaded and imported (named as on the PC, which gives the import its group): the TV's
     * dictionaries and the phone's reading characters. Answers what the import said.
     */
    suspend fun importFromPc(server: String, name: String): List<String> {
        val zip = File(context.cacheDir, name)
        withContext(Dispatchers.IO) {
            java.net.URL("$server/api/models/ja-dicts/${Uri.encode(name)}").openStream().use { i -> zip.outputStream().use { i.copyTo(it) } }
        }
        return try { import(listOf(Uri.fromFile(zip)), Lang.JAPANESE) {} } finally { zip.delete() }
    }

    /** Imports Yomitan zips picked by the user for [lang]. Answers one line per file. */
    suspend fun import(uris: List<Uri>, lang: Lang, progress: (String) -> Unit): List<String> = work.withLock { withContext(Dispatchers.IO) {
        uris.map { uri ->
            val name = runCatching {
                context.contentResolver.query(uri, arrayOf(android.provider.OpenableColumns.DISPLAY_NAME), null, null, null)
                    ?.use { if (it.moveToFirst()) it.getString(0) else null }
            }.getOrNull() ?: uri.lastPathSegment?.substringAfterLast('/') ?: "dictionary.zip"
            runCatching {
                progress(tr("Importing %s…", name))
                val zip = File(context.cacheDir, "yomitan-import.zip")
                context.contentResolver.openInputStream(uri)?.use { input -> zip.outputStream().use { input.copyTo(it) } }
                    ?: throw IOException(tr("can't read %s", name))
                importFile(zip, lang, null, groupOf(name))
            }.getOrElse { "$name: ${it.message}" }
        }
    } }

    /**
     * Imports one zip (then deletes it). A dictionary with the same title, or [replacing] (an update, whose title may
     * have changed: kty-de-en became wty-de-en), is replaced in place: same position, same on/off.
     */
    private fun importFile(zip: File, lang: Lang, replacing: Dict?, group: String = replacing?.group ?: ""): String {
        val tmp = File(base, ".import").apply { deleteRecursively(); mkdirs() }
        try {
            val r = JSONObject(Hoshidicts.nativeImport(zip.path, tmp.path))
            if (!r.optBoolean("ok")) throw IOException(r.optString("error").ifBlank { tr("not a Yomitan dictionary") })
            val folder = r.getString("folder")
            synchronized(this) {
                closeAll()
                replacing?.let { if (it.folder != folder) File(base, it.folder).deleteRecursively() }
                File(base, folder).deleteRecursively()
                if (!File(tmp, folder).renameTo(File(base, folder))) throw IOException(tr("couldn't move %s into place", folder))
                val title = r.getString("title")
                val grp = group.ifBlank { wtyGroup(title) }
                val d = Dict(folder, title, lang.code, r.optString("revision"), r.optLong("terms"),
                    r.optLong("freq"), r.optLong("pitch"), r.optLong("kanji"), true, r.optBoolean("isUpdatable"),
                    r.optString("indexUrl").takeIf { it.isNotBlank() && it != "null" },
                    r.optString("downloadUrl").takeIf { it.isNotBlank() && it != "null" }, grp)
                val old = _all.value.indexOfFirst { it.folder == folder || it.folder == replacing?.folder }
                save(if (old >= 0) _all.value.toMutableList().also { it[old] = d.copy(enabled = it[old].enabled) }
                     else _all.value + d)
            }
            return tr("%1\$s %2\$s: imported (%3\$s)", r.getString("title"), r.optString("revision"), listOf(r.optLong("terms") to tr("words"),
                r.optLong("freq") to tr("frequencies"), r.optLong("pitch") to tr("pronunciations")).filter { it.first > 0 }
                .joinToString { "${it.first} ${it.second}" })
        } finally {
            zip.delete()
            tmp.deleteRecursively()
        }
    }

    /** Downloads [url] (a dictionary zip) and imports it for [lang]. */
    private fun install(url: String, lang: Lang, replacing: Dict?, progress: (String) -> Unit): String {
        val zip = File(context.cacheDir, "yomitan-download.zip")
        DictFetch.download(url, zip) { mb -> progress(tr("Downloading… %d MB", mb)) }
        progress(tr("Importing…"))
        return importFile(zip, lang, replacing, replacing?.group ?: "")
    }

    /** The starter set for [lang] ([Recommended]): installs those not there yet. Answers one line per dictionary. */
    suspend fun installRecommended(lang: Lang, progress: (String) -> Unit): List<String> = work.withLock { withContext(Dispatchers.IO) {
        Recommended.of(lang).map { indexUrl ->
            runCatching {
                Recommended.ZIPS[indexUrl]?.let { t ->
                    return@runCatching if (Recommended.missingZips(listOf(indexUrl), of(lang)).isEmpty()) tr("%s: already there", t)
                        else install(indexUrl, lang, null) { progress("$t: $it") }
                }
                val index = JSONObject(DictFetch.text(indexUrl))
                val title = index.getString("title")
                if (of(lang).any { it.title == title || it.indexUrl == indexUrl }) return@runCatching tr("%s: already there", title)
                progress("$title…")
                install(index.getString("downloadUrl"), lang, null) { progress("$title: $it") }
            }.getOrElse { "${indexUrl.substringAfterLast('/').substringBefore('?')}: ${it.message}" }
        }
    } }

    /**
     * Checks every updatable dictionary (Yomitan's isUpdatable + indexUrl + downloadUrl, as Hachidori does): a
     * different revision is downloaded, imported and swapped in; a failed update keeps the working one. Answers one
     * line per updated or failed dictionary.
     */
    suspend fun update(progress: (String) -> Unit = {}): List<String> = work.withLock { withContext(Dispatchers.IO) {
        _all.value.filter { it.updatable && it.indexUrl != null }.mapNotNull { d ->
            runCatching {
                progress(tr("Checking %s…", d.title))
                val index = JSONObject(DictFetch.text(d.indexUrl!!))
                val revision = index.optString("revision")
                if (revision.isBlank() || revision == d.revision) return@runCatching null
                val url = index.optString("downloadUrl").ifBlank { d.downloadUrl ?: throw IOException(tr("no download link")) }
                install(url, Lang.of(d.lang), d) { progress("${d.title}: $it") }
            }.getOrElse { tr("%1\$s: update failed (%2\$s)", d.title, it.message) }
        }
    } }

    fun lacksRecommended(lang: Lang) = of(lang).isEmpty() || Recommended.missingZips(Recommended.of(lang), of(lang)).isNotEmpty()

    @Synchronized fun setEnabled(folder: String, on: Boolean) = edit { l -> l.map { if (it.folder == folder) it.copy(enabled = on) else it } }

    /** Moves a dictionary one place up (-1) or down (+1) among its language's dictionaries. */
    @Synchronized fun move(folder: String, by: Int) = edit { l ->
        val d = l.first { it.folder == folder }
        val same = l.filter { it.lang == d.lang && !it.hidden }
        val i = same.indexOf(d)
        val j = (i + by).coerceIn(0, same.lastIndex)
        if (i == j) l else {
            val reordered = same.toMutableList().apply { removeAt(i); add(j, d) }
            var k = 0
            l.map { if (it.lang == d.lang && !it.hidden) reordered[k++] else it }
        }
    }

    @Synchronized fun delete(folder: String) {
        closeAll()
        File(base, folder).deleteRecursively()
        save(_all.value.filter { it.folder != folder })
    }

    /** Every term entry for [word] in [lang]'s enabled dictionaries, in their order. */
    fun query(lang: Lang, word: String): List<Term> = synchronized(this) {
        personal.entry(lang.code, word)?.let { personalTerms(lang, it) } ?: imported(lang, word)
    }

    /** What the imported dictionaries (not [personal]) have for [word]. */
    private fun imported(lang: Lang, word: String): List<Term> {
        val h = handle(lang) ?: return emptyList()
        return Redirects.follow(parseTerms(JSONArray(Hoshidicts.nativeQuery(h, word)))) { parseTerms(JSONArray(Hoshidicts.nativeQuery(h, it))) }.filterNotNull()
    }

    /** Your own words, found by [query] and [scan] like a dictionary's. */
    val personal = PersonalDictionary.get(context)

    private fun personalTerm(e: PersonalDictionary.Entry) = Term(e.target.ifEmpty { e.text }, e.reading,
        listOf(Glossary(PersonalDictionary.TITLE, listOfNotNull(e.meaning.takeIf { it.isNotBlank() }), "", raw = JSONArray().put(e.meaning).toString())),
        emptyList(), emptyList())

    /** An entry of its own: its meaning, then what the dictionaries have for it. The same as another word: that word's (可可阿: カカオ's). */
    private fun personalTerms(lang: Lang, e: PersonalDictionary.Entry): List<Term> {
        if (e.target.isEmpty()) return listOf(personalTerm(e)) + imported(lang, e.text)
        val own = personal.entry(lang.code, e.target)?.takeIf { it.target.isEmpty() }?.let(::personalTerm)
        return listOfNotNull(own) + imported(lang, e.target).ifEmpty { if (own == null) listOf(personalTerm(e)) else emptyList() }
    }

    /**
     * The name when only a character dictionary has [word] (壬氏様 -> 壬氏, 壬氏 -> 壬氏), else null. A word no character has
     * costs one look in that dictionary alone: a Japanese episode asks thousands of times when it opens.
     */
    fun characterName(lang: Lang, word: String): String? = synchronized(this) {
        if (!isCharacter(lang, word)) return null
        // No own entry: one look in the other dictionaries, entries read from the character ones only (all of them: ~68 ms a name, tablet 2026-12-03).
        val glossaries = if (personal.entry(lang.code, word) != null) query(lang, word).flatMap { it.glossaries }
            else if (has(group("others:", lang) { !isChar(it) }, word)) return null
            else parseTerms(JSONArray(Hoshidicts.nativeQuery(handles.getValue("names:" + lang.code), word))).flatMap { it.glossaries }
        val found = glossaries.map { character(it.raw) ?: return null }
        word.removeSuffix(found.firstNotNullOfOrNull { it.second }.orEmpty()).takeIf { found.isNotEmpty() }
    }

    /** A character dictionary has [word]: one look in that dictionary alone. */
    fun isCharacter(lang: Lang, word: String): Boolean = synchronized(this) { has(group("names:", lang, ::isChar), word) }
    private fun isChar(d: Dict) = d.title.contains("character", ignoreCase = true)
    private fun has(h: Long?, word: String) = h != null && Hoshidicts.nativeQuery(h, word).length > 2 // "[]"
    /** One handle on [lang]'s enabled term dictionaries that [pick] keeps (kept as [key]), null when there are none. */ private fun group(key: String, lang: Lang, pick: (Dict) -> Boolean): Long? = handles.getOrPut(key + lang.code) {
        val dicts = _all.value.filter { it.lang == lang.code && it.enabled && it.terms > 0 && pick(it) }
        if (dicts.isEmpty()) return null
        Hoshidicts.nativeOpen().also { h -> dicts.forEach { Hoshidicts.nativeAdd(h, File(base, it.folder).path, 0) } }
    }

    /**
     * A character's picture (Bee's "portrait-container" image) for [word], or null. With [work] (a book's or show's
     * title as the app has it, "くま クマ 熊 ベアー17") only that work's characters: the bear クマ in くまクマ熊ベアー
     * got another show's クマ (user, 2026-11-13). Without it, the first character with that name, whatever its show.
     */
    /** The character dictionaries' entries for [word]; the main lookup may lack a series dictionary built after it opened. */
    fun characterTerms(lang: Lang, word: String): List<Term> = synchronized(this) {
        if (!isCharacter(lang, word)) return emptyList()
        val h = handles["names:" + lang.code] ?: return emptyList()
        parseTerms(JSONArray(Hoshidicts.nativeQuery(h, word)))
    }

    fun characterPortrait(lang: Lang, word: String, work: String? = null): ByteArray? = synchronized(this) {
        if (!isCharacter(lang, word)) return null
        // From the character dictionaries alone: every dictionary's entry for the name took ~250 ms a name on the tablet.
        val h = handles["names:" + lang.code] ?: return null
        parseTerms(JSONArray(Hoshidicts.nativeQuery(h, word))).flatMap { it.glossaries }
            .filter { work.isNullOrBlank() || fromWork(it.raw, work) }
            .firstNotNullOfOrNull { g -> portraitPath(g.raw)?.let { Hoshidicts.nativeMedia(h, g.dict, it) } }
    }

    /**
     * A picture dictionary's picture for [word] (イナゴ: 新世紀ビジュアル大辞典's いなご), or null: drawn before the word like
     * a character's face (user, 2026-11-16). Katakana words are looked up in hiragana too (the dictionaries' headwords).
     */
    fun wordPicture(lang: Lang, word: String): ByteArray? = synchronized(this) {
        val h = group("pictures:", lang) { it.group == GlossaryHtml.PICTURES } ?: return null
        val hira = word.map { if (it in 'ァ'..'ヶ') it - 0x60 else it }.joinToString("")
        listOf(word, hira).distinct().asSequence()
            .flatMap { parseTerms(JSONArray(Hoshidicts.nativeQuery(h, it))).flatMap { t -> t.glossaries } }
            .firstNotNullOfOrNull { g -> picturePath(g.raw)?.let { Hoshidicts.nativeMedia(h, g.dict, it) } }
    }

    /** Yomitan's scan from the start of [text] (Japanese deinflection, longest match first): (matched text, term). */
    fun scan(lang: Lang, text: String, max: Int = 16): List<Pair<String, Term>> = synchronized(this) {
        val own = personal.startingAt(lang.code, text)?.let { e -> personalTerms(lang, e).map { e.text to it } }.orEmpty()
        val h = handle(lang) ?: return own
        val a = JSONArray(Hoshidicts.nativeLookup(h, text, max))
        own + (0 until a.length()).map { i -> a.getJSONObject(i).let { it.getString("matched") to parseTerms(JSONArray().put(it.getJSONObject("term"))).first() } }.let { s -> s.zip(Redirects.follow(s.map { it.second }) { w -> parseTerms(JSONArray(Hoshidicts.nativeQuery(h, w))) }).mapNotNull { (p, t) -> t?.let { p.first to it } } }
    }

    /** Each enabled dictionary's styles.css, by dictionary title. */
    fun styles(lang: Lang): Map<String, String> = synchronized(this) {
        val h = handle(lang) ?: return emptyMap()
        val o = JSONObject(Hoshidicts.nativeStyles(h))
        o.keys().asSequence().associateWith { o.getString(it) }
    }

    /** A dictionary's media file (an image in its structured content), or null. */
    fun media(lang: Lang, dict: String, path: String): ByteArray? = synchronized(this) {
        handle(lang)?.let { Hoshidicts.nativeMedia(it, dict, path) }
    }

    /** The group a dictionary belongs to, by its title. */
    fun groupOf(lang: Lang, title: String): String = if (title == PersonalDictionary.TITLE) "Bilingual" else
        of(lang).firstOrNull { it.title == title }?.group.orEmpty().let { if (it.startsWith("JA-JA")) "Monolingual" else it }
            .ifBlank { wtyGroup(title) } // wty dictionaries imported before groups were set (item 33)

    private fun handle(lang: Lang): Long? {
        handles[lang.code]?.let { return it }
        val dicts = of(lang).filter { it.enabled }
        if (dicts.none { it.terms > 0 }) return null
        val h = Hoshidicts.nativeOpen()
        for (d in dicts) {
            val dir = File(base, d.folder).path
            if (d.terms > 0) Hoshidicts.nativeAdd(h, dir, 0)
            if (d.freq > 0) Hoshidicts.nativeAdd(h, dir, 1)
            if (d.pitch > 0) Hoshidicts.nativeAdd(h, dir, 2)
            if (d.kanji > 0) Hoshidicts.nativeAdd(h, dir, 3)
        }
        handles[lang.code] = h
        return h
    }

    private fun closeAll() {
        handles.values.forEach { Hoshidicts.nativeClose(it) }
        handles.clear()
    }

    private fun edit(change: (List<Dict>) -> List<Dict>) {
        closeAll()
        save(change(_all.value))
    }

    private fun save(list: List<Dict>) {
        _all.value = list; _shown.value = list.filterNot { it.hidden }; version++
        listFile.writeText(JSONArray(list.map(::toJson)).toString())
    }

    /** A dictionary copied from another device into its folder (the Wi-Fi transfer): listed last, unless it is already. */
    fun addCopied(d: Dict) = synchronized(this) { if (_all.value.none { it.folder == d.folder }) edit { it + d } }

    private fun load(): List<Dict> = runCatching {
        val a = JSONArray(listFile.readText())
        (0 until a.length()).map { i -> fromJson(a.getJSONObject(i)) }.filter { File(base, it.folder).isDirectory }
    }.onFailure { if (listFile.exists()) Log.w("kumapie", "yomitan list: $it") }.getOrDefault(emptyList())

    /** A headword with what each dictionary says about it. */
    data class Term(val expression: String, val reading: String, val glossaries: List<Glossary>,
                    val frequencies: List<Pair<String, String>>, val pitches: List<Pair<String, List<Int>>>,
                    /** IPA transcriptions from IPA dictionaries (wty-de-en-ipa: "/fʁaɪ̯/"). */
                    val ipa: List<String> = emptyList())

    /** One dictionary's entry: its senses as plain text (structured content flattened), and its tags. */
    data class Glossary(val dict: String, val senses: List<String>, val tags: String, val formOf: List<String> = emptyList(),
                        /** The glossary as the dictionary has it (JSON: strings and structured content), for HTML. */
                        val raw: String = "")

    companion object {
        /** "[Bilingual, onomatopoeia] Onomatoproject.zip" -> "Bilingual"; no brackets -> "". */
        fun groupOf(fileName: String): String =
            Regex("""^\[([^\]]+)]""").find(fileName.substringAfterLast('/'))?.groupValues?.get(1)?.split(',', '・')?.first()?.trim()
                ?.let { if (it.startsWith("JA-JA")) "Monolingual" else it }.orEmpty()

        /** wty-en-en -> "Monolingual", wty-de-en -> "Bilingual"; any other title -> "". */
        fun wtyGroup(title: String): String =
            Regex("""^wty-(\w+)-(\w+)(-gloss)?$""").find(title)?.groupValues
                ?.let { if (it[1] == it[2]) "Monolingual" else "Bilingual" }.orEmpty()

        @Volatile private var instance: YomitanDictionaries? = null

        fun toJson(d: Dict): JSONObject = JSONObject().put("folder", d.folder).put("title", d.title).put("lang", d.lang)
            .put("revision", d.revision).put("terms", d.terms).put("freq", d.freq).put("pitch", d.pitch).put("kanji", d.kanji)
            .put("enabled", d.enabled).put("updatable", d.updatable).put("indexUrl", d.indexUrl).put("downloadUrl", d.downloadUrl)
            .put("group", d.group)

        fun fromJson(o: JSONObject) = Dict(o.getString("folder"), o.getString("title"), o.getString("lang"), o.optString("revision"),
            o.optLong("terms"), o.optLong("freq"), o.optLong("pitch"), o.optLong("kanji"), o.optBoolean("enabled", true),
            o.optBoolean("updatable"), o.optString("indexUrl").takeIf { it.isNotBlank() },
            o.optString("downloadUrl").takeIf { it.isNotBlank() }, o.optString("group"))

        /** One per process: the app and the update job share the list and the open dictionaries. */
        fun get(context: Context): YomitanDictionaries =
            instance ?: synchronized(this) { instance ?: YomitanDictionaries(context.applicationContext).also { instance = it } }

        fun parseTerms(a: JSONArray): List<Term> = (0 until a.length()).map { i ->
            val t = a.getJSONObject(i)
            val g = t.getJSONArray("glossaries")
            val f = t.getJSONArray("frequencies")
            val p = t.getJSONArray("pitches")
            Term(t.getString("expression"), JapaneseLookup.cleanReading(t.getString("reading")),
                (0 until g.length()).map { j ->
                    g.getJSONObject(j).let { e ->
                        Glossary(e.getString("dict"), senses(e.getString("glossary")),
                            listOf(e.optString("termTags"), e.optString("defTags")).filter { it.isNotBlank() }.joinToString(" "),
                            formOf(e.getString("glossary")), e.getString("glossary"))
                    }
                },
                (0 until f.length()).map { j ->
                    f.getJSONObject(j).let { e ->
                        val v = e.getJSONArray("values")
                        e.getString("dict") to (0 until v.length()).joinToString(", ") { k ->
                            v.getJSONObject(k).let { x -> x.optString("display").ifBlank { x.optInt("value").toString() } }
                        }
                    }
                },
                (0 until p.length()).map { j ->
                    p.getJSONObject(j).let { e ->
                        val pos = e.getJSONArray("positions")
                        e.getString("dict") to (0 until pos.length()).map { pos.getInt(it) }
                    }
                },
                (0 until p.length()).flatMap { j ->
                    p.getJSONObject(j).optJSONArray("ipa")?.let { a -> (0 until a.length()).map { a.getString(it) } }.orEmpty()
                }.distinct())
        }

        /**
         * A Yomitan glossary (a JSON array of strings and structured content) as plain-text senses: each list item of
         * structured content is one sense (kty and Jitendex put an entry's senses in one list), else each glossary
         * item is one. Etymology/notes (`details`), backlinks, furigana readings and images are left out.
         */
        fun senses(glossary: String): List<String> = runCatching {
            // A character's meaning is the name, not its From: and role lines.
            character(glossary)?.let { return listOf(it.first) }
            val a = JSONArray(glossary)
            (0 until a.length()).flatMap { i ->
                val item = a.get(i)
                // A Yomitan form-of item: [dictionary form, [inflection rules]] -> "second-person singular present of glauben".
                deinflection(item)?.let { (base, rules) -> return@flatMap listOf("${rules.joinToString(", ")} of $base") }
                // wty-xx-yy-gloss: one sense = an English label + its translations -> "libre, suelto (not imprisoned)".
                glossSense(item)?.let { return@flatMap listOf(it) }
                val items = ArrayList<Any?>().also { listItems(item, it) }
                (items.ifEmpty { listOf(item) }).mapNotNull { node ->
                    val sb = StringBuilder()
                    flatten(node, sb)
                    sb.toString().lines().map { it.trim().replace(Regex(" {2,}"), " ").replace(Regex(" ([;,.)])"), "$1") }
                        .filter { it.isNotEmpty() }.joinToString("; ").ifBlank { null }
                }
            }
        }.getOrDefault(listOf(glossary))

        /**
         * Bee's Character Dictionary (characterdictionary.tokyo): an entry's name in Latin letters and the honorific it
         * adds (壬氏様: "Jinshi", "様"; 壬氏: "Jinshi", null); null for any other dictionary's entry.
         */
        fun character(glossary: String): Pair<String, String?>? = runCatching {
            if ("\"name-romaji\"" !in glossary) return null
            val top = JSONArray(glossary).optJSONObject(0)?.optJSONArray("content") ?: return null
            val parts = (0 until top.length()).mapNotNull { top.optJSONObject(it) }
            val romaji = parts.firstOrNull { it.optJSONObject("data")?.optString("id") == "name-romaji" }?.optString("content")
            // An honorific's entry starts with a line of its own: [様, " — Very formal/respectful"].
            romaji?.let { it to parts.firstOrNull()?.takeIf { p -> !p.has("data") }?.optJSONArray("content")?.optJSONObject(0)?.optString("content") }
        }.getOrNull()

        /** A character entry's line under its face: the full name as written and its work ("高倉 健 · ダンダダン"); null for other entries. */
        fun who(glossary: String): String? = runCatching {
            if ("\"name-romaji\"" !in glossary) return null
            val top = JSONArray(glossary).optJSONObject(0)?.optJSONArray("content") ?: return null
            val name = (0 until top.length()).mapNotNull { top.optJSONObject(it) }
                .firstOrNull { it.optJSONObject("data")?.optString("id") == "name" }?.optString("content").orEmpty()
            val from = Regex("""From: ([^"\\]+)""").find(glossary)?.groupValues?.get(1)?.trim().orEmpty()
            listOf(name, from).filter { it.isNotBlank() }.joinToString(" · ").ifBlank { null }
        }.getOrNull()

        /**
         * A character entry is from [work]: its "From: <Japanese title>" and the work's title match once spaces,
         * punctuation and a volume number are gone ("くま クマ 熊 ベアー17" is くまクマ熊ベアー's). One holds the other,
         * so a sequel's book still finds its first season's title.
         */
        fun fromWork(glossary: String, work: String): Boolean {
            val w = workKey(work).trimEnd { it.isDigit() }
            if (w.length < 2) return false
            return Regex("""From: ([^"\\]+)""").findAll(glossary).any { m ->
                workKey(m.groupValues[1]).let { f -> f.length >= 2 && (f in w || w in f) }
            }
        }

        private fun workKey(s: String) =
            java.text.Normalizer.normalize(s, java.text.Normalizer.Form.NFKC).lowercase().filter { it.isLetterOrDigit() }

        /** The first picture in a glossary's structured content, not a letter drawn as an image (EPWING gaiji: sized in em). */
        fun picturePath(glossary: String): String? {
            fun walk(o: Any?): String? = when (o) {
                is JSONObject -> if (o.optString("tag") == "img" && o.has("path") && o.optString("sizeUnits") != "em") o.getString("path")
                    else o.keys().asSequence().firstNotNullOfOrNull { walk(o.opt(it)) }
                is JSONArray -> (0 until o.length()).firstNotNullOfOrNull { walk(o.opt(it)) }
                else -> null
            }
            if ("\"path\"" !in glossary) return null
            return walk(runCatching { org.json.JSONTokener(glossary).nextValue() }.getOrNull())
        }

        /** The image file of a character entry's portrait (not its voice actor's, which comes later), or null. JSON may escape its slash ("img\/c1.jpg": kumahub.chardict). */
        fun portraitPath(glossary: String): String? =
            if ("\"portrait-container\"" !in glossary) null else Regex(""""path"\s*:\s*"([^"]+)"""").find(glossary)?.groupValues?.get(1)?.replace("\\/", "/")

        private fun glossSense(item: Any?): String? {
            if (item !is JSONObject || !item.toString().contains("\"sense-label\"")) return null
            var label = ""
            val words = ArrayList<Any?>()
            fun walk(n: Any?) {
                when (n) {
                    is JSONArray -> for (i in 0 until n.length()) walk(n.get(i))
                    is JSONObject -> when {
                        n.optJSONObject("data")?.optString("content") == "sense-label" -> label = StringBuilder().also { flatten(n, it) }.toString().trim()
                        n.optString("tag") == "li" -> words += n
                        else -> walk(n.opt("content"))
                    }
                }
            }
            walk(item)
            val text = words.joinToString(", ") { StringBuilder().also { sb -> flatten(it, sb) }.toString().trim() }
            return if (text.isBlank()) null else text + if (label.isNotBlank()) " ($label)" else ""
        }

        /** The dictionary forms a glossary's form-of items point to ("glaubst" -> "glauben"). */
        fun formOf(glossary: String): List<String> = runCatching {
            val a = JSONArray(glossary)
            (0 until a.length()).mapNotNull { deinflection(a.get(it))?.first }.distinct()
        }.getOrDefault(emptyList())

        private fun deinflection(item: Any?): Pair<String, List<String>>? {
            if (item !is JSONArray || item.length() != 2 || item.opt(0) !is String || item.opt(1) !is JSONArray) return null
            val rules = item.getJSONArray(1)
            return item.getString(0) to (0 until rules.length()).map { rules.optString(it) }
        }

        private val blocks = setOf("div", "p", "li", "ol", "ul", "tr", "table", "br", "summary")
        private val skipped = setOf("rt", "rp", "img", "details")
        private val skippedData = setOf("backlink", "preamble", "attribution")

        private fun isSkipped(node: JSONObject) = node.optString("tag") in skipped ||
            node.optJSONObject("data")?.optString("content") in skippedData

        /** The outermost `li` nodes under [node] (not inside skipped parts). */
        private fun listItems(node: Any?, out: MutableList<Any?>) {
            when (node) {
                is JSONArray -> for (i in 0 until node.length()) listItems(node.get(i), out)
                is JSONObject -> when {
                    isSkipped(node) -> {}
                    node.optString("tag") == "li" -> out += node
                    else -> listItems(node.opt("content"), out)
                }
            }
        }

        private fun flatten(node: Any?, sb: StringBuilder) {
            when (node) {
                is String -> sb.append(node)
                is JSONArray -> for (i in 0 until node.length()) flatten(node.get(i), sb)
                is JSONObject -> when (node.optString("type")) {
                    "text" -> sb.append(node.optString("text"))
                    "image" -> {}
                    "structured-content" -> flatten(node.opt("content"), sb)
                    else -> {
                        if (isSkipped(node)) return
                        val block = node.optString("tag") in blocks
                        if (block && sb.isNotEmpty() && sb.last() != '\n') sb.append('\n')
                        flatten(node.opt("content"), sb)
                        if (block && sb.isNotEmpty() && sb.last() != '\n') sb.append('\n')
                        // Tag labels are separate spans ("vi" "vt" "rare"): keep them apart in plain text.
                        if (!block && sb.isNotEmpty() && !sb.last().isWhitespace()) sb.append(' ')
                    }
                }
            }
        }
    }
}

/** Weekly, on an unmetered network: updates every updatable Yomitan dictionary ([YomitanDictionaries.update]). */
class YomitanUpdateWorker(context: android.content.Context, params: androidx.work.WorkerParameters) :
    androidx.work.CoroutineWorker(context, params) {
    override suspend fun doWork(): Result {
        val lines = YomitanDictionaries.get(applicationContext).update()
        lines.forEach { Log.i("kumapie", "yomitan update: $it") }
        return Result.success()
    }

    companion object {
        fun schedule(context: android.content.Context) {
            val request = androidx.work.PeriodicWorkRequestBuilder<YomitanUpdateWorker>(7, java.util.concurrent.TimeUnit.DAYS)
                .setConstraints(androidx.work.Constraints.Builder().setRequiredNetworkType(androidx.work.NetworkType.UNMETERED).build())
                .build()
            androidx.work.WorkManager.getInstance(context)
                .enqueueUniquePeriodicWork("yomitan-update", androidx.work.ExistingPeriodicWorkPolicy.KEEP, request)
        }
    }
}
