package io.github.pedrubik2000.kumapie.lang

import android.content.SharedPreferences
import io.github.pedrubik2000.kumapie.settings.SettingsFixture
import org.junit.jupiter.api.io.TempDir
import java.io.File
import java.io.IOException
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class PcSettingsStoreTest {
    @TempDir lateinit var dir: File

    @Test fun aDefaultCannotOverwriteARepairedFile() {
        val file = File(dir, "prefs.json")
        file.writeText("{broken")
        val prefs = SharedPreferences(file)
        val editor = prefs.edit().putBoolean("plain_words", true)
        file.writeText("""{"plain_words":false}""")
        assertTrue(prefs.contains("plain_words"))
        assertFalse(editor.commit())
        assertFalse(SharedPreferences(file).getBoolean("plain_words", true))
    }

    @Test fun aLocalEditReportsWriteFailure() {
        val prefs = SharedPreferences(File(dir, "prefs.json"))
        val blocker = File(dir, "prefs.json.part")
        assertTrue(blocker.mkdir())
        val editor = prefs.edit().putInt("seek_step", 15)
        assertFailsWith<IOException> { editor.apply() }
        assertFalse(prefs.contains("seek_step"))
        assertTrue(blocker.delete())
        editor.apply()
        assertEquals(15, prefs.getInt("seek_step", 0))
    }

    @Test fun retryInProcess() = retry(false)
    @Test fun retryAfterRestart() = retry(true)

    private fun retry(restart: Boolean) {
        val file = File(dir, "prefs.json")
        val state = File(dir, "state.json")
        val prefs = SharedPreferences(file)
        assertTrue(prefs.commit(SettingsFixture.initial))
        val original = file.readText()
        val remote = SettingsFixture.remote()
        SettingsSync.outgoing(prefs, state, "local", 1)
        val before = state.readText()
        val blocker = File(dir, "prefs.json.part")
        assertTrue(blocker.mkdir())
        assertFailsWith<IOException> { SettingsSync.incoming(prefs, state, remote) }
        assertEquals(original, file.readText())
        assertEquals(before, state.readText())
        assertEquals(SettingsFixture.initial, prefs.all)
        assertTrue(blocker.delete())
        val retry = if (restart) SharedPreferences(file) else prefs
        val out = SettingsSync.outgoing(retry, state, "local", 100)
        assertEquals(5, out.getJSONObject("kumapie.seek_step").getInt("v"))
        assertEquals(SettingsFixture.changed, SettingsSync.incoming(retry, state, remote))
        val reopened = SharedPreferences(file)
        assertEquals(SettingsFixture.expected, reopened.all)
        assertTrue(SettingsSync.incoming(reopened, state, remote).isEmpty())
    }

    @Test fun unreadableFileBlocksSyncUntilRepaired() = repair(false)
    @Test fun unreadableFileCanBeRepairedAcrossRestart() = repair(true)

    private fun repair(restart: Boolean) {
        val file = File(dir, "prefs.json")
        val state = File(dir, "state.json")
        val good = SharedPreferences(file)
        assertTrue(good.commit(SettingsFixture.initial))
        SettingsSync.outgoing(good, state, "local", 1)
        val before = state.readText()
        val original = file.readText()
        file.writeText("{broken")
        val prefs = SharedPreferences(file)
        assertFalse(prefs.edit().clear().putInt("seek_step", 12).commit())
        assertFailsWith<IOException> { SettingsSync.outgoing(prefs, state, "local", 100) }
        assertFailsWith<IOException> { SettingsSync.incoming(prefs, state, SettingsFixture.remote()) }
        assertEquals("{broken", file.readText())
        assertEquals(before, state.readText())
        file.writeText(original)
        val retry = if (restart) SharedPreferences(file) else prefs
        assertEquals(SettingsFixture.changed, SettingsSync.incoming(retry, state, SettingsFixture.remote()))
        assertEquals(SettingsFixture.expected, SharedPreferences(file).all)
    }
}
