package io.github.pedrubik2000.kumapie.lang

import kumahub.jiten.SudachiSystem

import android.content.Context
import io.github.pedrubik2000.kumapie.i18n.tr
import androidx.work.Constraints
import androidx.work.ExistingWorkPolicy
import androidx.work.NetworkType
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkManager
import com.worksap.nlp.sudachi.Config
import com.worksap.nlp.sudachi.Dictionary
import com.worksap.nlp.sudachi.Tokenizer
import kotlinx.coroutines.flow.Flow
import java.io.File

class JapaneseModel(private val context: Context) : Model {
    private val base = File(context.getExternalFilesDir(null) ?: context.filesDir, "models")
    val dic = File(base, "sudachi-core-$VERSION.dic")
    override val label = "Japanese dictionary"
    override val name get() = if (splitterReady) "Sudachi core + Jiten" else "Sudachi core"
    override val about = "The Japanese dictionary (about 80 MB to download, 200 MB on the device, once) splits Japanese into words."
    override val downloadText = "Download the Japanese dictionary"
    override val isReady: Boolean get() = dic.exists()
    val splitterFiles = SPLITTER_FILES.map { File(base, it) }
    val splitterReady: Boolean get() = isReady && splitterFiles.all { it.exists() }
    private val work get() = WorkManager.getInstance(context)

    fun fetchSplitter(server: String) {
        base.mkdirs()
        for (f in splitterFiles) if (!f.exists()) {
            val part = File(f.path + ".part")
            (java.net.URL("$server/api/models/${f.name}").openConnection() as java.net.HttpURLConnection).run {
                connectTimeout = 15_000
                readTimeout = 60_000
                try {
                    if (responseCode != 200) throw java.io.IOException("${f.name}: HTTP $responseCode")
                    inputStream.use { i -> part.outputStream().use { i.copyTo(it) } }
                } finally { disconnect() }
            }
            if (!part.renameTo(f)) throw java.io.IOException("${f.name}: couldn't move it into place")
        }
    }

    override fun download() {
        val request = OneTimeWorkRequestBuilder<JapaneseModelWorker>()
            .setConstraints(Constraints.Builder().setRequiredNetworkType(NetworkType.CONNECTED).build())
            .build()
        work.enqueueUniqueWork(WORK, ExistingWorkPolicy.KEEP, request)
    }

    override fun state(): Flow<String?> = AssetWorker.state(work, WORK)

    data class Token(val surface: String, val base: String, val reading: String, val pos: String, val begin: Int, val sub: String = "") {
        val isWord: Boolean get() = pos != "補助記号" && pos != "空白"
    }

    fun parse(texts: List<String>): List<List<Token>> = synchronized(Companion) {
        val tok = tokenizer()
        texts.map { tokens(tok, it) }
    }

    fun words(texts: List<String>, background: Boolean = false): List<List<Token>> {
        if (texts.size == 1) lines[texts[0]]?.let { return listOf(it) }
        if (!background) building.incrementAndGet()
        try { return wordsOf(texts, background).also { if (!background && texts.size > 1) lines = texts.zip(it).toMap() } } finally { if (!background) building.decrementAndGet() }
    }

    private fun wordsOf(texts: List<String>, background: Boolean): List<List<Token>> {
        val s = splitter() ?: return parse(texts).map(::join)
        val saved = if (texts.size > 1) File(context.cacheDir, "jiten/" + key(texts, splitterFiles.sumOf { it.lastModified() }) + ".json") else null
        saved?.takeIf { it.exists() }?.let { f -> runCatching { decode(f.readText()) }.getOrNull()?.takeIf { it.size == texts.size } }?.let {
            android.util.Log.i("kumapie", "jiten split: ${texts.size} lines from the device")
            return it
        }
        val t = android.os.SystemClock.elapsedRealtime()
        var first = 0L
        return texts.mapIndexed { i, x ->
            if (background) while (building.get() > 0) Thread.sleep(200)
            synchronized(SPLIT) { s.split(x) }.also { if (i == 0) first = android.os.SystemClock.elapsedRealtime() - t }
        }
            .also { if (texts.size > 1) android.util.Log.i("kumapie", "jiten split: ${texts.size} lines in ${android.os.SystemClock.elapsedRealtime() - t} ms (first $first)") }
            .also { words -> saved?.let { f -> runCatching { f.parentFile?.mkdirs(); f.writeText(encode(words)) } } }
    }

    fun splitter(): JitenSplitter? = if (!splitterReady) null else synchronized(Companion) {
        jiten ?: JitenSplitter(splitterFiles[0], dic, splitterFiles[1]).also { jiten = it }
    }

    fun warm() {
        if (isReady) download()
        if (!splitterReady) return
        Thread {
            val t = android.os.SystemClock.elapsedRealtime()
            runCatching { splitter()?.let { s -> synchronized(SPLIT) { s.split("あ") } } }.onFailure { android.util.Log.w("kumapie", "jiten splitter warm failed: $it") }
            android.util.Log.i("kumapie", "jiten splitter warm in ${android.os.SystemClock.elapsedRealtime() - t} ms")
        }.apply { priority = Thread.MIN_PRIORITY; isDaemon = true }.start()
    }

