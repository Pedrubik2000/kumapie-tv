package io.github.pedrubik2000.kumapie

import io.github.pedrubik2000.kumapie.data.Addons
import io.github.pedrubik2000.kumapie.data.Episode
import io.github.pedrubik2000.kumapie.data.Found
import io.github.pedrubik2000.kumapie.data.Show
import io.github.pedrubik2000.kumapie.data.Settings
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class KeepFromPcTest {
    @Test fun progressComesAlong() = runBlocking {
        val prefs = Settings(RuntimeEnvironment.getApplication()).prefs.also { p ->
            p.edit().clear().putString("alone_ja_kitsu:1", "").putString("alone_ja_kitsu:3", "").commit() }
        fun going(title: String, ep: Int, resume: Double?): Pair<Show, Episode> {
            val e = Episode("$title:$ep", "Episode $ep", 1, ep, 1400.0, "", 0, 0, 0, resume)
            return Show(title, title, "stream", "", listOf(e), "ja", titleJa = if (title == "kitsu:2") "ダンダダン" else "") to e
        }
        val addons = Addons(emptyList(), prefs)
        addons.keepFromPc(listOf(Found("kitsu:1", "series", "Kept", "", ""), Found("kitsu:2", "series", "Dandadan", "", "")),
            listOf(going("kitsu:2", 3, 28.5), going("kitsu:3", 2, null)))
        assertEquals(listOf("kitsu:1", "kitsu:3", "kitsu:2"), addons.saved().map { it.id })
        assertEquals(setOf("kitsu:2:1", "kitsu:2:2", "kitsu:3:1"), prefs.getStringSet("alone_seen", null))
        assertEquals(28.5f, prefs.getFloat("alone_pos_kitsu:2:3", 0f))
        assertEquals(0f, prefs.getFloat("alone_pos_kitsu:3:2", 0f))
        assertEquals(listOf("kitsu:2:3" to 28.5, "kitsu:3:2" to null), addons.going().map { it.second.id to it.second.resume }.sortedBy { it.first })
        addons.played("kitsu:2:3", 0.0, 1400.0)
        assertEquals("kitsu:2:4", addons.going().first().second.id)
        assertEquals("ダンダダン", addons.saved().first { it.id == "kitsu:2" }.nameJa)
        assertEquals("ダンダダン", addons.going().first().first.titleJa)
    }
}
