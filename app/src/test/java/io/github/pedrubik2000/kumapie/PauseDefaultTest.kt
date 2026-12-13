package io.github.pedrubik2000.kumapie

import android.content.Context
import io.github.pedrubik2000.kumapie.data.Settings
import io.github.pedrubik2000.kumapie.data.Startup
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class PauseDefaultTest {
    private val app = RuntimeEnvironment.getApplication()
    private val prefs = app.getSharedPreferences("kumapie", Context.MODE_PRIVATE)

    @Before fun clean() { prefs.edit().clear().commit() }

    @Test fun aNewInstallDoesNotPauseAfterEachLineEvenAfterOnboarding() {
        assertFalse(Settings(app).pauseAtSceneEnd)
        prefs.edit().putBoolean(Startup.ONBOARDED, true).commit()
        assertFalse(Settings(app).pauseAtSceneEnd)
    }

    @Test fun anOnboardedInstallKeepsPausingWithoutWritingTheSyncedSetting() {
        prefs.edit().putBoolean(Startup.ONBOARDED, true).commit()
        assertTrue(Settings(app).pauseAtSceneEnd)
        assertFalse(prefs.contains("pause_at_scene_end"))
    }

    @Test fun aChoiceWins() {
        prefs.edit().putBoolean(Startup.ONBOARDED, true).putBoolean("pause_at_scene_end", false).commit()
        assertFalse(Settings(app).pauseAtSceneEnd)
    }
}
