package io.github.pedrubik2000.kumapie.data

import android.media.MediaCodecInfo.CodecProfileLevel
import android.media.MediaCodecList

object Playable {
    fun needs(name: String): Set<String> {
        val n = name.lowercase()
        val out = HashSet<String>()
        val tenBit = TEN_BIT.containsMatchIn(n)
        when {
            AV1.containsMatchIn(n) -> out += "av1"
            HEVC.containsMatchIn(n) -> if (!EIGHT_BIT.containsMatchIn(n)) out += "hevc10"
            HI10.containsMatchIn(n) -> out += "avc10"
            AVC.containsMatchIn(n) -> if (tenBit) out += "avc10"
            tenBit -> out += "hevc10"
        }
        if (UHD.containsMatchIn(n)) out += "4k"
        return out
    }

    private val TEN_BIT by lazy { Regex("""10[ ._-]?bits?|main ?10|\bma10p?\b|\bhdr(10)?\b|dolby ?vision|\bdv\b""") }
    private val AV1 by lazy { Regex("""\bav1\b""") }
    private val HEVC by lazy { Regex("""\bx265\b|\bhevc\b|\bh\.?265\b""") }
    private val EIGHT_BIT by lazy { Regex("""\b8[ ._-]?bits?\b""") }
    private val TEN_WORD by lazy { Regex("""hi10p?|hevc10""") }
    private val HI10 by lazy { Regex("""\bhi10p?\b""") }
    private val AVC by lazy { Regex("""\bx264\b|\bavc\b|\bh\.?264\b""") }
    private val UHD by lazy { Regex("""\b2160p\b|\b4k\b|\buhd\b""") }

    val device: Set<String> by lazy {
        val out = hashSetOf("avc")
        val decoders = MediaCodecList(MediaCodecList.REGULAR_CODECS).codecInfos.filter { !it.isEncoder }
        fun caps(mime: String) = decoders.filter { d -> d.supportedTypes.any { it.equals(mime, true) } }.map { it.getCapabilitiesForType(mime) }
        val hevc = caps("video/hevc")
        if (hevc.any { c -> c.profileLevels.any { it.profile == CodecProfileLevel.HEVCProfileMain10 && it.level >= CodecProfileLevel.HEVCMainTierLevel41 } }) out += "hevc10"
        if (decoders.any { d -> d.supportedTypes.any { it.equals("video/av01", true) } && hardware(d) }) out += "av1"
        if (caps("video/avc").any { c -> c.profileLevels.any { it.profile == CodecProfileLevel.AVCProfileHigh10 } }) out += "avc10"
        if ((caps("video/hevc") + caps("video/avc")).any { it.videoCapabilities?.isSizeSupported(3840, 2160) == true }) out += "4k"
        android.util.Log.i("Playable", "decodes $out")
        out
    }

    private fun hardware(d: android.media.MediaCodecInfo) =
        if (android.os.Build.VERSION.SDK_INT >= 29) d.isHardwareAccelerated else !d.name.lowercase().let { it.startsWith("omx.google.") || it.startsWith("c2.android.") }

    fun missing(name: String, has: Set<String> = device): List<String> = (needs(name) - has).map { LABELS.getValue(it) }

    val narrow: Boolean by lazy { android.os.Build.SUPPORTED_64_BIT_ABIS?.isEmpty() == true }

    fun weight(name: String, narrow: Boolean = Playable.narrow): Int {
        if (!narrow) return 0
        val n = name.lowercase()
        return (if (HEVC.containsMatchIn(n) || AV1.containsMatchIn(n) || "hevc10" in n) 1 else 0) + (if (UHD.containsMatchIn(n)) 2 else 0) + (if (TEN_BIT.containsMatchIn(n) || TEN_WORD.containsMatchIn(n)) 1 else 0)
    }

    private val LABELS = mapOf("hevc10" to "HEVC 10 bit", "av1" to "AV1", "avc10" to "H.264 10 bit", "4k" to "4K")
}
