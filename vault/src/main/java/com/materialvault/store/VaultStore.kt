package com.materialvault.store

import com.materialvault.crypto.CryptoException
import com.materialvault.crypto.KdfParams
import com.materialvault.crypto.RecoveryKey
import com.materialvault.crypto.VaultCrypto
import java.io.File

/**
 * The vault on disk plus, while open, the Vault Key and the decrypted document. Plain JVM code (java.io only), so all of
 * it runs in the JVM tests; the Android parts (timers, screen-off, Keystore) live in VaultSession / BioKey.
 *
 * Thread safety: every method is synchronized on the store. Key derivation is slow (about 0.5 to 1 s), so callers run
 * unlock / create / password changes off the main thread.
 *
 * Memory: the VK is a ByteArray zeroed on [lock]. Entry strings cannot be wiped (JVM strings are immutable); they
 * become unreachable on lock. This is the limit the plan states openly.
 */
class VaultStore(val dir: File, private val clock: () -> Long = System::currentTimeMillis) {
    val file get() = File(dir, VaultFile.NAME)
    val bioFile get() = File(dir, VaultFile.BIO_NAME)

    private var vk: ByteArray? = null
    private var header: VaultHeader? = null
    private var docRef: VaultDoc? = null
    private var lastActivity = 0L
    private val listeners = ArrayList<(Boolean) -> Unit>()

    /** Set after unlocking with the recovery key: the UI must ask for a new master password before anything else. */
    @Volatile var needsNewPassword = false
        private set

    val isOpen: Boolean @Synchronized get() = vk != null
    val doc: VaultDoc @Synchronized get() = docRef ?: throw IllegalStateException("vault is locked")
    val kdf: KdfParams? @Synchronized get() = header?.kdf ?: if (file.exists()) runCatching { VaultFile.parseHeader(file.readBytes()).kdf }.getOrNull() else null
    val hasRecovery: Boolean @Synchronized get() = header?.hasRecovery ?: runCatching { VaultFile.parseHeader(file.readBytes()).hasRecovery }.getOrDefault(false)

    fun exists() = file.exists()

    @Synchronized fun addListener(l: (Boolean) -> Unit) { listeners.add(l) }
    @Synchronized fun removeListener(l: (Boolean) -> Unit) { listeners.remove(l) }
    private fun notifyState() { val open = vk != null; for (l in listeners.toList()) l(open) }

    // ---------- create / unlock / lock ----------

    /**
     * Creates a new vault. [password] is zeroed by this call. Returns the recovery code to show once, or null.
     * [kdf] must meet the floor unless [allowWeakKdf] (tests only).
     */
    @Synchronized
    fun create(password: CharArray, kdf: KdfParams, withRecovery: Boolean, allowWeakKdf: Boolean = false): String? {
        check(!file.exists()) { "vault already exists" }
        require(allowWeakKdf || kdf.meetsFloor()) { "KDF parameters below the floor" }
        dir.mkdirs()
        val newVk = VaultCrypto.random(VaultCrypto.KEY_LEN)
        val pw = VaultCrypto.utf8(password)
        password.fill('\u0000')
        var h = try { VaultFile.passwordHeader(newVk, pw, kdf) } finally { pw.fill(0) }
        var code: String? = null
        if (withRecovery) {
            val rk = RecoveryKey.newKey()
            h = VaultFile.withRecovery(h, newVk, rk)
            code = RecoveryKey.encode(rk)
            rk.fill(0)
        }
        val d = VaultDoc()
        VaultFile.writeAtomic(file, VaultFile.seal(h, newVk, d))
        setOpen(newVk, h, d)
        return code
    }

