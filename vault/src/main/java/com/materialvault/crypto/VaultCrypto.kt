package com.materialvault.crypto

import java.security.MessageDigest
import java.security.SecureRandom
import javax.crypto.Cipher
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.SecretKeySpec

/**
 * Every failure to decrypt or authenticate. Deliberately one type with one message: a wrong password and a damaged
 * file look exactly the same from outside, so an attacker learns nothing from the error.
 */
class CryptoException(cause: Throwable? = null) : Exception("Password salah atau file rusak", cause)

/**
 * KDF parameters as they are stored in the file header. For Argon2id m is in KiB, t is passes, p is lanes.
 * For PBKDF2-HMAC-SHA256, t is the iteration count and m, p are 0.
 */
data class KdfParams(val id: Int, val m: Int, val t: Int, val p: Int) {
    companion object {
        const val ARGON2ID = 1
        const val PBKDF2 = 2

        /** Starting point; t is raised by [VaultCrypto.calibrate] on each phone. */
        val DEFAULT = KdfParams(ARGON2ID, 64 * 1024, 3, 1)
        /** Locked floor for anything the app creates (plan: m >= 32 MiB, t >= 2). */
        val MIN_ARGON = KdfParams(ARGON2ID, 32 * 1024, 2, 1)
        const val MIN_PBKDF2_ITER = 600_000
        const val MAX_M = 256 * 1024
    }

    /** Fits the floor that new vaults and rehashes must meet. */
    fun meetsFloor(): Boolean = when (id) {
        ARGON2ID -> m >= MIN_ARGON.m && t >= MIN_ARGON.t && p >= 1
        PBKDF2 -> t >= MIN_PBKDF2_ITER
        else -> false
    }

    /**
     * Sane upper bounds, checked before running the KDF on values read from disk: a damaged or hostile header must not
     * ask for more memory than an Android app can get (256 MiB) or minutes of work.
     */
    fun withinBounds(): Boolean = when (id) {
        ARGON2ID -> m in 8..MAX_M && t in 1..64 && p in 1..16 && m >= 8 * p
        PBKDF2 -> t in 1..50_000_000 && m == 0 && p == 0
        else -> false
    }

    /** True when [other] is at least as strong (same algorithm, no parameter lower). */
    fun atLeast(other: KdfParams): Boolean = id == other.id && m >= other.m && t >= other.t && p >= other.p
}

object VaultCrypto {
    const val KEY_LEN = 32
    const val NONCE_LEN = 12
    const val TAG_LEN = 16
    const val SALT_LEN = 16

    val rng: SecureRandom by lazy { SecureRandom() }

    fun random(n: Int): ByteArray = ByteArray(n).also { rng.nextBytes(it) }

    /** Derives a 256-bit key-encryption key. The caller zeroes [password] and the result. */
    fun deriveKey(password: ByteArray, salt: ByteArray, k: KdfParams): ByteArray {
        if (!k.withinBounds()) throw CryptoException()
        return when (k.id) {
            KdfParams.ARGON2ID -> try { Argon2.id(password, salt, k.m, k.t, k.p, KEY_LEN) } catch (e: OutOfMemoryError) { throw CryptoException(e) }
            KdfParams.PBKDF2 -> pbkdf2Sha256(password, salt, k.t, KEY_LEN)
            else -> throw CryptoException()
        }
    }

    // ---------- AES-256-GCM ----------

    /** Encrypts with a fresh random 96-bit nonce. Output: nonce || ciphertext || tag. */
    fun seal(key: ByteArray, plain: ByteArray, aad: ByteArray?): ByteArray = sealWithNonce(key, random(NONCE_LEN), plain, aad)

    /** Fixed nonce, for test vectors only (a nonce must never repeat under one key). */
    fun sealWithNonce(key: ByteArray, nonce: ByteArray, plain: ByteArray, aad: ByteArray?): ByteArray {
        require(key.size == KEY_LEN && nonce.size == NONCE_LEN)
        val c = Cipher.getInstance("AES/GCM/NoPadding")
        c.init(Cipher.ENCRYPT_MODE, SecretKeySpec(key, "AES"), GCMParameterSpec(TAG_LEN * 8, nonce))
        if (aad != null && aad.isNotEmpty()) c.updateAAD(aad)
        val ct = c.doFinal(plain)
        return nonce + ct
    }

