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

    private val building = java.util.Collections.newSetFromMap(java.util.concurrent.ConcurrentHashMap<Int, Boolean>())

    /**
     * A stream of [streamId] ("kitsu:12345:21") opened: builds its series' dictionary in the background unless it has
     * one or the switch is off. Its AniList id from the list as last read, else from Kitsu's mappings (a series not on the
     * list, or added by this open, Fruits Basket 2026-12-04).
     * It waits while any audio plays: its downloads, resizes and import stalled the player's thread on GC (0.6-1.2 s,
     * Chromecast 2026-12-04), so a new series' characters come at a pause or after the episode.
     * From the title page ([waitForPlay] false) it starts at once, so the first episode can have faces (user, 2026-12-05).
     */
    fun openedSoon(context: android.content.Context, streamId: String, waitForPlay: Boolean = true) = Thread {
        val kitsu = io.github.pedrubik2000.kumapie.data.AniListSync.titleOf(streamId)?.removePrefix("kitsu:") ?: return@Thread
        val s = Settings(context)
        if (!s.seriesCharacters) return@Thread
        val work = io.github.pedrubik2000.kumapie.data.AniListLists.cached(s.prefs, s.anilist).firstOrNull { it.kitsuId == kitsu }
        val id = work?.anilistId ?: runCatching { kotlinx.coroutines.runBlocking { io.github.pedrubik2000.kumapie.data.AniList.idOfKitsu(kitsu, s.prefs) } }.getOrNull() ?: return@Thread
        val dicts = YomitanDictionaries.get(context)
        val audio = context.getSystemService(android.media.AudioManager::class.java)
        var waited = 0L
        val quiet = { while (audio.isMusicActive) { Thread.sleep(2000); waited += 2000 } }
        if (dicts.series.any { idOf(it.title) == id } || !building.add(id)) return@Thread
        try {
            if (waitForPlay) for (i in 0 until 30) if (audio.isMusicActive) break else Thread.sleep(2000)
            quiet()
            val t = System.currentTimeMillis()
            val (bytes, r) = kumahub.chardict.CharacterDictionaryBuilder({ quiet(); AndroidImages.download(it) }, kumahub.chardict.ImageResizer { quiet(); AndroidImages.resizer.resize(it) })
                .buildForWork(id, "ANIME", title(id, work?.let { w -> w.native.ifEmpty { w.romaji } }.orEmpty()))
            if (r.characters == 0) { android.util.Log.w("kumapie", "series characters $id: none (${r.error ?: r.failed})"); return@Thread }
            val zip = java.io.File(context.cacheDir, "series-$id.zip").apply { writeBytes(bytes) }
            quiet()
            val said = kotlinx.coroutines.runBlocking { dicts.importSeries(zip) }
            android.util.Log.i("kumapie", "series characters $id: ${r.characters} from ${r.media.size} media in ${System.currentTimeMillis() - t} ms (${waited / 1000} s of it waiting for quiet): $said")
        } catch (e: Exception) {
            android.util.Log.w("kumapie", "series characters $id: $e") // the next open tries again
        } finally {
            building.remove(id)
        }
    }.apply { priority = Thread.MIN_PRIORITY; isDaemon = true }.start()

    /** [prune] by the AniList list as last read (Home and Library refresh it), in the background: at app start. */
    fun pruneSoon(context: android.content.Context) = Thread {
        runCatching {
            val s = Settings(context)
            prune(YomitanDictionaries.get(context), s, io.github.pedrubik2000.kumapie.data.AniListLists.cached(s.prefs, s.anilist))
        }.onFailure { android.util.Log.w("kumapie", "series characters prune: $it") }
    }.apply { priority = Thread.MIN_PRIORITY; isDaemon = true }.start()
}
