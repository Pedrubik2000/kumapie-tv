package io.github.pedrubik2000.kumapie.lang

import io.github.pedrubik2000.kumapie.data.AniList
import io.github.pedrubik2000.kumapie.data.AniListLists
import io.github.pedrubik2000.kumapie.data.AniListSync
import io.github.pedrubik2000.kumapie.data.Mine
import io.github.pedrubik2000.kumapie.data.Settings
import io.github.pedrubik2000.kumapie.data.StreamedEpisode
import kotlinx.coroutines.runBlocking
import kumahub.chardict.CharacterDictionaryBuilder

object SeriesCharacterIds {
    const val TITLE = "kumapie series characters · al"
    const val ANY = 0
    const val NONE = -1
    private val GONE = setOf("COMPLETED", "DROPPED")

    fun idOf(title: String) = title.takeIf { it.startsWith(TITLE) }?.removePrefix(TITLE)?.trimStart(':', '-')?.substringBefore(' ')?.toIntOrNull()
    fun title(anilistId: Int, name: String) = "$TITLE-$anilistId ${name.replace(Regex("""[<>:"/\\|?*]"""), " ")}".trimEnd(' ', '.')

    fun workOf(s: Settings, kitsu: String): Pair<Int, Mine?>? {
        val work = AniListLists.cached(s.prefs, s.anilist).firstOrNull { "kitsu:" + it.kitsuId == kitsu }
        val id = work?.anilistId ?: runCatching { runBlocking { AniList.idOfKitsu(kitsu, s.prefs) } }.getOrNull() ?: return null
        return id to work
    }

    fun playing(s: Settings, episodeId: String): Int {
        if (!s.seriesCharacters) return ANY
        val kitsu = AniListSync.titleOf(StreamedEpisode.addonId(episodeId)) ?: return NONE
        return workOf(s, kitsu)?.first ?: NONE
    }

    fun stale(titles: List<String>, on: Boolean, mine: List<Mine>): List<String> {
        if (!on) return titles
        val gone = mine.filter { it.status in GONE }.map { it.anilistId }.toSet()
        return titles.filter { idOf(it) in gone }
    }

    fun prune(dicts: YomitanDictionaries, settings: Settings, mine: List<Mine>) {
        val drop = stale(dicts.series.map { it.title }, settings.seriesCharacters, mine).toSet()
        dicts.series.filter { it.title in drop }.forEach { dicts.delete(it.folder) }
    }

    fun build(builder: CharacterDictionaryBuilder, id: Int, work: Mine?) =
        builder.buildForWork(id, "ANIME", title(id, work?.let { it.native.ifEmpty { it.romaji } }.orEmpty()))
}
