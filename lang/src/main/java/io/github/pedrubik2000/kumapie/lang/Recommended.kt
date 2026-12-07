package io.github.pedrubik2000.kumapie.lang

import io.github.pedrubik2000.kumapie.data.Lang

object Recommended {
    private const val JMDICT = "https://github.com/yomidevs/jmdict-yomitan/releases/latest/download"

    const val JPDB = "https://github.com/Kuuuube/yomitan-dictionaries/releases/download/yomitan-permalink/JPDB_v2.2_Frequency_Kana.zip"
    val ZIPS = mapOf(JPDB to "JPDBv2㋕")

    val SETS = mapOf(
        "ja" to listOf("$JMDICT/JMdict_english.json", "$JMDICT/JMnedict.json", JPDB),
        "ja-es" to listOf("$JMDICT/JMdict_spanish.json", "$JMDICT/JMdict_english.json", "$JMDICT/JMnedict.json", JPDB),
    )

    fun of(lang: Lang): List<String> = (SETS["${lang.code}-${Lang.speaker}"] ?: SETS[lang.code]).orEmpty()

    fun missingZips(urls: List<String>, installed: List<YomitanDictionaries.Dict>): List<String> =
        urls.filter { u -> ZIPS[u]?.let { t -> installed.none { it.title == t } } == true }

    const val UNPACKED = 7

    fun needed(zipBytes: Long) = zipBytes * (UNPACKED + 1)

    fun fits(zipBytes: Long, freeBytes: Long) = needed(zipBytes) <= freeBytes

    fun mb(bytes: Long) = (bytes + (1 shl 19)) shr 20
}
