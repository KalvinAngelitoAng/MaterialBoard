import com.materialvault.crypto.*
import java.io.File

/**
 * materialVault M1: BLAKE2b (RFC 7693) and Argon2 (RFC 9106). Every expected value comes from outside the Kotlin code:
 * the RFC texts and tools/vault/testdata/crosscheck.tsv (reference C implementations, see tools/vault/make_vectors.py).
 *
 *   kotlinc -d testout20 $(find vault/src/main/java/com/materialvault/crypto -name '*.kt') tools/jvm-tests/Test20.kt
 *   java -cp testout20:kotlin-stdlib.jar Test20Kt
 */
fun main() {
    var fails = 0
    fun check(n: String, ok: Boolean, x: String = "") { if (!ok) fails++; println((if (ok) "PASS " else "FAIL ") + n + (if (x.isEmpty()) "" else "  [$x]")) }
    fun hex(b: ByteArray) = b.joinToString("") { "%02x".format(it) }
    fun unhex(s: String): ByteArray = if (s == "-") ByteArray(0) else ByteArray(s.length / 2) { s.substring(2 * it, 2 * it + 2).toInt(16).toByte() }

    // ---- RFC 7693 appendix A: BLAKE2b-512("abc")
    check("RFC 7693 BLAKE2b-512(\"abc\")", hex(Blake2b.hash(64, "abc".toByteArray())) ==
        "ba80a53f981c4d0d6a2797b69f12f6e94c212f14685ac4b74b12bb6fdbffa2d17d87c5392aab792dc252d5de4533cc9518d38aa8dbf1925ab92386edd4009923")

    // ---- RFC 9106 section 5 (copied from the RFC text): m=32 KiB, t=3, p=4, T=32, with secret and associated data
    val pwd = ByteArray(32) { 1 }; val salt = ByteArray(16) { 2 }; val secret = ByteArray(8) { 3 }; val ad = ByteArray(12) { 4 }
    val rfc = mapOf(
        Argon2.TYPE_D to "512b391b6f1162975371d30919734294f868e3be3984f3c1a13a4db9fabe4acb",
        Argon2.TYPE_I to "c814d9d1dc7f37aa13f0d77f2494bda1c8de6b016dd388d29952a4c4672b6ce8",
        Argon2.TYPE_ID to "0d640df58d78766c08c037a34a8b53c9d01ef0452d75b65eb52520e96b01e659")
    for ((type, want) in rfc) {
        val got = hex(Argon2.hash(type, pwd, salt, 32, 3, 4, 32, secret, ad))
        check("RFC 9106 5.${type + 1} Argon2${arrayOf("d", "i", "id")[type]}", got == want, got)
    }

    // ---- cross-check against the reference implementations
    val f = File("tools/vault/testdata/crosscheck.tsv")
    check("cross-check file present", f.exists(), f.path)
    var bOk = 0; var bN = 0; var aOk = 0; var aN = 0; var big = 0L
    if (f.exists()) for (line in f.readLines()) {
        if (line.startsWith("#") || line.isBlank()) continue
        val c = line.split('\t')
        when (c[0]) {
            "blake2b" -> {
                bN++
                val key = unhex(c[2]).takeIf { it.isNotEmpty() }
                if (hex(Blake2b.hash(c[1].toInt(), unhex(c[3]), key)) == c[4]) bOk++ else println("   blake2b mismatch: $line")
            }
            "argon2" -> {
                aN++
                val m = c[2].toInt()
                val t0 = System.nanoTime()
                val got = hex(Argon2.hash(c[1].toInt(), unhex(c[6]), unhex(c[7]), m, c[3].toInt(), c[4].toInt(), c[5].toInt(), unhex(c[8]), unhex(c[9])))
                if (m >= 65536) big = (System.nanoTime() - t0) / 1_000_000
                if (got == c[10]) aOk++ else println("   argon2 mismatch: ${line.take(80)}… got $got")
            }
        }
    }
    check("BLAKE2b equals reference on all vectors", bN > 100 && bOk == bN, "$bOk/$bN")
    check("Argon2 equals reference on all vectors (d/i/id, 1-4 lanes, tags up to 128 B)", aN >= 200 && aOk == aN, "$aOk/$aN")
    check("vault-size Argon2id (64 MiB, t=3) included", big > 0, "${big} ms on this PC")

    // ---- streaming API = one-shot
    val data = ByteArray(1000) { (it * 7).toByte() }
    val streamed = Blake2b(64).update(data, 0, 1).update(data, 1, 127).update(data, 128, 1).update(data, 129, 871).digest()
    check("BLAKE2b streaming equals one-shot", hex(streamed) == hex(Blake2b.hash(64, data)))

    // ---- input validation
    fun throws(b: () -> Unit) = try { b(); false } catch (e: IllegalArgumentException) { true }
    check("rejects memory < 8 KiB per lane", throws { Argon2.id(pwd, salt, 15, 1, 2) })
    check("rejects short salt", throws { Argon2.id(pwd, ByteArray(4), 64, 1, 1) })
    check("rejects 0 passes", throws { Argon2.id(pwd, salt, 64, 0, 1) })

    // ---- KDF policy
    check("default params meet the floor", KdfParams.DEFAULT.meetsFloor())
    check("m=16 MiB is below the floor", !KdfParams(KdfParams.ARGON2ID, 16 * 1024, 3, 1).meetsFloor())
    check("t=1 is below the floor", !KdfParams(KdfParams.ARGON2ID, 64 * 1024, 1, 1).meetsFloor())
    check("absurd m from a damaged header is out of bounds", !KdfParams(KdfParams.ARGON2ID, Int.MAX_VALUE, 3, 1).withinBounds())
    check("PBKDF2 floor is 600k iterations", !KdfParams(KdfParams.PBKDF2, 0, 599_999, 0).meetsFloor() && KdfParams(KdfParams.PBKDF2, 0, 600_000, 0).meetsFloor())

    // ---- calibration: fake clock makes one pass "take" 200 ms -> t = 750/200 = 3; 1500 ms -> halves memory, t = 2
    var fake = 0L; var step = 200_000_000L
    val clock = { fake += step; fake }
    val p1 = VaultCrypto.calibrate(750, 64, clock)        // tiny memory so the real work is instant
    check("calibrate picks t from the measured time", p1.t == 3 && p1.meetsFloor(), "$p1")
    step = 5_000_000L                                         // 5 ms per pass -> capped at 10
    check("calibrate caps passes at 10", VaultCrypto.calibrate(750, 64, clock).t == 10)

    println(if (fails == 0) "ALL ARGON2/BLAKE2B TESTS PASSED" else "$fails FAILED")
    if (fails != 0) System.exit(1)
}
