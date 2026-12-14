package io.github.pedrubik2000.kumapie.data

import android.content.SharedPreferences

object JimakuRelease {
    const val ALWAYS = "jimaku_release_"
    const val ENTRY = "jimaku_entry_"

    private val CUT_WORDS = listOf(setOf("web", "webrip", "webdl", "netflix", "nf", "amzn", "amazon", "cr", "crunchyroll", "hidive", "dsnp", "abema", "unext", "horriblesubs", "subsplease", "erai"),
        setOf("bd", "bdrip", "bdremux", "bdmv", "bluray", "blu"), setOf("tv", "tvrip", "hdtv", "atx", "bs11"), setOf("dvd", "dvdrip", "dvdremux"))
    private val CUT_NAMES = listOf("WEB", "BD", "TV", "DVD")
    private val GROUP by lazy { Regex("""^\s*\[([^\]]+)\]""") }

    fun wordsOf(s: String) = Regex("[a-z0-9]+").findAll(s.lowercase()).map { it.value }.toSet()

    fun cutOf(words: Set<String>): Int? = CUT_WORDS.indexOfFirst { c -> words.any(c::contains) }.takeIf { it != -1 }

    fun always(prefs: SharedPreferences?, show: String) = prefs?.getString(ALWAYS + show, null).orEmpty()

    fun releaseOf(name: String): String = group(name)
        ?: name.substringAfterLast('/').lowercase().substringBeforeLast('.').replace(Regex("""\d+"""), "#")

    fun group(name: String): String? = GROUP.find(name)?.groupValues?.get(1)

    fun format(name: String): String = "." + name.substringAfterLast('.').lowercase() + (cutOf(wordsOf(name))?.let { " · " + CUT_NAMES[it] } ?: "")

    fun covers(names: List<String>, release: String): Pair<Int, Int> {
        val all = names.filter { !it.lowercase().endsWith(".zip") }
        fun eps(l: List<String>) = l.mapNotNull { Jimaku.numbers(it).second }.toSet().size
        return eps(all.filter { releaseOf(it).equals(release, ignoreCase = true) }) to eps(all)
    }
}
