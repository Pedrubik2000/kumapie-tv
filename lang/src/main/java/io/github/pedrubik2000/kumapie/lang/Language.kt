package io.github.pedrubik2000.kumapie.lang

import android.content.Context
import androidx.compose.ui.graphics.asImageBitmap
import io.github.pedrubik2000.kumapie.data.EpisodeDetail
import io.github.pedrubik2000.kumapie.data.Lang
import io.github.pedrubik2000.kumapie.data.Settings
import io.github.pedrubik2000.kumapie.data.Word
import io.github.pedrubik2000.kumapie.i18n.tr
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

sealed interface Language {
    val lang: Lang
    val known: KnownWords
    val voice: Voice
    val missing: String?
    suspend fun lookup(tap: Tap): List<Headword>
    suspend fun entries(tap: Tap): List<DictEntry>
    fun say(hw: Headword)
    fun markKey(word: String): String
    fun wordOfMark(key: String): String?
    val model: Model
    val parserId: String
    fun judgedField(note: AnkiCards.Note): String?
    fun cardKeys(note: AnkiCards.Note): List<String>
    fun wordKeys(fields: List<String>): List<Set<String>>
    fun autoKnown(word: String): Boolean = false
    fun joinNames(episode: EpisodeDetail): EpisodeDetail = episode
}

interface Model {
    val label: String
    val name: String
    val about: String
    val downloadText: String
    val isReady: Boolean
    fun download()
    fun state(): kotlinx.coroutines.flow.Flow<String?>
}

data class Tap(val text: String, val offset: Int, val length: Int = 0, val key: String? = null, val lemma: String? = null) {
    val word: String get() = text.substring(offset.coerceIn(0, text.length), (offset + length).coerceIn(0, text.length))
}

data class Headword(val expression: String, val reading: String, val terms: List<YomitanDictionaries.Term>) {
    val frequencies get() = terms.flatMap { it.frequencies }.distinctBy { it.first }
    val pitches get() = terms.flatMap { it.pitches }.distinctBy { it.first }
}

class Japanese(context: Context, private val settings: Settings, val yomitan: YomitanDictionaries, private val scope: CoroutineScope) : Language {
    private val appContext = context.applicationContext
    override val lang: Lang = Lang.JAPANESE
    override val model = JapaneseModel(appContext)
    override val parserId get() = "sudachi-B-${JapaneseModel.VERSION}" + if (model.splitterReady) "+${JitenSplitter.ID}" else ""
    override val known = KnownWords(context, settings, this)
    private val finder by lazy { JapaneseLookup(model, yomitan) { known.cardIndex.cards(it).isNotEmpty() } }
    override val voice by lazy {
        Voice(appContext, lang) { t -> runCatching { finder.lookup(t, 0, t.length).firstOrNull { it.expression == t }?.reading }.getOrNull()?.takeIf { it.isNotBlank() } }
    }
    val audio by lazy { JapaneseAudio(appContext) }
    override val missing: String? get() = if (model.isReady) null else tr("Download the Japanese words dictionary (Sudachi) in Settings first.")

    override fun judgedField(note: AnkiCards.Note): String? = if (note.fields["Word"].isNullOrBlank()) "Sentence" else "Word"
    override fun cardKeys(note: AnkiCards.Note): List<String> {
        val keys = CardIndex.japaneseKeys(note)
        val (spelling, reading) = keys.firstOrNull()?.split('	') ?: return keys
        val other = runCatching { model.splitter()?.spellings(spelling, reading) }.getOrNull().orEmpty()
        return (keys + other.flatMap { listOf(CardIndex.japaneseKey(it, reading), it) } + tapped(note, spelling)).distinct()
    }

    private fun tapped(note: AnkiCards.Note, spelling: String): List<String> {
        val bold = Regex("""<b>([^<\[]+)""").find(note.fields["Sentence"].orEmpty())?.groupValues?.get(1)?.trim()
            ?.takeIf { it.isNotEmpty() && it != spelling } ?: return emptyList()
        if (!model.isReady) return listOf(bold)
        val word = runCatching { model.words(listOf(bold)).first().filter { it.isWord }.singleOrNull() }.getOrNull() ?: return emptyList()
        return listOf(bold, word.base)
    }

    private val auto = java.util.concurrent.ConcurrentHashMap<String, Boolean>()
    @Volatile var series = SeriesCharacters.ANY
    @Volatile private var dictsSeen = -1

    private fun fresh() {
        if (yomitan.version == dictsSeen) return
        dictsSeen = yomitan.version
        auto.clear()
        synchronized(faces) { faces.clear(); noFace.clear() }
    }

    override fun autoKnown(word: String): Boolean {
        if (!model.isReady) return false
        fresh()
        val at = series
        return auto.getOrPut("$at|$word") {
            yomitan.characterName(lang, word, at) != null || runCatching { model.parse(listOf(word)).first() }.getOrNull()?.singleOrNull()
                ?.let { it.pos == "感動詞" || it.sub == "固有名詞" } ?: false
        }
    }

