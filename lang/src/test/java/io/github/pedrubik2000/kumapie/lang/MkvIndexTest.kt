package io.github.pedrubik2000.kumapie.lang

import io.github.pedrubik2000.kumapie.player.LineFit
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Assume.assumeTrue
import org.junit.Test

class MkvIndexTest {
    private fun bytes(v: Long, n: Int) = ByteArray(n) { (v shr (8 * (n - 1 - it))).toByte() }
    private fun id(v: Long) = bytes(v, (1..4).first { v < (1L shl (8 * it)) })
    private fun el(id: Long, content: ByteArray) = id(id) + byteArrayOf(1) + bytes(content.size.toLong(), 7) + content
    private fun num(id: Long, v: Long) = el(id, bytes(v, 8))
    private fun str(id: Long, v: String) = el(id, v.toByteArray())
    private fun track(n: Long, type: Long, codec: String, name: String, lang: String, frameNs: Long = 0) =
        el(0xAE, num(0xD7, n) + num(0x83, type) + str(0x86, codec) + str(0x536E, name) + str(0x22B59C, lang) + if (frameNs > 0) num(0x23E383, frameNs) else ByteArray(0))
    private fun cue(ms: Long, track: Long) = el(0xBB, num(0xB3, ms) + el(0xB7, num(0xF7, track) + num(0xF1, 0)))

    private val lineMs = listOf(4_610L, 9_000L, 12_500L, 20_000L, 26_250L, 31_000L)
    private val signMs = (0 until 30).map { 40_000L + it * 42 }
    private val cues = el(0x1C53BB6B, (listOf(0L, 8_000L, 16_000L).map { cue(it, 1) } + lineMs.map { cue(it, 4) } + lineMs.map { cue(it, 3) } +
        signMs.map { cue(it, 4) } + cue(60_000, 4) + cue(60_000, 4)).reduce(ByteArray::plus))

    private fun file(subs: ByteArray, padding: Int = 0, cues: ByteArray = this.cues): ByteArray {
        val info = el(0x1549A966, num(0x2AD7B1, 1_000_000))
        val tracks = el(0x1654AE6B, track(1, 1, "V_AV1", "", "und", 41_708_333) + track(2, 2, "A_OPUS", "", "jpn", 20_000_000) + subs)
        val cluster = el(0x1F43B675, ByteArray(5_000))
        val void = el(0xEC, ByteArray(padding))
        fun seekHead(tracksAt: Long, cuesAt: Long) = el(0x114D9B74,
            el(0x4DBB, el(0x53AB, id(0x1654AE6B)) + num(0x53AC, tracksAt)) + el(0x4DBB, el(0x53AB, id(0x1C53BB6B)) + num(0x53AC, cuesAt)))
        val n = seekHead(0, 0).size.toLong()
        val tracksAt = n + info.size + void.size
        val segment = seekHead(tracksAt, tracksAt + tracks.size + cluster.size) + info + void + tracks + cluster + cues
        return el(0x1A45DFA3, ByteArray(20)) + el(0x18538067, segment)
    }

    private val english = track(3, 17, "S_TEXT/ASS", "Signs & Songs", "eng") + track(4, 17, "S_TEXT/ASS", "English Subs", "eng")

    @Test fun theDialogueTracksLineStarts() {
        val b = file(english)
        val h = requireNotNull(MkvIndex.head(b))
        val t = requireNotNull(MkvIndex.dialogue(requireNotNull(h.tracks)))
        assertEquals(4L, t.number)
        val at = requireNotNull(h.cues).toInt()
        val all = MkvIndex.times(b.copyOfRange(at + 12, b.size), t.number, h.scale)
        assertEquals(lineMs.size + signMs.size + 1, all.size)
        assertEquals(lineMs + 60_000L, MkvIndex.spoken(all))
        assertEquals(listOf(461L, 900L), MkvIndex.times(b.copyOfRange(at + 12, b.size), t.number, 100_000).take(2))
    }

    @Test fun aJapaneseTrackIsTheOneToFitToAndNoSpokenTrackMeansNothing() {
        assertEquals(5L, MkvIndex.dialogue(MkvIndex.tracks(english + track(5, 17, "S_TEXT/UTF8", "", "ja")))?.number)
        assertNull(MkvIndex.dialogue(MkvIndex.tracks(track(4, 17, "S_TEXT/ASS", "Signs", "eng") + track(5, 17, "S_HDMV/PGS", "", "ja"))))
        assertNull(MkvIndex.dialogue(MkvIndex.tracks(track(3, 17, "S_TEXT/ASS", "Signs & Songs", "eng"))))
        assertEquals(4L, MkvIndex.dialogue(MkvIndex.tracks(track(3, 17, "S_HDMV/PGS", "English", "eng") + track(4, 17, "S_TEXT/ASS", "English", "eng")))?.number)
        assertEquals(4L, MkvIndex.dialogue(MkvIndex.tracks(english + track(5, 17, "S_TEXT/ASS", "Signs", "jpn")))?.number)
    }