    private fun tokenizer(): Tokenizer = synchronized(Companion) {
        loaded?.takeIf { it.first == dic.path }?.second ?: run {
            check(isReady) { tr("The Japanese dictionary isn't downloaded yet.") }
            val d: Dictionary = Dictionary.load(Config.defaultConfig().systemDictionary(SudachiSystem.of(dic.toPath())))
            d.tokenizer().also { loaded = dic.path to it }
        }
    }

    companion object {
        private val SPLIT = Any()
        @Volatile private var lines: Map<String, List<Token>> = emptyMap()
        private val building = java.util.concurrent.atomic.AtomicInteger()

        fun key(texts: List<String>, version: Long): String = java.security.MessageDigest.getInstance("SHA-1")
            .digest((version.toString() + "\n" + texts.joinToString("\n")).toByteArray()).joinToString("") { "%02x".format(it) }

        fun encode(words: List<List<Token>>): String = words.joinToString("\u001E") { line ->
            line.joinToString("\u001F") { listOf(it.surface, it.base, it.reading, it.pos, it.begin.toString(), it.sub).joinToString("\u001D") } }

        fun decode(text: String): List<List<Token>> = text.split('\u001E').map { line ->
            if (line.isEmpty()) emptyList() else line.split('\u001F').map { t ->
                t.split('\u001D').let { f -> Token(f[0], f[1], f[2], f[3], f[4].toInt(), f[5]) } } }

        private val HEADS = setOf("動詞", "形容詞")
        val HONORIFIC = setOf("さん", "ちゃん", "くん", "君", "様", "さま", "たち", "達", "殿", "氏")
        private val CONNECTIVE = setOf("て", "で", "ちゃ", "じゃ")

        fun tokens(tok: Tokenizer, text: String): List<Token> = tok.tokenize(Tokenizer.SplitMode.B, text).map {
            Token(it.surface(), modern(it.surface(), it.dictionaryForm()), it.readingForm(), it.partOfSpeech()[0], it.begin(), it.partOfSpeech()[1])
        }

        internal fun modern(surface: String, dictionary: String): String =
            if (dictionary.endsWith("ずる") && surface.startsWith(dictionary.dropLast(2) + "じ")) dictionary.dropLast(2) + "じる" else dictionary

        fun join(tokens: List<Token>): List<Token> {
            val out = ArrayList<Token>()
            var last = ""
            var opens = true
            var boundary = true
            for (t in tokens) {
                val cur = out.lastOrNull()
                if (cur != null && !boundary && cur.pos == "接頭辞" && t.pos in setOf("名詞", "形状詞", "動詞")) {
                    out[out.lastIndex] = cur.copy(surface = cur.surface + t.surface, base = t.base,
                        reading = cur.reading + t.reading, pos = t.pos, sub = t.sub)
                    last = t.pos
                    continue
                }
                var joins: String? = null
                if (cur != null && !boundary) {
                    val head = cur.pos
                    joins = when {
                        t.pos == "接尾辞" && t.surface !in HONORIFIC && head != "助詞" && head != "助動詞" -> "noun"
                        head in HEADS && (t.pos == "助動詞" ||
                            (t.pos == "助詞" && t.sub == "接続助詞" && t.surface in CONNECTIVE && last != "助詞") ||
                            (t.sub == "非自立可能" && t.pos in HEADS && last in setOf("助詞", "助動詞", "動詞"))) -> "inflect"
                        head == "助動詞" && (t.pos == "助動詞" || (t.pos == "形容詞" && t.sub == "非自立可能")) -> "inflect"
                        opens && cur.surface in setOf("で", "だ") && t.pos == "助詞" && t.surface in setOf("も", "って", "けど", "から", "けれど") -> "conj"
                        else -> null
                    }
                }
                when (joins) {
                    "noun" -> out[out.lastIndex] = cur!!.copy(surface = cur.surface + t.surface, base = cur.surface + t.surface,
                        reading = cur.reading + t.reading, pos = "名詞", sub = "")
                    "conj" -> out[out.lastIndex] = cur!!.copy(surface = cur.surface + t.surface, base = cur.surface + t.surface,
                        reading = cur.reading + t.reading, pos = "接続詞", sub = "")
                    "inflect" -> out[out.lastIndex] = cur!!.copy(surface = cur.surface + t.surface, reading = cur.reading + t.reading)
                    else -> { out += t; opens = boundary }
                }
                if (joins == "conj") opens = false
                last = t.pos
                boundary = t.pos == "補助記号" || t.pos == "空白"
            }
            return out
        }

        const val VERSION = "20260723.1"
        const val URL = "https://files.pythonhosted.org/packages/85/af/ba8419f684865b8cca587e01cedb41ba83fbdc985d75ab9e6ff38fdedf1a/" +
            "sudachidict_core-$VERSION-py3-none-any.whl"
        const val WHEEL_SHA256 = "2b711055dca03423869e491eca0ddbe3e17c4d7418ed738fd7c75d4e0eb9e4b1"
        private const val WORK = "japanese-model"
        @Volatile private var loaded: Pair<String, Tokenizer>? = null
        @Volatile private var jiten: JitenSplitter? = null
        val SPLITTER_FILES = listOf("jiten-lexicon.tsv.gz", "jiten_user_core.dic")
    }
}
