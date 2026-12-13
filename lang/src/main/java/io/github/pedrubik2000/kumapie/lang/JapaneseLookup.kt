package io.github.pedrubik2000.kumapie.lang

import io.github.pedrubik2000.kumapie.data.Lang
import io.github.pedrubik2000.kumapie.data.Segment

class JapaneseLookup(private val model: JapaneseModel, private val dicts: YomitanDictionaries, private val hasCard: (String) -> Boolean = { false }) {

    fun token(text: String, offset: Int): JapaneseModel.Token? =
        model.words(listOf(text)).first().lastOrNull { it.begin <= offset }?.takeIf { it.isWord }

    fun lookup(text: String, offset: Int, length: Int = 0): List<Headword> {
        val ja = Lang.JAPANESE
        dicts.personal.at(ja.code, text, offset)?.let { return headwords(dicts.query(ja, it.text)) }
        val tok = token(text, offset)
        val found = ArrayList<YomitanDictionaries.Term>()
        val from = tok?.begin ?: offset
        val scanned = dicts.scan(ja, text.substring(from.coerceIn(0, text.length)))
        val sudachi = tok?.let { t -> if (t.surface == t.base) readingIn(text, t) else if (prefixed(t) && t.surface.drop(1) == t.base) hiragana(t.reading).drop(1) else null }
        val bySudachi = { t: YomitanDictionaries.Term ->
            when {
                tok != null && t.expression != tok.base && kana(tok.surface) && readingOf(t) == hiragana(tok.surface) -> 1
                tok == null || t.expression != tok.base -> 2
                sudachi != null && readingOf(t).let { r -> r.isNotEmpty() && r != sudachi } -> 1
                else -> 0
            } }
        val sorted = scanned.sortedWith(compareBy({ -it.first.length }, { bySudachi(it.second) }))
        val (first, later) = if (tok != null && prefixed(tok)) sorted.partition { it.first.length >= tok.surface.length } else sorted to emptyList()
        found += first.map { it.second }
        if (tok != null) found += (dicts.query(ja, tok.base) + if (tok.surface != tok.base) dicts.query(ja, tok.surface) else emptyList())
            .sortedBy(bySudachi)
        found += later.map { it.second }
        return headwords(found.distinct())
    }

    private fun headwords(found: List<YomitanDictionaries.Term>): List<Headword> {
        val out = LinkedHashMap<Pair<String, String>, MutableList<YomitanDictionaries.Term>>()
        for (t in found) if (readingOf(t).isNotEmpty()) out.getOrPut(t.expression to readingOf(t)) { ArrayList() } += t
        for (t in found) if (readingOf(t).isEmpty()) {
            val key = out.keys.firstOrNull { it.first == t.expression } ?: (t.expression to "")
            out.getOrPut(key) { ArrayList() } += t
        }
        val order = found.map { it.expression }.distinct()
        return out.entries.sortedBy { order.indexOf(it.key.first) }.map { (k, v) -> Headword(k.first, k.second, v) }
    }

    private fun readingIn(text: String, t: JapaneseModel.Token) = reading(text, t.begin, t.base, hiragana(t.reading), dicts.query(Lang.JAPANESE, t.base), dicts.personal.reading(t.base), hasCard)