    /** Reverses [seal]. Any change to nonce, ciphertext, tag or AAD throws [CryptoException]. */
    fun open(key: ByteArray, sealed: ByteArray, aad: ByteArray?): ByteArray {
        if (key.size != KEY_LEN || sealed.size < NONCE_LEN + TAG_LEN) throw CryptoException()
        return try {
            val c = Cipher.getInstance("AES/GCM/NoPadding")
            c.init(Cipher.DECRYPT_MODE, SecretKeySpec(key, "AES"), GCMParameterSpec(TAG_LEN * 8, sealed, 0, NONCE_LEN))
            if (aad != null && aad.isNotEmpty()) c.updateAAD(aad)
            c.doFinal(sealed, NONCE_LEN, sealed.size - NONCE_LEN)
        } catch (e: Exception) {
            throw CryptoException(e)
        }
    }

    // ---------- Vault Key wrapping ----------

    /** VK (32 bytes) wrapped by a KEK: 12 + 32 + 16 = 60 bytes. [aad] binds the wrap to its header. */
    fun wrap(kek: ByteArray, vk: ByteArray, aad: ByteArray): ByteArray {
        require(vk.size == KEY_LEN)
        return seal(kek, vk, aad)
    }

    fun unwrap(kek: ByteArray, wrapped: ByteArray, aad: ByteArray): ByteArray {
        if (wrapped.size != NONCE_LEN + KEY_LEN + TAG_LEN) throw CryptoException()
        val vk = open(kek, wrapped, aad)
        if (vk.size != KEY_LEN) { vk.fill(0); throw CryptoException() }
        return vk
    }

    // ---------- PBKDF2-HMAC-SHA256 (documented fallback KDF; HMAC over raw bytes so every platform agrees) ----------

    fun pbkdf2Sha256(password: ByteArray, salt: ByteArray, iterations: Int, outLen: Int): ByteArray {
        require(iterations >= 1 && outLen >= 1)
        val md = MessageDigest.getInstance("SHA-256")
        val block = 64
        var key = password
        if (key.size > block) key = md.digest(key)
        val ipad = ByteArray(block) { 0x36 }
        val opad = ByteArray(block) { 0x5c }
        for (i in key.indices) { ipad[i] = (ipad[i].toInt() xor key[i].toInt()).toByte(); opad[i] = (opad[i].toInt() xor key[i].toInt()).toByte() }
        if (key !== password) key.fill(0)
        fun hmac(msg: ByteArray): ByteArray {
            md.reset(); md.update(ipad); md.update(msg); val inner = md.digest()
            md.reset(); md.update(opad); md.update(inner); inner.fill(0)
            return md.digest()
        }
        val out = ByteArray(outLen)
        var blockIdx = 1
        var pos = 0
        while (pos < outLen) {
            val s = salt + byteArrayOf((blockIdx ushr 24).toByte(), (blockIdx ushr 16).toByte(), (blockIdx ushr 8).toByte(), blockIdx.toByte())
            var u = hmac(s)
            val t = u.copyOf()
            for (i in 2..iterations) {
                val nu = hmac(u); u.fill(0); u = nu
                for (j in t.indices) t[j] = (t[j].toInt() xor u[j].toInt()).toByte()
            }
            val n = minOf(32, outLen - pos)
            System.arraycopy(t, 0, out, pos, n)
            t.fill(0); u.fill(0)
            pos += n; blockIdx++
        }
        ipad.fill(0); opad.fill(0)
        return out
    }

    // ---------- calibration ----------

    /**
     * Picks t so one key derivation takes about [targetMs] on this phone (plan: 0.5 to 1 s), never below the floor.
     * Times one pass at the chosen memory and scales; the result is capped at 10 passes.
     */
    fun calibrate(targetMs: Long = 750, memKiB: Int = KdfParams.DEFAULT.m, clock: () -> Long = System::nanoTime): KdfParams {
        val pw = random(16); val salt = random(SALT_LEN)
        Argon2.id(pw, salt, memKiB, 1, 1).fill(0)        // warm-up (JIT)
        val t0 = clock()
        Argon2.id(pw, salt, memKiB, 1, 1).fill(0)
        val onePassMs = ((clock() - t0) / 1_000_000L).coerceAtLeast(1)
        pw.fill(0)
        // a very slow phone: even the minimum 2 passes would take over 2 s, so halve the memory (never below the floor)
        if (onePassMs * KdfParams.MIN_ARGON.t > 2000 && memKiB / 2 >= KdfParams.MIN_ARGON.m) return calibrate(targetMs, memKiB / 2, clock)
        val t = (targetMs / onePassMs).toInt().coerceIn(KdfParams.MIN_ARGON.t, 10)
        return KdfParams(KdfParams.ARGON2ID, maxOf(memKiB, KdfParams.MIN_ARGON.m), t, 1)
    }

