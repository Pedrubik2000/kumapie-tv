package io.github.pedrubik2000.kumapie.lang

import io.github.pedrubik2000.kumapie.data.BestForYou
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Test

class BestForYouTest {
    private val saved = JSONObject(javaClass.classLoader!!.getResource("anilist_pedrubik.json")!!.readText())

    @Test fun sameTop20AsThePage() = assertEquals(
        listOf(237, 323, 13601, 5630, 5681, 185660, 106240, 2164, 21637, 11977, 110350, 1033, 213338, 4087, 98658, 128545, 6547, 99900, 19115, 98505),
        BestForYou.planning(BestForYou.items(saved)).take(20),
    )

    @Test fun customListsDontRepeatATitle() {
        val items = BestForYou.items(saved)
        assertEquals(items.size, items.map { it.id }.distinct().size)
        assertEquals(69, BestForYou.planning(items).size)
    }
}
