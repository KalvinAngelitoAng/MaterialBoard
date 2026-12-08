package com.materialvault.store

import com.materialvault.crypto.CryptoException
import com.materialvault.crypto.KdfParams
import com.materialvault.crypto.VaultCrypto
import java.io.File
import java.io.FileOutputStream
import java.io.IOException
import java.nio.ByteBuffer

/** The file was written by a newer materialVault. Not secret, so it gets its own message. */
class NewerVersionException(v: Int) : Exception("Brankas ini dibuat oleh versi materialVault yang lebih baru (format $v). Perbarui aplikasinya.")

/**
 * `vault.mvlt`, format version 1. All integers big-endian.
 *
 *   off  size  field
 *   0    4     magic "MVLT"
 *   4    2     format version (1)
 *   6    1     flags: bit 0 = recovery wrap present (other bits must be 0)
 *   7    1     KDF id (1 = Argon2id, 2 = PBKDF2-HMAC-SHA256)
 *   8    4     m  (Argon2id: memory KiB; PBKDF2: 0)
 *   12   4     t  (Argon2id: passes;     PBKDF2: iterations)
 *   16   4     p  (Argon2id: lanes;      PBKDF2: 0)
 *   20   16    salt for the master password
 *   36   60    VK wrapped by the password KEK: nonce(12) | ciphertext(32) | tag(16)
 *   96   76    only if flags bit 0: recovery salt(16) | nonce(12) | ciphertext(32) | tag(16)
 *   ..         body: nonce(12) | AES-256-GCM(VK, JSON) | tag(16), AAD = every header byte before it
 *
 * Wrap AADs: the password wrap is bound to "MVLT-pw" | bytes 7..36 (KDF id, m, t, p, salt), so changing the KDF
 * parameters or salt breaks it; the recovery wrap is bound to "MVLT-rk" | recovery salt. Neither includes the format
 * version, so a later version can upgrade the file without the keys.
 *
 * The recovery KEK always uses [RECOVERY_KDF]: the recovery key is 128 random bits, so it does not need the per-phone
 * tuning, and keeping it fixed means a rehash of the master password never strands the recovery wrap.
 *
 * Difference from the plan's table: one flags byte at offset 6 says whether the recovery wrap is there.
 */
class VaultHeader(
    val version: Int,
    val kdf: KdfParams,
    val salt: ByteArray,
    val pwWrap: ByteArray,
    val recSalt: ByteArray?,
    val recWrap: ByteArray?,
) {
    val hasRecovery get() = recWrap != null

    fun bytes(): ByteArray {
        val bb = ByteBuffer.allocate(size())
        bb.put(VaultFile.MAGIC)
        bb.putShort(version.toShort())
        bb.put((if (hasRecovery) 1 else 0).toByte())
        bb.put(kdfBlock())
        bb.put(pwWrap)
        if (hasRecovery) { bb.put(recSalt!!); bb.put(recWrap!!) }
        return bb.array()
    }

    fun size() = VaultFile.FIXED_HEADER + if (hasRecovery) VaultFile.RECOVERY_LEN else 0

    /** KDF id, m, t, p, salt: 29 bytes. */
    private fun kdfBlock(): ByteArray = ByteBuffer.allocate(29).put(kdf.id.toByte()).putInt(kdf.m).putInt(kdf.t).putInt(kdf.p).put(salt).array()

    fun passwordAad(): ByteArray = "MVLT-pw".toByteArray() + kdfBlock()

    fun with(kdf: KdfParams = this.kdf, salt: ByteArray = this.salt, pwWrap: ByteArray = this.pwWrap,
             recSalt: ByteArray? = this.recSalt, recWrap: ByteArray? = this.recWrap, version: Int = this.version) =
        VaultHeader(version, kdf, salt, pwWrap, recSalt, recWrap)

    companion object {
        fun recoveryAad(recSalt: ByteArray): ByteArray = "MVLT-rk".toByteArray() + recSalt
    }
}

object VaultFile {
    val MAGIC = byteArrayOf('M'.code.toByte(), 'V'.code.toByte(), 'L'.code.toByte(), 'T'.code.toByte())
    const val VERSION = 1
    const val FIXED_HEADER = 96
    const val RECOVERY_LEN = 76
    const val NAME = "vault.mvlt"
    const val BIO_NAME = "bio.key"

    val RECOVERY_KDF = KdfParams(KdfParams.ARGON2ID, 32 * 1024, 2, 1)

    class Opened(val header: VaultHeader, val vk: ByteArray, val doc: VaultDoc)

