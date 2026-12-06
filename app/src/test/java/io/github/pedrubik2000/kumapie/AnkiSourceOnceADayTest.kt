package io.github.pedrubik2000.kumapie

import io.github.pedrubik2000.kumapie.data.AnkiSource
import io.github.pedrubik2000.kumapie.data.Settings
import io.github.pedrubik2000.kumapie.lang.AnkiCards
import io.github.pedrubik2000.kumapie.lang.AnkiKnown
import io.github.pedrubik2000.kumapie.lang.Cards
import io.github.pedrubik2000.kumapie.lang.LangKit
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import java.io.File
import java.lang.reflect.Proxy

/** kuma3's collection (the known-words source) is read at most once a day; a forced read (Settings) always reads. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class AnkiSourceOnceADayTest {
    @org.junit.After fun forgetTheLanguageKit() {
        listOf(LangKit::class.java, io.github.pedrubik2000.kumapie.ui.TvMining::class.java).forEach { c ->
            c.declaredFields.firstOrNull { it.name == "kit" }?.apply { isAccessible = true }?.set(if (c == io.github.pedrubik2000.kumapie.ui.TvMining::class.java) io.github.pedrubik2000.kumapie.ui.TvMining else null, null)
        }
    }

    @Test fun anEpisodeStartReadsKuma3OnceADay() = runBlocking {
        val ctx = RuntimeEnvironment.getApplication()
        val settings = Settings(ctx).also { it.ankiSource = AnkiSource.KUMA3 }
        var reads = 0
        val kuma3 = Proxy.newProxyInstance(Cards::class.java.classLoader, arrayOf(Cards::class.java)) { _, m, _ ->
            when (m.name) {
                "installed" -> listOf("io.github.pedrubik2000.kuma3")
                "hasPermission" -> true
                "notes" -> { reads++; listOf(AnkiCards.Note(1, mapOf("Word" to "猫", "Reading" to "ねこ"), emptySet())) }
                else -> null
            }
        } as Cards
        val dir = File(ctx.cacheDir, "ankiknown").apply { deleteRecursively(); mkdirs() }
        val known = AnkiKnown(dir, settings, LangKit.get(ctx, settings).languages.japanese, kuma3)
        known.read(); known.read()
        assertEquals("second start the same day: no read", 1, reads)
        known.read(force = true)
        assertEquals("forced: reads", 2, reads)
        File(dir, "anki-known.txt").setLastModified(System.currentTimeMillis() - AnkiKnown.READ_EVERY_MS - 60_000)
        known.read()
        assertEquals("a day later: reads", 3, reads)
        settings.setAnkiDecks(io.github.pedrubik2000.kumapie.data.Lang.JAPANESE, listOf("Other deck"))
        known.read()
        assertEquals("another deck chosen: reads at once", 4, reads)
        known.read()
        assertEquals("then cached again", 4, reads)
    }
}
