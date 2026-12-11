package io.github.pedrubik2000.kumapie.lang

internal object TermHash {
    private const val P32_1 = 0x9E3779B1L
    private const val P32_2 = 0x85EBCA77L
    private const val P32_3 = 0xC2B2AE3DL
    private const val P64_1 = -0x61c8864e7a143579L
    private const val P64_2 = -0x3d4d51c2d82b14b1L
    private const val P64_3 = 0x165667B19E3779F9L
    private const val P64_4 = -0x7a1435883d4d519dL
    private const val P64_5 = 0x27D4EB2F165667C5L
    private const val MX1 = 0x165667919E3779F9L
    private const val MX2 = -0x604de39ae16720dbL
    private const val M32 = 0xFFFFFFFFL
    private val S = ("b8fe6c3923a44bbe7c01812cf721ad1cded46de9839097db7240a4a4b7b3671fcb79e64eccc0e578825ad07dccff7221b8084674f743248ee03590e6813a264c" +
        "3c2852bb91c300cb88d0658b1b532ea371644897a20df94e3819ef46a9deacd8a8fa763fe39c343ff9dcbbc7c70b4f1d8a51e04bcdb45931c89f7ec9d9787364" +
        "eac5ac8334d3ebc3c581a0fffa1363eb170ddd51b7f0da49d316552629d4689e2b16be587d47a1fc8ff8b8d17ad031ce45cb3a8f95160428afd7fbcabb4b407e")
        .chunked(2).map { it.toInt(16).toByte() }.toByteArray()

    fun hash(b: ByteArray): Long {
        val n = b.size
        return when {
            n == 0 -> xxh64Avalanche(le64(S, 56) xor le64(S, 64))
            n <= 3 -> {
                val c = ((b[0].toLong() and 0xFF) shl 16) or ((b[n shr 1].toLong() and 0xFF) shl 24) or (b[n - 1].toLong() and 0xFF) or (n.toLong() shl 8)
                xxh64Avalanche(c xor (le32(S, 0) xor le32(S, 4)))
            }
            n <= 8 -> rrmxmx((le32(b, n - 4) + (le32(b, 0) shl 32)) xor (le64(S, 8) xor le64(S, 16)), n)
            n <= 16 -> {
                val lo = le64(b, 0) xor (le64(S, 24) xor le64(S, 32))
                val hi = le64(b, n - 8) xor (le64(S, 40) xor le64(S, 48))
                avalanche(n + java.lang.Long.reverseBytes(lo) + hi + fold(lo, hi))
            }
            n <= 128 -> {
                var acc = n * P64_1
                if (n > 32) {
                    if (n > 64) {
                        if (n > 96) acc += mix16(b, 48, 96) + mix16(b, n - 64, 112)
                        acc += mix16(b, 32, 64) + mix16(b, n - 48, 80)
                    }
                    acc += mix16(b, 16, 32) + mix16(b, n - 32, 48)
                }
                avalanche(acc + mix16(b, 0, 0) + mix16(b, n - 16, 16))
            }
            n <= 240 -> {
                var acc = n * P64_1
                for (i in 0 until 8) acc += mix16(b, 16 * i, 16 * i)
                acc = avalanche(acc) + mix16(b, n - 16, 119)
                for (i in 8 until n / 16) acc += mix16(b, 16 * i, 16 * (i - 8) + 3)
                avalanche(acc)
            }
            else -> long(b)
        }
    }

    private fun long(b: ByteArray): Long {
        val n = b.size
        val acc = longArrayOf(P32_3, P64_1, P64_2, P64_3, P64_4, P32_2, P64_5, P32_1)
        val blocks = (n - 1) / 1024
        for (k in 0 until blocks) {
            for (s in 0 until 16) stripe(acc, b, k * 1024 + s * 64, s * 8)
            for (i in 0 until 8) acc[i] = (acc[i] xor (acc[i] ushr 47) xor le64(S, 128 + 8 * i)) * P32_1
        }
        for (s in 0 until (n - 1 - blocks * 1024) / 64) stripe(acc, b, blocks * 1024 + s * 64, s * 8)
        stripe(acc, b, n - 64, 121)
        var r = n * P64_1
        for (i in 0 until 4) r += fold(acc[2 * i] xor le64(S, 11 + 16 * i), acc[2 * i + 1] xor le64(S, 19 + 16 * i))
        return avalanche(r)
    }

    private fun stripe(acc: LongArray, b: ByteArray, at: Int, s: Int) {
        for (i in 0 until 8) {
            val v = le64(b, at + 8 * i)
            val k = v xor le64(S, s + 8 * i)
            acc[i xor 1] += v
            acc[i] += (k and M32) * (k ushr 32)
        }
    }

    private fun mix16(b: ByteArray, at: Int, s: Int) = fold(le64(b, at) xor le64(S, s), le64(b, at + 8) xor le64(S, s + 8))

    private fun fold(a: Long, b: Long): Long {
        val ll = (a and M32) * (b and M32)
        val hl = (a ushr 32) * (b and M32)
        val lh = (a and M32) * (b ushr 32)
        val hh = (a ushr 32) * (b ushr 32)
        val cross = (ll ushr 32) + (hl and M32) + lh
        return ((hl ushr 32) + (cross ushr 32) + hh) xor ((cross shl 32) or (ll and M32))
    }

    private fun avalanche(h0: Long): Long {
        var h = h0 xor (h0 ushr 37)
        h *= MX1
        return h xor (h ushr 32)
    }

    private fun rrmxmx(h0: Long, n: Int): Long {
        var h = h0 xor java.lang.Long.rotateLeft(h0, 49) xor java.lang.Long.rotateLeft(h0, 24)
        h *= MX2
        h = h xor ((h ushr 35) + n)
        h *= MX2
        return h xor (h ushr 28)
    }

    private fun xxh64Avalanche(h0: Long): Long {
        var h = h0 xor (h0 ushr 33)
        h *= P64_2
        h = h xor (h ushr 29)
        h *= P64_3
        return h xor (h ushr 32)
    }

    private fun le32(b: ByteArray, at: Int): Long =
        (b[at].toLong() and 0xFF) or ((b[at + 1].toLong() and 0xFF) shl 8) or ((b[at + 2].toLong() and 0xFF) shl 16) or ((b[at + 3].toLong() and 0xFF) shl 24)

    private fun le64(b: ByteArray, at: Int): Long = le32(b, at) or (le32(b, at + 4) shl 32)
}
