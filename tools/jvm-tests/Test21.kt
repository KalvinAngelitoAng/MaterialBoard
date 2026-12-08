import com.materialvault.crypto.*
import java.io.File

/**
 * materialVault M1: AES-256-GCM (NIST / McGrew-Viega vectors and OpenSSL cross-check), VK wrap/unwrap, PBKDF2
 * (RFC 7914 + hashlib), nonce uniqueness over 100,000 writes, recovery-key encoding.
 *
 *   kotlinc -d testout21 $(find vault/src/main/java/com/materialvault/crypto -name '*.kt') tools/jvm-tests/Test21.kt
 *   java -cp testout21:kotlin-stdlib.jar Test21Kt
 */
fun main() {
    var fails = 0
    fun check(n: String, ok: Boolean, x: String = "") { if (!ok) fails++; println((if (ok) "PASS " else "FAIL ") + n + (if (x.isEmpty()) "" else "  [$x]")) }
    fun hex(b: ByteArray) = b.joinToString("") { "%02x".format(it) }
    fun unhex(s: String): ByteArray = if (s == "-") ByteArray(0) else ByteArray(s.length / 2) { s.substring(2 * it, 2 * it + 2).toInt(16).toByte() }
    fun fails(b: () -> Unit) = try { b(); false } catch (e: CryptoException) { true }

    // ---- GCM spec test cases 13-16 (AES-256), values from the GCM specification
    val z32 = ByteArray(32); val z12 = ByteArray(12)
    check("GCM TC13 (empty)", hex(VaultCrypto.sealWithNonce(z32, z12, ByteArray(0), null).copyOfRange(12, 28)) == "530f8afbc74536b9a963b4f1c4cb738b")
    check("GCM TC14", hex(VaultCrypto.sealWithNonce(z32, z12, ByteArray(16), null).copyOfRange(12, 44)) ==
        "cea7403d4d606b6e074ec5d3baf39d18d0d1c8a799996bf0265b98b5d48ab919")
    val k15 = unhex("feffe9928665731c6d6a8f9467308308feffe9928665731c6d6a8f9467308308"); val iv15 = unhex("cafebabefacedbaddecaf888")
    val p15 = unhex("d9313225f88406e5a55909c5aff5269a86a7a9531534f7da2e4c303d8a318a721c3c0c95956809532fcf0e2449a6b525b16aedf5aa0de657ba637b391aafd255")
    val s15 = VaultCrypto.sealWithNonce(k15, iv15, p15, null)
    check("GCM TC15", hex(s15).endsWith("898015adb094dac5d93471bdec1a502270e3cc6c") && hex(s15).startsWith("cafebabefacedbaddecaf888522dc1f0"))
    val aad16 = unhex("feedfacedeadbeeffeedfacedeadbeefabaddad2")
    val s16 = VaultCrypto.sealWithNonce(k15, iv15, p15.copyOf(60), aad16)
    check("GCM TC16 (with AAD)", hex(s16) == "cafebabefacedbaddecaf888" +
        "522dc1f099567d07f47f37a32a84427d643a8cdcbfe5c0c97598a2bd2555d1aa8cb08e48590dbb3da7b08b1056828838c5f61e6393ba7a0abcc9f662" +
        "76fc6ece0f4e1768cddf8853bb2d551b")
    check("GCM TC16 opens", hex(VaultCrypto.open(k15, s16, aad16)) == hex(p15.copyOf(60)))

    // ---- OpenSSL cross-check
    var gOk = 0; var gN = 0; var pOk = 0; var pN = 0
    val f = File("tools/vault/testdata/crosscheck.tsv")
    if (f.exists()) for (line in f.readLines()) {
        val c = line.split('\t')
        when (c[0]) {
            "gcm" -> {
                gN++
                val aad = unhex(c[3]).takeIf { it.isNotEmpty() }
                val sealed = VaultCrypto.sealWithNonce(unhex(c[1]), unhex(c[2]), unhex(c[4]), aad)
                val back = VaultCrypto.open(unhex(c[1]), sealed, aad)
                if (hex(sealed) == c[2] + c[5] && hex(back) == (if (c[4] == "-") "" else c[4])) gOk++ else println("   gcm mismatch: ${line.take(60)}")
            }
            "pbkdf2" -> {
                pN++
                if (hex(VaultCrypto.pbkdf2Sha256(unhex(c[2]), unhex(c[3]), c[1].toInt(), c[4].toInt())) == c[5]) pOk++ else println("   pbkdf2 mismatch: ${line.take(60)}")
            }
        }
    }
    check("AES-GCM equals OpenSSL on all vectors", gN >= 40 && gOk == gN, "$gOk/$gN")
    check("PBKDF2 equals hashlib (incl. RFC 7914 vector)", pN >= 21 && pOk == pN, "$pOk/$pN")
    check("RFC 7914 PBKDF2-HMAC-SHA256(passwd, salt, 1)", hex(VaultCrypto.pbkdf2Sha256("passwd".toByteArray(), "salt".toByteArray(), 1, 64)) ==
        "55ac046e56e3089fec1691c22544b605f94185216dde0465e68b9d57c20dacbc49ca9cccf179b645991664b39d77ef317c71b845b1e30bd509112041d3a19783")

    // ---- authentication: any change fails, with the one generic exception
    val key = VaultCrypto.random(32); val aad = "MVLT header".toByteArray()
    val sealed = VaultCrypto.seal(key, "rahasia".toByteArray(), aad)
    var allFail = true
    for (bit in 0 until sealed.size * 8) {
        val t = sealed.copyOf(); t[bit / 8] = (t[bit / 8].toInt() xor (1 shl (bit % 8))).toByte()
        if (!fails { VaultCrypto.open(key, t, aad) }) allFail = false
    }
    check("every flipped bit (nonce, ciphertext, tag) is rejected", allFail, "${sealed.size * 8} bits")
    check("changed AAD is rejected", fails { VaultCrypto.open(key, sealed, "MVLT headeR".toByteArray()) })
    check("wrong key is rejected", fails { VaultCrypto.open(VaultCrypto.random(32), sealed, aad) })
    check("truncated input is rejected", fails { VaultCrypto.open(key, sealed.copyOf(20), aad) })
    val msgWrong = try { VaultCrypto.open(VaultCrypto.random(32), sealed, aad); "" } catch (e: CryptoException) { e.message }
    val msgBroken = try { VaultCrypto.open(key, sealed.copyOf(5), aad); "" } catch (e: CryptoException) { e.message }
    check("wrong key and damaged data give the same message", msgWrong == msgBroken, "$msgWrong")

    // ---- VK wrap/unwrap
    val vk = VaultCrypto.random(32); val kek = VaultCrypto.random(32)
    val w = VaultCrypto.wrap(kek, vk, aad)
    check("wrapped VK is 60 bytes", w.size == 60)
    check("unwrap returns the VK", VaultCrypto.same(VaultCrypto.unwrap(kek, w, aad), vk))
    check("unwrap with other KEK fails", fails { VaultCrypto.unwrap(VaultCrypto.random(32), w, aad) })
    check("unwrap bound to its header", fails { VaultCrypto.unwrap(kek, w, "other".toByteArray()) })

    // ---- nonces never repeat in 100,000 writes
    val seen = HashSet<String>()
    var dup = false
    repeat(100_000) { if (!seen.add(hex(VaultCrypto.seal(key, ByteArray(1), null).copyOf(12)))) dup = true }
    check("no repeated nonce in 100,000 writes", !dup && seen.size == 100_000)

    // ---- UTF-8 of a CharArray equals String.toByteArray (incl. emoji and lone surrogate replacement)
    val samples = listOf("", "abc", "sandi-ÄÖÜ-ß", "日本語パス", "kucing🐈‍⬛", "naïve café")
    check("CharArray UTF-8 matches Java's encoder", samples.all { VaultCrypto.utf8(it.toCharArray()).contentEquals(it.toByteArray(Charsets.UTF_8)) })
    check("lone surrogate becomes U+FFFD", VaultCrypto.utf8(charArrayOf('a', '\uD800', 'b')).contentEquals("a\uFFFDb".toByteArray(Charsets.UTF_8)))

    // ---- recovery key
    val rk = RecoveryKey.newKey()
    val code = RecoveryKey.encode(rk)
    check("recovery code is 7 groups of 4", Regex("^([0-9A-Z]{4}-){6}[0-9A-Z]{4}$").matches(code), code)
    check("recovery code round-trips", RecoveryKey.decode(code)?.contentEquals(rk) == true)
    check("lower case, spaces, O/I/L read as 0/1/1", RecoveryKey.decode(code.lowercase().replace("-", " ").replace('0', 'o').replace('1', 'l'))?.contentEquals(rk) == true)
    var caught = 0; var tries = 0
    val alpha = "0123456789ABCDEFGHJKMNPQRSTVWXYZ"
    for (pos in code.indices) {
        if (code[pos] == '-') continue
        for (rep in alpha) {
            if (rep == code[pos]) continue
            tries++
            if (RecoveryKey.decode(code.substring(0, pos) + rep + code.substring(pos + 1)) == null) caught++
        }
    }
    check("checksum catches nearly every single-character typo", caught >= tries * 0.99, "$caught/$tries")
    check("garbage rejected", RecoveryKey.decode("hello") == null && RecoveryKey.decode("") == null)
    var allRt = true
    repeat(2000) { val k = RecoveryKey.newKey(); if (RecoveryKey.decode(RecoveryKey.encode(k))?.contentEquals(k) != true) allRt = false }
    check("2000 random recovery keys round-trip", allRt)

    println(if (fails == 0) "ALL GCM/WRAP/PBKDF2 TESTS PASSED" else "$fails FAILED")
    if (fails != 0) System.exit(1)
}
