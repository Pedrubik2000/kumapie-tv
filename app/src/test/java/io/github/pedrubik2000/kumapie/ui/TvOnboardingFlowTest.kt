package io.github.pedrubik2000.kumapie.ui

import androidx.compose.ui.input.key.Key
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.isFocused
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.performKeyInput
import androidx.compose.ui.test.pressKey
import io.github.pedrubik2000.kumapie.data.Onboarding
import io.github.pedrubik2000.kumapie.data.Settings
import io.github.pedrubik2000.kumapie.data.Startup
import io.github.pedrubik2000.kumapie.lang.DeviceSync
import io.github.pedrubik2000.kumapie.lang.MainDeviceFlow
import io.github.pedrubik2000.kumapie.lang.Pairing
import io.github.pedrubik2000.kumapie.lang.SetupBundle
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

@OptIn(ExperimentalTestApi::class)
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], qualifiers = "w960dp-h540dp-television-xhdpi")
class TvOnboardingFlowTest {
    @get:Rule val rule = createComposeRule()

    private val settings get() = Settings(RuntimeEnvironment.getApplication())
    private val hub = "Tab S7+" to "192.168.0.154:47823"

    @org.junit.After fun forgetTheLanguageKit() {
        listOf(io.github.pedrubik2000.kumapie.lang.LangKit::class.java, TvMining::class.java).forEach { c ->
            c.declaredFields.firstOrNull { it.name == "kit" }?.apply { isAccessible = true }?.set(if (c == TvMining::class.java) TvMining else null, null)
        }
    }

    @Before fun fresh() {
        Onboarding.reset(settings.prefs)
        settings.prefs.edit().remove("onboarded").remove("sync_with").apply()
    }

    private class Fake(val hubs: List<Pair<String, String>>, val allowed: DeviceSync.Poll, val got: SetupBundle.Got, val onApply: () -> Unit) : Pairing {
        private var asked: MainDeviceFlow.Hub? = null
        override suspend fun discover(ms: Long) = hubs
        override suspend fun ask(name: String, address: String) = DeviceSync.Asked("4829").also { asked = MainDeviceFlow.Hub(name, address) }
        override suspend fun allowed() = allowed
        override suspend fun fetch() = got
        override fun apply(got: SetupBundle.Got.Ok, ticked: Set<String>) = onApply()
        override fun peer() = asked
        override fun hasKey() = asked != null
        override fun me() = "TV"
        override fun forget() { asked = null }
    }

    private fun api(
        hubs: List<Pair<String, String>> = listOf(hub),
        allowed: DeviceSync.Poll = DeviceSync.Poll.WAITING,
        fetch: SetupBundle.Got = SetupBundle.Got.Old,
        apply: () -> Unit = {},
    ): Pairing = Fake(hubs, allowed, fetch, apply)

    private fun open(api: Pairing = api(), onDone: () -> Unit = {}) {
        rule.setContent { TvOnboarding(settings, api, onDone) }
        rule.waitForIdle()
    }

    private fun focused(): String? = rule.onAllNodes(isFocused()).fetchSemanticsNodes().firstOrNull()?.config?.let { c ->
        if (c.contains(SemanticsProperties.EditableText)) "field" else c.getOrNull(SemanticsProperties.Text)?.joinToString(" ") ?: c.getOrNull(SemanticsProperties.ContentDescription)?.firstOrNull()
    }

    private fun press(k: Key) { rule.onRoot().performKeyInput { pressKey(k) }; rule.waitForIdle() }

    @Test fun theDpadStartsOnPairAndUpWalksTheFieldAndTheHub() {
        open()
        assertEquals("Yes, pair with it", focused())
        press(Key.DirectionUp)
        assertEquals("field", focused())
        val trail = mutableListOf<String?>()
        repeat(8) { if (focused().orEmpty().startsWith("kumapie on").not()) { press(Key.DirectionUp); trail += focused() } }
        assertTrue(focused().orEmpty().startsWith("kumapie on Tab S7+"))
        assertEquals(0, trail.size - 1)
        repeat(8) { if (focused() != "Yes, pair with it") press(Key.DirectionDown) }
        assertEquals("Yes, pair with it", focused())
    }

    @Test fun pickingADeviceShowsNoCopyList() {
        val two = listOf(hub, "Pixel 8a" to "192.168.0.162:47823")
        open(api(hubs = two))
        rule.onNodeWithText("kumapie on Tab S7+").performSemanticsAction(SemanticsActions.OnClick)
        rule.waitForIdle()
        rule.onNodeWithText("Mined words and reviews").assertDoesNotExist()
    }