    fun forms(text: String, offset: Int): List<Form> {
        dicts.personal.at(Lang.JAPANESE.code, text, offset)?.let { e ->
            val written = e.target.ifEmpty { e.text }
            val heads = headwords(dicts.query(Lang.JAPANESE, e.text))
            val head = heads.firstOrNull { it.expression == written } ?: heads.firstOrNull()
            val reading = head?.reading?.takeIf { it.isNotBlank() } ?: hiragana(e.reading).ifBlank {
                model.parse(listOf(written)).first().joinToString("") { hiragana(it.reading) } }
            return listOf(Form(written, reading, head, surface = e.text))
        }
        val w = model.words(listOf(text)).first().lastOrNull { it.begin <= offset }?.takeIf { it.isWord } ?: return emptyList()
        val heads = lookup(text, w.begin, w.surface.length)
        if (prefixed(w)) whole(w.surface, w.base) { dicts.query(Lang.JAPANESE, it) }?.let { terms ->
            val r = hiragana(w.reading)
            val found = headwords(terms).let { hs -> hs.firstOrNull { it.reading.isNotEmpty() && it.reading in r } ?: hs.firstOrNull() }
            return listOf(found?.let { Form(it.expression, it.reading, it, surface = w.surface) } ?: Form(w.surface, r, null))
        }
        val skip = if (prefixed(w)) 1 else 0
        val (written, reading) = when {
            skip == 1 -> w.surface.drop(1) to hiragana(w.reading).drop(1)
            stretched(w) -> w.surface.replace("ー", "") to hiragana(w.reading).replace("ー", "")
            else -> w.surface to if (w.surface == w.base) readingIn(text, w) else hiragana(w.reading)
        }
        val scanned = dicts.scan(Lang.JAPANESE, text.substring(w.begin + skip))
        val covers = scanned.filter { it.first.length >= w.surface.length - skip }.map { it.second.expression }.toSet() + w.base + w.surface
        val covering = heads.filter { it.expression in covers && !piece(it.expression, w.surface) }
        val meant = covering.filter { h -> h.terms.any(::bilingual) }
        val own = meant.firstOrNull { it.expression == w.base && it.reading == reading } ?: meant.firstOrNull { it.expression == w.base }
            ?: meant.firstOrNull { kana(w.surface) && it.reading == reading } ?: meant.firstOrNull() ?: covering.firstOrNull { it.expression == w.base } ?: covering.firstOrNull()
        val out = mutableListOf(Form(written, reading, own))
        if (w.surface == w.base && dicts.personal.reading(w.base) == reading) out += readings(w.base, dicts.query(Lang.JAPANESE, w.base))
            .filter { it != reading && hasCard(japaneseKey(written, it)) }.map { r -> Form(written, r, heads.firstOrNull { it.expression == w.base && it.reading == r }) }
        val longest = scanned.filter { it.first.length == scanned.maxOfOrNull { s -> s.first.length } && it.first.length >= w.surface.length - skip }
        name(longest, heads)?.let { return listOf(it) }
        val (matched, term) = longest.firstOrNull { it.second.expression == w.base && readingOf(it.second) == reading && bilingual(it.second) }
            ?: longest.firstOrNull { it.second.expression == w.base && bilingual(it.second) }
            ?: longest.firstOrNull { bilingual(it.second) } ?: longest.firstOrNull() ?: return out
        val head = heads.firstOrNull { it.expression == term.expression && readingOf(term).let { r -> r.isEmpty() || r == it.reading } }
            ?: Headword(term.expression, readingOf(term), listOf(term))
        out += Form(matched, head.reading.takeIf { matched == term.expression && it.isNotBlank() }
            ?: model.parse(listOf(matched)).first().joinToString("") { hiragana(it.reading) }, head)
        out += Form(term.expression, head.reading, head)
        val dictionary = setOf(w.base, term.expression)
        val conjugated = { f: Form -> f.written !in dictionary && out.any { it.written in dictionary } &&
            (f.written == written || f.written == matched) && (w.surface != w.base || matched != term.expression) }
        return entryFirst(out.filterNot { written != w.surface && it.written == w.surface }.filterNot(conjugated).distinctBy { it.key },
            matched, Form(term.expression, head.reading, head), w.surface.length - skip)
    }

    private fun name(longest: List<Pair<String, YomitanDictionaries.Term>>, heads: List<Headword>): Form? {
        if (longest.isEmpty() || !longest.all { (_, t) -> t.glossaries.isNotEmpty() && t.glossaries.all { YomitanDictionaries.character(it.raw) != null } }) return null
        val (matched, term) = longest.first()
        if (matched.all { it in 'ぁ'..'ゖ' }) return null
        val honorific = term.glossaries.firstNotNullOfOrNull { YomitanDictionaries.character(it.raw)?.second }.orEmpty()
        val base = term.expression.removeSuffix(honorific)
        heads.firstOrNull { it.expression == base && readingOf(term).startsWith(it.reading) }?.let { return Form(it.expression, it.reading, it) }
        val own = heads.firstOrNull { it.expression == base }?.terms.orEmpty().filter { t -> t.glossaries.any { YomitanDictionaries.character(it.raw) != null } }
        if (readingOf(term).isEmpty() && own.isNotEmpty()) return Form(base, "", Headword(base, "", own))
        val head = heads.firstOrNull { it.expression == term.expression } ?: return null
        return Form(head.expression, head.reading, head)
    }

    private fun bilingual(t: YomitanDictionaries.Term) = t.glossaries.any { dicts.groupOf(Lang.JAPANESE, it.dict).contains("bilingual", ignoreCase = true) }

