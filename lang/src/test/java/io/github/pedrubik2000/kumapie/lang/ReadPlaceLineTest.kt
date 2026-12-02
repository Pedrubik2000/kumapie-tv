package io.github.pedrubik2000.kumapie.lang

import kumahub.srs.SyncProtocol
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class ReadPlaceLineTest {
    private val now = 1_700_007_200_000L // ms

    @Test fun showsTheNewestMangaPlaceAndNothingWithoutOne() {
        val p = JSONObject()
            .put("kumahon Tab", JSONObject().put("read", JSONObject().put("al:1", SyncProtocol.readPlace(3.0, 42, 180, 1_700_000_000_000L))))
            .put("Pixel-a1", JSONObject().put("pos", JSONObject()))
        assertEquals("Read in kumahon · vol 3, p 43 / 180 · Tab · 2 h ago", ReadPlaceLine.of(p, listOf("al:2", "al:1"), now))
        assertNull(ReadPlaceLine.of(p, listOf("al:2", "t:x"), now))
        assertEquals(1, p.length() - 1) // untouched
    }

    @Test fun pageIsZeroBasedSoTheLineShowsTheNextNumber() {
        val p = JSONObject().put("kumahon SM-T970", JSONObject().put("read", JSONObject().put("al:59211", SyncProtocol.readPlace(18.0, 5, null, 1_700_000_000_000L))))
        assertEquals("Read in kumahon · vol 18, p 6 · Tab S7+ · 2 h ago", ReadPlaceLine.of(p, listOf("al:59211"), now))
    }

    @Test fun theDevicesLabelWinsOverItsName() {
        val p = JSONObject().put("kumahon SM-T970", JSONObject().put("read", JSONObject().put("al:1", SyncProtocol.readPlace(2.0, 0, null, 1_700_000_000_000L))))
        val labels = JSONObject().put("kumahon SM-T970", "Galaxy Tab S7+")
        assertEquals("Read in kumahon · vol 2, p 1 · Galaxy Tab S7+ · 2 h ago", ReadPlaceLine.of(p, listOf("al:1"), now, labels))
    }

    @Test fun aSecondsStampFromAnotherDeviceCountsInMs() {
        val p = JSONObject().put("hoshi Tab", JSONObject().put("books", JSONObject().put("t:x", SyncProtocol.bookPlace(500, 1000, 1_700_000_000L))))
        assertEquals("Read in hoshi · 50% · Tab · 2 h ago", ReadPlaceLine.of(p, listOf("t:x"), now))
    }
}
