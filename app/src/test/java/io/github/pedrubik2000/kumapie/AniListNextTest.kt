package io.github.pedrubik2000.kumapie

import io.github.pedrubik2000.kumapie.data.AniListNext
import io.github.pedrubik2000.kumapie.data.objects
import org.json.JSONArray
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class AniListNextTest {
    private fun text(name: String) = javaClass.classLoader!!.getResourceAsStream(name)!!.readBytes().toString(Charsets.UTF_8)

    private val nodes = JSONArray(text("bakemonogatari-anilist.json")).objects().associateBy { it.getInt("id") }

    private val skipped = Regex("""(\d+)ep\s*×\s*(\d+)\s*(sec|min)""")

    private val reached = AniListNext.walk(5081) { ids -> ids.mapNotNull(nodes::get) }.values.map { it.getInt("idMal") }

    private fun chiaki(): List<Int> = text("bakemonogatari-chiaki.tsv").lines().filter { it.isNotBlank() }.map { it.split('\t') }
        .dropWhile { it[1] != "5081" }.drop(1).filter { row ->
            val format = row[3].split(" | ")[1].trim()
            val short = skipped.find(row[3])?.let { it.groupValues[1].toInt() <= 1 && (it.groupValues[3] == "sec" || it.groupValues[2].toInt() <= 5) } == true
            format !in setOf("Music", "PV") && !short && !row[2].contains("Recap") && row[1].toInt() in reached
        }.map { it[1].toInt() }

    @Test fun releaseOrderMatchesChiaki() {
        val mine = AniListNext.order(AniListNext.walk(5081) { ids -> ids.mapNotNull(nodes::get) }, 5081).map { it.getInt("idMal") }
        assertTrue(mine.isNotEmpty())
        assertEquals(chiaki(), mine)
    }

    @Test fun walksOnlyStoryRelations() {
        val ids = AniListNext.walkIds(nodes.getValue(5081))
        assertEquals(listOf(15689, 11597, 21520, 143663), ids)
    }

    @Test fun nothingAfterTheLast() = assertTrue(AniListNext.order(nodes, 195448).isEmpty())

    private fun node(id: Int, year: Int, month: Int? = null, day: Int? = null) = org.json.JSONObject().put("id", id).put("format", "TV").put("episodes", 12)
        .put("startDate", org.json.JSONObject().put("year", year).put("month", month ?: org.json.JSONObject.NULL).put("day", day ?: org.json.JSONObject.NULL))

    @Test fun announcedSequelKnownOnlyByYearStays() {
        val all = mapOf(1 to node(1, 2026, 3, 5), 2 to node(2, 2026))
        assertEquals(listOf(2), AniListNext.order(all, 1).map { it.getInt("id") })
    }
}
