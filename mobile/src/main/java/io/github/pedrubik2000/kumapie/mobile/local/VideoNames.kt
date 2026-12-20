package io.github.pedrubik2000.kumapie.mobile.local

import io.github.pedrubik2000.kumapie.data.Addons
import io.github.pedrubik2000.kumapie.data.Found
import java.io.File

internal object VideoNames {
    data class Video(val uri: String, val name: String, val parent: String)

    private val VIDEO = setOf("mkv", "mp4", "avi", "webm", "m4v", "mov", "ts")
    private val TAGS = Regex("""\[[^\]]*]|\([^)]*\)|【[^】]*】""")
    private val PATTERNS = listOf(
        Regex("""(?i)\bS(\d{1,2})\s?E(\d{1,3})\b"""), Regex("""第\s*(\d{1,3})\s*[話话回集]"""), Regex("""(?i)\b(?:EP?|Episode|Folge)\.?\s?(\d{1,3})\b"""),
        Regex("""\s-\s(\d{1,3})(?:v\d)?\b"""), Regex("""\s(\d{1,3})\s*$"""),
    )

    class Ep(val file: Video, val number: Int)

    class Group(val key: String, val show: String, val season: Int?, val eps: List<Ep>) {
        val query get() = show + if ((season ?: 1) > 1) " Season $season" else ""
        private fun title(match: Found?) = match?.id ?: "folder-${key.hashCode().toUInt()}"

        fun resolve(id: String, match: Found?, delta: Int = 0): Map<String, String>? {
            val title = title(match)
            if (Addons.titleOf(id) != title) return null
            val n = if (id == title) 1 else id.substringAfterLast(':').toIntOrNull() ?: return null
            return eps.firstOrNull { it.number == n + delta }?.let { play(it, match) }
        }

        fun play(ep: Ep, match: Found?): Map<String, String> {
            val name = match?.name ?: query
            return mapOf("lang" to "ja", "type" to (match?.type ?: "series"), "show" to name, "title" to "$name ${ep.number}",
                "id" to title(match) + (if (match == null) ":1:" else ":") + ep.number, "file" to ep.file.name, "url" to ep.file.uri)
        }
    }

    internal fun parse(path: String): Triple<String, Int?, Int>? {
        val file = File(path)
        var s = file.nameWithoutExtension.replace(TAGS, " ").replace('_', ' ')
        if (' ' !in s.trim()) s = s.replace('.', ' ')
        val trim = charArrayOf(' ', '-', '.', '_')
        if (s.trim().toIntOrNull() != null) s = " $s"
        for (p in PATTERNS) {
            val m = p.find(s) ?: continue
            val title = s.substring(0, m.range.first).trim(*trim).ifEmpty { file.parentFile?.name?.replace(TAGS, " ")?.trim(*trim).orEmpty() }
            val season = if (m.groupValues.size > 2) m.groupValues[1].toInt() else null
            return title.takeIf { it.isNotEmpty() }?.let { Triple(it, season, m.groupValues.last().toInt()) }
        }
        return s.trim(*trim).takeIf { it.isNotEmpty() }?.let { Triple(it, null, 1) }
    }

    internal fun group(files: List<Video>): List<Group> = files.filter { it.name.substringAfterLast('.', "").lowercase() in VIDEO }
        .mapNotNull { f -> parse(File(f.parent, f.name).path)?.let { (t, s, n) -> Triple(t, s, Ep(f, n)) } }
        .groupBy { (t, s, _) -> t.lowercase().filter(Char::isLetterOrDigit) + "|" + (s ?: 1) }
        .map { (k, v) -> Group(k, v.first().first, v.firstNotNullOfOrNull { it.second }, v.map { it.third }.sortedBy { it.number }) }
        .sortedBy { it.show.lowercase() }
}
