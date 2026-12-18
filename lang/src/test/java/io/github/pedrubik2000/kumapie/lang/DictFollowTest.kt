package io.github.pedrubik2000.kumapie.lang

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class DictFollowTest {
    private fun dict(title: String, folder: String = title, owner: String = "", key: String = "") =
        YomitanDictionaries.Dict(folder, title, "ja", "1", 1, 0, 0, 0, owner = owner, key = key)

    private fun theirs(d: YomitanDictionaries.Dict, origin: String? = null) =
        ShareClient.Dict(d.folder, d.title, 5_000_000, DictJson.toJson(d).apply { origin?.let { put(DictFollow.ORIGIN, it) } })

    private class Side(start: List<YomitanDictionaries.Dict>) {
        val list = start.toMutableList()
        val prefs = SetupBundleTest.Prefs()
        val store = DictFollow.Store({ list.toList() }, { f -> list.removeAll { it.folder == f } })
        val said = mutableListOf<String>()
        fun pass(me: String, source: String, offered: List<ShareClient.Dict>, follow: Boolean = true, fail: String? = null) =
            DictFollow.pass(store, prefs, me, source, { ShareClient.Listing(emptyList(), offered, follow = follow) },
                { d, _ -> if (d.title == fail) throw java.io.IOException("gone"); list += DictJson.fromJson(d.extra!!) }, { said += it })
    }

    @Test fun aNewDictionaryOnTheOtherSideIsTaken() {
        val phone = Side(listOf(dict("JMdict")))
        assertEquals(1, phone.pass("phone", "pc", listOf(theirs(dict("JMdict")), theirs(dict("Daijirin")))))
        assertEquals(listOf("JMdict", "Daijirin"), phone.list.map { it.title })
        assertEquals(0, phone.pass("phone", "pc", listOf(theirs(dict("JMdict")), theirs(dict("Daijirin")))))
    }

    @Test fun aSideThatDoesNotFollowIsLeftAlone() {
        val phone = Side(emptyList())
        assertEquals(0, phone.pass("phone", "old pc", listOf(theirs(dict("Daijirin"))), follow = false))
        assertTrue(phone.list.isEmpty())
    }

    @Test fun nothingIsDeletedByAMarkOlderThanTheFirstRun() {
        val tablet = Side(listOf(dict("JMdict"), dict("Daijirin")))
        tablet.prefs.edit().putString(DictFollow.REMOVED + DictFollow.id("Daijirin"), "1000").apply()
        DictFollow.tidy(tablet.store, tablet.prefs, now = 5_000)
        assertEquals(2, tablet.list.size)
    }

    @Test fun removedEverywhereReachesTheOtherDeviceAndIsNotTakenBack() {
        val tablet = Side(listOf(dict("JMdict"), dict("Daijirin")))
        val phone = Side(listOf(dict("JMdict"), dict("Daijirin")))
        DictFollow.tidy(tablet.store, tablet.prefs, now = 1_000)
        DictFollow.tidy(phone.store, phone.prefs, now = 1_000)
        DictFollow.removeEverywhere(tablet.store, tablet.prefs, "Daijirin", now = 2_000)
        assertEquals(listOf("JMdict"), tablet.list.map { it.title })
        phone.prefs.edit().putString(DictFollow.REMOVED + DictFollow.id("Daijirin"), tablet.prefs.getString(DictFollow.REMOVED + DictFollow.id("Daijirin"), null)).apply()
        DictFollow.tidy(phone.store, phone.prefs, now = 3_000)
        assertEquals(listOf("JMdict"), phone.list.map { it.title })
        assertEquals(0, tablet.pass("tablet", "pc", listOf(theirs(dict("Daijirin")))))
        assertEquals(listOf("JMdict"), tablet.list.map { it.title })
    }

    @Test fun importingARemovedDictionaryAgainBringsItBackEverywhere() {
        val tablet = Side(listOf(dict("JMdict"), dict("Daijirin")))
        DictFollow.tidy(tablet.store, tablet.prefs, now = 1_000)
        DictFollow.removeEverywhere(tablet.store, tablet.prefs, "Daijirin", now = 2_000)
        DictFollow.added(tablet.prefs, "Daijirin", now = 3_000)
        assertEquals("-3000", tablet.prefs.getString(DictFollow.REMOVED + DictFollow.id("Daijirin"), null))
        assertFalse(DictFollow.id("Daijirin") in DictFollow.removed(tablet.prefs))
        assertEquals(1, tablet.pass("tablet", "pc", listOf(theirs(dict("Daijirin")))))
    }

    @Test fun aDeleteMadeOutsideTheRemoveButtonStaysOnThisDeviceOnly() {
        val pc = Side(listOf(dict("JMdict"), dict("Daijirin")))
        DictFollow.tidy(pc.store, pc.prefs, now = 1_000)
        pc.list.removeAll { it.title == "Daijirin" }
        assertEquals(0, pc.pass("pc", "tablet", listOf(theirs(dict("Daijirin")))))
        assertTrue(DictFollow.removed(pc.prefs).isEmpty())
        DictFollow.added(pc.prefs, "Daijirin")
        assertEquals(1, pc.pass("pc", "tablet", listOf(theirs(dict("Daijirin")))))
    }

    @Test fun anEmptyStoreIsNotReadAsEverythingDeletedHere() {
        val pc = Side(listOf(dict("JMdict")))
        DictFollow.tidy(pc.store, pc.prefs, now = 1_000)
        pc.list.clear()
        assertTrue(DictFollow.tidy(pc.store, pc.prefs, now = 2_000).isEmpty())
    }

    @Test fun kumapiesOwnSeriesDictionariesAreNeverCopied() {
        val phone = Side(emptyList())
        assertEquals(0, phone.pass("phone", "pc", listOf(theirs(dict(SeriesCharacterIds.TITLE + ":21")))))
    }

    @Test fun anOwnedDictionaryIsCopiedOnceByOwnerAndKey() {
        val built = dict("chars A (tablet)", "t-a", "app.kumahon", "chars:a")
        val phone = Side(listOf(dict("chars A (phone)", "p-a", "app.kumahon", "chars:a")))
        assertEquals(0, phone.pass("phone", "pc", listOf(theirs(built, "tablet"))))
        val other = Side(emptyList())
        assertEquals(1, other.pass("phone", "pc", listOf(theirs(built, "tablet"))))
        assertEquals("app.kumahon" to "chars:a", other.list.single().let { it.owner to it.key })
        assertTrue(other.list.single().hidden)
        assertEquals("tablet", DictFollow.origin(other.prefs, "phone", "t-a"))
    }

    @Test fun aDeviceNeverTakesBackItsOwnBuildFromAThirdDevice() {
        val tablet = Side(emptyList())
        assertEquals(0, tablet.pass("tablet", "pc", listOf(theirs(dict("chars A", "t-a", "app.kumahon", "chars:a"), "tablet"))))
    }

    @Test fun aCopyGoesWhenItsSourceNoLongerListsIt() {
        val built = dict("chars A", "t-a", "app.kumahon", "chars:a")
        val kept = dict("chars B", "t-b", "app.kumahon", "chars:b")
        val pc = Side(emptyList())
        assertEquals(2, pc.pass("pc", "tablet", listOf(theirs(built), theirs(kept))))
        assertEquals("tablet", DictFollow.origin(pc.prefs, "pc", "t-a"))
        assertEquals(0, pc.pass("pc", "phone", listOf(theirs(dict("chars C", "p-c", "app.kumahon", "chars:b")))))
        assertEquals(2, pc.list.size)
        assertEquals(0, pc.pass("pc", "tablet", listOf(theirs(kept))))
        assertEquals(listOf("chars B"), pc.list.map { it.title })
        assertEquals(0, pc.pass("pc", "tablet", emptyList()))
        assertEquals(listOf("chars B"), pc.list.map { it.title })
    }

    @Test fun aBrokenTransferStopsThePassAndTheNextOneContinues() {
        val phone = Side(emptyList())
        val offered = listOf(theirs(dict("JMdict")), theirs(dict("Daijirin")))
        assertTrue(runCatching { phone.pass("phone", "pc", offered, fail = "Daijirin") }.isFailure)
        assertEquals(listOf("JMdict"), phone.list.map { it.title })
        assertEquals(1, phone.pass("phone", "pc", offered))
    }

    @Test fun aRemovalMarkIsASyncedSetting() {
        assertEquals("kumapie.dict_removed_abc", SettingsSync.name(DictFollow.REMOVED + "abc"))
        assertEquals(DictFollow.REMOVED + "abc", SettingsSync.key("kumapie.dict_removed_abc"))
    }
}
