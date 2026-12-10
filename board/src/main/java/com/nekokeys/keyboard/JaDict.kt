package com.nekokeys.keyboard

import com.materialboard.mbui.*

import java.io.File
import java.io.RandomAccessFile
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.nio.channels.FileChannel

/** One dictionary word: how it is read, how it is written, its Mozc POS ids and its cost (lower = more common). */
class JaEntry(val reading: String, val surface: String, val lid: Int, val rid: Int, val cost: Int)

/**
 * Read-only view of the Japanese dictionary (assets/ja_dict.bin) and the POS connection matrix (assets/ja_conn.bin),
 * both built by tools/build_japanese.py from the open-source Mozc dictionary.
 *
 * The files are memory-mapped: the OS pages in what a lookup touches, the Java heap only holds a few small tables.
 * Every method is safe to call from any thread (only absolute ByteBuffer reads are used).
 *
 * ja_dict.bin (little endian):
 *   header (64 bytes): "NKJ1", nReadings, nBlocks, nSurfaceChars, oAlpha, oSurfaceChars, oBlockIndex, oData,
 *                      nPred, oPredIndex, oPredData, nKanji, oKanjiIndex, oKanjiData, blockSize
 *   alphabet:      255 x u16, the char of reading byte 1..255 (sorted, so byte order == string order)
 *   surface chars: nSurfaceChars x u16, most frequent first
 *   block index:   nBlocks x u32 offsets into data; every block starts with a reading stored in full
 *   data:          per reading: shared-prefix u8, suffix-len u8, suffix bytes, entry count (varint), entries
 *     entry:       flags u8 (bits 0-1 surface type: 0 = reading itself, 1 = katakana of reading, 2 = chars, 3 = chars +
 *                  hiragana tail of the reading; bit 2: rid == lid), lid u16, cost u16, [rid u16], [n varint, n x char
 *                  varint, [tail u8]]
 *   prediction:    nPred x u32 index into records: prefix-len u8, prefix bytes, count u8, count x (reading index u32, entry u8)
 *   single kanji:  nKanji x u32 index into records: reading-len u8, reading bytes, n u16, n x u16 chars
 * ja_conn.bin: "NKC1", n u16, step u16, n*n bytes (cost of rid -> lid = byte * step), n POS flag bytes.
 */
class JaDict private constructor(private val d: ByteBuffer, private val c: ByteBuffer) {

    companion object {
        const val F_FUNC = 1; const val F_PROPER = 2; const val F_PREFIX = 4; const val F_SYMBOL = 8; const val F_NOPRED = 16
        const val POS_NOUN = 1851; const val POS_NUMBER = 2044; const val POS_SYMBOL = 2644; const val POS_PROPER = 1920

        private fun map(f: File): ByteBuffer = RandomAccessFile(f, "r").use { raf ->
            raf.channel.map(FileChannel.MapMode.READ_ONLY, 0, raf.length()).order(ByteOrder.LITTLE_ENDIAN)
        }

        /** Opens the two files; returns null if they are missing or not in the expected format. */
        fun open(dict: File, conn: File): JaDict? = try {
            if (!dict.isFile || !conn.isFile) null else {
                val dd = map(dict); val cc = map(conn)
                if (dd.getInt(0) != 0x314A4B4E || cc.getInt(0) != 0x31434B4E) null else JaDict(dd, cc)   // "NKJ1", "NKC1"
            }
        } catch (e: Exception) { null }

        fun toKatakana(s: String): String {
            val sb = StringBuilder(s.length)
            for (ch in s) sb.append(if (ch in 'ぁ'..'ゖ') ch + 0x60 else ch)
            return sb.toString()
        }
    }

    private val nReadings = d.getInt(4)
    private val nBlocks = d.getInt(8)
    private val nSchars = d.getInt(12)
    private val oAlpha = d.getInt(16)
    private val oStable = d.getInt(20)
    private val oBidx = d.getInt(24)
    private val oData = d.getInt(28)
    private val nPred = d.getInt(32)
    private val oPidx = d.getInt(36)
    private val oPdata = d.getInt(40)
    private val nKanji = d.getInt(44)
    private val oKidx = d.getInt(48)
    private val oKdata = d.getInt(52)
    private val block = d.getInt(56)

