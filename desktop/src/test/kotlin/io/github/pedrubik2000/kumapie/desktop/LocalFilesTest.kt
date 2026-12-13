package io.github.pedrubik2000.kumapie.desktop

import java.io.File
import kotlin.test.Test
import kotlin.test.assertEquals

class LocalFilesTest {
    private fun p(name: String) = LocalFiles.parse("C:/videos/$name")

    @Test
    fun parsesCommonNames() {
        assertEquals(Triple("Dandadan", null, 5), p("[SubsPlease] Dandadan - 05 (1080p) [ABCD1234].mkv"))
        assertEquals(Triple("Ore Monogatari!!", 1, 9), p("Ore Monogatari!! S01E09.mkv"))
        assertEquals(Triple("ダンダダン", null, 5), p("ダンダダン 第05話.mp4"))
        assertEquals(Triple("Frieren Beyond Journeys End", 1, 12), p("Frieren.Beyond.Journeys.End.S01E12.1080p.WEB-DL.x264-GRP.mkv"))
        assertEquals(Triple("Mushishi", null, 3), p("Mushishi_EP03.avi"))
        assertEquals(Triple("Kaiji", null, 7), p("[Group] Kaiji - 07v2 [720p].mkv"))
        assertEquals(Triple("videos", null, 4), LocalFiles.parse("C:/anime/videos/E04.mkv"))
    }

    @Test
    fun groupsByShowAndSeason() {
        val files = listOf("[A] Dandadan - 02.mkv", "[A] Dandadan - 01.mkv", "DANDADAN S01E03.mkv", "Dandadan S02E01.mkv", "Mushishi 01.mkv").map { File("C:/v/$it") }
        val groups = LocalFiles.group(files)
        assertEquals(listOf("Dandadan|1" to listOf(1, 2, 3), "Dandadan|2" to listOf(1), "Mushishi|1" to listOf(1)).map { it.second }, groups.map { g -> g.eps.map { it.number } })
        assertEquals(listOf("Dandadan", "Dandadan", "Mushishi"), groups.map { it.show })
        assertEquals("Dandadan Season 2", groups[1].query)
    }

    @Test
    fun sidecarPrefersJapaneseNextToVideo() {
        val dir = kotlin.io.path.createTempDirectory("ローカル テスト").toFile()
        val video = File(dir, "ep01.mkv").apply { writeText("") }
        File(dir, "ep01.en.srt").writeText("1\n00:00:01,000 --> 00:00:02,000\nHello there\n")
        File(dir, "ep01.ja.srt").writeText("1\n00:00:01,000 --> 00:00:02,000\nこんにちは\n")
        assertEquals(listOf("こんにちは"), LocalFiles.subtitles(video.toPath().toUri().toASCIIString())?.map { it.text })
        assertEquals(null, LocalFiles.subtitles("https://example.com/a.mkv"))
        dir.deleteRecursively()
    }
}
