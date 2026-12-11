package io.github.pedrubik2000.kumapie

import io.github.pedrubik2000.kumapie.data.AniList
import io.github.pedrubik2000.kumapie.data.AniList.Entry
import io.github.pedrubik2000.kumapie.data.AniListSync
import io.github.pedrubik2000.kumapie.data.Settings
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class AniListSyncEditTest {
    private val prefs = Settings(RuntimeEnvironment.getApplication()).prefs
    private val saved = mutableListOf<Triple<Int, Entry, Entry>>()
    private var offline = true

    private val api = AniListSync.Api(
        lookup = { error("an edit by media id needs no lookup") }, entry = { _, _ -> Entry(status = "CURRENT", progress = 1, episodes = 12) },
        save = { _, m, before, after -> if (offline) throw java.io.IOException("offline"); saved += Triple(m, before, after); after },
        format = { "POINT_10" },
    )

    private fun sync() = AniListSync(prefs, api, CoroutineScope(Dispatchers.Unconfined), { "2026-12-10" })

    @Before fun login() {
        prefs.edit().clear().putString("anilist_token", "t").commit()
        AniListSync.resetState()
    }

    @Test fun anEditWaitsOfflineAndGoesOutWhole() = runBlocking {
        val s = sync()
        val e = Entry("COMPLETED", 8.0, 12, 1, "2026-01-02", "2026-02-03", 12)
        s.edit("al:77", e)
        assertEquals(1, s.flushNow())
        offline = false
        assertEquals(0, s.flushNow())
        val (media, before, after) = saved.single()
        assertEquals(77, media)
        assertEquals(1, before.progress)
        assertEquals(e.copy(episodes = 12), after.copy(episodes = 12))
    }

    @Test fun aLoggedOutEditIsNotQueued() {
        prefs.edit().putString("anilist_token", "").commit()
        assertFalse(sync().edit("al:77", Entry("CURRENT")))
    }

    @Test fun aRefusalIsKeptForTheEditorOnce() = runBlocking {
        val refusing = AniListSync.Api(lookup = { 1 }, entry = { _, _ -> Entry(status = "CURRENT") },
            save = { _, _, _, _ -> throw AniList.Failed(400, "bad score") }, format = { "POINT_10" })
        val s = AniListSync(prefs, refusing, CoroutineScope(Dispatchers.Unconfined), { "2026-12-10" })
        s.edit("al:77", Entry("COMPLETED", 99.0))
        assertEquals(0, s.flushNow())
        assertTrue(s.refusal("al:77")!!.contains("bad score"))
        assertNull(s.refusal("al:77"))
    }
}