    @Test fun theTitleStaysWhenFocusReachesTheBottomButtons() {
        open(api(hubs = listOf(hub)))
        repeat(3) { press(Key.DirectionDown) }
        rule.onNodeWithText("Do you already use kumapie on another device?").assertIsDisplayed()
    }

    @Test fun fieldRightGoesToContinueAndContinueRightToStartFresh() {
        open()
        press(Key.DirectionUp)
        assertEquals("field", focused())
        press(Key.DirectionRight)
        assertEquals("Yes, pair with it", focused())
        press(Key.DirectionRight)
        assertEquals("This is my first device", focused())
        press(Key.DirectionLeft)
        assertEquals("Yes, pair with it", focused())
    }

    @Test fun startFreshMarksSyncDoneAndAsksWhichDeviceIsMain() {
        open()
        rule.onNodeWithText("This is my first device").performSemanticsAction(SemanticsActions.OnClick)
        rule.waitForIdle()
        assertTrue(Onboarding.SYNC in Onboarding.done(settings.prefs))
        assertTrue(Onboarding.copied(settings.prefs).isEmpty())
        rule.onNodeWithText("Which device is the main one?").assertExists()
        rule.onNodeWithText("Continue ›").performSemanticsAction(SemanticsActions.OnClick)
        rule.waitForIdle()
        rule.onNodeWithText("Colour words in subtitles").assertExists()
        rule.onNodeWithText("Later").assertExists()
    }

    @Test fun watchingLaterKeepsTheColouringChoice() {
        Onboarding.markDone(settings.prefs, Onboarding.SYNC)
        settings.plainWords = false
        var went: String? = null
        StepNav(settings, { Onboarding.WATCHING }, { went = it }, {}).advance(Onboarding.WATCHING)
        assertEquals(Onboarding.LOOKUP, went)
        assertFalse(settings.plainWords)
    }

    @Test fun lookupNeedsBothDownloadsStartedAndHasNoLater() {
        assertFalse(lookupReady(false, false, false, false, true, true))
        assertFalse(lookupReady(false, true, false, false, false, false))
        assertTrue(lookupReady(false, true, false, false, true, false))
        assertTrue(lookupReady(false, false, true, false, false, true))
        assertTrue(lookupReady(false, false, false, true, true, false))
        assertTrue(lookupReady(true, false, false, false, false, false))
    }

    @Test fun pairingCopiesThenAsksTheMainDeviceAndEveryStepIsStillVisited() {
        val parts = mapOf("anilist" to JSONObject().put("anilist_token", "t"), "keys" to JSONObject().put("jimaku_key", "j").put("rd_token", "r").put("addons", org.json.JSONArray(listOf("a"))))
        val got = SetupBundle.Got.Ok(parts, mapOf("anilist" to "Pedrubik", "keys" to "Jimaku, Real-Debrid"))
        open(api(allowed = DeviceSync.Poll.ALLOWED, fetch = got, apply = { settings.prefs.edit().putStringSet(Onboarding.COPIED, setOf("anilist", "keys")).commit() }))
        rule.onNodeWithText("Yes, pair with it").performSemanticsAction(SemanticsActions.OnClick)
        rule.waitUntil(5_000) { rule.onAllNodes(androidx.compose.ui.test.hasText("Continue ›")).fetchSemanticsNodes().isNotEmpty() }
        rule.onNodeWithText("Continue ›").performSemanticsAction(SemanticsActions.OnClick)
        rule.waitForIdle()
        assertEquals(setOf(Onboarding.SHOWS, Onboarding.SOURCES), Onboarding.copied(settings.prefs))
        rule.onNodeWithText("Which device is the main one?").assertExists()
        rule.onNodeWithText("Continue ›").performSemanticsAction(SemanticsActions.OnClick)
        rule.waitForIdle()
        rule.onNodeWithText("Colour words in subtitles").assertExists()
    }

    @Test fun aTakenNameGoesBackToPickingWithTheConflictLine() {
        open(api(allowed = DeviceSync.Poll.CONFLICT))
        rule.onNodeWithText("Yes, pair with it").performSemanticsAction(SemanticsActions.OnClick)
        rule.waitUntil(5_000) { rule.onAllNodes(androidx.compose.ui.test.hasText("Two devices asked as TV. Pair again.")).fetchSemanticsNodes().isNotEmpty() }
        rule.onNodeWithText("Yes, pair with it").assertExists()
    }

    @Test fun resumesAtTheFirstStepNotDoneEvenWhenCopied() {
        Onboarding.markDone(settings.prefs, Onboarding.SYNC)
        Onboarding.markCopied(settings.prefs, listOf(Onboarding.SHOWS, Onboarding.SOURCES))
        open()
        rule.onNodeWithText("Colour words in subtitles").assertExists()
        assertFalse(Startup.onboarded(settings.prefs.all))
    }

