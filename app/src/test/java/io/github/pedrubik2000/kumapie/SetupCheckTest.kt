package io.github.pedrubik2000.kumapie

import org.robolectric.RuntimeEnvironment
import io.github.pedrubik2000.kumapie.data.SetupCheck
import io.github.pedrubik2000.kumapie.data.SetupCheck.Verdict
import io.github.pedrubik2000.kumapie.data.Settings
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class SetupCheckTest {
    private fun settings() = Settings(RuntimeEnvironment.getApplication()).also { it.prefs.edit().clear().commit() }
    private fun verdicts(s: Settings) = runBlocking { SetupCheck.run(s) }.map { it.what to it.verdict }

    @Test fun nothingSetSaysWhatToAdd() {
        val s = settings()
        assertEquals(listOf("Jimaku" to Verdict.WARN, "Stremio addons" to Verdict.FAIL), verdicts(s))
    }
}
