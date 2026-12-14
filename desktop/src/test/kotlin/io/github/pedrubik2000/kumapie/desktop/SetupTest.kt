package io.github.pedrubik2000.kumapie.desktop

import io.github.pedrubik2000.kumapie.data.Settings
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class SetupTest {
    private val s = Settings(android.content.Context())

    @Test
    fun existingUserNeverSeesIt() {
        for (key in listOf("addons", "rd_token", Settings.TORRENTS)) {
            s.prefs.edit().clear().putString(key, "x").apply()
            assertFalse(Setup.due(s), key)
            assertFalse(s.prefs.getBoolean(Setup.PENDING, false), key)
        }
        s.prefs.edit().clear().apply()
    }

    @Test
    fun staysDueUntilDoneEvenAfterTheAppWritesItsKeys() {
        s.prefs.edit().clear().apply()
        assertTrue(Setup.due(s))
        s.prefs.edit().putBoolean(Settings.TORRENTS, true).putString("addons", "x").apply()
        assertTrue(Setup.due(s))
        Setup.finish(s)
        assertFalse(Setup.due(s))
        s.prefs.edit().clear().apply()
    }

    @Test
    fun copiedStepsFollowTheSyncedPrefs() {
        assertEquals(emptySet(), copiedSteps { null })
        assertEquals(emptySet(), copiedSteps { if (it == Settings.TORRENTS) "false" else "" })
        assertEquals(setOf("AniList"), copiedSteps(mapOf("anilist_token" to "t")::get))
        assertEquals(setOf("Videos"), copiedSteps(mapOf("rd_token" to "r")::get))
        assertEquals(setOf("Videos"), copiedSteps(mapOf(Settings.TORRENTS to "true")::get))
        assertEquals(setOf("Videos"), copiedSteps(mapOf("addons" to "[]")::get))
        assertEquals(setOf("Subtitles"), copiedSteps(mapOf("jimaku_key" to "k")::get))
    }
}