    /** Reads the header. Anything malformed is a [CryptoException] (same as a wrong password). */
    fun parseHeader(file: ByteArray): VaultHeader {
        if (file.size < FIXED_HEADER + 28) throw CryptoException()
        for (i in 0..3) if (file[i] != MAGIC[i]) throw CryptoException()
        val bb = ByteBuffer.wrap(file)
        bb.position(4)
        val version = bb.short.toInt() and 0xFFFF
        if (version > VERSION) throw NewerVersionException(version)
        if (version < 1) throw CryptoException()
        val flags = bb.get().toInt() and 0xFF
        if (flags and 0xFE != 0) throw CryptoException()
        val kdf = KdfParams(bb.get().toInt() and 0xFF, bb.int, bb.int, bb.int)
        if (!kdf.withinBounds()) throw CryptoException()
        val salt = ByteArray(16).also { bb.get(it) }
        val pw = ByteArray(60).also { bb.get(it) }
        var rs: ByteArray? = null; var rw: ByteArray? = null
        if (flags and 1 != 0) {
            if (file.size < FIXED_HEADER + RECOVERY_LEN + 28) throw CryptoException()
            rs = ByteArray(16).also { bb.get(it) }
            rw = ByteArray(60).also { bb.get(it) }
        }
        return VaultHeader(version, kdf, salt, pw, rs, rw)
    }

    /** Encrypts [doc] under [vk] behind [header]. A fresh body nonce on every call. */
    fun seal(header: VaultHeader, vk: ByteArray, doc: VaultDoc): ByteArray {
        val hb = header.bytes()
        val json = Json.write(doc.toJson()).toByteArray(Charsets.UTF_8)
        try {
            return hb + VaultCrypto.seal(vk, json, hb)
        } finally {
            json.fill(0)
        }
    }

    /** Decrypts the body with a known VK (biometric unlock, or after unwrapping). */
    fun openWithVk(file: ByteArray, vk: ByteArray): Opened {
        val h = parseHeader(file)
        val hs = h.size()
        val body = VaultCrypto.open(vk, file.copyOfRange(hs, file.size), file.copyOf(hs))
        try {
            val doc = try { VaultDoc.fromJson(String(body, Charsets.UTF_8)) } catch (e: Json.ParseException) {
                // authenticated but unparsable: only a newer schema gets here in practice
                if (e.message?.contains("newer") == true) throw NewerVersionException(VERSION + 1)
                throw CryptoException(e)
            }
            return Opened(h, vk, doc)
        } finally {
            body.fill(0)
        }
    }

    fun openWithPassword(file: ByteArray, password: ByteArray): Opened {
        val h = parseHeader(file)
        val kek = VaultCrypto.deriveKey(password, h.salt, h.kdf)
        val vk = try { VaultCrypto.unwrap(kek, h.pwWrap, h.passwordAad()) } finally { kek.fill(0) }
        return try { openWithVk(file, vk) } catch (e: Exception) { vk.fill(0); throw e }
    }

    fun openWithRecovery(file: ByteArray, recoveryKey: ByteArray): Opened {
        val h = parseHeader(file)
        if (!h.hasRecovery) throw CryptoException()
        val kek = VaultCrypto.deriveKey(recoveryKey, h.recSalt!!, RECOVERY_KDF)
        val vk = try { VaultCrypto.unwrap(kek, h.recWrap!!, VaultHeader.recoveryAad(h.recSalt)) } finally { kek.fill(0) }
        return try { openWithVk(file, vk) } catch (e: Exception) { vk.fill(0); throw e }
    }

    /** A new header with VK wrapped under [password] (fresh salt). Keeps the recovery wrap of [old], if any. */
    fun passwordHeader(vk: ByteArray, password: ByteArray, kdf: KdfParams, old: VaultHeader? = null): VaultHeader {
        val salt = VaultCrypto.random(16)
        val probe = VaultHeader(VERSION, kdf, salt, ByteArray(60), old?.recSalt, old?.recWrap)
        val kek = VaultCrypto.deriveKey(password, salt, kdf)
        try {
            return probe.with(pwWrap = VaultCrypto.wrap(kek, vk, probe.passwordAad()), version = VERSION)
        } finally {
            kek.fill(0)
        }
    }

    /** Adds (or replaces) the recovery wrap. */
    fun withRecovery(h: VaultHeader, vk: ByteArray, recoveryKey: ByteArray): VaultHeader {
        val rs = VaultCrypto.random(16)
        val kek = VaultCrypto.deriveKey(recoveryKey, rs, RECOVERY_KDF)
        try {
            return h.with(recSalt = rs, recWrap = VaultCrypto.wrap(kek, vk, VaultHeader.recoveryAad(rs)))
        } finally {
            kek.fill(0)
        }
    }

    fun withoutRecovery(h: VaultHeader) = h.with(recSalt = null, recWrap = null)

    /**
     * Atomic replace: write a temp file, fsync it, rename over the target (same pattern as materialBoard's learning
     * data). A crash leaves either the old file or the new one, never half of each.
     */
    fun writeAtomic(target: File, data: ByteArray) {
        val tmp = File(target.parentFile, target.name + ".tmp")
        FileOutputStream(tmp).use { out ->
            out.write(data)
            out.flush()
            out.fd.sync()
        }
        if (!tmp.renameTo(target)) {
            tmp.delete()
            throw IOException("could not replace ${target.name}")
        }
    }
}
