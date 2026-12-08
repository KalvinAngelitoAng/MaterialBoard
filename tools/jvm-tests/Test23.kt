import com.materialvault.crypto.*
import com.materialvault.store.*
import java.io.File

/**
 * materialVault M2: migration. The frozen format-1 file (tools/vault/testdata/v1_sample.mvlt) must open in every later
 * version; weak KDF parameters are raised transparently on the next unlock; the independent Python reader
 * (tools/vault/mvlt_inspect.py) must decrypt what the Kotlin code writes, so the format matches its documentation.
 *
 *   kotlinc -d testout23 $(find vault/src/main/java/com/materialvault/{crypto,store} -name '*.kt') tools/jvm-tests/Test23.kt
 *   java -cp testout23:kotlin-stdlib.jar Test23Kt
 */
fun main() {
    var fails = 0
    fun check(n: String, ok: Boolean, x: String = "") { if (!ok) fails++; println((if (ok) "PASS " else "FAIL ") + n + (if (x.isEmpty()) "" else "  [$x]")) }

    val fixture = File("tools/vault/testdata/v1_sample.mvlt")
    val recovery = File("tools/vault/testdata/v1_sample.recovery.txt").readText().trim()
    val dir = File(System.getProperty("java.io.tmpdir"), "mvlt-mig-${System.nanoTime()}").also { it.mkdirs() }
    fixture.copyTo(File(dir, VaultFile.NAME))
    val s = VaultStore(dir)

    // ---- the frozen v1 file opens and reads exactly as written
    s.unlockWithPassword("contoh-v1-sandi".toCharArray())
    val bca = s.doc.get("11111111-1111-4111-8111-111111111111")
    val gmail = s.doc.get("22222222-2222-4222-8222-222222222222")
    check("v1 fixture opens with its password", s.isOpen && s.doc.entries.size == 2)
    check("v1 entry fields intact", bca?.password == "S4ndi-BCA-2!" && bca.history.map { it.password } == listOf("S4ndi-BCA!") &&
        bca.apps == listOf(AppLink("com.bca", "aa".repeat(32))) && bca.tags == listOf("bank"))
    check("v1 unicode notes intact", gmail?.notes == "baris 1\nbaris 2 — \"kutip\" \\ ✓ 日本" && gmail.favorite)
    s.lock()
    s.unlockWithRecovery(recovery)
    check("v1 fixture opens with its recovery code", s.isOpen && s.needsNewPassword)
    s.lock()

    // ---- transparent rehash: weak stored parameters are raised to the target on unlock
    val target = KdfParams.MIN_ARGON          // 32 MiB, t=2: the floor
    check("fixture starts below the target", VaultFile.parseHeader(File(dir, VaultFile.NAME).readBytes()).kdf.let { it.m == 64 && it.t == 1 })
    s.unlockWithPassword("contoh-v1-sandi".toCharArray(), target)
    val after = VaultFile.parseHeader(File(dir, VaultFile.NAME).readBytes())
    check("rehash wrote the target parameters", after.kdf == target, "${after.kdf}")
    check("rehash kept the recovery wrap", after.hasRecovery)
    s.lock()
    s.unlockWithPassword("contoh-v1-sandi".toCharArray(), target)
    check("same password opens after the rehash", s.isOpen && s.doc.entries.size == 2)
    val bytesAfter = File(dir, VaultFile.NAME).readBytes()
    s.lock()
    s.unlockWithPassword("contoh-v1-sandi".toCharArray(), target)
    s.lock()
    check("no rewrite when parameters already meet the target", File(dir, VaultFile.NAME).readBytes().contentEquals(bytesAfter))
    s.unlockWithRecovery(recovery)
    check("recovery code still opens after the rehash (fixed recovery KDF)", s.isOpen)
    s.lock()
    s.unlockWithPassword("contoh-v1-sandi".toCharArray(), KdfParams(KdfParams.ARGON2ID, 8, 1, 1))
    check("a weaker target never lowers the stored parameters", VaultFile.parseHeader(File(dir, VaultFile.NAME).readBytes()).kdf == target)

    // ---- PBKDF2 fallback vaults work end to end
    val d2 = File(dir, "pbkdf2").also { it.mkdirs() }
    val p = VaultStore(d2)
    p.create("Cadangan-PBKDF2".toCharArray(), KdfParams(KdfParams.PBKDF2, 0, 1000, 0), false, allowWeakKdf = true)
    p.edit { d, t -> d.put(Entry(title = "pbkdf2"), t) }
    p.lock(); p.unlockWithPassword("Cadangan-PBKDF2".toCharArray())
    check("PBKDF2 vault round trip", p.doc.entries.single().title == "pbkdf2")
    p.lock()

    // ---- independent reader (Python + reference Argon2 + OpenSSL) decrypts files written by this code
    val py = File("tools/vault/mvlt_inspect.py")
    fun runPy(vararg args: String): Pair<Int, String> = try {
        val pr = ProcessBuilder(listOf("python3", py.path) + args).redirectErrorStream(true).start()
        val out = pr.inputStream.bufferedReader().readText(); pr.waitFor() to out
    } catch (e: Exception) { -1 to (e.message ?: "") }
    val (rc0, _) = runPy("--help")
    if (rc0 != 0) println("SKIP python cross-check (python3 with argon2-cffi + cryptography not available)")
    else {
        val (rc1, out1) = runPy(File(dir, VaultFile.NAME).path, "--password", "contoh-v1-sandi")
        check("Python reader decrypts the rehashed vault", rc1 == 0 && out1.contains("entries=2") && out1.contains("m=32768"), out1.lines().first())
        val (rc2, out2) = runPy(File(d2, VaultFile.NAME).path, "--password", "Cadangan-PBKDF2")
        check("Python reader decrypts the PBKDF2 vault", rc2 == 0 && out2.contains("PBKDF2"))
        val (rc3, out3) = runPy(File(dir, VaultFile.NAME).path, "--recovery", recovery)
        check("Python reader opens with the recovery code", rc3 == 0 && out3.contains("entries=2"))
        val (rc4, _) = runPy(File(dir, VaultFile.NAME).path, "--password", "salah")
        check("Python reader rejects a wrong password", rc4 == 1)
    }

    dir.deleteRecursively()
    println(if (fails == 0) "ALL MIGRATION TESTS PASSED" else "$fails FAILED")
    if (fails != 0) System.exit(1)
}