    @Test fun theFrameRateIsTheVideoTracksAndOnlyASaneOne() {
        assertEquals(25f, requireNotNull(MkvIndex.frameRate(MkvIndex.tracks(track(2, 2, "A_AAC", "", "jpn", 21_333_333) + track(1, 1, "V_AV1", "", "und", 40_000_000)))), 0.001f)
        assertNull(MkvIndex.frameRate(MkvIndex.tracks(track(1, 1, "V_AV1", "", "und"))))
        assertNull(MkvIndex.frameRate(MkvIndex.tracks(track(1, 1, "V_AV1", "", "und", 1_000_000))))
        assertNull(MkvIndex.frameRate(MkvIndex.tracks(english)))
    }

    @Test fun aFrameRoundedToWholeMsIsTheVideoRateItStandsFor() {
        assertEquals(24000f / 1001, requireNotNull(MkvIndex.frameRate(MkvIndex.tracks(track(1, 1, "V_MPEG4/ISO/AVC", "", "und", 42_000_000)))), 0.001f)
        assertEquals(25f, MkvIndex.standard(25f), 0.001f)
        assertEquals(60000f / 1001, MkvIndex.standard(59.88f), 0.001f)
        assertEquals(15f, MkvIndex.standard(15f), 0.001f)
    }

    @Test fun aFileWithoutLinesToFitStillSaysItsFrameRate() = serve(file(track(3, 17, "S_HDMV/PGS", "Signs", "jpn")), ranges = true) { url, asked ->
        val index = MkvIndex.read(url)
        assertTrue(index.starts.isEmpty())
        assertEquals(23.976f, requireNotNull(index.frameRate), 0.001f)
        assertEquals(1, asked.size)
    }

    @Test fun anImageTrackWithTwiceTheLinesBeatsATextTrack() {
        val pgsMs = (1..20).map { it * 3_000L }
        val few = el(0x1C53BB6B, (lineMs.take(3).map { cue(it, 3) } + pgsMs.map { cue(it, 4) }).reduce(ByteArray::plus))
        val tracks = track(3, 17, "S_TEXT/ASS", "Full Subs (FFF)", "eng") + track(4, 17, "S_HDMV/PGS", "Full Subs", "eng")
        assertEquals(3L, MkvIndex.dialogue(MkvIndex.tracks(tracks))?.number)
        fun starts(c: ByteArray) = MkvIndex.read(java.io.File.createTempFile("episode", ".mkv").apply { writeBytes(file(tracks, cues = c)); deleteOnExit() }.toURI().toString()).starts
        assertEquals(pgsMs, starts(few))
        val even = el(0x1C53BB6B, (lineMs.map { cue(it, 3) } + lineMs.flatMap { listOf(cue(it, 4), cue(it + 2_000, 4)) }).reduce(ByteArray::plus))
        assertEquals(lineMs, starts(even))
        val pgsFirst = track(3, 17, "S_HDMV/PGS", "Full Subs", "eng") + track(4, 17, "S_TEXT/ASS", "English", "eng")
        val tie = el(0x1C53BB6B, (lineMs.flatMap { listOf(cue(it, 3), cue(it + 2_000, 3)) } + pgsMs.take(6).map { cue(it, 4) }).reduce(ByteArray::plus))
        val g = java.io.File.createTempFile("episode", ".mkv").apply { writeBytes(file(pgsFirst, cues = tie)); deleteOnExit() }
        assertEquals(pgsMs.take(6), MkvIndex.read(g.toURI().toString()).starts)
    }

    @Test fun theIndexSaysWhetherItsLinesAreJapanese() {
        fun read(tracks: ByteArray) = MkvIndex.read(java.io.File.createTempFile("episode", ".mkv").apply { writeBytes(file(tracks)); deleteOnExit() }.toURI().toString())
        assertTrue(read(track(4, 17, "S_TEXT/ASS", "", "jpn")).japanese)
        assertTrue(!read(english).japanese)
    }

    @Test fun aSavedFileReadsLikeTheSameFileOverHttp() {
        val b = file(english, padding = 3_000)
        val f = java.io.File.createTempFile("episode", ".mkv").apply { writeBytes(b); deleteOnExit() }
        val local = MkvIndex.read(f.toURI().toString())
        serve(b, ranges = true) { url, _ -> assertEquals(MkvIndex.read(url).starts, local.starts) }
        assertEquals(lineMs + 60_000L, local.starts)
    }

    @Test fun notMatroskaOrCutShort() {
        assertNull(MkvIndex.head(ByteArray(4096) { it.toByte() }))
        assertNull(MkvIndex.head(ByteArray(0)))
        val b = file(english, padding = 3_000)
        val h = requireNotNull(MkvIndex.head(b.copyOf(2_500)))
        assertNull(h.tracks)
        assertTrue(requireNotNull(h.tracksAt) > 2_500)
        assertTrue(MkvIndex.times(ByteArray(7) { 0xBB.toByte() }, 4, 1_000_000).isEmpty())
    }

