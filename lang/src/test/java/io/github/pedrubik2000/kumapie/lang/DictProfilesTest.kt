package io.github.pedrubik2000.kumapie.lang

import org.json.JSONArray
import org.junit.Assert.assertEquals
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test

class DictProfilesTest {
    private fun d(t: String, on: Boolean = true) = YomitanDictionaries.Dict("f$t", t, "ja", "", 1, 0, 0, 0, on)
    private fun titles(l: List<YomitanDictionaries.Dict>) = l.map { it.title + if (it.enabled) "" else "-" }
    private fun ids(text: String?) = DictProfiles.live(text).map { it.id to it.name }

    @Test fun aFreshDeviceSeedsMainFromTheSharedOrder() {
        val shared = DictOrder.of(listOf(d("JPDB"), d("Kumahon only"), d("JMdict", on = false)))
        val text = DictProfiles.outgoing(null, shared, DictOrder.apply(listOf(d("JMdict"), d("JPDB")), shared), DictProfiles.MAIN)
        assertEquals(shared, DictProfiles.order(text, "main"))
        assertEquals(listOf("main" to "Main"), ids(text))
        val first = JSONArray(text).getJSONObject(0)
        assertEquals(setOf("id", "name", "order"), first.keys().asSequence().toSet())
        assertEquals(listOf("JPDB", "JMdict-"), titles(DictOrder.apply(listOf(d("JMdict"), d("JPDB")), DictProfiles.order(text, "main"))))
    }

    @Test fun nothingDifferentSendsTheSameText() {
        val list = listOf(d("JMdict"), d("JPDB"))
        val text = DictProfiles.create(DictProfiles.outgoing(null, null, list, "main"), "abc123abc123", "Reading", DictOrder.of(list.reversed()))
        val here = DictOrder.apply(list, DictProfiles.order(text, "abc123abc123"))
        assertSame(text, DictProfiles.outgoing(text, null, here, "abc123abc123"))
        assertSame(text, DictProfiles.outgoing(text, null, list, "main"))
    }

    @Test fun eachProfileKeepsItsOwnOrderAndGetsNewDictionaries() {
        val list = listOf(d("JMdict"), d("JPDB"))
        var text = DictProfiles.outgoing(null, null, list, "main")
        text = DictProfiles.create(text, "aaaaaaaaaaaa", "Reading", DictOrder.of(listOf(d("JPDB"), d("JMdict", on = false))))
        val reading = DictOrder.apply(list + d("Kanjium"), DictProfiles.order(text, "aaaaaaaaaaaa"))
        assertEquals(listOf("JPDB", "JMdict-", "Kanjium"), titles(reading))
        text = DictProfiles.outgoing(text, null, reading, "aaaaaaaaaaaa")
        assertEquals(listOf("JMdict", "JPDB", "Kanjium"), titles(DictOrder.apply(list + d("Kanjium"), DictProfiles.order(text, "main"))))
        assertEquals(listOf("JPDB", "JMdict-", "Kanjium"), titles(DictOrder.apply(list + d("Kanjium"), DictProfiles.order(text, "aaaaaaaaaaaa"))))
    }

    @Test fun twoDevicesKeepBothProfilesRenamesAndTombstones() {
        val base = DictProfiles.outgoing(null, null, listOf(d("JMdict")), "main")
        val tablet = DictProfiles.create(DictProfiles.create(base, "aaaaaaaaaaaa", "Novels", "[]"), "cccccccccccc", "Old", "[]")
        val phone = DictProfiles.create(base, "bbbbbbbbbbbb", "Anime", "[]")
        val phoneTook = DictProfiles.merge(phone, tablet)
        assertEquals(listOf("main", "aaaaaaaaaaaa", "cccccccccccc", "bbbbbbbbbbbb"), ids(phoneTook).map { it.first })
        val renamed = DictProfiles.delete(DictProfiles.rename(phoneTook, "aaaaaaaaaaaa", "Manga"), "cccccccccccc")!!
        val tabletTook = DictProfiles.merge(tablet, renamed)
        assertEquals(listOf("main" to "Main", "aaaaaaaaaaaa" to "Manga", "bbbbbbbbbbbb" to "Anime"), ids(tabletTook))
        assertSame(renamed, tabletTook)
        val stale = DictProfiles.merge(renamed, tablet)
        assertTrue(ids(stale).none { it.first == "cccccccccccc" })
        assertEquals("main", DictProfiles.active(tabletTook, "cccccccccccc"))
        assertEquals("bbbbbbbbbbbb", DictProfiles.active(tabletTook, "bbbbbbbbbbbb"))
        assertEquals("main", DictProfiles.active(tabletTook, null))
        assertSame(base, DictProfiles.delete(base, "main"))
    }

    @Test fun anOldDeviceDictOrderBecomesMain() {
        val text = DictProfiles.create(DictProfiles.outgoing(null, null, listOf(d("JMdict"), d("JPDB")), "main"), "aaaaaaaaaaaa", "X", "[]")
        val kumahon = DictOrder.of(listOf(d("JPDB"), d("JMdict", on = false)))
        val took = DictProfiles.takeMain(text, kumahon)!!
        assertEquals(listOf("JPDB", "JMdict-"), titles(DictOrder.apply(listOf(d("JMdict"), d("JPDB")), DictProfiles.order(took, "main"))))
        assertEquals(listOf("main", "aaaaaaaaaaaa"), ids(took).map { it.first })
        assertSame(took, DictProfiles.takeMain(took, kumahon))
        assertEquals(listOf("main"), ids(DictProfiles.takeMain(null, kumahon)).map { it.first })
    }

    @Test fun aBrokenIncomingValueKeepsMine() {
        val mine = DictProfiles.create(DictProfiles.outgoing(null, null, listOf(d("JMdict")), "main"), "aaaaaaaaaaaa", "Novels", "[]")
        listOf("garbage", "{}", """[{"name":"x"}]""", """[{"id":"main","name":"Main"},7]""").forEach { assertSame(it, mine, DictProfiles.merge(mine, it)) }
        assertEquals("[]", DictProfiles.merge(null, "garbage"))
    }

    @Test fun anIdIsTwelveHex() = assertTrue(DictProfiles.newId().matches(Regex("[0-9a-f]{12}")))
}
