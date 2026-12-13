package io.github.pedrubik2000.kumapie.lang

import java.net.HttpURLConnection
import java.net.URL

object Jiten {
    private const val API = "https://api.jiten.moe/api"
    private const val LISTS = "https://raw.githubusercontent.com/Pedrubik2000/kumapie-tv/main/wordlists/ja.tsv"

    val SETS = linkedMapOf(
        "particles" to "Particles",
        "counters" to "Counters",
        "onomatopoeia" to "Onomatopoeia",
        "grammar" to "Grammar",
        "honorific" to "Honorifics",
        "interjections" to "Interjections",
    )

    val TOPS = listOf(1000, 2000, 5000, 10000)

    fun choice(raw: String?): Pair<Int, Set<String>>? = runCatching { raw?.split('|')?.let { (n, s) -> n.toInt() to s.split(',').filter(String::isNotEmpty).toSet() } }.getOrNull()

    fun encode(top: Int, sets: Set<String>) = "$top|${sets.joinToString(",")}"

    fun words(n: Int, sets: Collection<String>): Set<String> =
        top(n) + if (sets.isEmpty()) emptySet() else open(LISTS).inputStream.bufferedReader().useLines { lists(it, sets.toSet()) }

    fun lists(lines: Sequence<String>, sets: Set<String>): Set<String> =
        lines.filter { !it.startsWith("#") }.map { it.split('\t') }
            .filter { it.size == 2 && it[0] in sets && it[1].isNotBlank() }.map { it[1] }.toSet()

    fun top(n: Int, transport: JitenTransport = JitenHttp): Set<String> {
        val out = HashSet<String>()
        if (n <= 0) return out
        val url = "$API/frequency-list/download?downloadType=csv"
        val reply = transport.get(url, userAgent())
        if (reply.code != 200) error("${URL(url).host}: HTTP ${reply.code} for $url")
        reply.body.bufferedReader().useLines { lines ->
            for (line in lines.drop(1)) {
                val cols = line.split(',')
                val rank = cols.lastOrNull()?.toIntOrNull() ?: continue
                if (rank > n) break
                cols[0].takeIf { it.isNotBlank() }?.let(out::add)
            }
        }
        return out
    }

    @Volatile var appVersion = "0.0.0"

    fun userAgent() = "kumapie/$appVersion (https://github.com/Pedrubik2000/kumapie-tv)"

    private fun open(url: String): HttpURLConnection = (URL(url).openConnection() as HttpURLConnection).apply {
        connectTimeout = 15_000
        readTimeout = 60_000
        if (responseCode != 200) error("${URL(url).host}: HTTP $responseCode for $url")
    }
}