    private val alpha = CharArray(256)
    private val code = ByteArray(65536)          // char -> reading byte (0 = not in the alphabet)
    private val schars = CharArray(nSchars)

    val posCount = c.getShort(4).toInt() and 0xFFFF
    private val step = c.getShort(6).toInt() and 0xFFFF
    private val flagOff = 8 + posCount * posCount

    init {
        for (i in 1..255) {
            val ch = d.getShort(oAlpha + (i - 1) * 2).toInt().toChar()
            alpha[i] = ch
            if (ch != '\u0000') code[ch.code] = i.toByte()
        }
        for (i in 0 until nSchars) schars[i] = d.getShort(oStable + i * 2).toInt().toChar()
    }

    val size get() = nReadings

    /** Cost of a word ending with POS [rid] followed by a word starting with POS [lid] (0 = sentence start/end). */
    fun conn(rid: Int, lid: Int): Int = (c.get(8 + rid * posCount + lid).toInt() and 0xFF) * step

    fun flags(pos: Int): Int = if (pos in 0 until posCount) c.get(flagOff + pos).toInt() and 0xFF else 0

    /** Encodes s[start, end) as reading bytes; false if a char is not in the alphabet. */
    fun encode(s: CharSequence, start: Int, end: Int, out: ByteArray): Boolean {
        if (end - start > out.size) return false
        for (i in start until end) {
            val b = code[s[i].code]
            if (b.toInt() == 0) return false
            out[i - start] = b
        }
        return true
    }

    // ---------- sequential reading cursor ----------

    /** Walks readings in order. [buf]/[len] hold the current reading, [entOff]/[nEnt] its entries. */
    inner class Cursor {
        val buf = ByteArray(64)
        var len = 0
        var index = -1
        var entOff = 0
        var nEnt = 0
        private var off = 0
        private var fresh = true

        fun startBlock(b: Int) { index = b * block - 1; off = oData + d.getInt(oBidx + b * 4); fresh = true }

        /** Moves to the next reading; false at the end. */
        fun next(): Boolean {
            if (index + 1 >= nReadings) return false
            if (!fresh) off = skipEntries(entOff, nEnt)
            fresh = false
            index++
            val shared = d.get(off).toInt() and 0xFF
            val suf = d.get(off + 1).toInt() and 0xFF
            for (i in 0 until suf) buf[shared + i] = d.get(off + 2 + i)
            len = shared + suf
            var p = off + 2 + suf
            var v = 0; var sh = 0
            while (true) { val b = d.get(p++).toInt() and 0xFF; v = v or ((b and 0x7F) shl sh); if (b < 0x80) break; sh += 7 }
            nEnt = v
            entOff = p
            return true
        }

        fun reading(): String { val sb = StringBuilder(len); for (i in 0 until len) sb.append(alpha[buf[i].toInt() and 0xFF]); return sb.toString() }

        /** Compares the current reading with key[0, klen): <0, 0, >0. */
        fun compare(key: ByteArray, klen: Int): Int {
            val n = minOf(len, klen)
            for (i in 0 until n) {
                val a = buf[i].toInt() and 0xFF; val b = key[i].toInt() and 0xFF
                if (a != b) return a - b
            }
            return len - klen
        }

        fun startsWith(key: ByteArray, klen: Int): Boolean {
            if (len < klen) return false
            for (i in 0 until klen) if (buf[i] != key[i]) return false
            return true
        }

        fun entries(out: MutableList<JaEntry>, limit: Int = Int.MAX_VALUE) {
            val r = reading()
            var p = entOff
            for (i in 0 until minOf(nEnt, limit)) p = decodeEntry(p, r, out)
        }
    }

    private fun varintAt(p0: Int, res: IntArray): Int {
        var p = p0; var v = 0; var sh = 0
        while (true) { val b = d.get(p++).toInt() and 0xFF; v = v or ((b and 0x7F) shl sh); if (b < 0x80) break; sh += 7 }
        res[0] = v
        return p
    }

