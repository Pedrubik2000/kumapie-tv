package io.github.pedrubik2000.kumapie.lang

import io.github.pedrubik2000.kumapie.data.Settings

object SeriesCharacters {
    private val building = java.util.Collections.newSetFromMap(java.util.concurrent.ConcurrentHashMap<Int, Boolean>())

    fun openedSoon(context: android.content.Context, streamId: String, waitForPlay: Boolean = true) = Thread {
        val kitsu = io.github.pedrubik2000.kumapie.data.AniListSync.titleOf(streamId)?.removePrefix("kitsu:") ?: return@Thread
        val s = Settings(context)
        if (!s.seriesCharacters) return@Thread
        val (id, work) = SeriesCharacterIds.workOf(s, "kitsu:$kitsu") ?: return@Thread
        val dicts = YomitanDictionaries.get(context)
        val audio = context.getSystemService(android.media.AudioManager::class.java)
        var waited = 0L
        val quiet = { while (audio.isMusicActive) { Thread.sleep(2000); waited += 2000 } }
        if (dicts.series.any { SeriesCharacterIds.idOf(it.title) == id } || !building.add(id)) return@Thread
        try {
            if (waitForPlay) for (i in 0 until 30) if (audio.isMusicActive) break else Thread.sleep(2000)
            quiet()
            val t = System.currentTimeMillis()
            val (bytes, r) = SeriesCharacterIds.build(kumahub.chardict.CharacterDictionaryBuilder({ quiet(); ImageDownload.bytes(it) }, kumahub.chardict.ImageResizer { quiet(); AndroidImages.resizer.resize(it) }), id, work)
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
            SeriesCharacterIds.prune(YomitanDictionaries.get(context), s, io.github.pedrubik2000.kumapie.data.AniListLists.cached(s.prefs, s.anilist))
        }.onFailure { android.util.Log.w("kumapie", "series characters prune: $it") }
    }.apply { priority = Thread.MIN_PRIORITY; isDaemon = true }.start()
}
