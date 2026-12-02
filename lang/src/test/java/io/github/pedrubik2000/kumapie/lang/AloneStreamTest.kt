package io.github.pedrubik2000.kumapie.lang

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

/** The no-PC stream's bookkeeping, shared by the TV and the phone/tablet ([AloneStream]). */
class AloneStreamTest {
    @Test fun theLateFitMovesTheBuiltLinesByTheDifference() {
        assertNull("not built yet", AloneStream.lateShift(null, 2.4, 2.4))
        assertNull("no fit yet", AloneStream.lateShift(0.0, 0.0, null))
        assertEquals(2.4, AloneStream.lateShift(0.0, 2.4, 2.4)!!, 1e-9)
        // A hand shift saved earlier wins over the fit: the offset didn't change, nothing moves.
        assertEquals(0.0, AloneStream.lateShift(-1.5, -1.5, 2.4)!!, 1e-9)
    }

    @Test fun nearTheEndStartsOverNextTime() {
        assertEquals(0.0, AloneStream.place(1350.0, 1420.0), 0.0)
        assertEquals(600.0, AloneStream.place(600.0, 1420.0), 0.0)
    }

    @Test fun backBeforeTheVideoStartsSavesNoPlace() {
        // A saved 0 means "finished, go on with the next": Back on the waiting screen (0 s played) must not write one.
        org.junit.Assert.assertFalse(AloneStream.worthSaving(0, 1_420_000))
        org.junit.Assert.assertTrue(AloneStream.worthSaving(1_500, 1_420_000))
    }

    @Test fun aNewEpisodeStartsWithItsNeighboursOffset() {
        val f = { n: Int -> "[HorribleSubs] Baby Steps - %02d [1080p].mkv".format(n) }
        val all = mapOf<String, Any?>(
            AloneStream.offKey("kitsu:8093:5", f(5)) to -1.1f, AloneStream.offKey("kitsu:8093:7", f(7)) to -1.0f,
            AloneStream.offKey("kitsu:8093:7", f(7)) + "|nudge" to 0.4f, AloneStream.offKey("kitsu:8093:8", f(8)) to 0f,
            AloneStream.offKey("kitsu:8093:9", "[Other] Baby Steps 09.mkv") to 12f, AloneStream.offKey("kitsu:1:7", f(7)) to 3f,
            AloneStream.offKey("kitsu:8093:2", f(2)) to -0.3f)
        assertEquals(-1.0, AloneStream.startOffset(all, "alone:kitsu:8093:8", f(8)), 1e-6)
        assertEquals(-1.1, AloneStream.startOffset(all, "kitsu:8093:5", f(5)), 1e-6)
        assertEquals(-0.3, AloneStream.startOffset(all, "kitsu:8093:1", f(1)), 1e-6)
        assertEquals(0.0, AloneStream.startOffset(all, "kitsu:8093:8", "[Another] Baby Steps - 08.mkv"), 0.0)
        assertEquals(0.0, AloneStream.startOffset(all, "kitsu:2:8", f(8)), 0.0)
        assertEquals(0.0, AloneStream.startOffset(all, "tt0245429", "film.mkv"), 0.0)
        assertEquals(-1.1, AloneStream.startOffset(all, "kitsu:8093:6", f(6)), 1e-6)
        val fitted = all + (AloneStream.offKey("kitsu:8093:8", f(8)) + "|fit" to true) + (AloneStream.offKey("kitsu:80931:7", f(7)) to 9f)
        assertEquals(0.0, AloneStream.startOffset(fitted, "kitsu:8093:8", f(8)), 0.0)
        assertEquals(0.0, AloneStream.startOffset(fitted, "kitsu:8093:9", f(9)), 0.0)
        assertEquals(0.0, AloneStream.startOffset(mapOf(AloneStream.offKey("kitsu:8092", "Movie 1.mkv") to 4f), "kitsu:8093", "Movie 2.mkv"), 0.0)
        val crc = mapOf<String, Any?>(AloneStream.offKey("tt1:1:4", "[SubsPlease] X - 04 (1080p) [3F2A9C1B].mkv") to 0.7f)
        assertEquals(0.7, AloneStream.startOffset(crc, "tt1:1:5", "[SubsPlease] X - 05 (1080p) [0B77AD2E].mkv"), 1e-6)
    }

    @Test fun keysAndNumbersFromTheId() {
        assertEquals("alone_off_kitsu:46474:3", AloneStream.offKey("alone:kitsu:46474:3"))
        assertEquals("alone_off_kitsu:46474:3", AloneStream.offKey("kitsu:46474:3"))
        assertEquals(3, AloneStream.episodeNumber("kitsu:46474:3"))
        assertNull(AloneStream.episodeNumber("tt0245429"))
    }
}

class PoisonedPrefsTest {
    private val log = mutableListOf<String>()

    private fun prefs(map: Map<String, Any?>) = java.lang.reflect.Proxy.newProxyInstance(javaClass.classLoader, arrayOf(android.content.SharedPreferences::class.java)) { _, m, _ ->
        when (m.name) {
            "getAll" -> map
            "edit" -> java.lang.reflect.Proxy.newProxyInstance(javaClass.classLoader, arrayOf(android.content.SharedPreferences.Editor::class.java)) { e, em, a ->
                log += em.name + ":" + a?.firstOrNull()
                if (em.name == "apply") null else e
            }
            else -> error(m.name)
        }
    } as android.content.SharedPreferences

    @Test fun importKeepsTypesAndOldPeersStillWork() {
        val theirs = org.json.JSONObject().put("alone_off_clean", true).put("alone_off_x|hand", false).put("alone_pos_a:1", 1.5)
            .put("alone_big", 123456789012L).put("alone_seen", org.json.JSONArray(listOf("a")))
        val out = DeviceFile.streams(emptyMap(), theirs)
        assertEquals(null, out["alone_off_clean"])
        assertEquals(false, out["alone_off_x|hand"])
        assertEquals(1.5f, out["alone_pos_a:1"])
        assertEquals(setOf("a"), out["alone_seen"])
        assertEquals(123456789012L.toFloat(), out["alone_big"])
    }

    @Test fun readsHealPoisonedStrings() {
        assertEquals(true, AloneStream.flag(prefs(mapOf("k" to true)), "k"))
        assertEquals(true, AloneStream.flag(prefs(mapOf("k" to "true")), "k"))
        assertEquals(false, AloneStream.flag(prefs(mapOf("k" to "false")), "k"))
        assertEquals(false, AloneStream.flag(prefs(mapOf("k" to 1.5f)), "k"))
        assertEquals(false, AloneStream.flag(prefs(emptyMap()), "k"))
        val all = mapOf("alone_off_x" to 40f, "alone_off_x|hand" to "true", "alone_off_y" to 40f)
        assertEquals(listOf("alone_off_y"), AloneStream.staleOffsets(all))
    }

    @Test fun aPoisonedCleanMarkerRunsTheCleanupAgain() {
        AloneStream.cleanOffsets(prefs(mapOf("alone_off_clean" to "true", "alone_off_y" to 40f)))
        assertEquals(listOf("remove:alone_off_y", "putBoolean:alone_off_clean", "apply:null"), log)
        log.clear()
        AloneStream.cleanOffsets(prefs(mapOf("alone_off_clean" to true, "alone_off_y" to 40f)))
        assertEquals(emptyList<String>(), log)
    }
}
