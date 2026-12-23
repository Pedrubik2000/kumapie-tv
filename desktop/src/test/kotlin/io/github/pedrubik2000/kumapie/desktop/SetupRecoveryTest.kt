package io.github.pedrubik2000.kumapie.desktop

import android.content.SharedPreferences
import java.io.File
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue
import org.junit.jupiter.api.io.TempDir

class SetupRecoveryTest {
    @Test fun unreadablePreferencesDoNotTriggerSetup(@TempDir dir: File) {
        val file = File(dir, "prefs.json")
        file.writeText("{broken")
        val prefs = SharedPreferences(file)
        assertFalse(Setup.due(prefs) { error("unreadable preferences") })
        assertEquals("{broken", file.readText())
        file.writeText("""{"desktop_setup_done":true}""")
        assertFalse(Setup.due(prefs) { error("existing installation") })
    }

    @Test fun freshInstallRetriesAfterStorageRecovers(@TempDir dir: File) {
        val file = File(dir, "prefs.json")
        val prefs = SharedPreferences(file)
        val blocker = File(dir, "prefs.json.part")
        assertTrue(blocker.mkdir())
        assertFalse(Setup.due(prefs) { true })
        assertTrue(blocker.delete())
        assertTrue(Setup.due(prefs) { true })
        assertTrue(SharedPreferences(file).getBoolean(Setup.PENDING, false))
    }
}
