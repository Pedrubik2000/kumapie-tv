package io.github.pedrubik2000.kumapie.lang

import kumahub.jiten.SudachiSystem

import com.worksap.nlp.sudachi.Config
import com.worksap.nlp.sudachi.DictionaryFactory
import com.worksap.nlp.sudachi.Tokenizer
import kumahub.jiten.DeckWord
import kumahub.jiten.JitenLexicon
import kumahub.jiten.JitenParser
import kumahub.jiten.JmDictFormType
import kumahub.jiten.KanaConverter
import kumahub.jiten.MorphologicalAnalyser
import kumahub.jiten.PartOfSpeech
import org.json.JSONArray
import org.json.JSONObject
import java.io.File

class JitenSplitter(private val lexicon: File, private val systemDic: File, private val userDic: File?) {
    private var parser: JitenParser? = null
    private var sudachi: Tokenizer? = null

    private fun parser(): JitenParser = parser ?: JitenLexicon.cached(lexicon, File(lexicon.parentFile, "jiten-lexicon.bin")).let { lex ->
        JitenParser(lex, MorphologicalAnalyser(lex, systemDic.toPath(), userDic?.toPath()))
    }.also { parser = it }

    @Synchronized
    fun spellings(spelling: String, reading: String): Set<String> {
        val lex = parser().lexicon
        fun ids(text: String) = (lex.lookup(text)?.toList().orEmpty() + lex.lookup(KanaConverter.toHiragana(text))?.toList().orEmpty())
            .distinct().filterNot(lex::isNameOnly)
        val read = KanaConverter.toHiragana(reading)
        val entries = ids(spelling).mapNotNull(lex::getWord).filter { w -> w.forms.any { it.text == spelling } }
        val words = entries.filter { w -> w.forms.any { it.formType == JmDictFormType.KanaForm && KanaConverter.toHiragana(it.text) == read } }
            .ifEmpty { entries.takeIf { it.size == 1 }.orEmpty() }
        return words.flatMap { w ->
            w.forms.filter { f -> !f.isSearchOnly && (f.formType == JmDictFormType.KanjiForm || ids(f.text) == listOf(w.wordId)) }
                .map { it.text }
        }.toSet() - spelling
    }

    @Synchronized
    fun split(text: String): List<JapaneseModel.Token> {
        val p = parser()
        val words = runCatching { p.parseText(text) }.getOrElse { emptyList() }
        val out = ArrayList<JapaneseModel.Token>()
        var at = 0
        val pieces = Pieces(text)
        for (w in words) {
            val surface = w.originalText
            val found = if (surface.isEmpty()) -1 else text.indexOf(surface, at)
            if (found < 0) continue
            gap(text, at, found, out)
            out += token(p, w, found).let { t -> pieces.reading(found, found + surface.length)?.let { t.copy(reading = it) } ?: t }
            at = found + surface.length
        }
        gap(text, at, text.length, out)
        return joinPrefix(out)
    }

    private fun gap(text: String, from: Int, to: Int, out: MutableList<JapaneseModel.Token>) {
        if (from >= to) return
        val piece = text.substring(from, to)
        if (!JAPANESE.containsMatchIn(piece)) {
            out += JapaneseModel.Token(piece, piece, "", if (piece.isBlank()) "空白" else "補助記号", from)
            return
        }
        JapaneseModel.join(JapaneseModel.tokens(sudachi(), piece)).forEach { out += it.copy(begin = it.begin + from) }
    }

    private fun sudachi() = sudachi ?: DictionaryFactory().create(Config.defaultConfig().systemDictionary(SudachiSystem.of(systemDic.toPath()))).create()
        .also { sudachi = it }

    private inner class Pieces(private val text: String) {
        private val modes = listOf(Tokenizer.SplitMode.C, Tokenizer.SplitMode.B, Tokenizer.SplitMode.A)
        private val split = arrayOfNulls<List<com.worksap.nlp.sudachi.Morpheme>>(modes.size)

        fun reading(from: Int, to: Int): String? {
            for (m in modes.indices) {
                val ms = split[m] ?: sudachi().tokenize(modes[m], text).toList().also { split[m] = it }
                val first = ms.indexOfFirst { it.begin() == from }.takeIf { it >= 0 } ?: continue
                val read = StringBuilder()
                for (x in ms.subList(first, ms.size)) {
                    read.append(x.readingForm())
                    if (x.end() == to) return read.toString()
                    if (x.end() > to) break
                }
            }
            return null
        }
    }

