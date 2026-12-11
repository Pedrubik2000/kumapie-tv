package io.github.pedrubik2000.kumapie

import io.github.pedrubik2000.kumapie.data.Lang
import io.github.pedrubik2000.kumapie.lang.YomitanDictionaries
import io.github.pedrubik2000.kumapie.lang.DictJson
import org.json.JSONArray
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import org.robolectric.shadows.ShadowSystemClock
import java.io.File
import java.time.Duration

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class SharedDictListTest {
    private val yomitan get() = YomitanDictionaries.get(RuntimeEnvironment.getApplication())
    private val folders = listOf("s_one", ".hdw-generation-1/s_two")

    @After fun clean() {
        folders.forEach { f -> yomitan.all.value.firstOrNull { it.folder == f }?.let { yomitan.delete(f) } }
        File(yomitan.base, ".hdw-generation-1").deleteRecursively()
    }

    private fun writeAsHachidori(vararg rows: Pair<String, Boolean>) {
        File(yomitan.base, "dictionaries.json").writeText(JSONArray(rows.map { (f, on) ->
            DictJson.toJson(YomitanDictionaries.Dict(f, f.substringAfterLast('/'), "ja", "1", 1, 0, 0, 0, on))
        }).toString())
        ShadowSystemClock.advanceBy(Duration.ofSeconds(2))
    }

    @Test fun anEditMadeByHachidoriShowsUpInKumapiesList() {
        folders.forEach { File(yomitan.base, it).mkdirs() }
        writeAsHachidori("s_one" to true, ".hdw-generation-1/s_two" to true)
        assertEquals(listOf("s_one", ".hdw-generation-1/s_two"), yomitan.of(Lang.JAPANESE).map { it.folder })
        writeAsHachidori(".hdw-generation-1/s_two" to true, "s_one" to false)
        assertEquals(listOf(".hdw-generation-1/s_two" to true, "s_one" to false), yomitan.of(Lang.JAPANESE).map { it.folder to it.enabled })
    }

    @Test fun kumapiesOwnEditKeepsHachidorisLatestList() {
        folders.forEach { File(yomitan.base, it).mkdirs() }
        writeAsHachidori("s_one" to true)
        yomitan.of(Lang.JAPANESE)
        writeAsHachidori("s_one" to true, ".hdw-generation-1/s_two" to true)
        yomitan.setEnabled("s_one", false)
        assertEquals(listOf("s_one" to false, ".hdw-generation-1/s_two" to true), yomitan.of(Lang.JAPANESE).map { it.folder to it.enabled })
    }
}
