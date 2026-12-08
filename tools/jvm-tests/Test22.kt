import com.materialvault.crypto.*
import com.materialvault.store.*
import java.io.File

/**
 * materialVault M2: the .mvlt format and VaultStore. Round trip, every flipped header/body bit rejected, wrong password
 * indistinguishable from damage, atomic writes, password change / recovery / biometric blob, import/export, idle lock,
 * attempt backoff, history cap, JSON edge cases.
 *
 *   kotlinc -d testout22 $(find vault/src/main/java/com/materialvault/{crypto,store} -name '*.kt') tools/jvm-tests/Test22.kt
 *   java -cp testout22:kotlin-stdlib.jar Test22Kt
 */
fun main() {
    var fails = 0
    fun check(n: String, ok: Boolean, x: String = "") { if (!ok) fails++; println((if (ok) "PASS " else "FAIL ") + n + (if (x.isEmpty()) "" else "  [$x]")) }
    fun err(b: () -> Unit): String? = try { b(); null } catch (e: Exception) { e.javaClass.simpleName + ": " + e.message }

    val weak = KdfParams(KdfParams.ARGON2ID, 64, 1, 1)      // tests only: real vaults are >= 32 MiB, t >= 2
    fun tmpDir() = File(System.getProperty("java.io.tmpdir"), "mvlt-test-${System.nanoTime()}").also { it.mkdirs() }
    var now = 1_800_000_000_000L
    val clock = { now }

    // ---- create, add, lock, reopen
    val dir = tmpDir()
    val s = VaultStore(dir, clock)
    check("refuses KDF below the floor", err { s.create("x".toCharArray(), weak, false) } != null && !s.exists())
    val pwChars = "Kucing-Oren-42!".toCharArray()
    val code = s.create(pwChars, weak, withRecovery = true, allowWeakKdf = true)
    check("password CharArray is zeroed after create", pwChars.all { it == '\u0000' })
    check("recovery code returned", code != null && RecoveryKey.decode(code) != null)
    val e1 = s.edit { d, t -> d.put(Entry(title = "Gmail pribadi", username = "budi@gmail.com", password = "rahasia-1", urls = listOf("accounts.google.com"), notes = "baris\n\"kutip\" ✓ 日本 🐈"), t) }
    s.edit { d, t -> d.put(Entry(title = "BCA mobile", username = "budi", password = "S4ndi", apps = listOf(AppLink("com.bca", "ab".repeat(32))), favorite = true, tags = listOf("bank")), t) }
    check("no temp file left behind", !File(dir, "vault.mvlt.tmp").exists())
    s.lock()
    check("lock drops the document", !s.isOpen && err { s.doc } != null)
    s.unlockWithPassword("Kucing-Oren-42!".toCharArray())
    check("reopen restores both entries", s.doc.entries.size == 2 && s.doc.get(e1.id)?.notes == "baris\n\"kutip\" ✓ 日本 🐈")
    check("search finds by site, tag and username", s.doc.search("google").size == 1 && s.doc.search("BANK").size == 1 && s.doc.search("budi").size == 2)
    check("favorites and tags", s.doc.favorites().map { it.title } == listOf("BCA mobile") && s.doc.tags() == listOf("bank"))

    // ---- wrong password vs damaged file: same exception, same message
    s.lock()
    val wrong = err { s.unlockWithPassword("salah".toCharArray()) }
    val good = File(dir, "vault.mvlt").readBytes()
    val broken = good.copyOf(); broken[broken.size - 1] = (broken[broken.size - 1].toInt() xor 1).toByte()
    File(dir, "vault.mvlt").writeBytes(broken)
    val damaged = err { s.unlockWithPassword("Kucing-Oren-42!".toCharArray()) }
    File(dir, "vault.mvlt").writeBytes(good)
    check("wrong password and damaged file look the same", wrong != null && wrong == damaged, "$wrong")

    // ---- every single-bit flip anywhere in the file fails to open (header incl. recovery section, and body)
    val hdrSize = VaultFile.parseHeader(good).size()
    var headerOpened = 0; var bodyOpened = 0; var otherErr = 0
    for (bit in 0 until good.size * 8) {
        val t = good.copyOf(); t[bit / 8] = (t[bit / 8].toInt() xor (1 shl (bit % 8))).toByte()
        try {
            VaultFile.openWithPassword(t, "Kucing-Oren-42!".toByteArray())
            if (bit / 8 < hdrSize) headerOpened++ else bodyOpened++
        } catch (e: CryptoException) {
        } catch (e: NewerVersionException) {
        } catch (e: Exception) { otherErr++; if (otherErr < 3) println("   unexpected ${e.javaClass.simpleName} at bit $bit: ${e.message}") }
    }
    check("every flipped header bit is rejected", headerOpened == 0, "${hdrSize * 8} bits")
    check("every flipped body bit is rejected", bodyOpened == 0, "${(good.size - hdrSize) * 8} bits")
    check("flips only raise the expected exceptions", otherErr == 0)
    check("truncated / empty / foreign files are rejected", listOf(good.copyOf(50), ByteArray(0), "hello".toByteArray() + ByteArray(200))
        .all { b -> err { VaultFile.openWithPassword(b, "Kucing-Oren-42!".toByteArray()) }?.startsWith("CryptoException") == true })

    // ---- atomic write: a leftover temp file from a crash does not hurt; the real file stays readable
    File(dir, "vault.mvlt.tmp").writeBytes(ByteArray(10) { 7 })
    s.unlockWithPassword("Kucing-Oren-42!".toCharArray())
    s.edit { d, t -> d.put(d.get(e1.id)!!.copy(title = "Gmail"), t) }
    check("save after a crashed write replaces the stale temp file", !File(dir, "vault.mvlt.tmp").exists() && s.doc.get(e1.id)?.title == "Gmail")

    // ---- a failing edit saves nothing
    val before = File(dir, "vault.mvlt").readBytes()
    err { s.edit<Unit> { d, t -> d.put(Entry(title = "half"), t); throw IllegalStateException("boom") } }
    check("a failed edit is rolled back and not written", s.doc.entries.none { it.title == "half" } && File(dir, "vault.mvlt").readBytes().contentEquals(before))

    // ---- password history (max 5) and timestamps
    now += 1000
    var e = s.doc.get(e1.id)!!
    for (i in 2..8) e = e.withPassword("rahasia-$i", now + i)
    s.edit { d, t -> d.put(e, t) }
    val h = s.doc.get(e1.id)!!.history
    check("history keeps the last 5 passwords, newest first", h.size == 5 && h.first().password == "rahasia-7" && h.last().password == "rahasia-3", h.map { it.password }.toString())
    check("same password does not add history", e.withPassword(e.password, now) === e)
    check("createdAt survives edits, updatedAt moves", s.doc.get(e1.id)!!.createdAt < s.doc.get(e1.id)!!.updatedAt)

    // ---- change password: VK stays the same (bio blob keeps working), old password stops working
    val vkBefore = s.vkCopy()
    s.changePassword("Sandi-Baru-99".toCharArray(), weak, allowWeakKdf = true)
    check("VK unchanged by a password change", s.vkCopy().contentEquals(vkBefore))
    s.lock()
    check("old password rejected", err { s.unlockWithPassword("Kucing-Oren-42!".toCharArray()) } != null)
    s.unlockWithPassword("Sandi-Baru-99".toCharArray())
    check("new password opens", s.isOpen)

    // ---- recovery: still valid after the password change; forces a new password
    s.lock()
    s.unlockWithRecovery(code!!.lowercase().replace("-", " "))
    check("recovery code opens (any case/spacing) and asks for a new password", s.isOpen && s.needsNewPassword)
    s.changePassword("Setelah-Lupa-1".toCharArray(), weak, allowWeakKdf = true)
    check("new password clears the flag", !s.needsNewPassword)
    s.lock(); s.unlockWithPassword("Setelah-Lupa-1".toCharArray()); check("password set after recovery works", s.isOpen)
    check("bad recovery code is rejected", err { s.lock(); s.unlockWithRecovery("AAAA-BBBB-CCCC-DDDD-EEEE-FFFF-GGGG") } != null)
    s.unlockWithPassword("Setelah-Lupa-1".toCharArray())
    val code2 = s.setRecovery(true)
    s.lock()
    check("old recovery code stops working after a new one is made", err { s.unlockWithRecovery(code) } != null)
    s.unlockWithRecovery(code2!!); s.changePassword("Setelah-Lupa-1".toCharArray(), weak, allowWeakKdf = true)
    s.setRecovery(false)
    check("recovery can be turned off", !s.hasRecovery && VaultFile.parseHeader(File(dir, "vault.mvlt").readBytes()).size() == VaultFile.FIXED_HEADER)

    // ---- biometric path: a VK opens; a wrong one fails and removes the stale bio.key
    val vk = s.vkCopy()
    s.writeBio(byteArrayOf(1, 2, 3))
    s.lock()
    s.unlockWithVk(vk.copyOf())
    check("VK from the Keystore opens the vault", s.isOpen)
    s.lock()
    check("wrong VK fails", err { s.unlockWithVk(VaultCrypto.random(32)) } != null)
    check("stale bio.key is deleted", !s.hasBio())

    // ---- verifyPassword does not change state
    check("verifyPassword: right/wrong, vault stays locked", s.verifyPassword("Setelah-Lupa-1".toCharArray()) && !s.verifyPassword("x".toCharArray()) && !s.isOpen)

    // ---- export / import (merge keeps the newer updatedAt; replace swaps all; current password unchanged)
    s.unlockWithPassword("Setelah-Lupa-1".toCharArray())
    now += 10_000
    val exported = s.exportBytes()
    check("export is the encrypted file and records the time", VaultFile.parseHeader(exported).kdf == weak && s.doc.settings.lastExportAt == now)
    val dir2 = tmpDir()
    val other = VaultStore(dir2, clock)
    other.create("Brankas-Lain-7".toCharArray(), weak, false, allowWeakKdf = true)
    now += 5_000
    val shared = s.doc.entries.first { it.title == "BCA mobile" }
    other.edit { d, _ -> d.merge(listOf(shared.copy(password = "lebih-baru", updatedAt = now))) }
    other.edit { d, t -> d.put(Entry(title = "Shopee", username = "budi"), t) }
    val (added, updated) = s.importVault(other.file.readBytes(), "Brankas-Lain-7".toCharArray(), merge = true)
    check("merge: one new entry, one newer entry updated", added == 1 && updated == 1, "$added/$updated")
    check("merge: newer password won", s.doc.get(shared.id)?.password == "lebih-baru")
    val (n, _) = s.importVault(other.file.readBytes(), "Brankas-Lain-7".toCharArray(), merge = true)
    check("merging the same file again changes nothing", n == 0)
    check("import with the wrong password fails", err { s.importVault(other.file.readBytes(), "salah".toCharArray(), merge = true) } != null)
    s.importVault(other.file.readBytes(), "Brankas-Lain-7".toCharArray(), merge = false)
    check("replace: exactly the imported entries", s.doc.entries.map { it.title }.sorted() == listOf("BCA mobile", "Shopee"))
    s.lock(); s.unlockWithPassword("Setelah-Lupa-1".toCharArray())
    check("import keeps the current master password", s.isOpen)

    // ---- idle lock
    s.touch()
    now += 4 * 60_000
    check("not locked before the timeout", !s.lockIfIdle(5 * 60_000L) && s.isOpen)
    now += 61_000
    check("locked after 5 minutes idle", s.lockIfIdle(5 * 60_000L) && !s.isOpen)
    var events = ArrayList<Boolean>()
    s.addListener { events.add(it) }
    s.unlockWithPassword("Setelah-Lupa-1".toCharArray()); s.lock(); s.lock()
    check("listeners hear open then locked, once each", events == listOf(true, false), events.toString())

    // ---- attempt backoff
    check("backoff: 4 free, then 30 s, 1 min, 5 min", (1..4).all { Lockout.delayAfter(it) == 0L } &&
        Lockout.delayAfter(5) == 30_000L && Lockout.delayAfter(6) == 60_000L && Lockout.delayAfter(7) == 300_000L && Lockout.delayAfter(50) == 300_000L)

    // ---- destroy
    s.writeBio(byteArrayOf(9)); s.destroy()
    check("destroy removes vault and bio.key", !s.exists() && !s.hasBio() && !s.isOpen)

    // ---- JSON
    val tricky = "\u0000\u001f\"\\/\b\u000c\n\r\t\u2028 é 日本 🐈‍⬛"
    check("JSON string round trip incl. control chars", (Json.parse(Json.write(mapOf("s" to tricky))) as Map<*, *>)["s"] == tricky)
    check("JSON numbers", Json.parse("[0,-1,9007199254740993,1.5,2e3]") == listOf(0L, -1L, 9007199254740993L, 1.5, 2000.0))
    val bad = listOf("", "{", "{\"a\":1,}", "[1 2]", "{\"a\":1,\"a\":2}", "\"\\x\"", "01", "nul", "{} x", "\"a\nb\"", "[".repeat(100) + "]".repeat(100))
    check("malformed JSON rejected (incl. duplicate keys and deep nesting)", bad.all { b -> err { Json.parse(b) }?.startsWith("ParseException") == true })
    val dup = VaultDoc.fromJson("""{"schemaVersion":1,"entries":[{"id":"x","title":"a"},{"id":"x","title":"b"}]}""")
    check("duplicate entry ids are made unique on load", dup.entries.map { it.id }.toSet().size == 2)
    check("newer schema is refused", err { VaultDoc.fromJson("""{"schemaVersion":99,"entries":[]}""") } != null)
    check("missing fields get defaults", VaultDoc.fromJson("""{"entries":[{"title":"t"}]}""").entries[0].let { it.password == "" && it.urls.isEmpty() && it.id.isNotEmpty() })

    dir.deleteRecursively(); dir2.deleteRecursively()
    println(if (fails == 0) "ALL VAULT FORMAT TESTS PASSED" else "$fails FAILED")
    if (fails != 0) System.exit(1)
}
