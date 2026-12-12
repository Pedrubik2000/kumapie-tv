package io.github.pedrubik2000.kumapie.desktop

import io.github.pedrubik2000.kumapie.data.Settings
import kotlin.test.Test
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class SetupTest {
    @Test
    fun onlyAFreshInstallSeesIt() {
        val s = Settings(android.content.Context())
        val p = s.prefs
        p.edit().clear().apply()
        assertTrue(Setup.due(s))
        for (key in listOf("addons", "rd_token", Settings.TORRENTS)) {
            p.edit().clear().putString(key, "x").apply()
            assertFalse(Setup.due(s), key)
        }
        p.edit().clear().putBoolean(Setup.DONE, true).apply()
        assertFalse(Setup.due(s))
        p.edit().clear().apply()
    }
}
