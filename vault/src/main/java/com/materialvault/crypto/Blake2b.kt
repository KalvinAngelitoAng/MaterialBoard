package com.materialvault.crypto

/**
 * BLAKE2b (RFC 7693) in plain Kotlin: digest sizes 1..64 bytes, optional key (0..64 bytes).
 * Only used inside Argon2 (H0 and H'), so it favours clarity over raw speed; Argon2's cost is in its own
 * compression function, not here.
 */
class Blake2b(private val outLen: Int, key: ByteArray? = null) {
    private val h = LongArray(8)
    private val buf = ByteArray(128)
    private var bufLen = 0
    private var t0 = 0L   // byte counter, low 64 bits
    private var t1 = 0L   // high 64 bits (never needed in practice, kept for correctness)
    private val m = LongArray(16)
    private val v = LongArray(16)

    init {
        require(outLen in 1..64) { "BLAKE2b output must be 1..64 bytes" }
        val kl = key?.size ?: 0
        require(kl <= 64) { "BLAKE2b key must be at most 64 bytes" }
        for (i in 0..7) h[i] = IV[i]
        h[0] = h[0] xor (0x01010000L or (kl.toLong() shl 8) or outLen.toLong())
        if (key != null && kl > 0) {
            update(key, 0, kl)
            bufLen = 128            // the key block is padded to a full block
            java.util.Arrays.fill(buf, kl, 128, 0)
        }
    }

    fun update(b: ByteArray, off: Int = 0, len: Int = b.size): Blake2b {
        var o = off
        var n = len
        while (n > 0) {
            if (bufLen == 128) {          // compress only when more data follows (the last block is special)
                incr(128)
                compress(buf, 0, false)
                bufLen = 0
            }
            val take = minOf(128 - bufLen, n)
            System.arraycopy(b, o, buf, bufLen, take)
            bufLen += take; o += take; n -= take
        }
        return this
    }

    fun updateLE32(x: Int): Blake2b {
        val b = byteArrayOf(x.toByte(), (x ushr 8).toByte(), (x ushr 16).toByte(), (x ushr 24).toByte())
        return update(b)
    }

    fun digest(): ByteArray {
        incr(bufLen)
        java.util.Arrays.fill(buf, bufLen, 128, 0)
        compress(buf, 0, true)
        val out = ByteArray(outLen)
        for (i in 0 until outLen) out[i] = (h[i ushr 3] ushr (8 * (i and 7))).toByte()
        java.util.Arrays.fill(buf, 0)
        java.util.Arrays.fill(h, 0)
        return out
    }

    private fun incr(n: Int) {
        val old = t0
        t0 += n
        if (java.lang.Long.compareUnsigned(t0, old) < 0) t1++
    }

    private fun compress(b: ByteArray, off: Int, last: Boolean) {
        for (i in 0..15) m[i] = le64(b, off + 8 * i)
        for (i in 0..7) { v[i] = h[i]; v[i + 8] = IV[i] }
        v[12] = v[12] xor t0
        v[13] = v[13] xor t1
        if (last) v[14] = v[14].inv()
        for (r in 0..11) {
            val s = SIGMA[r % 10]
            g(0, 4, 8, 12, m[s[0]], m[s[1]])
            g(1, 5, 9, 13, m[s[2]], m[s[3]])
            g(2, 6, 10, 14, m[s[4]], m[s[5]])
            g(3, 7, 11, 15, m[s[6]], m[s[7]])
            g(0, 5, 10, 15, m[s[8]], m[s[9]])
            g(1, 6, 11, 12, m[s[10]], m[s[11]])
            g(2, 7, 8, 13, m[s[12]], m[s[13]])
            g(3, 4, 9, 14, m[s[14]], m[s[15]])
        }
        for (i in 0..7) h[i] = h[i] xor v[i] xor v[i + 8]
    }

    private fun g(a: Int, b: Int, c: Int, d: Int, x: Long, y: Long) {
        v[a] = v[a] + v[b] + x; v[d] = java.lang.Long.rotateRight(v[d] xor v[a], 32)
        v[c] = v[c] + v[d];     v[b] = java.lang.Long.rotateRight(v[b] xor v[c], 24)
        v[a] = v[a] + v[b] + y; v[d] = java.lang.Long.rotateRight(v[d] xor v[a], 16)
        v[c] = v[c] + v[d];     v[b] = java.lang.Long.rotateRight(v[b] xor v[c], 63)
    }

    companion object {
        private val IV = longArrayOf(
            0x6a09e667f3bcc908L, -0x4498517a7b3558c5L, 0x3c6ef372fe94f82bL, -0x5ab00ac5a0e2c90fL,
            0x510e527fade682d1L, -0x64fa9773d4c193e1L, 0x1f83d9abfb41bd6bL, 0x5be0cd19137e2179L)

        private val SIGMA = arrayOf(
            intArrayOf(0, 1, 2, 3, 4, 5, 6, 7, 8, 9, 10, 11, 12, 13, 14, 15),
            intArrayOf(14, 10, 4, 8, 9, 15, 13, 6, 1, 12, 0, 2, 11, 7, 5, 3),
            intArrayOf(11, 8, 12, 0, 5, 2, 15, 13, 10, 14, 3, 6, 7, 1, 9, 4),
            intArrayOf(7, 9, 3, 1, 13, 12, 11, 14, 2, 6, 5, 10, 4, 0, 15, 8),
            intArrayOf(9, 0, 5, 7, 2, 4, 10, 15, 14, 1, 11, 12, 6, 8, 3, 13),
            intArrayOf(2, 12, 6, 10, 0, 11, 8, 3, 4, 13, 7, 5, 15, 14, 1, 9),
            intArrayOf(12, 5, 1, 15, 14, 13, 4, 10, 0, 7, 6, 3, 9, 2, 8, 11),
            intArrayOf(13, 11, 7, 14, 12, 1, 3, 9, 5, 0, 15, 4, 8, 6, 2, 10),
            intArrayOf(6, 15, 14, 9, 11, 3, 0, 8, 12, 2, 13, 7, 1, 4, 10, 5),
            intArrayOf(10, 2, 8, 4, 7, 6, 1, 5, 15, 11, 9, 14, 3, 12, 13, 0))

        fun le64(b: ByteArray, o: Int): Long {
            var r = 0L
            for (i in 7 downTo 0) r = (r shl 8) or (b[o + i].toLong() and 0xFF)
            return r
        }

        /** One-shot hash. */
        fun hash(outLen: Int, data: ByteArray, key: ByteArray? = null): ByteArray =
            Blake2b(outLen, key).update(data).digest()
    }
}
