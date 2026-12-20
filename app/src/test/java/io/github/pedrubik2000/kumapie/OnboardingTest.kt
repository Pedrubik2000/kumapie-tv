package io.github.pedrubik2000.kumapie

import io.github.pedrubik2000.kumapie.data.Onboarding
import io.github.pedrubik2000.kumapie.data.Onboarding.State
import io.github.pedrubik2000.kumapie.data.Settings
import io.github.pedrubik2000.kumapie.data.Startup
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class OnboardingTest {
    private val prefs = Settings(RuntimeEnvironment.getApplication()).prefs.also { Onboarding.reset(it) }

    @Test fun theStepsAreTheSevenSettingsSectionsInOrder() {
        assertEquals(listOf("sync", "watching", "lookup", "review", "shows", "sources", "device"), Onboarding.STEPS)
        assertEquals(setOf("lookup", "shows", "sources"), Onboarding.FORCED)
    }

    @Test fun nextIsTheFirstStepNotDone() {
        assertEquals("sync", Onboarding.next(emptySet(), true))
        assertEquals("watching", Onboarding.next(setOf("sync"), true))
        assertEquals("device", Onboarding.next(Onboarding.STEPS.toSet() - "device", true))
        assertNull(Onboarding.next(Onboarding.STEPS.toSet(), true))
    }

    @Test fun aCopyStillVisitsEveryStep() {
        val copied = Onboarding.stepsOf(setOf("anilist", "keys", "colouring", "sync"))
        assertEquals(setOf("shows", "sources", "watching", "review", "sync"), copied)
        assertEquals("watching", Onboarding.next(setOf("sync"), true))
    }

    @Test fun notLearningJapaneseLeavesOutWatchingAndReview() {
        val done = setOf("sync")
        assertEquals("lookup", Onboarding.next(done, false))
        assertFalse(Onboarding.list(done, emptySet(), false).any { it.step == "watching" || it.step == "review" })
        assertEquals(listOf("sync", "lookup", "shows", "sources", "device"), Onboarding.counted(false))
    }

    @Test fun listStates() {
        val l = Onboarding.list(setOf("sync"), setOf("shows"), true, mapOf("sync" to "Tab S7+")).associateBy { it.step }
        assertEquals(State.DONE to "Tab S7+", l.getValue("sync").let { it.state to it.sub })
        assertEquals(State.COPIED to "copied", l.getValue("shows").let { it.state to it.sub })
        assertEquals(State.NEEDED to "Needed", l.getValue("lookup").let { it.state to it.sub })
        assertEquals(State.NEEDED to "Needed", l.getValue("sources").let { it.state to it.sub })
        assertEquals(State.OPTIONAL to "Optional", l.getValue("watching").let { it.state to it.sub })
        assertEquals(State.OPTIONAL to "Optional", l.getValue("device").let { it.state to it.sub })
        assertEquals(Onboarding.STEPS, Onboarding.list(emptySet(), emptySet(), true).map { it.step })
    }

    @Test fun labelsAreTheSettingsSectionNames() {
        assertEquals(listOf("Sync", "Watching", "Looking up words", "Review", "Shows", "Video sources", "On this device"),
            Onboarding.list(emptySet(), emptySet(), true).map { it.label })
    }

    @Test fun doneWithoutDetailSaysDoneAndCurrentShowsItsDetail() {
        val l = Onboarding.list(setOf("sync", "device"), emptySet(), true, mapOf("sync" to "Tab S7+"), current = "sync").associateBy { it.step }
        assertEquals("Tab S7+", l.getValue("sync").sub)
        assertEquals("Done", l.getValue("device").sub)
        val c = Onboarding.list(emptySet(), emptySet(), true, mapOf("sync" to "Tab S7+"), current = "sync").associateBy { it.step }
        assertEquals("Tab S7+", c.getValue("sync").sub)
        assertEquals("Needed", c.getValue("shows").sub)
    }

    @Test fun copiedStepsNameTheDeviceTheyCameFrom() {
        val l = Onboarding.list(setOf("sync"), setOf("shows"), true, hub = "Tab S7+").associateBy { it.step }
        assertEquals("copied from Tab S7+", l.getValue("shows").sub)
    }

    @Test fun startFreshMarksSyncAndCopiesNothing() {
        Onboarding.markCopied(prefs, listOf("shows"))
        Onboarding.startFresh(prefs)
        assertEquals(setOf("sync"), Onboarding.done(prefs))
        assertEquals(emptySet<String>(), Onboarding.copied(prefs))
    }

    @Test fun marksPersistAndAccumulate() {
        Onboarding.markDone(prefs, "sync")
        Onboarding.markCopied(prefs, listOf("shows", "sources"))
        Onboarding.markCopied(prefs, listOf("watching"))
        assertEquals(setOf("sync"), Onboarding.done(prefs))
        assertEquals(setOf("shows", "sources", "watching"), Onboarding.copied(prefs))
    }

    @Test fun resetAndOnboardClearThem() {
        Onboarding.markDone(prefs, "sync")
        Onboarding.markCopied(prefs, listOf("shows"))
        Onboarding.reset(prefs)
        assertEquals(emptySet<String>(), Onboarding.done(prefs) + Onboarding.copied(prefs))
        Onboarding.markDone(prefs, "sync")
        Onboarding.markCopied(prefs, listOf("shows"))
        Startup.onboard(prefs)
        assertEquals(emptySet<String>(), Onboarding.done(prefs) + Onboarding.copied(prefs))
        assertEquals(true, Startup.onboarded(prefs.all))
    }
}
