package io.github.pedrubik2000.kumapie.lang

import io.github.pedrubik2000.kumapie.player.Song
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class SongFinderTest {
    private fun bytes(v: Long, n: Int) = ByteArray(n) { (v shr (8 * (n - 1 - it))).toByte() }
    private fun id(v: Long) = bytes(v, (1..4).first { v < (1L shl (8 * it)) })
    private fun el(id: Long, content: ByteArray) = id(id) + byteArrayOf(1) + bytes(content.size.toLong(), 7) + content
    private fun num(id: Long, v: Long) = el(id, bytes(v, 8))
    private fun atom(startS: Long, endS: Long?, name: String) = el(0xB6, num(0x91, startS * 1_000_000_000) +
        (if (endS != null) num(0x92, endS * 1_000_000_000) else ByteArray(0)) + el(0x80, el(0x85, name.toByteArray())))

    private val answer = """{"found":true,"results":[
        {"interval":{"startTime":10.5,"endTime":100.0},"skipType":"op","episodeLength":1420.0},
        {"interval":{"startTime":1300.0,"endTime":1400.0},"skipType":"mixed-ed","episodeLength":1422.5},
        {"interval":{"startTime":5.0,"endTime":50.0},"skipType":"recap","episodeLength":1420.0},
        {"interval":{"startTime":1.0,"endTime":9.0},"skipType":"op","episodeLength":1300.0}]}"""

    @Test fun aniSkipKeepsOnlyMatchingLength() =
        assertEquals(listOf(Song(10.5, 100.0, false), Song(1300.0, 1400.0, true)), SongFinder.parse(answer, 1421.0))

    @Test fun aniSkipSlackIsThreeSeconds() {
        assertEquals(1, SongFinder.parse(answer, 1423.4).size)
        assertEquals(0, SongFinder.parse(answer, 1426.0).size)
    }

    @Test fun notFoundIsEmpty() = assertEquals(emptyList<Song>(), SongFinder.parse("""{"found":false,"results":[]}""", 1400.0))

    @Test fun names() {
        assertEquals(false, SongFinder.isEnding("OP"))
        assertEquals(false, SongFinder.isEnding("Opening Theme"))
        assertEquals(false, SongFinder.isEnding("OP1"))
        assertEquals(false, SongFinder.isEnding("Intro"))
        assertEquals(true, SongFinder.isEnding("ED"))
        assertEquals(true, SongFinder.isEnding("Ending"))
        assertEquals(true, SongFinder.isEnding("Credits"))
        assertEquals(true, SongFinder.isEnding("Ending Theme"))
        assertEquals(false, SongFinder.isEnding("Anime Opening"))
        assertNull(SongFinder.isEnding("Part A"))
        assertNull(SongFinder.isEnding("Operation"))
        assertNull(SongFinder.isEnding("Edge"))
    }

    @Test fun chaptersFromEbml() {
        val body = el(0x45B9, atom(0, 90, "Prologue") + atom(90, null, "OP") + atom(180, null, "Part A") + atom(1300, 1380, "Ending") + atom(1380, null, "Preview"))
        val chapters = MkvIndex.chapters(body)
        assertEquals(5, chapters.size)
        assertEquals(listOf(Song(90.0, 180.0, false), Song(1300.0, 1380.0, true)), SongFinder.fromChapters(chapters, 1420.0))
    }

    @Test fun lastChapterEndsAtDuration() =
        assertEquals(listOf(Song(1300.0, 1420.0, true)), SongFinder.fromChapters(MkvIndex.chapters(el(0x45B9, atom(0, null, "Part A") + atom(1300, null, "ED"))), 1420.0))
}
