package io.github.pedrubik2000.kumapie.lang

import io.github.pedrubik2000.kumapie.data.Mine
import io.github.pedrubik2000.kumapie.data.Settings

/**
 * One small characters' dictionary per series (Pedro, 2026-12-03, via Tomás): built when the series is first opened,
 * with its prequels' characters, imported hidden ([YomitanDictionaries.Dict.hidden]: no list, no popup entry, still
 * faces and joined names). Removed when AniList has the series Completed or Dropped, all of them when the switch
 * ([Settings.seriesCharacters]) is off. Replaces Bee's dictionary of the whole AniList list.
 */
object SeriesCharacters {
    /** Every series dictionary's title starts so, then its AniList id and a space: "kumapie series characters · al:21709 ベイビーステップ". */
    const val TITLE = "kumapie series characters · al:"
    private val GONE = setOf("COMPLETED", "DROPPED")

    fun title(anilistId: Int, name: String) = "$TITLE$anilistId $name"
    fun idOf(title: String) = title.removePrefix(TITLE).substringBefore(' ').toIntOrNull()

    /** The series dictionaries to remove: off = all; else those of series [mine] (the AniList list) has Completed or Dropped. */
    fun stale(titles: List<String>, on: Boolean, mine: List<Mine>): List<String> {
        if (!on) return titles
        val gone = mine.filter { it.status in GONE }.map { it.anilistId }.toSet()
        return titles.filter { idOf(it) in gone }
    }

    /** Removes [stale] ones. Blocking: off the main thread. */
    fun prune(dicts: YomitanDictionaries, settings: Settings, mine: List<Mine>) {
        val series = dicts.series
        val drop = stale(series.map { it.title }, settings.seriesCharacters, mine).toSet()
        series.filter { it.title in drop }.forEach { dicts.delete(it.folder) }
    }

    /** [prune] by the AniList list as last read (Home and Library refresh it), in the background: at app start. */
    fun pruneSoon(context: android.content.Context) = Thread {
        runCatching {
            val s = Settings(context)
            prune(YomitanDictionaries.get(context), s, io.github.pedrubik2000.kumapie.data.AniListLists.cached(s.prefs, s.anilist))
        }.onFailure { android.util.Log.w("kumapie", "series characters prune: $it") }
    }.apply { priority = Thread.MIN_PRIORITY; isDaemon = true }.start()
}
