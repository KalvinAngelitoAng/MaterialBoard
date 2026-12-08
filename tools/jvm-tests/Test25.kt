import com.materialvault.autofill.*
import com.materialvault.store.*
import java.io.File

/**
 * materialVault M3: Public Suffix List + Matcher. login.bank.co.id matches bank.co.id; bank.co.id.evil.com does not;
 * an app with a borrowed package name but a different certificate is refused; webDomain is believed only from a
 * pinned browser.
 */
fun main() {
    var fails = 0
    fun check(n: String, ok: Boolean, x: String = "") { if (!ok) fails++; println((if (ok) "PASS " else "FAIL ") + n + (if (x.isEmpty()) "" else "  [$x]")) }

    val psl = File("vault/src/main/assets/psl.txt").inputStream().use { PublicSuffix.load(it) }
    check("PSL loaded", psl.size > 9000, "${psl.size} rules")

    // ---- registrable domains (cases from the PSL project's test list plus Indonesian ones)
    val cases = listOf(
        "example.com" to "example.com", "www.example.com" to "example.com", "a.b.example.com" to "example.com",
        "login.bank.co.id" to "bank.co.id", "bank.co.id" to "bank.co.id", "co.id" to null, "id" to null,
        "www.klikbca.com" to "klikbca.com", "m.tokopedia.com" to "tokopedia.com", "seller.shopee.co.id" to "shopee.co.id",
        "alice.github.io" to "alice.github.io", "github.io" to null, "www.ck" to "www.ck", "foo.bar.ck" to "foo.bar.ck",
        "test.kyoto.jp" to "test.kyoto.jp", "b.ide.kyoto.jp" to "b.ide.kyoto.jp", "a.b.ide.kyoto.jp" to "b.ide.kyoto.jp",
        "city.kobe.jp" to "city.kobe.jp", "www.city.kobe.jp" to "city.kobe.jp", "c.kobe.jp" to null,
        "WWW.Example.COM." to "example.com", "食狮.公司.cn" to "xn--85x722f.xn--55qx5d.cn", "192.168.1.1" to null,
        "localhost" to null, "" to null, "a..b.com" to null)
    var ok = 0
    for ((h, want) in cases) { val got = psl.registrable(h); if (got == want) ok++ else println("   registrable($h) = $got, want $want") }
    check("registrable domain for ${cases.size} hostnames", ok == cases.size, "$ok/${cases.size}")

    // ---- hostOf
    check("hostOf strips scheme, port, path, credentials", Matcher.hostOf("https://user:pw@Login.Bank.co.id:443/a?b#c") == "login.bank.co.id")
    check("hostOf accepts a bare host", Matcher.hostOf("accounts.google.com") == "accounts.google.com")
    check("hostOf refuses non-web schemes", Matcher.hostOf("androidapp://com.bca") == null && Matcher.hostOf("javascript:alert(1)") == null)

    // ---- same-site rules
    check("login.bank.co.id matches bank.co.id", Matcher.sameSite(psl, "login.bank.co.id", "bank.co.id"))
    check("bank.co.id.evil.com does NOT match bank.co.id", !Matcher.sameSite(psl, "bank.co.id.evil.com", "bank.co.id"))
    check("bank-login.example does NOT match bank.example", !Matcher.sameSite(psl, "bank-login.example", "bank.example"))
    check("alice.github.io does NOT match bob.github.io (private suffix)", !Matcher.sameSite(psl, "alice.github.io", "bob.github.io"))
    check("two .co.id sites do not match through the suffix", !Matcher.sameSite(psl, "a.co.id", "b.co.id"))
    check("IP only matches itself", Matcher.sameSite(psl, "10.0.0.1", "10.0.0.1") && !Matcher.sameSite(psl, "10.0.0.1", "10.0.0.2"))
    check("homograph is not the real domain", !Matcher.sameSite(psl, "gооgle.com", "google.com"))   // Cyrillic о

    // ---- entries and targets
    val certBca = "ab".repeat(32); val certFake = "cd".repeat(32)
    val chrome = BrowserList.ALL.first { it.pkg == "com.android.chrome" }
    val entries = listOf(
        Entry(id = "bca", title = "BCA mobile", apps = listOf(AppLink("com.bca", certBca))),
        Entry(id = "bank", title = "Bank web", urls = listOf("https://bank.co.id/login")),
        Entry(id = "gmail", title = "Gmail", urls = listOf("accounts.google.com"), lastUsedAt = 5),
        Entry(id = "gmail2", title = "Gmail kerja", urls = listOf("https://mail.google.com"), lastUsedAt = 9),
        Entry(id = "imported", title = "Shopee (CSV)", apps = listOf(AppLink("com.shopee.id", ""))),
    )
    fun find(pkg: String, certs: Set<String>, domain: String? = null) = Matcher.find(psl, entries, Matcher.Target(pkg, certs, domain))

    val r1 = find("com.bca", setOf(certBca))
    check("app with the recorded certificate matches", r1.matches.map { it.id } == listOf("bca"))
    val r2 = find("com.bca", setOf(certFake))
    check("app with a different certificate is refused and reported", r2.matches.isEmpty() && r2.certMismatch.map { it.id } == listOf("bca"))
    val r3 = find("com.shopee.id", setOf(certFake))
    check("imported entry without a certificate needs confirmation", r3.matches.isEmpty() && r3.unpinned.map { it.id } == listOf("imported"))

    val r4 = find(chrome.pkg, chrome.certs, "login.bank.co.id")
    check("Chrome on login.bank.co.id offers the bank entry", r4.matches.map { it.id } == listOf("bank"))
    val r5 = find(chrome.pkg, chrome.certs, "bank.co.id.evil.com")
    check("Chrome on bank.co.id.evil.com offers nothing", r5.matches.isEmpty())
    val r6 = find(chrome.pkg, chrome.certs, "accounts.google.com")
    check("subdomains of one site match; the exact host comes before a more recently used sibling", r6.matches.map { it.id } == listOf("gmail", "gmail2"))
    val r7 = find("com.evil.app", setOf(certFake), "accounts.google.com")
    check("an ordinary app claiming a webDomain is not believed", r7.matches.isEmpty() && r7.domainIgnored)
    val r8 = find("com.android.chrome", setOf(certFake), "accounts.google.com")
    check("a fake 'com.android.chrome' with another key is not a browser", r8.matches.isEmpty() && r8.domainIgnored)
    check("all plan browsers are pinned", listOf("com.android.chrome", "org.mozilla.firefox", "com.sec.android.app.sbrowser", "com.microsoft.emmx", "com.brave.browser")
        .all { p -> BrowserList.ALL.any { it.pkg == p && it.certs.all { c -> c.length == 64 } } })

    // ---- the exact host comes first among same-site matches
    val sion = listOf(
        Entry(id = "el", title = "elearning", urls = listOf("elearning.stikom-bali.ac.id"), lastUsedAt = 50),
        Entry(id = "siap", title = "siap", urls = listOf("siap.stikom-bali.ac.id"), lastUsedAt = 40),
        Entry(id = "sion", title = "sion", urls = listOf("https://sion.stikom-bali.ac.id/login")))
    val rs = Matcher.find(psl, sion, Matcher.Target(chrome.pkg, chrome.certs, "sion.stikom-bali.ac.id"))
    check("exact host first, then the rest of the site by recent use", rs.matches.map { it.id } == listOf("sion", "el", "siap"), rs.matches.map { it.id }.toString())

    // ---- short chip titles
    check("chip title shortens a hostname title", Matcher.chipTitle(psl, Entry(title = "elearning.stikom-bali.ac.id")) == "elearning" &&
        Matcher.chipTitle(psl, Entry(title = "www.tokopedia.com")) == "tokopedia" && Matcher.chipTitle(psl, Entry(title = "BCA mobile")) == "BCA mobile" &&
        Matcher.chipTitle(psl, Entry(urls = listOf("accounts.google.com"))) == "accounts", )

    // ---- linking helpers
    val linked = Matcher.link(entries[4], "com.shopee.id", certFake.uppercase())
    check("link pins a certificate (lower-case)", linked.apps.single().certSha256 == certFake)
    check("linkSite adds a new site once", Matcher.linkSite(psl, entries[1], "www.bank.co.id") === entries[1] &&
        Matcher.linkSite(psl, entries[1], "other.com").urls.size == 2)
    check("mask hides most of a username", Matcher.mask("budi@gmail.com") == "b•••@gmail.com" && Matcher.mask("budisantoso") == "bu•••o")

    println(if (fails == 0) "ALL MATCHER TESTS PASSED" else "$fails FAILED")
    if (fails != 0) System.exit(1)
}
