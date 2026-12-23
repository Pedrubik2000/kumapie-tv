package io.github.pedrubik2000.kumapie.lang

import android.content.SharedPreferences
import io.github.pedrubik2000.kumapie.settings.SettingsFixture
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.IOException
import java.io.File

class AndroidSettingsStoreTest {
    @get:Rule val tmp = TemporaryFolder()

    private class FailingPrefs(
        private val memory: SetupBundleTest.Prefs = SetupBundleTest.Prefs(SettingsFixture.initial)
    ) : SharedPreferences by memory {
        var writable = false
        var disk = memory.all

        override fun edit(): SharedPreferences.Editor {
            val edit = memory.edit()
            return object : SharedPreferences.Editor by edit {
                override fun commit(): Boolean {
                    edit.commit()
                    if (writable) disk = memory.all
                    return writable
                }
            }
        }
    }

    @Test fun retryInProcess() = retry(false)
    @Test fun retryAfterRestart() = retry(true)

    @Test fun failedCommitLeavesNoListenerSuppression() {
        val state = File(tmp.root, "state.json")
        val prefs = FailingPrefs()
        SettingsSync.outgoing(prefs, state, "local", 1)
        assertThrows(IOException::class.java) { SettingsSync.incoming(prefs, state, SettingsFixture.remote()) }
        prefs.writable = true
        assertTrue(prefs.edit().putInt("seek_step", 10).commit())
        assertFalse(SettingsSync.took("seek_step"))
        assertTrue(SettingsSync.pending(prefs, state, "seek_step"))
        SettingsFixture.changed.forEach { assertFalse(SettingsSync.took(it)) }
    }

    @Test fun delayedNotificationDoesNotHideANewerLocalEdit() {
        val state = File(tmp.root, "state.json")
        val prefs = SetupBundleTest.Prefs(SettingsFixture.initial)
        SettingsSync.incoming(prefs, state, SettingsFixture.remote())
        prefs.edit().putInt("seek_step", 15).apply()
        assertFalse(SettingsSync.took("seek_step"))
        assertTrue(SettingsSync.pending(prefs, state, "seek_step"))
        assertTrue(SettingsSync.took("slow"))
        assertTrue(SettingsSync.took("learning"))
    }

    private fun retry(restart: Boolean) {
        val state = File(tmp.root, "state.json")
        val prefs = FailingPrefs()
        val remote = SettingsFixture.remote()
        SettingsSync.outgoing(prefs, state, "local", 1)
        val before = state.readText()
        assertThrows(IOException::class.java) { SettingsSync.incoming(prefs, state, remote) }
        assertEquals(before, state.readText())
        assertEquals(SettingsFixture.initial, prefs.disk)
        assertEquals(prefs.disk, prefs.all)
        val retry = if (restart) FailingPrefs(SetupBundleTest.Prefs(prefs.disk)) else prefs
        retry.writable = true
        val out = SettingsSync.outgoing(retry, state, "local", 100)
        assertEquals(5, out.getJSONObject("kumapie.seek_step").getInt("v"))
        assertEquals(SettingsFixture.changed, SettingsSync.incoming(retry, state, remote))
        assertEquals(SettingsFixture.expected, retry.disk)
        assertEquals(emptySet<String>(), SettingsSync.incoming(SetupBundleTest.Prefs(retry.disk), state, remote))
    }
}
