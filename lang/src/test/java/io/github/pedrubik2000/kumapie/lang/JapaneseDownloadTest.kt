package io.github.pedrubik2000.kumapie.lang

import org.json.JSONArray
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File
import java.io.IOException

class JapaneseDownloadTest {
    @get:Rule val tmp = TemporaryFolder()

    private val names = JapaneseModel.SPLITTER_FILES

    private fun sha(text: String) = tmp.newFile().apply { writeText(text) }.let { sha256Of(it) }

    private fun release(version: String, body: String, badSha: Boolean = false): Map<String, String> {
        val files = JSONArray()
        for (n in names) files.put(JSONObject().put("name", n).put("size", body.length).put("sha256", if (badSha) "0".repeat(64) else sha(body)))
        return mapOf(SplitterManifest.NAME to JSONObject().put("version", version).put("files", files).toString()) + names.associateWith { body }
    }

    private class Net(val served: Map<String, String>) {
        val got = ArrayList<String>()
        fun fetch(url: String, part: File, quiet: Boolean) {
            val name = url.substringAfterLast('/')
            got += name
            part.writeText(served.getValue(name))
        }
    }

    private fun run(dir: File, net: Net) {
        val dic = File(dir, "dic").apply { writeText("x") }
        JapaneseDownload.run(dic, File(dir, "local"), { null }, net::fetch) { _, _ -> }
    }

    private fun stamp(dir: File) = File(dir, "jiten-splitter.version")

    @Test fun downloadsThenSkipsTheSameVersionThenTakesANewerOne() {
        val dir = tmp.newFolder()
        val first = Net(release("1", "aaa"))
        run(dir, first)
        assertEquals(setOf(SplitterManifest.NAME) + names, first.got.toSet())
        assertEquals("aaa", File(dir, names[0]).readText())

        stamp(dir).setLastModified(1_000_000L)
        val same = Net(release("1", "aaa"))
        run(dir, same)
        assertEquals(listOf(SplitterManifest.NAME), same.got)

        stamp(dir).setLastModified(1_000_000L)
        val newer = Net(release("2", "bbbb"))
        run(dir, newer)
        assertEquals("bbbb", File(dir, names[1]).readText())
        assertEquals("2", stamp(dir).readText())
    }

    @Test fun freshStampMeansNoRequest() {
        val dir = tmp.newFolder()
        run(dir, Net(release("1", "aaa")))
        val net = Net(emptyMap())
        run(dir, net)
        assertTrue(net.got.isEmpty())
    }

    @Test fun aBadChecksumKeepsNothing() {
        val dir = tmp.newFolder()
        try { run(dir, Net(release("1", "aaa", badSha = true))); error("accepted") } catch (e: IOException) {}
        assertFalse(File(dir, names[0]).exists())
        assertFalse(stamp(dir).exists())
        assertTrue(dir.listFiles().orEmpty().none { it.name.endsWith(".part") })
    }
}
