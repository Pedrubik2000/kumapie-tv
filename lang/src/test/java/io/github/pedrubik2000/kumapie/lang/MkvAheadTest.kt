package io.github.pedrubik2000.kumapie.lang

import io.github.pedrubik2000.kumapie.player.LiveLines
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.ByteArrayInputStream

class MkvAheadTest {
    private fun bytes(v: Long, n: Int) = ByteArray(n) { (v shr (8 * (n - 1 - it))).toByte() }
    private fun id(v: Long) = bytes(v, (1..4).first { v < (1L shl (8 * it)) })
    private fun el(id: Long, content: ByteArray) = id(id) + byteArrayOf(1) + bytes(content.size.toLong(), 7) + content
    private fun num(id: Long, v: Long) = el(id, bytes(v, 8))
    private fun block(id: Long, track: Int, rel: Int, size: Int = 4) = el(id, byteArrayOf((0x80 or track).toByte()) + bytes(rel.toLong() and 0xFFFF, 2) + byteArrayOf(0) + ByteArray(size))
    private fun group(track: Int, rel: Int) = el(0xA0, block(0xA1, track, rel, 6) + num(0x9B, 2_000))
    private fun cluster(ts: Long, vararg inside: ByteArray) = el(0x1F43B675, num(0xE7, ts) + inside.fold(ByteArray(0), ByteArray::plus))
    private fun unknownCluster(ts: Long, vararg inside: ByteArray) = id(0x1F43B675) + byteArrayOf(0x01, -1, -1, -1, -1, -1, -1, -1) + num(0xE7, ts) + inside.fold(ByteArray(0), ByteArray::plus)
    private fun cue(t: Long, track: Long) = el(0xBB, num(0xB3, t) + el(0xB7, num(0xF7, track) + num(0xF1, 0)))

    private fun scan(b: ByteArray, scale: Long = 1_000_000, stop: () -> Boolean = { false }, maxMs: Long = 300_000): Pair<List<List<Long>>, MkvAhead.Result> {
        val batches = ArrayList<List<Long>>()
        val r = MkvAhead.scan(ByteArrayInputStream(b), 2, scale, { batches += it }, stop, maxMs)
        return batches to r
    }

    private val video = block(0xA3, 1, 0, 3_000)
    private val file = cluster(0, video, block(0xA3, 2, 4_070), video, el(0xEC, ByteArray(30)), block(0xA3, 3, 100), block(0xA3, 2, 7_930)) +
        cluster(10_000, video, group(2, 560), block(0xA3, 2, 1_400), video) +
        unknownCluster(20_000, block(0xA3, 2, 830), group(2, 3_020), video) +
        cluster(30_000, block(0xA3, 2, 390), video)

    @Test fun theDialogueTracksStartsComeInBatchesPerCluster() {
        val (batches, r) = scan(file)
        assertEquals(listOf(4_070L, 7_930L, 10_560L, 11_400L, 20_830L, 23_020L, 30_390L), batches.flatten())
        assertTrue(batches.size >= 3)
        assertEquals("end of file", r.why)
        assertEquals(7, r.starts)
    }

    @Test fun theTimesAreTheOnesTheCuesGive() {
        for (scale in listOf(1_000_000L, 100_000L, 1_000_000L / 3 * 3 + 7)) {
            val (batches, _) = scan(file, scale)
            val stamps = listOf(4_070L, 7_930L, 10_560L, 11_400L, 20_830L, 23_020L, 30_390L)
            val cues = el(0x1C53BB6B, stamps.map { cue(it, 2) }.reduce(ByteArray::plus))
            assertEquals(MkvIndex.times(cues.copyOfRange(12, cues.size), 2, scale), batches.flatten())
        }
    }

    @Test fun aTypesettingRunIsLeftOutAsTheIndexDoes() {
        val sign = (0 until 10).map { block(0xA3, 2, 5_000 + it * 40) }.reduce(ByteArray::plus)
        val (batches, _) = scan(cluster(0, block(0xA3, 2, 1_000), sign, block(0xA3, 2, 8_000)) + cluster(10_000, block(0xA3, 2, 500)))
        assertEquals(listOf(1_000L, 8_000L, 10_500L), batches.flatten())
    }

    @Test fun aCutOffStreamKeepsWhatItHadAndNeverThrows() {
        val (batches, r) = scan(file.copyOfRange(0, file.size - 3_018))
        assertEquals(listOf(4_070L, 7_930L, 10_560L, 11_400L, 20_830L, 23_020L), batches.flatten())
        assertEquals("end of file", r.why)
    }

    @Test fun itStopsAtTheLimitsAndWhenTold() {
        assertEquals(listOf(4_070L, 7_930L, 10_560L, 11_400L), scan(file, maxMs = 15_000).first.flatten())
        assertEquals("15 s of video", scan(file, maxMs = 15_000).second.why)
        var n = 0
        val (batches, r) = scan(file, stop = { n++ >= 8 })
        assertEquals("left or fitted", r.why)
        assertTrue(batches.flatten().size < 7)
        val r2 = MkvAhead.scan(ByteArrayInputStream(file), 2, 1_000_000, {}, maxBytes = 10)
        assertTrue(r2.why.endsWith("MB"))
        var t = 0L
        assertEquals("0 s of time", MkvAhead.scan(ByteArrayInputStream(file), 2, 1_000_000, {}, maxWallMs = 5, clock = { t += 10; t }).why)
    }

    @Test fun garbageEndsTheReadWithoutAThrow() {
        assertEquals("end of file", scan(ByteArray(0)).second.why)
        assertTrue(scan(byteArrayOf(0x42, 0x42, -1, 1, 2, 3)).second.why.isNotEmpty())
    }

    @Test fun theHeadSaysWhereToReadFrom() {
        val tracks = el(0x1654AE6B, ByteArray(0))
        val info = el(0x1549A966, num(0x2AD7B1, 1_000_000))
        val seg = info + tracks + file
        val b = el(0x1A45DFA3, ByteArray(20)) + el(0x18538067, seg)
        val h = requireNotNull(MkvIndex.head(b))
        assertEquals(b.size - file.size - 0L, h.firstCluster)
        assertTrue(LiveLines.notDialogue("Signs") && h.next == null)
    }
}