    data class Form(val written: String, val reading: String, val head: Headword?,
                    val surface: String = written) {
        val key get() = japaneseKey(written, reading)
    }

    private fun readingOf(t: YomitanDictionaries.Term): String =
        if (t.reading.isEmpty() || (t.reading == t.expression && t.expression.any { it.code in 0x4E00..0x9FFF })) "" else hiragana(t.reading)

    companion object {
        fun nameHeadword(dicts: YomitanDictionaries, written: String, word: String, series: Int): Headword? {
            val (w, chars) = listOf(written, word).filter { it == written || (written.length > it.length && written.startsWith(it)) }
                .firstNotNullOfOrNull { w -> dicts.characterTerms(Lang.JAPANESE, w, series).takeIf { it.isNotEmpty() }?.let { w to it } } ?: return null
            val terms = dicts.query(Lang.JAPANESE, w).filter { it.expression == w } + chars
            return Headword(w, terms.first().reading, terms)
        }

        fun bilingualMeanings(entry: String): List<String> = meanings(entry.replace(Regex("""｟[^｠]*｠|〔[^〕]*〕|〖[^〗]*〗|（[぀-ヿ㐀-鿿][^）]*）"""), ""), Int.MAX_VALUE).filter { m ->
            m.any { it in 'a'..'z' } && !(m.first().isUpperCase() && m.count { it == ' ' } >= 4 && m.trimEnd().last() in ".?!")
        }.flatMap { m ->
            val senses = mutableListOf(mutableListOf<String>())
            var translation = false
            var note = false
            var seenEnglish = false
            val pieces = m.split(';', '；').map(::englishPart).filter { it.isNotEmpty() }
            for (p in pieces) {
                val english = p.any { it in 'a'..'z' || it in 'A'..'Z' }
                if (english) seenEnglish = true
                when {
                    note -> note = false
                    p == "Note" -> note = true
                    !english -> { if (senses.last().isNotEmpty()) senses += mutableListOf<String>(); translation = seenEnglish }
                    translation -> translation = false
                    p.startsWith("See also") || pieces.size > 1 && p.lowercase().split(' ').all { w -> w in TAGS || w.matches(Regex("""\d*-?dan""")) } -> {}
                    p.any { it in 'a'..'z' } && p !in senses.last() -> senses.last() += p
                }
            }
            senses.filter { it.isNotEmpty() }.map { it.joinToString("; ").let { s -> if (s.length > 90) s.take(88).trimEnd() + "…" else s } }
        }.distinct().ifEmpty {
            listOfNotNull(Regex("""〖([^〗]*)〗""").find(entry)?.groupValues?.get(1)?.trim()?.takeIf { o -> o.any { it in 'a'..'z' || it in 'A'..'Z' } })
        }

        private fun englishPart(piece: String): String {
            val p = piece.trim()
            val latin = p.indexOfFirst { it in 'a'..'z' || it in 'A'..'Z' }
            if (latin < 0) return p
            var quoted = false
            val ja = p.withIndex().indexOfFirst { (i, c) ->
                if (c == '«') quoted = true else if (c == '»') quoted = false
                i > latin && !quoted && (c.code in 0x3040..0x30FF || c.code in 0x3400..0x9FFF || c in "《〔「【")
            }
            val start = if (p.take(latin).any { it.code in 0x3040..0x30FF || it.code in 0x3400..0x9FFF }) latin else 0
            return (if (ja < 0) p.substring(start) else p.substring(start, ja)).replace(Regex(" {2,}"), " ").trimEnd(' ', '.', '。', '←', '→')
        }

        private val TAGS = setOf("noun", "abbr.", "abbr", "transitive", "intransitive", "na-adj", "no-adj", "i-adj", "adverb", "adv",
            "suru", "kana", "usually", "colloquial", "honorific", "humble", "polite", "pronoun", "expression", "prefix", "suffix",
            "counter", "interjection", "conjunction", "particle", "auxiliary", "onomatopoeia", "slang", "archaic", "derogatory",
            "baseball", "sports", "music", "computing", "medicine", "law", "food", "cooking", "mathematics", "physics", "chemistry",
            "biology", "buddhism", "shinto", "finance", "business", "grammar", "linguistics", "military", "video", "games", "manga", "anime")

        fun monolingualDefinition(entry: String): String? = meanings(entry).asSequence()
            .map { it.replace(Regex("""（[^）]*）|《[^》]*》|〔[^〕]*〕|\([^)]*\)|〈[^〉]*〉|［[^］]*］|[■□＊*◆◇⦅⦆①-⑳㊀-㊉]"""), "")
                .substringBefore('「').substringBefore('；').trim(' ', ';', '：', ':', '・') }
            .firstOrNull { d -> d.count { it.code in 0x3040..0x30FF || it.code in 0x3400..0x9FFF } >= 4 }

        fun meanings(entry: String, max: Int = 90): List<String> =
            entry.split(Regex("""(?:^|[;；。\s])\s*(?:\d{1,2}|[①-⑳])\s+(?=\S)"""))
                .let { parts -> if (parts.size > 1 && parts[0].none { it in 'a'..'z' } && parts[0].length <= 16) parts.drop(1) else parts }
                .map { meaning(it.substringBefore('►').substringBefore(" ・").substringBefore("　・")).trimEnd(';', '；', ' ', '.') }
                .filter { it.length > 1 }
                .map { if (it.length > max) it.take(max - 2).trimEnd() + "…" else it }
                .distinct()

        fun meaning(s: String) = s.substringAfterLast('】').replace(Regex("""〘[^〙]*〙|［[^］]*］|\[[^\]]*]|→\S+"""), "")
            .replace(Regex("""^[\s;；:・.\d①-⑳◉ⓐ-ⓩ]+"""), "").trim()

        fun joinNames(segments: List<Segment>, name: (String) -> String?): List<Segment> {
            val out = ArrayList<Segment>(segments.size)
            var i = 0
            while (i < segments.size) {
                val first = segments[i]
                val hit = if (first.word == null || first.text.firstOrNull() in 'ぁ'..'ゖ') null
                    else (minOf(i + 5, segments.size) downTo i + 2).firstNotNullOfOrNull { end ->
                        val pieces = segments.subList(i, end)
                        if (pieces.any { it.word == null }) null
                        else pieces.joinToString("") { it.text }.let { t -> name(t)?.let { Segment(t, it) to end } }
                    }
                out += hit?.first ?: first
                i = hit?.second ?: (i + 1)
            }
            return out
        }

        fun prefixed(t: JapaneseModel.Token) =
            t.surface.length > 1 && t.surface[0] in "おご" && t.base.firstOrNull() != t.surface[0] && t.surface[1] == t.base.firstOrNull()

        fun tries(word: String): List<String> {
            val bare = JapaneseModel.HONORIFIC.firstOrNull { word.length > it.length && word.endsWith(it) }?.let { word.dropLast(it.length) } ?: word
            val prefix = word.length > 1 && word[0] in "おご"
            return listOfNotNull(word, bare, word.drop(1).takeIf { prefix }, bare.drop(1).takeIf { prefix && bare.length > 1 }).distinct()
        }

        fun whole(word: String, base: String, query: (String) -> List<YomitanDictionaries.Term>): List<YomitanDictionaries.Term>? {
            val tries = tries(word)
            if (tries.size < 2) return null
            query(word).takeIf { it.isNotEmpty() }?.let { return it }
            if (base !in tries && base.isNotEmpty() && !piece(base, word)) return null
            return tries.drop(1).filterNot { piece(it, word) }.firstNotNullOfOrNull { t -> query(t).takeIf { it.isNotEmpty() } }.orEmpty()
        }

        fun reading(text: String, begin: Int, word: String, sudachi: String, terms: List<YomitanDictionaries.Term>,
                    chosen: String? = null, hasCard: (String) -> Boolean = { false }): String {
            val own = terms.filter { it.expression == word && it.reading.isNotEmpty() && it.reading != word }
            val readings = readings(word, terms)
            if (readings.size < 2) return sudachi
            chosen?.takeIf { it in readings }?.let { return it }
            if (!text.startsWith(word, begin) && text.getOrNull(begin)?.let { kana(it.toString()) } == true)
                return hiragana(text.substring(begin)).let { l -> readings.filter { l.startsWith(it) }.maxByOrNull { it.length } } ?: sudachi
            val before = text.getOrNull(begin - 1)
            val after = text.getOrNull(begin + word.length)
            val line = when (word) {
                "何" -> if (after != null && (after in "でだのと" || after in COUNTERS)) "なん" else "なに"
                "一日" -> "ついたち".takeIf { before == '月' }
                else -> null
            }
            if (line != null && line in readings) return line
            if (before != null && (before.isDigit() || before in '一'..'鿿' || before == '々')) return sudachi
            readings.singleOrNull { hasCard(japaneseKey(word, it)) }?.let { return it }
            val dict = HdSync.sortDictionary()?.takeIf { d -> own.any { t -> t.frequencies.any { it.first == d } } } ?: own.flatMap { it.frequencies }.firstOrNull()?.first
            val ranks = own.mapNotNull { t ->
                t.frequencies.firstOrNull { it.first == dict }?.second?.split(", ")?.filter { '㋕' !in it || word.none { c -> c in '一'..'鿿' } }
                    ?.mapNotNull { Regex("""\d+""").find(it)?.value?.toIntOrNull() }?.minOrNull()?.let { hiragana(t.reading) to it }
            }.groupBy({ it.first }, { it.second }).mapValues { it.value.min() }
            val top = ranks.minByOrNull { it.value }
            val mine = ranks[sudachi] ?: return COMMON[word]?.takeIf { it in readings } ?: sudachi
            return if (top != null && mine > 10 * top.value) top.key else sudachi
        }

        private const val COUNTERS = "人回度時歳年日月分個本枚匹台冊階番"
        private val COMMON = mapOf("私" to "わたし", "明日" to "あした", "日本" to "にほん", "一日" to "いちにち")

        fun readings(word: String, terms: List<YomitanDictionaries.Term>): List<String> =
            terms.filter { it.expression == word && it.reading.isNotEmpty() && it.reading != word }.map { hiragana(it.reading) }.distinct()

        fun next(readings: List<String>, now: String): String = if (readings.isEmpty()) now else readings[(readings.indexOf(now) + 1) % readings.size]

        fun entryFirst(rows: List<Form>, matched: String, entry: Form, tapped: Int): List<Form> =
            if (matched == entry.written && matched.length > tapped) rows.sortedBy { it.key != entry.key } else rows

        fun kana(s: String) = s.isNotEmpty() && s.all { it in 'ぁ'..'ゖ' || it in 'ァ'..'ヶ' || it == 'ー' }

        fun piece(found: String, word: String) = word.length > 1 && found.length == 1 && (found[0] in 'ぁ'..'ゖ' || found[0] in 'ァ'..'ヶ')

        fun stretched(t: JapaneseModel.Token) = 'ー' in t.surface && t.surface.replace("ー", "").length > 1 &&
            t.surface.all { it == 'ー' || it in 'ぁ'..'ゖ' }

        fun hiragana(s: String): String = buildString { for (c in s) append(if (c in 'ァ'..'ヶ') c - 0x60 else c) }

        fun morae(kana: String): List<String> {
            val small = "ゃゅょぁぃぅぇぉャュョァィゥェォ"
            val out = ArrayList<String>()
            for (c in kana) if (c in small && out.isNotEmpty()) out[out.lastIndex] = out.last() + c else out += c.toString()
            return out
        }

        fun high(i: Int, n: Int) = when (n) { 0 -> i > 0; 1 -> i == 0; else -> i in 1 until n }

        fun japaneseKey(written: String, reading: String): String =
            written + "\t" + hiragana(cleanReading(reading).ifBlank { written })

        fun cleanReading(r: String): String =
            if (r.any { it in 'a'..'z' || it in 'A'..'Z' } && r.any { it in 'ぁ'..'ゖ' || it in 'ァ'..'ヶ' }) "" else r

        fun sameSound(a: String, b: String) = spoken(a) == spoken(b)

        private fun spoken(s: String) = buildString {
            for (c in hiragana(s).replace('づ', 'ず').replace('ぢ', 'じ')) {
                val vowel = lastOrNull()?.let { p -> VOWELS.firstOrNull { p in it }?.first() }
                append(when {
                    c == 'ー' && vowel != null -> vowel
                    c == 'う' && vowel == 'お' -> 'お'
                    c == 'い' && vowel == 'え' -> 'え'
                    else -> c
                })
            }
        }

        private val VOWELS = listOf("あかがさざただなはばぱまやゃらわぁ", "いきぎしじちにひびぴみりぃ", "うくぐすずつぬふぶぷむゆゅるぅ",
            "えけげせぜてでねへべぺめれぇ", "おこごそぞとどのほぼぽもよょろをぉ")
    }
}