    // ---------- helpers ----------

    /** UTF-8 bytes of a password held in a CharArray, without creating a String. The caller zeroes both. */
    fun utf8(chars: CharArray): ByteArray {
        val out = java.io.ByteArrayOutputStream(chars.size * 2)
        var i = 0
        while (i < chars.size) {
            var cp = chars[i].code
            if (Character.isHighSurrogate(chars[i]) && i + 1 < chars.size && Character.isLowSurrogate(chars[i + 1])) {
                cp = Character.toCodePoint(chars[i], chars[i + 1]); i++
            } else if (Character.isSurrogate(chars[i])) cp = 0xFFFD
            when {
                cp < 0x80 -> out.write(cp)
                cp < 0x800 -> { out.write(0xC0 or (cp shr 6)); out.write(0x80 or (cp and 0x3F)) }
                cp < 0x10000 -> { out.write(0xE0 or (cp shr 12)); out.write(0x80 or ((cp shr 6) and 0x3F)); out.write(0x80 or (cp and 0x3F)) }
                else -> { out.write(0xF0 or (cp shr 18)); out.write(0x80 or ((cp shr 12) and 0x3F)); out.write(0x80 or ((cp shr 6) and 0x3F)); out.write(0x80 or (cp and 0x3F)) }
            }
            i++
        }
        val b = out.toByteArray()
        // ByteArrayOutputStream keeps its own buffer; overwrite it before it is garbage
        out.reset(); repeat(b.size) { out.write(0) }
        return b
    }

    /** Constant-time comparison. */
    fun same(a: ByteArray, b: ByteArray): Boolean = MessageDigest.isEqual(a, b)
}

/**
 * The recovery key: 128 random bits shown once as a group code, e.g. `K7Q2-9XMB-...` (7 groups of 4).
 * Crockford Base32 (no I, L, O, U; those letters are read as 1, 1, 0, V) with a 10-bit checksum in the last two
 * characters, so a typo is caught before an expensive key derivation runs.
 */
object RecoveryKey {
    private const val ALPHA = "0123456789ABCDEFGHJKMNPQRSTVWXYZ"
    const val BYTES = 16

    fun newKey(): ByteArray = VaultCrypto.random(BYTES)

    fun encode(key: ByteArray): String {
        require(key.size == BYTES)
        val chars = StringBuilder()
        var acc = 0; var bits = 0
        for (b in key) {
            acc = (acc shl 8) or (b.toInt() and 0xFF); bits += 8
            while (bits >= 5) { bits -= 5; chars.append(ALPHA[(acc shr bits) and 31]) }
        }
        if (bits > 0) chars.append(ALPHA[(acc shl (5 - bits)) and 31])   // 128 bits -> 26 chars (last one holds 3 bits)
        val ck = checksum(key)
        chars.append(ALPHA[(ck shr 5) and 31]).append(ALPHA[ck and 31])
        return chars.chunked(4).joinToString("-")
    }

    /** Parses a typed code (case, spaces and dashes ignored). Returns null when it is malformed or the checksum fails. */
    fun decode(text: String): ByteArray? {
        val clean = StringBuilder()
        for (ch in text.uppercase()) {
            val c = when (ch) { 'I', 'L' -> '1'; 'O' -> '0'; 'U' -> 'V'; else -> ch }
            if (c == '-' || c == ' ' || c == '\n' || c == '\t') continue
            if (ALPHA.indexOf(c) < 0) return null
            clean.append(c)
        }
        if (clean.length != 28) return null
        val out = ByteArray(BYTES)
        var acc = 0; var bits = 0; var o = 0
        for (i in 0 until 26) {
            acc = (acc shl 5) or ALPHA.indexOf(clean[i]); bits += 5
            if (bits >= 8 && o < BYTES) { bits -= 8; out[o++] = (acc shr bits).toByte() }
            acc = acc and 0xFFFF
        }
        val ck = (ALPHA.indexOf(clean[26]) shl 5) or ALPHA.indexOf(clean[27])
        if (ck != checksum(out)) { out.fill(0); return null }
        return out
    }

    private fun checksum(key: ByteArray): Int {
        val d = MessageDigest.getInstance("SHA-256").digest(key)
        return ((d[0].toInt() and 0xFF) shl 2 or ((d[1].toInt() and 0xFF) ushr 6)) and 0x3FF
    }
}
