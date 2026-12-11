package io.github.pedrubik2000.kumapie.mobile

import io.github.pedrubik2000.kumapie.lang.SeriesCharacterIds
import io.github.pedrubik2000.kumapie.lang.YomitanDictionaries
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import java.nio.file.Files

@RunWith(RobolectricTestRunner::class)
@org.robolectric.annotation.Config(sdk = [35])
class DictRowsTest {
    private fun d(folder: String, title: String = folder, on: Boolean = true) =
        YomitanDictionaries.Dict(folder, title, "ja", "r1", 5, 3, 0, 0, on)

    @Test fun rowsSkipHiddenAndCarryRankSwitchAndFiles() {
        val list = listOf(d("jmdict"), d("chars", SeriesCharacterIds.TITLE + " 1"), d("jpdb", on = false))
        val rows = DictRows.rows(list) { listOf("index.json", "blobs.bin") }
        assertEquals(2, rows.size)
        assertEquals(listOf("jpdb", "jpdb", "ja", "meanings,frequency", "r1", 1, 0, "[\"index.json\",\"blobs.bin\"]"), rows[1].toList())
        assertEquals(DictRows.COLUMNS.size, rows[0].size)
    }

    @Test fun onlyAFileOfAKnownFolderOpens() {
        val base = Files.createTempDirectory("dicts").toFile()
        base.resolve("jmdict").apply { mkdirs(); resolve("index.json").writeText("{}"); resolve("sub").mkdirs() }
        base.resolve("secret.txt").writeText("x")
        val list = listOf(d("jmdict"))
        assertEquals(base.resolve("jmdict/index.json"), DictRows.file(base, list, listOf("dicts", "jmdict", "index.json")))
        listOf(listOf("dicts", "jmdict", "../secret.txt"), listOf("dicts", "..", "secret.txt"), listOf("dicts", "jmdict", "sub"),
            listOf("dicts", "other", "index.json"), listOf("dicts", "jmdict"), listOf("x", "jmdict", "index.json"),
            listOf("dicts", "jmdict", "missing.bin")).forEach { assertNull(it.toString(), DictRows.file(base, list, it)) }
        assertEquals(32, DictRows.digest(DictRows.ALLOWED.getValue("app.kumahon")).size)
    }
}