    private fun serve(b: ByteArray, ranges: Boolean, test: (String, MutableList<String>) -> Unit) =
        serve(b.size.toLong(), ranges, { from, n -> b.copyOfRange(from.toInt(), from.toInt() + n) }, test)

    private fun serve(size: Long, ranges: Boolean, read: (Long, Int) -> ByteArray, test: (String, MutableList<String>) -> Unit) {
        val asked = java.util.Collections.synchronizedList(ArrayList<String>())
        val server = com.sun.net.httpserver.HttpServer.create(java.net.InetSocketAddress("127.0.0.1", 0), 0)
        server.createContext("/v.mkv") { x ->
            val range = x.requestHeaders.getFirst("Range").orEmpty().removePrefix("bytes=")
            asked += range
            val from = if (ranges) range.substringBefore("-").toLong() else 0L
            val to = minOf(size - 1, (if (ranges) range.substringAfter("-").toLongOrNull() else null) ?: (from + 16 * 1024 * 1024))
            val part = read(from, (to - from + 1).toInt())
            x.sendResponseHeaders(if (ranges) 206 else 200, part.size.toLong())
            runCatching { x.responseBody.use { it.write(part) } }
        }
        server.start()
        try { test("http://127.0.0.1:${server.address.port}/v.mkv", asked) } finally { server.stop(0) }
    }

    @Test fun overHttpRanges() = serve(file(english, padding = 300_000), ranges = true) { url, asked ->
        val index = MkvIndex.read(url)
        assertEquals(lineMs + 60_000L, index.starts)
        assertEquals(23.976f, requireNotNull(index.frameRate), 0.001f)
        assertEquals(3, asked.size)
        assertEquals("0-262143", asked[0])
    }

    @Test fun aServerWithoutRangesGivesNothing() = serve(file(english, padding = 300_000), ranges = false) { url, _ ->
        assertTrue(MkvIndex.starts(url).isEmpty())
        assertTrue(MkvIndex.starts("file:///sdcard/v.mkv").isEmpty())
    }

    @Test fun theLineOnScreenTakesItsStretchsOffset() {
        val pieces = listOf(0.0 to 2.0, 180.0 to -0.5, 900.0 to null)
        assertEquals(0.0, LineFit.pieceShift(pieces, 2.0, 60.0), 1e-9)
        assertEquals(-2.5, LineFit.pieceShift(pieces, 2.0, 200.0), 1e-9)
        assertEquals(-2.5, LineFit.pieceShift(pieces, 2.0, 1000.0), 1e-9)
        assertEquals(0.0, LineFit.pieceShift(pieces, null, 200.0), 1e-9)
        assertEquals(0.0, LineFit.pieceShift(emptyList(), 2.0, 200.0), 1e-9)
    }

    @Test fun theFirstOffsetOfAWholeEpisodeIsItsFirstStretchs() {
        val starts = java.util.Random(17).let { r -> (0 until 320).runningFold(5.0) { t, _ -> t + 2.0 + r.nextInt(50) / 10.0 } }
        val refs = starts.map { if (it < 300) it + 2.0 else it - 0.8 }
        assertEquals(-0.8, requireNotNull(LineFit.fit(refs, starts)), 0.05)
        val f = LineFit.first(refs, starts, whole = true)
        assertEquals(2.0, requireNotNull(f.offset), 0.05)
        val p = requireNotNull(f.pieces)
        assertEquals(f.offset, p.first().second)
        val moved = ArrayList<Pair<Double, Double>>()
        assertEquals(2, AloneStream.moves(p, 1) { by, from -> moved += by to from })
        assertEquals(-2.8, moved.single().first, 0.05)
        assertNull(LineFit.first(refs, starts, whole = false).pieces)
        assertEquals(-0.8, requireNotNull(LineFit.first(refs, starts, whole = false).offset), 0.05)
        assertNull(LineFit.first(refs, starts.map { it * 1.37 + 11 }, whole = true).offset)
    }

    @Test fun aRealFile() {
        val path = System.getenv("KUMAPIE_MKV").orEmpty()
        assumeTrue(path.isNotEmpty())
        if (path.startsWith("http")) return println("MkvIndex: ${MkvIndex.starts(path).size} line starts from $path")
        val f = java.io.RandomAccessFile(path, "r")
        serve(f.length(), true, { from, n -> ByteArray(n).also { f.seek(from); f.readFully(it) } }) { url, asked ->
            val starts = MkvIndex.starts(url)
            println("MkvIndex: ${starts.size} line starts, first ${starts.take(6)}, requests $asked")
            assertTrue(starts.size > 50)
        }
    }
}
