package io.github.pedrubik2000.kumapie.lang

import org.junit.Assert.assertEquals
import org.junit.Test

class DictOrderTest {
    private fun d(t: String, on: Boolean = true, lang: String = "ja") = YomitanDictionaries.Dict("f$t", t, lang, "", 1, 0, 0, 0, on)
    private fun titles(l: List<YomitanDictionaries.Dict>) = l.map { it.title + if (it.enabled) "" else "-" }

    @Test fun theOrderAndSwitchesTravel() {
        val tablet = listOf(d("JMdict"), d("Shinmeikai"), d("JPDB"))
        val pc = listOf(d("JPDB"), d("JMdict", on = false), d("Shinmeikai"))
        assertEquals(listOf("JMdict", "Shinmeikai", "JPDB"), titles(DictOrder.apply(pc, DictOrder.of(tablet))))
        assertEquals(listOf("JPDB", "JMdict-", "Shinmeikai"), titles(DictOrder.apply(tablet, DictOrder.of(pc))))
    }

    @Test fun dictionariesOwnedByAnotherAppStayOutOfTheSyncedOrderAndKeepTheirOwner() {
        val owned = d("Characters").copy(owner = "app.kumahon", key = "al:1")
        assertEquals(DictOrder.of(listOf(d("JMdict"))), DictOrder.of(listOf(d("JMdict"), owned)))
        assertEquals(owned, DictJson.fromJson(DictJson.toJson(owned)))
        assertEquals("", DictJson.fromJson(DictJson.toJson(d("JMdict"))).owner)
    }

    @Test fun anUpdatedDictionaryKeepsItsPlace() {
        val tablet = listOf(d("JMdict [2026-12-09]"), d("Jitendex.org [2026-11-23]", on = false))
        val pc = listOf(d("Jitendex.org [2026-10-03]"), d("JMdict [2026-12-08]"))
        assertEquals(listOf("JMdict [2026-12-08]", "Jitendex.org [2026-10-03]-"), titles(DictOrder.apply(pc, DictOrder.of(tablet))))
        assertEquals("A [x]", DictOrder.base("A [x] [2026-01-01] "))
    }

    @Test fun aTakenOrderIsSentBackUnchangedEvenWithoutTheOthersDictionaries() {
        val recorded = DictOrder.of(listOf(d("JPDB"), d("Kumahon only"), d("JMdict", on = false)))
        val here = DictOrder.apply(listOf(d("JMdict"), d("JPDB")), recorded)
        assertEquals(recorded, DictOrder.outgoing(recorded, here))
    }

    @Test fun aLocalChangeKeepsTheOthersEntries() {
        val recorded = DictOrder.of(listOf(d("JPDB"), d("Kumahon only"), d("JMdict")))
        val sent = DictOrder.outgoing(recorded, listOf(d("JMdict"), d("JPDB", on = false), d("New")))
        assertEquals(DictOrder.of(listOf(d("JMdict"), d("Kumahon only"), d("JPDB", on = false), d("New"))), sent)
    }

    @Test fun twoVersionsOfOneDictionaryOnlyTheFirstTakesTheSwitch() {
        val out = DictOrder.apply(listOf(d("JMdict [1]"), d("JMdict [2]")), DictOrder.of(listOf(d("JMdict [3]", on = false))))
        assertEquals(listOf("JMdict [1]-", "JMdict [2]"), titles(out))
    }

    @Test fun aDictionaryOnlyHereKeepsItsPlace() {
        val tablet = listOf(d("JMdict"), d("Shinmeikai"), d("JPDB"))
        val pc = listOf(d("JMdict"))
        assertEquals(listOf("JMdict", "Shinmeikai", "JPDB"), titles(DictOrder.apply(tablet, DictOrder.of(pc))))
        val other = listOf(d("JPDB"), d("Daijirin"), d("JMdict"))
        assertEquals(listOf("JMdict", "Daijirin", "JPDB"), titles(DictOrder.apply(other, DictOrder.of(tablet))))
    }

    @Test fun seriesCharactersAndBadInputStayPut() {
        val list = listOf(d("JMdict"), d(SeriesCharacterIds.TITLE + " 1"), d("JPDB"))
        assertEquals(list, DictOrder.apply(list, "not json"))
        assertEquals(listOf("JPDB", SeriesCharacterIds.TITLE + " 1", "JMdict"),
            titles(DictOrder.apply(list, """[{"t":"JPDB","l":"ja","on":true},{"t":"JMdict","l":"ja","on":true}]""")))
    }
}