    private fun skipEntries(p0: Int, n: Int): Int {
        var p = p0
        val tmp = IntArray(1)
        repeat(n) {
            val f = d.get(p).toInt() and 0xFF
            p += 5
            if (f and 4 == 0) p += 2
            val t = f and 3
            if (t >= 2) {
                p = varintAt(p, tmp)
                repeat(tmp[0]) { while (d.get(p++).toInt() and 0x80 != 0) {} }
                if (t == 3) p++
            }
        }
        return p
    }

    private fun decodeEntry(p0: Int, reading: String, out: MutableList<JaEntry>): Int {
        var p = p0
        val f = d.get(p).toInt() and 0xFF
        val lid = d.getShort(p + 1).toInt() and 0xFFFF
        val cost = d.getShort(p + 3).toInt() and 0xFFFF
        p += 5
        var rid = lid
        if (f and 4 == 0) { rid = d.getShort(p).toInt() and 0xFFFF; p += 2 }
        val surface: String = when (f and 3) {
            0 -> reading
            1 -> toKatakana(reading)
            else -> {
                val tmp = IntArray(1)
                p = varintAt(p, tmp)
                val sb = StringBuilder(tmp[0] + 4)
                repeat(tmp[0]) { p = varintAt(p, tmp); sb.append(if (tmp[0] < nSchars) schars[tmp[0]] else '?') }
                if (f and 3 == 3) { val tail = d.get(p++).toInt() and 0xFF; sb.append(reading, reading.length - tail, reading.length) }
                sb.toString()
            }
        }
        out.add(JaEntry(reading, surface, lid, rid, cost))
        return p
    }

    private fun blockFirstCompare(b: Int, key: ByteArray, klen: Int): Int {
        val off = oData + d.getInt(oBidx + b * 4)
        val len = d.get(off + 1).toInt() and 0xFF    // shared is 0 at a block start
        val n = minOf(len, klen)
        for (i in 0 until n) {
            val a = d.get(off + 2 + i).toInt() and 0xFF; val k = key[i].toInt() and 0xFF
            if (a != k) return a - k
        }
        return len - klen
    }

    /** Positions [cur] on the first reading >= key (false if there is none). */
    fun seek(cur: Cursor, key: ByteArray, klen: Int): Boolean {
        var lo = 0; var hi = nBlocks - 1; var b = 0
        while (lo <= hi) {
            val mid = (lo + hi) ushr 1
            if (blockFirstCompare(mid, key, klen) <= 0) { b = mid; lo = mid + 1 } else hi = mid - 1
        }
        cur.startBlock(b)
        while (cur.next()) if (cur.compare(key, klen) >= 0) return true
        return false
    }

    // ---------- lookups ----------

    /**
     * Every dictionary word whose reading is s[start, start+k) for some k <= [maxLen], shortest first.
     * Stops as soon as no reading in the dictionary starts with the current prefix.
     */
    fun commonPrefix(s: CharSequence, start: Int, maxLen: Int, out: MutableList<JaEntry>) {
        val key = ByteArray(64)
        val cur = Cursor()
        val end = minOf(s.length, start + minOf(maxLen, 60))
        for (e in start + 1..end) {
            val b = code[s[e - 1].code]
            if (b.toInt() == 0) return
            key[e - 1 - start] = b
            val klen = e - start
            if (!seek(cur, key, klen) || !cur.startsWith(key, klen)) return
            if (cur.len == klen) cur.entries(out)
        }
    }

    fun exact(reading: String): List<JaEntry> {
        val key = ByteArray(64)
        if (reading.isEmpty() || !encode(reading, 0, reading.length, key)) return emptyList()
        val cur = Cursor()
        if (!seek(cur, key, reading.length) || cur.len != reading.length || !cur.startsWith(key, reading.length)) return emptyList()
        val out = ArrayList<JaEntry>(cur.nEnt)
        cur.entries(out)
        return out
    }

