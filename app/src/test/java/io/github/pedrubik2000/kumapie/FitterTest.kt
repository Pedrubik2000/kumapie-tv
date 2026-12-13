package io.github.pedrubik2000.kumapie

import io.github.pedrubik2000.kumapie.data.Settings
import io.github.pedrubik2000.kumapie.lang.FitKeys
import io.github.pedrubik2000.kumapie.lang.Fitter
import io.github.pedrubik2000.kumapie.player.LineFit
import io.github.pedrubik2000.kumapie.player.LiveLines
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class FitterTest {
    private val prefs = Settings(RuntimeEnvironment.getApplication()).prefs
    private val id = "alone:kitsu:10051:1"
    private val file = "ep1.mkv"
    private val own = listOf(4.07, 7.93, 10.56, 11.40, 13.96, 18.07, 20.83, 23.02, 28.44, 30.39, 31.84, 122.30)
    private val jimaku = (own.map { it + 1.1 } + listOf(50.0, 61.2, 75.5, 90.1)).map { Triple(it, it + 1.5, "これはテストです") }

    @Test fun japaneseReferenceLinesGetNoLeadIn() = runBlocking {
        val live = LiveLines(null, jimaku = { jimaku })
        live.withoutPlayer()
        live.japaneseRefs = true
        val job = launch(Dispatchers.Default) { live.run() }
        own.forEach { live.addAhead(listOf((it * 1000).toLong())) }
        withTimeout(10_000) { while (live.fitted == null) delay(50) }
        job.cancel()
        assertEquals(-1.1, requireNotNull(live.fitted), 0.01)
    }

    @Test fun aFitIsSavedAndTheSecondStartIsSettledWithoutFitting() = runBlocking {
        val live = LiveLines(null, jimaku = { jimaku })
        val first = Fitter(prefs, id, file, true, live)
        assertFalse(first.settled)
        live.withoutPlayer()
        val job = launch(Dispatchers.Default) { live.run() }
        own.forEach { live.addAhead(listOf((it * 1000).toLong())) }
        withTimeout(10_000) { while (live.fitted == null) delay(50) }
        job.cancel()
        first.built = live.offset
        first.save()
        assertEquals(-1.1 + LineFit.LEAD_IN, prefs.getFloat(FitKeys.offKey(id, file), 0f).toDouble(), 0.01)
        assertTrue(prefs.getBoolean(FitKeys.offKey(id, file) + "|fit", false))

        val again = LiveLines(null, jimaku = { jimaku })
        val second = Fitter(prefs, id, file, true, again)
        assertTrue(second.settled)
        assertEquals(0L, FitKeys.fitWait(!second.lent, second.borrowed, true))
        assertEquals(-1.1 + LineFit.LEAD_IN, again.offset, 0.01)
        assertNull(again.fitted)
    }
}
