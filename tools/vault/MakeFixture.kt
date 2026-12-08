import com.materialvault.crypto.KdfParams
import com.materialvault.store.*
import java.io.File

/**
 * Writes tools/vault/testdata/v1_sample.mvlt: a frozen format-1 vault that every later version must still open
 * (tools/jvm-tests/Test23.kt). Run once per format version and commit the file; never regenerate an existing one.
 *
 *   kotlinc -d out-fixture $(find vault/src/main/java/com/materialvault/{crypto,store} -name '*.kt') tools/vault/MakeFixture.kt
 *   java -cp out-fixture:kotlin-stdlib.jar MakeFixtureKt
 *
 * Password: contoh-v1-sandi   (weak KDF parameters on purpose, so the test is fast; real vaults never use them)
 */
fun main() {
    val out = File("tools/vault/testdata/v1_sample.mvlt")
    require(!out.exists()) { "$out exists; fixtures are frozen" }
    val tmp = File(System.getProperty("java.io.tmpdir"), "mvlt-fixture-${System.nanoTime()}")
    var now = 1_765_000_000_000L
    val store = VaultStore(tmp) { now }
    val code = store.create("contoh-v1-sandi".toCharArray(), KdfParams(KdfParams.ARGON2ID, 64, 1, 1), withRecovery = true, allowWeakKdf = true)
    store.edit { d, t ->
        d.put(Entry(id = "11111111-1111-4111-8111-111111111111", title = "BCA mobile", username = "budi", password = "S4ndi-BCA!",
            apps = listOf(AppLink("com.bca", "aa".repeat(32))), tags = listOf("bank")), t)
        d.put(Entry(id = "22222222-2222-4222-8222-222222222222", title = "Gmail pribadi", username = "budi@gmail.com",
            password = "kucing oren makan tahu", urls = listOf("accounts.google.com"), favorite = true,
            notes = "baris 1\nbaris 2 — \"kutip\" \\ ✓ 日本"), t)
    }
    now += 60_000
    store.edit { d, t -> d.put(d.get("11111111-1111-4111-8111-111111111111")!!.withPassword("S4ndi-BCA-2!", t), t) }
    out.parentFile.mkdirs()
    store.file.copyTo(out)
    File("tools/vault/testdata/v1_sample.recovery.txt").writeText("$code\n")
    println("wrote $out (${out.length()} B), recovery code $code")
}
