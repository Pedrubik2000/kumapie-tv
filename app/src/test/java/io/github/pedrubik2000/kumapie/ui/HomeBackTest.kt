package io.github.pedrubik2000.kumapie.ui

import io.github.pedrubik2000.kumapie.data.fileUsed
import io.github.pedrubik2000.kumapie.data.forgetFile
import io.github.pedrubik2000.kumapie.data.pickKey
import io.github.pedrubik2000.kumapie.data.rememberFile
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class HomeBackTest {
    @Test fun secondBackCountsOnlyInsideTheWindow() {
        assertTrue(againInTime(2_000, 0))
        assertFalse(againInTime(3_000, 0))
        assertFalse(againInTime(100, -3_000))
    }

    @Test fun titleEntryIsTakenOnce() {
        TitleEntry.episodes = true
        assertTrue(TitleEntry.take())
        assertFalse(TitleEntry.take())
    }

    private fun prefs() = RuntimeEnvironment.getApplication().getSharedPreferences("file_used", 0).also { it.edit().clear().commit() }

    @Test fun theFileLastUsedForAnEpisodeComesBack() {
        val prefs = prefs()
        val q = mapOf("id" to "kitsu:1:3", "url" to "https://x/y.mkv", "file" to "y.mkv", "title" to "Show 3")
        prefs.rememberFile(q)
        assertEquals(q, prefs.fileUsed("kitsu:1:3"))
        assertNull(prefs.fileUsed("kitsu:1:4"))
        prefs.rememberFile(mapOf("id" to "kitsu:1:4", "hash" to "abc"))
        assertNull(prefs.fileUsed("kitsu:1:4"))
    }

    @Test fun oneEntryPerTitleAndItIsForgotten() {
        val prefs = prefs()
        prefs.rememberFile(mapOf("id" to "kitsu:1:3", "url" to "u3"))
        prefs.rememberFile(mapOf("id" to "kitsu:1:4", "url" to "u4"))
        assertEquals(1, prefs.all.size)
        assertNull(prefs.fileUsed("kitsu:1:3"))
        prefs.forgetFile("kitsu:1:3")
        assertEquals("u4", prefs.fileUsed("kitsu:1:4")?.get("url"))
        prefs.forgetFile("kitsu:1:4")
        assertTrue(prefs.all.isEmpty())
    }

    @Test fun keyIsNeitherExportedNorTheSubtitleFileKey() {
        val prefs = prefs()
        prefs.rememberFile(mapOf("id" to "kitsu:7", "url" to "https://rd/key"))
        assertTrue(prefs.all.keys.none { it.startsWith("alone_") })
        assertTrue(pickKey("kitsu:7") != io.github.pedrubik2000.kumapie.lang.AloneStream.fileKey("kitsu:7"))
    }
}