    /**
     * Opens with the master password ([password] is zeroed). If the stored KDF parameters are weaker than [target], the
     * VK is re-wrapped with [target] right away (transparent rehash). Throws [CryptoException] on a wrong password.
     */
    @Synchronized
    fun unlockWithPassword(password: CharArray, target: KdfParams? = null) {
        val bytes = file.readBytes()
        val pw = VaultCrypto.utf8(password)
        password.fill('\u0000')
        try {
            val o = VaultFile.openWithPassword(bytes, pw)
            setOpen(o.vk, o.header, o.doc)
            if (target != null && target.meetsFloor() && !o.header.kdf.atLeast(target)) {
                header = VaultFile.passwordHeader(o.vk, pw, target, o.header)
                saveLocked()
            } else if (o.header.version < VaultFile.VERSION) {
                header = o.header.with(version = VaultFile.VERSION)
                saveLocked()
            }
        } finally {
            pw.fill(0)
        }
    }

    /** Opens with the recovery code; afterwards [needsNewPassword] is true until [changePassword] runs. */
    @Synchronized
    fun unlockWithRecovery(code: String) {
        val rk = RecoveryKey.decode(code) ?: throw CryptoException()
        try {
            val o = VaultFile.openWithRecovery(file.readBytes(), rk)
            setOpen(o.vk, o.header, o.doc)
            needsNewPassword = true
        } finally {
            rk.fill(0)
        }
    }

    /** Opens with a VK released by the biometric Keystore key. A stale bio.key (VK changed) is deleted. */
    @Synchronized
    fun unlockWithVk(key: ByteArray) {
        try {
            val o = VaultFile.openWithVk(file.readBytes(), key.copyOf())
            setOpen(o.vk, o.header, o.doc)
        } catch (e: CryptoException) {
            deleteBio()
            throw e
        } finally {
            key.fill(0)
        }
    }

    private fun setOpen(k: ByteArray, h: VaultHeader, d: VaultDoc) {
        vk?.let { if (it !== k) it.fill(0) }
        vk = k; header = h; docRef = d
        lastActivity = clock()
        notifyState()
    }

    /** Zeroes the VK and drops the document. Safe to call when already locked. */
    @Synchronized
    fun lock() {
        val was = vk != null
        vk?.fill(0)
        vk = null
        docRef = null
        needsNewPassword = false
        if (was) notifyState()
    }

    // ---------- inactivity ----------

    @Synchronized fun touch() { if (vk != null) lastActivity = clock() }

    /** Locks when nothing happened for [timeoutMs]. 0 = lock at once. Returns true if it locked. */
    @Synchronized
    fun lockIfIdle(timeoutMs: Long): Boolean {
        if (vk == null) return false
        if (clock() - lastActivity >= timeoutMs) { lock(); return true }
        return false
    }

    fun idleFor(): Long = synchronized(this) { clock() - lastActivity }

    // ---------- changes ----------

    /** Applies [block] to the document and saves. Nothing is saved if [block] throws. */
    @Synchronized
    fun <T> edit(block: (VaultDoc, Long) -> T): T {
        val d = doc
        val snapshot = d.entries.toList() to d.settings
        val r = try { block(d, clock()) } catch (e: Exception) { d.replaceAll(snapshot.first); d.settings = snapshot.second; throw e }
        saveLocked()
        lastActivity = clock()
        return r
    }

    private fun saveLocked() {
        val k = vk ?: throw IllegalStateException("vault is locked")
        VaultFile.writeAtomic(file, VaultFile.seal(header!!, k, docRef!!))
    }

    /** New master password: only the VK wrap changes (plus a fresh body nonce), the entries are not re-keyed. */
    @Synchronized
    fun changePassword(newPassword: CharArray, kdf: KdfParams, allowWeakKdf: Boolean = false) {
        require(allowWeakKdf || kdf.meetsFloor()) { "KDF parameters below the floor" }
        val k = vk ?: throw IllegalStateException("vault is locked")
        val pw = VaultCrypto.utf8(newPassword)
        newPassword.fill('\u0000')
        try {
            header = VaultFile.passwordHeader(k, pw, kdf, header)
        } finally {
            pw.fill(0)
        }
        saveLocked()
        needsNewPassword = false
    }

