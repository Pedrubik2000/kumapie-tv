package io.github.pedrubik2000.kumapie.lang

import io.github.pedrubik2000.kumapie.data.Scene

object SensePick {
    fun best(entries: List<DictEntry>, english: String): Pair<Int, Int>? {
        val en = words(english)
        if (en.isEmpty()) return null
        var best: Pair<Int, Int>? = null
        var top = 0
        entries.forEachIndexed { i, e ->
            e.senses.forEachIndexed { j, s ->
                val score = 2 * (words(s.gloss.substringBefore('(')) intersect en).size + (words(s.gloss) intersect en).size
                if (score > top) { top = score; best = i to j }
            }
        }
        return best
    }

    fun bestMeaning(meanings: List<String>, english: String): Int? {
        val en = words(english)
        if (en.isEmpty()) return null
        var best: Int? = null
        var top = 0
        meanings.forEachIndexed { i, m ->
            val score = 2 * (words(m.substringBefore('(')) intersect en).size + (words(m) intersect en).size
            if (score > top) { top = score; best = i }
        }
        return best
    }

    fun english(scene: Scene, line: Int): String {
        val cue = scene.cues.getOrNull(line) ?: return ""
        val near = scene.english.filter { it.end > cue.start && it.start < cue.end }
        return (near.ifEmpty { scene.english }).joinToString(" ") { it.text }
    }

    private val STOP = ("to a an the of or and be is in on for with by as e g etc someone something one's it that this at from " +
        "up out not used i you he she we they me my your his her its our their do does have has").split(" ").toSet() + LIGHT

    private val LIGHT get() = setOf("give", "get", "take", "make", "go", "come", "put", "let", "keep", "break", "way")

    private val STOP_ES = ("a al de del el la los las lo un una unos unas y o u e ni que en con por para se su sus mi mis tu " +
        "es son ser está estar fue era muy más no sí ya le les me te nos yo él ella ellos ellas usted algo alguien como pero").split(" ").toSet()

    private fun words(text: String): Set<String> {
        if (io.github.pedrubik2000.kumapie.data.Lang.speaker == "es") {
            val plain = java.text.Normalizer.normalize(text.lowercase(), java.text.Normalizer.Form.NFD).replace(Regex("\\p{M}"), "")
            return Regex("[a-zñ]+").findAll(plain).map { it.value }.filter { it !in STOP_ES && it.length > 1 }.map { it.take(5) }.toSet()
        }
        return Regex("[a-z']+").findAll(text.lowercase()).map { it.value }.filter { it !in STOP }.map(::stem).toSet()
    }

    private fun stem(w: String): String {
        for (suffix in listOf("ing", "ed", "es", "s", "ly")) if (w.length > 4 && w.endsWith(suffix)) return w.dropLast(suffix.length)
        return w
    }
}
