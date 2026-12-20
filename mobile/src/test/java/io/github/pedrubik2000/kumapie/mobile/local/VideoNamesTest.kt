package io.github.pedrubik2000.kumapie.mobile.local

import io.github.pedrubik2000.kumapie.data.Addons
import io.github.pedrubik2000.kumapie.data.Found
import io.github.pedrubik2000.kumapie.mobile.local.VideoNames.Video
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class VideoNamesTest {
    private val match = Found("kitsu:42", "series", "Show", "", "")
    private val episodes = VideoNames.group(listOf(
        Video("content://two", "[A] Show - 02 (1080p).MKV", "Videos"),
        Video("content://one", "E01.mp4", "Show"),
        Video("content://subs", "E01.ja.srt", "Show"),
        Video("content://three", "Show.S02E01.1080p.webm", "Videos"),
    ))

    @Test fun groupsBySeasonAndSortsEpisodes() {
        assertEquals(listOf("Show", "Show Season 2"), episodes.map { it.query })
        assertEquals(listOf(1, 2), episodes.first().eps.map { it.number })
        assertEquals(Triple("ダンダダン", null, 5), VideoNames.parse("ダンダダン 第05話.mp4"))
        assertEquals(Triple("Show", null, 7), VideoNames.parse("Show/07.avi"))
    }

    @Test fun selectsTheRightDocumentForAMatchedEpisode() {
        val group = episodes.first()
        assertEquals("content://two", group.resolve("kitsu:42:2", match)?.get("url"))
        assertNull(group.resolve("kitsu:42:3", match))
        assertNull(group.resolve("kitsu:43:2", match))
        assertNull(group.resolve("kitsu:42:2", null))
    }

    @Test fun playsWithoutAMatchAndFindsTheNextFile() {
        val group = episodes.first()
        val first = group.play(group.eps.first(), null)
        assertEquals("content://one", first["url"])
        assertEquals("E01.mp4", first["file"])
        val next = requireNotNull(Addons.nextId("series", first.getValue("id")))
        assertEquals("content://two", group.resolve(next, null)?.get("url"))
    }
}