    override fun joinNames(episode: EpisodeDetail): EpisodeDetail {
        fresh()
        val at = SeriesCharacters.playing(settings, episode.id).also { series = it }
        val started = System.currentTimeMillis()
        val scenes = episode.scenes.map { s -> s.copy(cues = s.cues.map { c ->
            c.copy(segments = JapaneseLookup.joinNames(c.segments) { yomitan.characterName(lang, it, at) })
        }) }
        val names = scenes.flatMap { s -> s.cues.flatMap { c -> c.segments.mapNotNull { it.word } } }.toSet() - episode.words.keys
        val faceStart = System.currentTimeMillis()
        val keys = scenes.flatMap { s -> s.cues.flatMap { c -> c.segments.mapNotNull { it.word } } }.toSet()
        var faceMs = 0L
        var charMs = 0L
        var autoMs = 0L
        var chars = 0
        fun <T> timed(add: (Long) -> Unit, f: () -> T): T { val t = System.currentTimeMillis(); return f().also { add(System.currentTimeMillis() - t) } }
        val portraits = keys.mapNotNull { k ->
            if (!timed({ charMs += it }) { yomitan.isCharacter(lang, k, at) }) return@mapNotNull null
            chars++
            if (!timed({ autoMs += it }) { if (model.isReady) autoKnown(k) else yomitan.characterName(lang, k, at) != null }) null
            else timed({ faceMs += it }) { face(k, episode.work, at) }?.let { k to it }
        }.toMap()
        val pictureStart = System.currentTimeMillis()
        val unknown = (keys - portraits.keys - names).filter { episode.words[it]?.let { w -> w.status == "k" || w.marked } != true && known.status(it) != "k" }
        val pictures = unknown.mapNotNull { k -> picture(k)?.let { k to it } }.toMap()
        android.util.Log.i("kumapie", "names: ${names.size} in ${faceStart - started} ms, faces: ${portraits.keys} of ${keys.size} words in " +
            "${pictureStart - faceStart} ms (isCharacter $charMs, $chars characters: autoKnown $autoMs, pictures $faceMs), pictures: ${pictures.size} of ${unknown.size} asked in ${System.currentTimeMillis() - pictureStart} ms")
        return episode.copy(scenes = scenes, words = episode.words + names.associateWith { Word("k", "") }, portraits = pictures + portraits)
    }

    private val faces = object : LinkedHashMap<String, androidx.compose.ui.graphics.ImageBitmap>(64, 0.75f, true) {
        override fun removeEldestEntry(eldest: MutableMap.MutableEntry<String, androidx.compose.ui.graphics.ImageBitmap>) = size > FACES
    }
    private val noFace = HashSet<String>()

    private fun cached(key: String, load: () -> ByteArray?): androidx.compose.ui.graphics.ImageBitmap? {
        synchronized(faces) { faces[key]?.let { return it }; if (key in noFace) return null }
        val bitmap = runCatching { load()?.let(::small)?.asImageBitmap() }.getOrNull()
        synchronized(faces) { if (bitmap != null) faces[key] = bitmap else noFace += key }
        return bitmap
    }

    private fun face(word: String, work: String?, at: Int) = cached("$at|${work.orEmpty()}|$word") { yomitan.characterPortrait(lang, word, work, at) }
    private fun picture(word: String) = cached("|pic|$word") { yomitan.wordPicture(lang, word) }

    private fun small(bytes: ByteArray): android.graphics.Bitmap? {
        val bounds = android.graphics.BitmapFactory.Options().apply { inJustDecodeBounds = true }
        android.graphics.BitmapFactory.decodeByteArray(bytes, 0, bytes.size, bounds)
        var sample = 1
        while (maxOf(bounds.outWidth, bounds.outHeight) / (sample * 2) >= 128) sample *= 2
        return android.graphics.BitmapFactory.decodeByteArray(bytes, 0, bytes.size, android.graphics.BitmapFactory.Options().apply { inSampleSize = sample })
    }

    override fun wordKeys(fields: List<String>): List<Set<String>> {
        val texts = fields.map(::plain)
        val words = if (model.splitterReady) model.words(texts) else null
        return model.parse(texts).mapIndexed { i, tokens ->
            (tokens + words?.get(i).orEmpty()).filter { it.isWord }.map { it.base }.toSet()
        }
    }

    private fun plain(field: String): String = android.text.Html.fromHtml(field, 0).toString()
        .replace(Regex("""\[[^\]]*]"""), "").replace(Regex(""":[0-9A-Za-z\-,]*"""), "").replace(Regex("""\s+"""), "")

    override suspend fun lookup(tap: Tap): List<Headword> =
        withContext(Dispatchers.Default) { finder.lookup(tap.text, tap.offset, tap.length) }

    override suspend fun entries(tap: Tap): List<DictEntry> = emptyList()

    fun readings(word: String): List<String> = JapaneseLookup.readings(word, yomitan.query(lang, word))

    fun nextReading(word: String, now: String): String = JapaneseLookup.next(readings(word), now).also { yomitan.personal.choose(word, it) }

    suspend fun forms(text: String, offset: Int): List<JapaneseLookup.Form> =
        withContext(Dispatchers.Default) { finder.forms(text, offset) }

    override fun markKey(word: String) = word
    override fun wordOfMark(key: String) = markWord(key)

    override fun say(hw: Headword) {
        scope.launch { if (!audio.play(hw.expression, hw.reading)) voice.speak(hw.expression, hw.reading.takeIf { it.isNotBlank() }) }
    }
}

class Languages(context: Context, settings: Settings, yomitan: YomitanDictionaries) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main)
    val japanese = Japanese(context, settings, yomitan, scope)
    val all: List<Language> = listOf(japanese)

    fun of(lang: Lang): Language = all.firstOrNull { it.lang == lang } ?: japanese
    fun of(code: String): Language = of(Lang.of(code))
    fun ofWord(word: String, code: String): Language = if (JAPANESE_TEXT.containsMatchIn(word)) japanese else of(code)
}

private const val FACES = 150

private val JAPANESE_TEXT = Regex("[぀-ヿ㐀-鿿]")
private val PREFIXED = Regex("^[a-z]{2}:")
private val LATIN = Regex("[A-Za-zÀ-ɏ]")

internal fun markWord(key: String): String? =
    key.takeIf { !PREFIXED.containsMatchIn(it) && (JAPANESE_TEXT.containsMatchIn(it) || !LATIN.containsMatchIn(it)) }
