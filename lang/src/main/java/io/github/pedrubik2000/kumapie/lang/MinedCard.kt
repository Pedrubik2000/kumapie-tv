package io.github.pedrubik2000.kumapie.lang

import io.github.pedrubik2000.kumapie.data.Cue
import io.github.pedrubik2000.kumapie.data.Lang
import io.github.pedrubik2000.kumapie.data.Scene

object MinedCard {
    const val DEF_BI = "Definition (bilingual)"
    const val DEF_MONO = "Definition (monolingual)"
    const val SENSE = "Sentence Meaning"

    fun esc(s: String): String = buildString {
        for (c in s) append(when (c) { '<' -> "&lt;"; '>' -> "&gt;"; '&' -> "&amp;"; '\'' -> "&#39;"; '"' -> "&quot;"; else -> c })
    }

    fun slug(s: String) = s.lowercase().replace(Regex("[^\\p{L}\\p{N}]+"), "_").trim('_')

    fun line(scene: Scene, line: Int, surface: String? = null): Pair<String, List<Cue>> {
        val text = scene.cues[line].text.trim()
        val lines = text.lines().map { it.trim() }.filter { it.isNotEmpty() }
        val own = surface?.takeIf { lines.size > 1 }?.let { s -> lines.firstOrNull { s in it } }
        return (own ?: text) to listOf(scene.cues[line])
    }

    fun lineMs(cues: List<Cue>): Pair<Long, Long> =
        ((cues.first().start - 0.25).coerceAtLeast(0.0) * 1000).toLong() to ((cues.last().end + 0.25) * 1000).toLong()

    fun english(scene: Scene, cues: List<Cue>): String {
        val start = cues.first().start
        val end = cues.last().end
        val overlapping = scene.english.filter { it.end > start + 0.1 && it.start < end - 0.1 }
        return (overlapping.ifEmpty { scene.english }).joinToString(" ") { it.text }
    }

    fun sense(scene: Scene, key: String?): String? = key?.let(scene.meanings::get)?.substringAfter(" = ")?.trim()?.takeIf { it.isNotEmpty() }

    fun reading(expression: String, reading: String?): String? = reading?.takeIf { expression.any { it.code in 0x3400..0x9FFF } && it.isNotBlank() }

    fun word(expression: String, reading: String?, pitch: Int?): String =
        esc(expression) + (reading?.let { "[${esc(it)}]" } ?: "") + (pitch?.let { ":$it-" } ?: "")

    fun sentence(text: String, surface: String?, reading: String?): String {
        val at = if (surface != null) text.indexOf(surface) else -1
        return if (at < 0) esc(text) else esc(text.substring(0, at)) + "<b>" + esc(requireNotNull(surface) { "bold word without a surface" }) +
            (reading?.let { "[${esc(it)}]" } ?: "") + "</b>" + esc(text.substring(at + surface.length))
    }

    fun formOf(notes: String?, formOf: String?): String? = formOf?.let { (notes?.let { n -> "$n<br>" } ?: "") + esc("form of $it") } ?: notes

    fun context(how: String, show: String, title: String, ms: Int): String =
        esc("$how in kumapie: $show · $title, at ${ms / 60_000}:${"%02d".format(ms / 1000 % 60)}.")

    const val KUMAPIE_TAG = "kumapie"

    fun tags(source: String, lang: Lang, word: Boolean): List<String> = listOf(slug(source), KUMAPIE_TAG, lang.tag(if (word) "word" else "sentence"))

    fun sceneWord(show: String, title: String, scene: Scene, line: Int, key: String?, expression: String, surface: String,
                  reading: String?, pitch: Int?, definition: String, mono: String?, formOf: String? = null): HashMap<String, String> {
        val fields = HashMap<String, String>()
        sense(scene, key)?.let { fields[SENSE] = it }
        val shown = reading(expression, reading)
        fields["Word"] = word(expression, shown, pitch)
        fields[DEF_BI] = definition
        mono?.takeIf { it.isNotBlank() }?.let { fields[DEF_MONO] = esc(it) }
        val (text, cues) = line(scene, line, surface)
        fields["Sentence"] = sentence(text, surface, shown?.takeIf { surface == expression })
        fields["Notes"] = requireNotNull(formOf(esc(english(scene, cues)), formOf)) { "notes with no english" }
        fields["Context"] = context("Mined", show, title, scene.ms)
        return fields
    }
}