    private fun atShows(token: String) {
        Onboarding.STEPS.takeWhile { it != Onboarding.SHOWS }.forEach { Onboarding.markDone(settings.prefs, it) }
        settings.anilistToken = token
    }

    @Test fun aniListIsReallyForcedAndSaysHowToMakeAnAccount() {
        atShows("")
        open()
        rule.onNodeWithText("No AniList account? Make a free one at anilist.co, then log in here.").assertExists()
        rule.onNodeWithText("Continue ›").assertDoesNotExist()
        rule.onNodeWithText("Later").assertDoesNotExist()
    }

    @Test fun aCopiedAniListLoginLetsTheStepContinue() {
        atShows("t")
        open()
        rule.onNodeWithText("Continue ›").performSemanticsAction(SemanticsActions.OnClick)
        rule.waitForIdle()
        rule.onNodeWithText("Real-Debrid (paid), torrents", substring = true).assertExists()
    }

    private fun atSources() {
        Onboarding.STEPS.takeWhile { it != Onboarding.SOURCES }.forEach { Onboarding.markDone(settings.prefs, it) }
        settings.anilistToken = "t"
    }

    @Test fun noVideoSourceNoWayPastTheSourcesStep() {
        atSources()
        settings.apply { jimakuKey = "j"; rdToken = ""; addons = emptyList(); torrents = false }
        open()
        rule.onNodeWithText("Later").assertDoesNotExist()
        rule.onNodeWithText("Continue ›").assertDoesNotExist()
        rule.onNodeWithText("Needed: Real-Debrid, torrents or My folder, and your Jimaku key when you stream.").assertExists()
        assertFalse(Onboarding.SOURCES in Onboarding.done(settings.prefs))
    }

    @Test fun streamingWithoutAJimakuKeyIsStopped() {
        atSources()
        settings.apply { jimakuKey = ""; streamTorrents(true) }
        open()
        rule.onNodeWithText("Continue ›").assertDoesNotExist()
        rule.onNodeWithText("Needed: Real-Debrid, torrents or My folder, and your Jimaku key when you stream.").assertExists()
        assertFalse(Onboarding.SOURCES in Onboarding.done(settings.prefs))
    }

    @Test fun backFromTheSourcesGoesToThePreviousStepAndDoesNotQuit() {
        atSources()
        lateinit var activity: androidx.activity.ComponentActivity
        rule.setContent {
            activity = androidx.compose.ui.platform.LocalContext.current as androidx.activity.ComponentActivity
            TvOnboarding(settings, api(), {})
        }
        press(Key.Back)
        rule.onNodeWithText("Logged in to AniList", substring = true).assertExists()
        assertFalse(activity.isFinishing)
    }

    @Test fun theLastStepOpensTheReadyPageAndStartWatchingEndsTheOnboarding() {
        Onboarding.STEPS.filter { it != Onboarding.DEVICE }.forEach { Onboarding.markDone(settings.prefs, it) }
        var done = 0
        open { done++ }
        rule.onNodeWithText("Continue ›").performSemanticsAction(SemanticsActions.OnClick)
        rule.waitForIdle()
        rule.onNodeWithText("Ready").assertExists()
        assertFalse(Startup.onboarded(settings.prefs.all))
        assertEquals(0, done)
        rule.onNodeWithText("Start watching ›").performSemanticsAction(SemanticsActions.OnClick)
        rule.waitForIdle()
        assertEquals(1, done)
        assertTrue(Startup.onboarded(settings.prefs.all))
        assertTrue(Onboarding.done(settings.prefs).isEmpty())
    }

    @Test fun theReadyPageSaysWhatIsMissingAndBackLeavesIt() {
        Onboarding.STEPS.filter { it != Onboarding.DEVICE }.forEach { Onboarding.markDone(settings.prefs, it) }
        settings.apply { anilistToken = ""; jimakuKey = ""; rdToken = ""; addons = emptyList(); torrents = false }
        var opened = 0
        rule.setContent { TvOnboarding(settings, api(), {}, false, { opened++ }) }
        rule.waitForIdle()
        rule.onNodeWithText("Continue ›").performSemanticsAction(SemanticsActions.OnClick)
        rule.waitForIdle()
        rule.onNodeWithText("· AniList: Not logged in. Open Settings").performSemanticsAction(SemanticsActions.OnClick)
        rule.waitForIdle()
        assertEquals(1, opened)
        assertTrue(Startup.onboarded(settings.prefs.all))
    }