    private fun token(p: JitenParser, w: DeckWord, begin: Int): JapaneseModel.Token {
        val form = p.lexicon.getWord(w.wordId)?.forms?.getOrNull(w.readingIndex)?.text
            ?.takeUnless { katakana(it) == katakana(w.originalText) }
        val pos = w.partsOfSpeech.firstOrNull() ?: w.sudachiPartOfSpeech
        return JapaneseModel.Token(w.originalText, form ?: w.originalText, katakana(w.sudachiReading), SUDACHI_POS[pos] ?: "名詞", begin,
            if (pos == PartOfSpeech.Name) "固有名詞" else "")
    }

    companion object {
        const val ID = "jiten-2"
        private val JAPANESE = Regex("[぀-ヿ㐀-鿿々]")

        private val PREFIX = setOf("お", "ご", "御")
        private val JOINS = setOf("名詞", "形状詞", "形容詞", "動詞")

        fun joinPrefix(tokens: List<JapaneseModel.Token>): List<JapaneseModel.Token> {
            val out = ArrayList<JapaneseModel.Token>()
            for (t in tokens) {
                val p = out.lastOrNull()
                if (p != null && p.pos == "接頭辞" && p.surface in PREFIX && p.begin + p.surface.length == t.begin &&
                    t.pos in JOINS && t.sub != "固有名詞")
                    out[out.lastIndex] = t.copy(surface = p.surface + t.surface, reading = p.reading + t.reading, begin = p.begin)
                else out += t
            }
            return out
        }

        private fun katakana(s: String) = buildString { for (c in s) append(if (c in 'ぁ'..'ゖ') c + 0x60 else c) }

        private val SUDACHI_POS = mapOf(
            PartOfSpeech.Verb to "動詞", PartOfSpeech.IAdjective to "形容詞", PartOfSpeech.NaAdjective to "形状詞",
            PartOfSpeech.Adverb to "副詞", PartOfSpeech.AdverbTo to "副詞", PartOfSpeech.Particle to "助詞",
            PartOfSpeech.Auxiliary to "助動詞", PartOfSpeech.Conjunction to "接続詞", PartOfSpeech.Adnominal to "連体詞",
            PartOfSpeech.PrenounAdjectival to "連体詞", PartOfSpeech.Interjection to "感動詞", PartOfSpeech.Filler to "感動詞",
            PartOfSpeech.Prefix to "接頭辞", PartOfSpeech.Suffix to "接尾辞", PartOfSpeech.NounSuffix to "接尾辞",
            PartOfSpeech.Pronoun to "代名詞", PartOfSpeech.Symbol to "補助記号", PartOfSpeech.SupplementarySymbol to "補助記号",
            PartOfSpeech.BlankSpace to "空白",
        )

        fun segments(text: String, tokens: List<JapaneseModel.Token>): JSONArray {
            val out = JSONArray()
            var pos = 0
            for (t in tokens.sortedBy { it.begin }) {
                if (!t.isWord || t.begin < pos) continue
                if (t.begin > pos) out.put(JSONArray().put(text.substring(pos, t.begin)).put(JSONObject.NULL))
                out.put(JSONArray().put(t.surface).put(t.base))
                pos = t.begin + t.surface.length
            }
            if (pos < text.length) out.put(JSONArray().put(text.substring(pos)).put(JSONObject.NULL))
            return out
        }
    }
}

fun resplitEpisode(json: JSONObject, split: (String) -> List<JapaneseModel.Token>): JSONObject {
    val old = json.optJSONObject("words") ?: JSONObject()
    val words = JSONObject()
    val scenes = json.optJSONArray("scenes") ?: JSONArray()
    for (i in 0 until scenes.length()) {
        val scene = scenes.getJSONObject(i)
        if (!scene.optBoolean("german", true)) continue
        val cues = scene.optJSONArray("cues") ?: continue
        for (j in 0 until cues.length()) {
            val cue = cues.getJSONObject(j)
            val seg = cue.optJSONArray("seg") ?: continue
            val text = buildString { for (k in 0 until seg.length()) append(seg.getJSONArray(k).getString(0)) }
            val fresh = JitenSplitter.segments(text, split(text))
            cue.put("seg", fresh)
            for (k in 0 until fresh.length()) {
                val key = fresh.getJSONArray(k).opt(1) as? String ?: continue
                if (!words.has(key)) words.put(key, old.optJSONObject(key) ?: JSONObject().put("s", "u").put("g", ""))
            }
        }
    }
    json.put("words", words)
    json.put("splitter", JitenSplitter.ID)
    return json
}

fun resplitEpisode(json: JSONObject, splitter: JitenSplitter): JSONObject = resplitEpisode(json, splitter::split)