    private fun readingAt(idx: Int, entry: Int): JaEntry? {
        if (idx !in 0 until nReadings) return null
        val cur = Cursor()
        cur.startBlock(idx / block)
        while (cur.index < idx) if (!cur.next()) return null
        val out = ArrayList<JaEntry>(entry + 1)
        cur.entries(out, entry + 1)
        return out.getOrNull(entry)
    }

    /**
     * Words whose reading starts with [prefix] and is longer than it, roughly most common first.
     * Short prefixes come from a precomputed table, longer ones from a bounded scan of the sorted readings.
     */
    fun predict(prefix: String, limit: Int): List<JaEntry> {
        val key = ByteArray(64)
        if (prefix.isEmpty() || prefix.length > 40 || !encode(prefix, 0, prefix.length, key)) return emptyList()
        val klen = prefix.length
        // precomputed table
        var lo = 0; var hi = nPred - 1
        while (lo <= hi) {
            val mid = (lo + hi) ushr 1
            val off = oPdata + d.getInt(oPidx + mid * 4)
            val pl = d.get(off).toInt() and 0xFF
            var cmp = 0
            for (i in 0 until minOf(pl, klen)) {
                val a = d.get(off + 1 + i).toInt() and 0xFF; val b = key[i].toInt() and 0xFF
                if (a != b) { cmp = a - b; break }
            }
            if (cmp == 0) cmp = pl - klen
            if (cmp == 0) {
                val cnt = d.get(off + 1 + pl).toInt() and 0xFF
                val res = ArrayList<JaEntry>(cnt)
                for (i in 0 until minOf(cnt, limit)) {
                    val p = off + 2 + pl + i * 5
                    readingAt(d.getInt(p), d.get(p + 4).toInt() and 0xFF)?.let { res.add(it) }
                }
                return res
            }
            if (cmp < 0) lo = mid + 1 else hi = mid - 1
        }
        // bounded scan
        val cur = Cursor()
        if (!seek(cur, key, klen)) return emptyList()
        val all = ArrayList<JaEntry>()
        val tmp = ArrayList<JaEntry>()
        var scanned = 0
        do {
            if (!cur.startsWith(key, klen)) break
            if (cur.len > klen) {
                tmp.clear()
                cur.entries(tmp, 6)
                val extra = cur.len - klen
                for (e in tmp) {
                    if (flags(e.lid) and F_NOPRED != 0) continue
                    val pen = if (flags(e.lid) and F_PROPER != 0) 2500 else 0
                    val c = e.cost + pen + 350 * extra
                    if (c <= 9000) all.add(JaEntry(e.reading, e.surface, e.lid, e.rid, c))   // same limit as the table
                    break
                }
            }
        } while (++scanned < 1500 && cur.next())
        all.sortWith(Comparator { a, b -> a.cost - b.cost })
        val seen = HashSet<String>()
        val res = ArrayList<JaEntry>()
        for (e in all) if (seen.add(e.surface)) { res.add(e); if (res.size >= limit) break }
        return res
    }

    /** Single kanji that can be read as [reading] (most common first), or "". */
    fun singleKanji(reading: String): String {
        val key = ByteArray(64)
        if (reading.isEmpty() || reading.length > 60 || !encode(reading, 0, reading.length, key)) return ""
        val klen = reading.length
        var lo = 0; var hi = nKanji - 1
        while (lo <= hi) {
            val mid = (lo + hi) ushr 1
            val off = oKdata + d.getInt(oKidx + mid * 4)
            val rl = d.get(off).toInt() and 0xFF
            var cmp = 0
            for (i in 0 until minOf(rl, klen)) {
                val a = d.get(off + 1 + i).toInt() and 0xFF; val b = key[i].toInt() and 0xFF
                if (a != b) { cmp = a - b; break }
            }
            if (cmp == 0) cmp = rl - klen
            if (cmp == 0) {
                val n = d.getShort(off + 1 + rl).toInt() and 0xFFFF
                val sb = StringBuilder(n)
                for (i in 0 until n) sb.append(d.getShort(off + 3 + rl + i * 2).toInt().toChar())
                return sb.toString()
            }
            if (cmp < 0) lo = mid + 1 else hi = mid - 1
        }
        return ""
    }
}
