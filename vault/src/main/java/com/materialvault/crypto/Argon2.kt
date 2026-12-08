package com.materialvault.crypto

/**
 * Argon2 version 1.3 (RFC 9106) in plain Kotlin: Argon2d, Argon2i and Argon2id, any number of lanes, optional secret
 * and associated data. materialVault only uses Argon2id with p = 1, but the full algorithm is implemented so it can be
 * checked against every test vector in RFC 9106 section 5.
 *
 * Lanes are computed one after another inside each slice. That is exactly equivalent to the parallel version, because
 * a block never references a block of another lane in the same slice (RFC 9106, 3.4.1.2).
 *
 * Memory is one LongArray of m' x 128 words; it is zeroed before [hash] returns.
 */
object Argon2 {
    const val TYPE_D = 0
    const val TYPE_I = 1
    const val TYPE_ID = 2
    private const val VERSION = 0x13
    private const val QWORDS = 128            // 1 KiB block = 128 x 64-bit words
    private const val SYNC_POINTS = 4

    /**
     * @param memKiB  m: memory in KiB (>= 8 * lanes)
     * @param passes  t: number of passes (>= 1)
     * @param lanes   p: degree of parallelism (1..2^24-1)
     * @param tagLen  T: output length in bytes (>= 4)
     */
    fun hash(type: Int, password: ByteArray, salt: ByteArray, memKiB: Int, passes: Int, lanes: Int, tagLen: Int,
             secret: ByteArray = ByteArray(0), ad: ByteArray = ByteArray(0)): ByteArray {
        require(type in 0..2) { "unknown Argon2 type" }
        require(lanes in 1..0xFFFFFF) { "lanes out of range" }
        require(memKiB >= 8 * lanes) { "memory must be at least 8 KiB per lane" }
        require(passes >= 1) { "passes must be >= 1" }
        require(tagLen >= 4) { "tag must be >= 4 bytes" }
        require(salt.size >= 8) { "salt must be >= 8 bytes" }

        // H0
        val h0b = Blake2b(64)
        h0b.updateLE32(lanes).updateLE32(tagLen).updateLE32(memKiB).updateLE32(passes).updateLE32(VERSION).updateLE32(type)
        h0b.updateLE32(password.size).update(password)
        h0b.updateLE32(salt.size).update(salt)
        h0b.updateLE32(secret.size).update(secret)
        h0b.updateLE32(ad.size).update(ad)
        val h0 = h0b.digest()

        val segLen = memKiB / (SYNC_POINTS * lanes)
        val laneLen = segLen * SYNC_POINTS
        val blocks = laneLen * lanes
        val mem = LongArray(blocks * QWORDS)
        val st = State(mem, laneLen, segLen, lanes, passes, type, blocks)
        try {
            // first two blocks of each lane
            val seed = ByteArray(72)
            System.arraycopy(h0, 0, seed, 0, 64)
            for (l in 0 until lanes) {
                for (j in 0..1) {
                    putLE32(seed, 64, j); putLE32(seed, 68, l)
                    val b = hPrime(1024, seed)
                    val base = (l * laneLen + j) * QWORDS
                    for (w in 0 until QWORDS) mem[base + w] = Blake2b.le64(b, 8 * w)
                    java.util.Arrays.fill(b, 0)
                }
            }
            java.util.Arrays.fill(seed, 0)
            for (pass in 0 until passes) for (slice in 0 until SYNC_POINTS) for (l in 0 until lanes) st.fillSegment(pass, l, slice)

            // final block = XOR of the last block of every lane
            val fin = LongArray(QWORDS)
            for (l in 0 until lanes) {
                val base = (l * laneLen + laneLen - 1) * QWORDS
                for (w in 0 until QWORDS) fin[w] = fin[w] xor mem[base + w]
            }
            val fb = ByteArray(1024)
            for (w in 0 until QWORDS) putLE64(fb, 8 * w, fin[w])
            java.util.Arrays.fill(fin, 0)
            val tag = hPrime(tagLen, fb)
            java.util.Arrays.fill(fb, 0)
            return tag
        } finally {
            java.util.Arrays.fill(mem, 0)
            java.util.Arrays.fill(h0, 0)
            st.wipe()
        }
    }

