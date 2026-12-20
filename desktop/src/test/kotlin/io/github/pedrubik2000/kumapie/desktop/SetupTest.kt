package io.github.pedrubik2000.kumapie.desktop

import io.github.pedrubik2000.kumapie.data.Onboarding
import io.github.pedrubik2000.kumapie.data.Settings
import kumahub.setup.SetupCopy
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
    fun aCopyMarksTheStepsItFilled() {
        s.prefs.edit().clear().apply()
        val bundle = SetupCopy.Bundle(mapOf("anilist" to mapOf("anilist_token" to "t", "anilist_viewer" to "Me"), "keys" to mapOf("rd_token" to "r")))
        copySetup(s.prefs, bundle)
        assertEquals(setOf(Onboarding.SHOWS, Onboarding.SOURCES), Onboarding.copied(s.prefs))
        assertEquals("r", s.prefs.getString("rd_token", null))
        s.prefs.edit().clear().apply()
    }

    @Test
    fun forcedStepsHoldUntilTheirThingIsDone() {
        assertFalse(canContinue(Onboarding.LOOKUP, SetupFacts(dictionaries = true)))
        assertTrue(canContinue(Onboarding.LOOKUP, SetupFacts(dictionaries = true, splitter = true)))
        assertFalse(canContinue(Onboarding.SHOWS, SetupFacts()))
        assertTrue(canContinue(Onboarding.SHOWS, SetupFacts(anilist = true)))
        assertTrue(canContinue(Onboarding.WATCHING, SetupFacts()))
        assertTrue(canContinue(Onboarding.REVIEW, SetupFacts()))
    }

    @Test
    fun oneSourceIsForcedAndStreamingNeedsTheJimakuKey() {
        assertFalse(canContinue(Onboarding.SOURCES, SetupFacts()))
        assertTrue(canContinue(Onboarding.SOURCES, SetupFacts(folder = true)))
        assertFalse(canContinue(Onboarding.SOURCES, SetupFacts(rd = true)))
        assertFalse(canContinue(Onboarding.SOURCES, SetupFacts(torrents = true, folder = true)))
        assertTrue(canContinue(Onboarding.SOURCES, SetupFacts(rd = true, jimaku = true)))
        assertTrue(canContinue(Onboarding.SOURCES, SetupFacts(torrents = true, jimaku = true)))
    }

    @Test
    fun theSpaceLinesShowOnlyWhenSpaceIsLow() {
        assertTrue(lowSpace(3L shl 30))
        assertFalse(lowSpace(5L shl 30))
    }
}
