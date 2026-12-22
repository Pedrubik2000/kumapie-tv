package io.github.pedrubik2000.kumapie.desktop

import android.content.Context
import android.content.SharedPreferences
import io.github.pedrubik2000.kumapie.data.Addons
import io.github.pedrubik2000.kumapie.data.AniList
import io.github.pedrubik2000.kumapie.data.AniListSync
import java.io.IOException
import java.nio.file.Files
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers

class AniListEndTest {
    @Test fun vlcResetsPositionButBothCompletionsReachTheSeason() {
        val root = Context.dataDir.resolve("prefs").apply { mkdirs() }
        val dir = Files.createTempDirectory(root.toPath(), "anilist-end-").toFile()
        AniListSync.resetState()
        try {
            val prefs = SharedPreferences.open("${dir.name}/pc")
            prefs.edit().putString("anilist_token", "test").apply()
            var remote = AniList.Entry("CURRENT", progress = 7, episodes = 12)
            val saves = mutableListOf<Int>()
            var offline = false
            val api = AniListSync.Api(
                lookup = { assertEquals("kitsu:50021", it); 195516 },
                entry = { _, media -> assertEquals(195516, media); remote },
                save = { _, media, _, after ->
                    assertEquals(195516, media)
                    if (offline) throw IOException("offline")
                    saves.add(after.progress)
                    remote = after
                    after
                },
            )
            val sync = AniListSync(prefs, api, CoroutineScope(Dispatchers.Unconfined))
            val addons = Addons(emptyList(), prefs, sync)
            fun finish(number: Int) {
                val backend = StreamBackend(addons, prefs, mapOf("id" to "kitsu:50021:$number"))
                backend.opened(false, 1440085)
                var sent = 0
                backend.reachedEnd(-1) { sent++ }
                backend.reachedEnd(-1) { sent++ }
                backend.leave(0.0, -1) { sent++ }
                assertEquals(1, sent)
            }
            finish(8)
            assertEquals(8, remote.progress)
            offline = true
            finish(9)
            assertEquals(1, sync.waiting())
            offline = false
            sync.retry()
            assertEquals(9, remote.progress)
            offline = true
            finish(10)
            remote = remote.copy(progress = 11)
            offline = false
            sync.retry()
            assertEquals(0, sync.waiting())
            assertEquals(listOf(8, 9), saves)
            assertEquals(11, remote.progress)
        } finally {
            AniListSync.resetState()
            dir.deleteRecursively()
        }
    }
}