    /** Argon2id with no secret / associated data: what the vault uses. */
    fun id(password: ByteArray, salt: ByteArray, memKiB: Int, passes: Int, lanes: Int, tagLen: Int = 32): ByteArray =
        hash(TYPE_ID, password, salt, memKiB, passes, lanes, tagLen)

    /** H' (RFC 9106 3.3): variable-length hash built from BLAKE2b. */
    fun hPrime(outLen: Int, x: ByteArray): ByteArray {
        if (outLen <= 64) return Blake2b(outLen).updateLE32(outLen).update(x).digest()
        val out = ByteArray(outLen)
        val r = (outLen + 31) / 32 - 2
        var v = Blake2b(64).updateLE32(outLen).update(x).digest()
        System.arraycopy(v, 0, out, 0, 32)
        for (i in 1 until r) {
            val nv = Blake2b.hash(64, v); java.util.Arrays.fill(v, 0); v = nv
            System.arraycopy(v, 0, out, 32 * i, 32)
        }
        val last = Blake2b.hash(outLen - 32 * r, v)
        java.util.Arrays.fill(v, 0)
        System.arraycopy(last, 0, out, 32 * r, last.size)
        java.util.Arrays.fill(last, 0)
        return out
    }

    private class State(val mem: LongArray, val laneLen: Int, val segLen: Int, val lanes: Int, val passes: Int,
                        val type: Int, val blocks: Int) {
        private val r = LongArray(QWORDS)      // scratch: R = X ^ Y
        private val tmp = LongArray(QWORDS)    // scratch: copy of R
        private val zero = LongArray(QWORDS)
        private val input = LongArray(QWORDS)
        private val address = LongArray(QWORDS)

        fun wipe() { java.util.Arrays.fill(r, 0); java.util.Arrays.fill(tmp, 0); java.util.Arrays.fill(input, 0); java.util.Arrays.fill(address, 0) }

        fun fillSegment(pass: Int, lane: Int, slice: Int) {
            val indep = type == TYPE_I || (type == TYPE_ID && pass == 0 && slice < SYNC_POINTS / 2)
            if (indep) {
                java.util.Arrays.fill(input, 0)
                input[0] = pass.toLong(); input[1] = lane.toLong(); input[2] = slice.toLong()
                input[3] = blocks.toLong(); input[4] = passes.toLong(); input[5] = type.toLong()
            }
            var start = 0
            if (pass == 0 && slice == 0) {
                start = 2
                if (indep) nextAddresses()
            }
            var curr = lane * laneLen + slice * segLen + start
            var prev = if (curr % laneLen == 0) curr + laneLen - 1 else curr - 1
            for (i in start until segLen) {
                if (curr % laneLen == 1) prev = curr - 1
                val rand: Long = if (indep) {
                    if (i % QWORDS == 0) nextAddresses()
                    address[i % QWORDS]
                } else mem[prev * QWORDS]
                var refLane = ((rand ushr 32) % lanes).toInt()
                if (pass == 0 && slice == 0) refLane = lane
                val refIdx = indexAlpha(pass, slice, i, rand and 0xFFFFFFFFL, refLane == lane)
                val ref = refLane * laneLen + refIdx
                fillBlock(mem, prev * QWORDS, mem, ref * QWORDS, mem, curr * QWORDS, pass != 0)
                curr++; prev++
            }
        }

        private fun nextAddresses() {
            input[6]++
            fillBlock(zero, 0, input, 0, address, 0, false)
            fillBlock(zero, 0, address, 0, address, 0, false)
        }

        private fun indexAlpha(pass: Int, slice: Int, index: Int, pseudo: Long, sameLane: Boolean): Int {
            val area: Long = if (pass == 0) {
                if (slice == 0) (index - 1).toLong()
                else if (sameLane) (slice * segLen + index - 1).toLong()
                else (slice * segLen + if (index == 0) -1 else 0).toLong()
            } else {
                if (sameLane) (laneLen - segLen + index - 1).toLong()
                else (laneLen - segLen + if (index == 0) -1 else 0).toLong()
            }
            var rel = pseudo
            rel = (rel * rel) ushr 32
            rel = area - 1 - ((area * rel) ushr 32)
            val startPos = if (pass != 0 && slice != SYNC_POINTS - 1) ((slice + 1) * segLen).toLong() else 0L
            return ((startPos + rel) % laneLen).toInt()
        }

        /** next = G(prev, ref) (xor next when [withXor], for passes after the first). Arrays may alias. */
        private fun fillBlock(pa: LongArray, po: Int, ra: LongArray, ro: Int, na: LongArray, no: Int, withXor: Boolean) {
            for (w in 0 until QWORDS) { val x = pa[po + w] xor ra[ro + w]; r[w] = x; tmp[w] = x }
            if (withXor) for (w in 0 until QWORDS) tmp[w] = tmp[w] xor na[no + w]
            // rows: 8 groups of 16 consecutive words
            for (i in 0..7) {
                val b = 16 * i
                round(b, b + 1, b + 2, b + 3, b + 4, b + 5, b + 6, b + 7, b + 8, b + 9, b + 10, b + 11, b + 12, b + 13, b + 14, b + 15)
            }
            // columns: pairs of words, stride 16
            for (i in 0..7) {
                val b = 2 * i
                round(b, b + 1, b + 16, b + 17, b + 32, b + 33, b + 48, b + 49, b + 64, b + 65, b + 80, b + 81, b + 96, b + 97, b + 112, b + 113)
            }
            for (w in 0 until QWORDS) na[no + w] = tmp[w] xor r[w]
        }

        private fun round(v0: Int, v1: Int, v2: Int, v3: Int, v4: Int, v5: Int, v6: Int, v7: Int,
                          v8: Int, v9: Int, v10: Int, v11: Int, v12: Int, v13: Int, v14: Int, v15: Int) {
            gb(v0, v4, v8, v12); gb(v1, v5, v9, v13); gb(v2, v6, v10, v14); gb(v3, v7, v11, v15)
            gb(v0, v5, v10, v15); gb(v1, v6, v11, v12); gb(v2, v7, v8, v13); gb(v3, v4, v9, v14)
        }

        private fun gb(a: Int, b: Int, c: Int, d: Int) {
            val v = r
            var va = v[a]; var vb = v[b]; var vc = v[c]; var vd = v[d]
            va = va + vb + 2 * (va and 0xFFFFFFFFL) * (vb and 0xFFFFFFFFL); vd = java.lang.Long.rotateRight(vd xor va, 32)
            vc = vc + vd + 2 * (vc and 0xFFFFFFFFL) * (vd and 0xFFFFFFFFL); vb = java.lang.Long.rotateRight(vb xor vc, 24)
            va = va + vb + 2 * (va and 0xFFFFFFFFL) * (vb and 0xFFFFFFFFL); vd = java.lang.Long.rotateRight(vd xor va, 16)
            vc = vc + vd + 2 * (vc and 0xFFFFFFFFL) * (vd and 0xFFFFFFFFL); vb = java.lang.Long.rotateRight(vb xor vc, 63)
            v[a] = va; v[b] = vb; v[c] = vc; v[d] = vd
        }
    }

    internal fun putLE32(b: ByteArray, o: Int, x: Int) {
        b[o] = x.toByte(); b[o + 1] = (x ushr 8).toByte(); b[o + 2] = (x ushr 16).toByte(); b[o + 3] = (x ushr 24).toByte()
    }

    internal fun putLE64(b: ByteArray, o: Int, x: Long) {
        for (i in 0..7) b[o + i] = (x ushr (8 * i)).toByte()
    }
}
