package io.github.pedrubik2000.kumapie.mobile.ui

import io.github.pedrubik2000.kumapie.lang.CopiedList
import io.github.pedrubik2000.kumapie.data.RdAuth
import io.github.pedrubik2000.kumapie.data.RdAccount

import io.github.pedrubik2000.kumapie.data.Onboarding
import io.github.pedrubik2000.kumapie.data.Settings
import io.github.pedrubik2000.kumapie.mobile.ui.SourcesRule.Need
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class OnboardingRulesTest {
    private val settings = Settings(RuntimeEnvironment.getApplication())

    @Test fun nothingChosenNeedsASource() = assertEquals(Need.SOURCE, SourcesRule.need("", false, false, ""))

    @Test fun myFolderAloneIsASourceAndNeedsNoJimaku() = assertEquals(Need.NONE, SourcesRule.need("", false, true, ""))

    @Test fun streamingNeedsJimakuEvenWithAFolder() {
        assertEquals(Need.JIMAKU, SourcesRule.need("key", false, true, ""))
        assertEquals(Need.JIMAKU, SourcesRule.need("", true, false, " "))
        assertEquals(Need.NONE, SourcesRule.need("", true, false, "j"))
    }

    @Test fun copiedListHasOneLinePerPartAndSkipsSync() {
        CopiedList.save(settings.prefs, mapOf("anilist" to "Pedro", "keys" to "Jimaku, Real-Debrid", "sync" to "x", "languages" to "es · ja", "colouring" to ""), setOf("anilist", "keys", "colouring", "languages", "sync"))
        assertEquals(listOf("AniList: Pedro", "Keys: Jimaku, Real-Debrid", "Word colouring", "Languages: es · ja"), CopiedList.lines(settings.prefs))
        CopiedList.clear(settings.prefs)
        assertTrue(CopiedList.lines(settings.prefs).isEmpty())
    }

    @Test fun runSetupAgainKeepsEverythingAndOpensAtSync() {
        settings.jimakuKey = "k"
        Onboarding.markDone(settings.prefs, Onboarding.SOURCES)
        SetupAgain.start(settings.prefs, "Tablet")
        assertEquals("k", settings.jimakuKey)
        assertEquals(setOf(Onboarding.SYNC), Onboarding.done(settings.prefs))
        assertEquals(Onboarding.WATCHING, Onboarding.next(Onboarding.done(settings.prefs), true))
        assertTrue(SetupAgain.active.value)
        SetupAgain.active.value = false
    }

    @Test fun readyListsWhatIsMissingWithItsSettingsPlace() {
        val lines = Ready.lines("", true, false, false, false, "", false, false, false, false)
        assertEquals(listOf("sync", "watching", "lookup", "review", "shows", "sources", "sources"), lines.map { it.section })
        assertEquals(listOf("lookup", "review", "shows", "sources"), lines.filter { it.value == null }.map { it.section })
        val all = Ready.lines("Tablet", true, true, true, true, "Pedro", true, false, false, true)
        assertTrue(all.none { it.value == null })
    }

    @Test fun jimakuIsNotMissingWithoutStreaming() {
        val folderOnly = Ready.lines("", true, false, true, true, "x", false, false, true, false)
        assertFalse(folderOnly.any { it.value == null })
        val streaming = Ready.lines("", true, false, true, true, "x", true, false, false, false)
        assertEquals(1, streaming.count { it.value == null })
    }

    @Test fun codeLoginStoresTheTokenInTheAddonAndCountsAsLoggedIn() {
        RdAccount.store(settings, RdAuth.Tokens("acc", "ref", "id", "sec", 0))
        assertEquals("acc", settings.rdToken)
        assertTrue(settings.addons.any { "realdebrid=acc" in it })
        assertTrue((RdAccount.state(settings) == RdAccount.State.OURS))
        settings.rdToken = "typed"
        assertFalse((RdAccount.state(settings) == RdAccount.State.OURS))
    }
}