    /** Checks the master password without changing state (for "show password" re-prompts and dangerous settings). */
    @Synchronized
    fun verifyPassword(password: CharArray): Boolean {
        val pw = VaultCrypto.utf8(password)
        password.fill('\u0000')
        return try { VaultFile.openWithPassword(file.readBytes(), pw).vk.fill(0); true } catch (e: CryptoException) { false } finally { pw.fill(0) }
    }

    /** Turns the recovery key on (returns the new code to show once) or off (returns null). A new code replaces the old one. */
    @Synchronized
    fun setRecovery(enabled: Boolean): String? {
        val k = vk ?: throw IllegalStateException("vault is locked")
        var code: String? = null
        header = if (enabled) {
            val rk = RecoveryKey.newKey()
            code = RecoveryKey.encode(rk)
            VaultFile.withRecovery(header!!, k, rk).also { rk.fill(0) }
        } else VaultFile.withoutRecovery(header!!)
        saveLocked()
        return code
    }

    // ---------- biometric blob (VK wrapped by the Keystore; never exported) ----------

    @Synchronized fun vkCopy(): ByteArray = (vk ?: throw IllegalStateException("vault is locked")).copyOf()
    fun hasBio() = bioFile.exists()
    @Synchronized fun writeBio(blob: ByteArray) = VaultFile.writeAtomic(bioFile, blob)
    fun readBio(): ByteArray? = if (bioFile.exists()) bioFile.readBytes() else null
    fun deleteBio() { bioFile.delete() }

    // ---------- backup ----------

    /** The encrypted file as it is on disk (bio.key is never included). Opens with the master password or recovery key. */
    @Synchronized
    fun exportBytes(): ByteArray {
        val k = vk ?: throw IllegalStateException("vault is locked")
        docRef!!.settings = docRef!!.settings.copy(lastExportAt = clock())
        VaultFile.writeAtomic(file, VaultFile.seal(header!!, k, docRef!!))
        return file.readBytes()
    }

    /**
     * Reads another .mvlt with its own master password (or recovery code if [password] is null and [recovery] set).
     * merge = true: same id keeps the newer updatedAt, new ids are added. merge = false: replace all entries.
     * The current vault keeps its own keys and password either way. Returns (added, updated).
     */
    @Synchronized
    fun importVault(bytes: ByteArray, password: CharArray?, recovery: String? = null, merge: Boolean): Pair<Int, Int> {
        check(vk != null) { "vault is locked" }
        val opened = if (password != null) {
            val pw = VaultCrypto.utf8(password); password.fill('\u0000')
            try { VaultFile.openWithPassword(bytes, pw) } finally { pw.fill(0) }
        } else {
            val rk = RecoveryKey.decode(recovery ?: "") ?: throw CryptoException()
            try { VaultFile.openWithRecovery(bytes, rk) } finally { rk.fill(0) }
        }
        opened.vk.fill(0)
        return edit { d, _ ->
            if (merge) d.merge(opened.doc.entries)
            else { val n = opened.doc.entries.size; d.replaceAll(opened.doc.entries); n to 0 }
        }
    }

    /** Adds entries (CSV import). Returns how many were added. */
    fun addAll(entries: List<Entry>): Int = edit { d, now -> entries.forEach { d.put(it, now) }; entries.size }

    /** Wipes the vault from this phone (and bio.key). Used by "hapus brankas" in settings. */
    @Synchronized
    fun destroy() {
        lock()
        file.delete(); deleteBio(); File(dir, VaultFile.NAME + ".tmp").delete()
    }
}

/**
 * Wrong-password backoff (plan: after 5 wrong tries wait 30 s, then 1 min, then 5 min). Pure function so it is tested;
 * the counter and time are kept in VaultPrefs.
 */
object Lockout {
    const val FREE_TRIES = 5

    /** Milliseconds to wait after [failures] consecutive wrong attempts. */
    fun delayAfter(failures: Int): Long = when {
        failures < FREE_TRIES -> 0L
        failures == FREE_TRIES -> 30_000L
        failures == FREE_TRIES + 1 -> 60_000L
        else -> 300_000L
    }
}
