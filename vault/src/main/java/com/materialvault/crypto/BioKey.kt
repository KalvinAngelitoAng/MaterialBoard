package com.materialvault.crypto

import android.content.Context
import android.hardware.biometrics.BiometricManager
import android.hardware.biometrics.BiometricPrompt
import android.os.CancellationSignal
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyPermanentlyInvalidatedException
import android.security.keystore.KeyProperties
import android.security.keystore.StrongBoxUnavailableException
import java.nio.ByteBuffer
import java.security.KeyStore
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

/**
 * Biometric unlock: an AES-256 key in the Android Keystore wraps the Vault Key (bio.key).
 *  - every use needs a fresh Class 3 (Strong) biometric through BiometricPrompt + CryptoObject (timeout 0),
 *  - adding a fingerprint/face invalidates the key (setInvalidatedByBiometricEnrollment), so bio.key stops working
 *    and the master password is needed again,
 *  - StrongBox when the phone has it.
 * The key never leaves the secure hardware; bio.key is useless on another phone and is never exported.
 *
 * bio.key = "MVBK" | version(1) | ivLen(1) | iv | ciphertext+tag
 */
object BioKey {
    private const val ALIAS = "materialvault.bio.v1"
    private const val STORE = "AndroidKeyStore"

    fun available(ctx: Context): Boolean {
        val bm = ctx.getSystemService(BiometricManager::class.java) ?: return false
        return bm.canAuthenticate(BiometricManager.Authenticators.BIOMETRIC_STRONG) == BiometricManager.BIOMETRIC_SUCCESS
    }

    private fun keyStore() = KeyStore.getInstance(STORE).apply { load(null) }

    private fun key(): SecretKey? = keyStore().getKey(ALIAS, null) as? SecretKey

    private fun createKey(ctx: Context): SecretKey {
        fun spec(strongBox: Boolean) = KeyGenParameterSpec.Builder(ALIAS, KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT)
            .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
            .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
            .setKeySize(256)
            .setUserAuthenticationRequired(true)
            .setUserAuthenticationParameters(0, KeyProperties.AUTH_BIOMETRIC_STRONG)
            .setInvalidatedByBiometricEnrollment(true)
            .setIsStrongBoxBacked(strongBox)
            .build()
        val kg = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, STORE)
        val hasStrongBox = ctx.packageManager.hasSystemFeature("android.hardware.strongbox_keystore")
        if (hasStrongBox) {
            try { kg.init(spec(true)); return kg.generateKey() } catch (e: StrongBoxUnavailableException) { }
        }
        kg.init(spec(false))
        return kg.generateKey()
    }

    /** Removes the Keystore key (biometric turned off, or invalidated). The caller deletes bio.key. */
    fun delete() { try { keyStore().deleteEntry(ALIAS) } catch (e: Exception) { } }

    /** A cipher ready to encrypt the VK once the user authenticates. A new key replaces any old one. */
    fun encryptCipher(ctx: Context): Cipher {
        delete()
        val k = createKey(ctx)
        return Cipher.getInstance("AES/GCM/NoPadding").apply { init(Cipher.ENCRYPT_MODE, k) }
    }

    /**
     * A cipher ready to decrypt [blob] once the user authenticates, or null when the key is gone or was invalidated
     * by a new fingerprint (then both the key and bio.key must be deleted).
     */
    fun decryptCipher(blob: ByteArray): Cipher? {
        val (iv, _) = parse(blob) ?: return null
        val k = key() ?: return null
        return try {
            Cipher.getInstance("AES/GCM/NoPadding").apply { init(Cipher.DECRYPT_MODE, k, GCMParameterSpec(128, iv)) }
        } catch (e: KeyPermanentlyInvalidatedException) {
            delete(); null
        } catch (e: Exception) { null }
    }

    /** After authentication: encrypt the VK into a bio.key blob. */
    fun seal(c: Cipher, vk: ByteArray): ByteArray {
        val ct = c.doFinal(vk)
        val iv = c.iv
        return ByteBuffer.allocate(6 + iv.size + ct.size).put("MVBK".toByteArray()).put(1).put(iv.size.toByte()).put(iv).put(ct).array()
    }

    /** After authentication: the VK from a bio.key blob. */
    fun open(c: Cipher, blob: ByteArray): ByteArray {
        val (_, ct) = parse(blob) ?: throw CryptoException()
        return try { c.doFinal(ct) } catch (e: Exception) { throw CryptoException(e) }
    }

    private fun parse(b: ByteArray): Pair<ByteArray, ByteArray>? {
        if (b.size < 6 || String(b, 0, 4) != "MVBK" || b[4].toInt() != 1) return null
        val n = b[5].toInt() and 0xFF
        if (n < 12 || b.size < 6 + n + 17) return null
        return b.copyOfRange(6, 6 + n) to b.copyOfRange(6 + n, b.size)
    }

    /** Shows the system biometric sheet for [cipher]. [onFallback] = user chose the master password or gave up. */
    fun prompt(ctx: Context, title: String, subtitle: String?, cipher: Cipher,
               onOk: (Cipher) -> Unit, onFallback: () -> Unit, onError: (String) -> Unit): CancellationSignal {
        val cancel = CancellationSignal()
        val exec = ctx.mainExecutor
        val b = BiometricPrompt.Builder(ctx)
            .setTitle(title)
            .setAllowedAuthenticators(BiometricManager.Authenticators.BIOMETRIC_STRONG)
            .setConfirmationRequired(false)
            .setNegativeButton("Pakai master password", exec) { _, _ -> onFallback() }
        if (subtitle != null) b.setSubtitle(subtitle)
        b.build().authenticate(BiometricPrompt.CryptoObject(cipher), cancel, exec, object : BiometricPrompt.AuthenticationCallback() {
            override fun onAuthenticationSucceeded(r: BiometricPrompt.AuthenticationResult) {
                val c = r.cryptoObject?.cipher
                if (c != null) onOk(c) else onError("Sidik jari tidak menghasilkan kunci")
            }
            override fun onAuthenticationError(code: Int, msg: CharSequence) {
                if (code == BiometricPrompt.BIOMETRIC_ERROR_USER_CANCELED || code == BiometricPrompt.BIOMETRIC_ERROR_CANCELED) onFallback()
                else onError(msg.toString())
            }
        })
        return cancel
    }
}