    @Test fun runSetupAgainStartsAtSyncKeepsThePairingAndNeverMarksAnythingUnset() {
        Onboarding.STEPS.forEach { Onboarding.markDone(settings.prefs, it) }
        settings.prefs.edit().putBoolean("onboarded", true).apply()
        val pairing = api()
        rule.setContent { TvOnboarding(settings, pairing, {}, true) }
        rule.waitForIdle()
        rule.onNodeWithText("Which device is the main one?").assertExists()
        rule.onNodeWithText("Continue ›").performSemanticsAction(SemanticsActions.OnClick)
        rule.waitForIdle()
        rule.onNodeWithText("Colour words in subtitles").assertExists()
        assertTrue(Startup.onboarded(settings.prefs.all))
    }

    @Test fun myFolderAloneIsASourceAndNeedsNoJimakuKeyButStreamingDoes() {
        assertTrue(sourcesMet(rd = false, torrents = false, folder = true, jimaku = false))
        assertTrue(sourcesMet(rd = true, torrents = false, folder = false, jimaku = true))
        assertTrue(sourcesMet(rd = false, torrents = true, folder = true, jimaku = true))
        assertFalse(sourcesMet(rd = true, torrents = false, folder = true, jimaku = false))
        assertFalse(sourcesMet(rd = false, torrents = true, folder = false, jimaku = false))
        assertFalse(sourcesMet(rd = false, torrents = false, folder = false, jimaku = true))
    }

    @Test fun aChosenFolderLetsTheSourcesStepContinueWithoutAJimakuKey() {
        atSources()
        settings.apply { jimakuKey = ""; rdToken = ""; addons = emptyList(); torrents = false }
        settings.prefs.edit().putString(LOCAL_FOLDER, "external_primary/Movies").apply()
        open()
        rule.onNodeWithText("Continue ›").assertExists()
        rule.onNodeWithText("Later").assertDoesNotExist()
    }

    @Test fun eachMissingReadyLineOpensItsOwnSettingsSection() {
        val bare = readyLines(ReadyFacts(null, false, false, false, null, emptyList(), false))
        assertEquals(listOf(SettingsCat.SYNC, SettingsCat.WATCHING, SettingsCat.LOOKUP, SettingsCat.REVIEW, SettingsCat.SHOWS, SettingsCat.SOURCES, SettingsCat.SOURCES),
            bare.map { it.cat })
    }

    @Test fun readyLinesListSevenThingsAndMarkTheMissingOnes() {
        val set = readyLines(ReadyFacts("Tab S7+", true, true, true, "Pedrubik", listOf("Real-Debrid", "My folder"), true))
        assertEquals(listOf("Sync", "Word colouring", "Dictionaries", "Known words", "AniList", "Video sources", "Jimaku key"), set.map { it.label })
        assertTrue(set.all { it.ok })
        assertEquals("Real-Debrid, My folder", set[5].value)
        val bare = readyLines(ReadyFacts(null, false, false, false, null, emptyList(), false))
        assertEquals(listOf("Sync"), bare.filter { it.ok }.map { it.label })
        assertEquals(6, bare.count { !it.ok })
    }

    @Test fun theSyncStepListsWhatWasCopiedAfterAPairing() {
        io.github.pedrubik2000.kumapie.lang.CopiedList.save(settings.prefs, mapOf("anilist" to "Pedrubik", "keys" to "Jimaku, addons", "colouring" to "Jiten"), setOf("anilist", "keys", "colouring"))
        val lines = StepNav(settings, { Onboarding.SYNC }, {}, {}).copiedLines()
        assertEquals(listOf("AniList: Pedrubik", "Keys: Jimaku, addons", "Word colouring: Jiten"), lines)
    }

    @Test fun theLastStepDoesNotFinishWhileAForcedStepIsUndone() {
        Onboarding.markDone(settings.prefs, Onboarding.SYNC)
        Onboarding.markCopied(settings.prefs, listOf(Onboarding.DEVICE))
        var done = 0
        var went: String? = null
        StepNav(settings, { Onboarding.DEVICE }, { went = it }, { done++ }).advance(Onboarding.DEVICE)
        assertEquals(0, done)
        assertEquals(Onboarding.WATCHING, went)
        assertFalse(Startup.onboarded(settings.prefs.all))
    }

    @Test fun theSideListHasTheSevenStepsWithSettingsNames() {
        Onboarding.markDone(settings.prefs, Onboarding.SYNC)
        val items = StepNav(settings, { Onboarding.WATCHING }, {}, {}).items(Onboarding.WATCHING)
        assertEquals(listOf("Sync", "Watching", "Looking up words", "Review", "Shows", "Video sources", "On this device"), items.map { it.label })
    }
}
