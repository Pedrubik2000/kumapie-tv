package io.github.pedrubik2000.kumapie.lang

import io.github.pedrubik2000.kumapie.data.Mine
import io.github.pedrubik2000.kumapie.data.Settings

object SeriesCharacters {
    const val TITLE = "kumapie series characters · al:"
    private val GONE = setOf("COMPLETED", "DROPPED")

    fun title(anilistId: Int, name: String) = "$TITLE$anilistId $name"
    fun idOf(title: String) = title.takeIf { it.startsWith(TITLE) }?.removePrefix(TITLE)?.substringBefore(' ')?.toIntOrNull()

    const val ANY = 0
    const val NONE = -1

    fun playing(s: Settings, episodeId: String): Int {
        if (!s.seriesCharacters) return ANY
        val kitsu = io.github.pedrubik2000.kumapie.data.AniListSync.titleOf(io.github.pedrubik2000.kumapie.data.StreamedEpisode.addonId(episodeId)) ?: return NONE
        return io.github.pedrubik2000.kumapie.data.AniListLists.cached(s.prefs, s.anilist).firstOrNull { "kitsu:" + it.kitsuId == kitsu }?.anilistId
            ?: runCatching { kotlinx.coroutines.runBlocking { io.github.pedrubik2000.kumapie.data.AniList.idOfKitsu(kitsu, s.prefs) } }.getOrNull() ?: NONE
    }

    fun stale(titles: List<String>, on: Boolean, mine: List<Mine>): List<String> {
        if (!on) return titles
        val gone = mine.filter { it.status in GONE }.map { it.anilistId }.toSet()
        return titles.filter { idOf(it) in gone }
    }

    fun prune(dicts: YomitanDictionaries, settings: Settings, mine: List<Mine>) {
        val series = dicts.series
        val drop = stale(series.map { it.title }, settings.seriesCharacters, mine).toSet()
        series.filter { it.title in drop }.forEach { dicts.delete(it.folder) }
    }

    private val building = java.util.Collections.newSetFromMap(java.util.concurrent.ConcurrentHashMap<Int, Boolean>())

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
            android.util.Log.w("kumapie", "series characters $id: $e")
        } finally {
            building.remove(id)
        }
    }.apply { priority = Thread.MIN_PRIORITY; isDaemon = true }.start()

    fun pruneSoon(context: android.content.Context) = Thread {
        runCatching {
            val s = Settings(context)
            prune(YomitanDictionaries.get(context), s, io.github.pedrubik2000.kumapie.data.AniListLists.cached(s.prefs, s.anilist))
        }.onFailure { android.util.Log.w("kumapie", "series characters prune: $it") }
    }.apply { priority = Thread.MIN_PRIORITY; isDaemon = true }.start()
}
