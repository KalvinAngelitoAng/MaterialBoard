import com.materialvault.store.*

/** materialVault M6: CSV import from Google Password Manager / Chrome, Bitwarden, Firefox and generic files. */
fun main() {
    var fails = 0
    fun check(n: String, ok: Boolean, x: String = "") { if (!ok) fails++; println((if (ok) "PASS " else "FAIL ") + n + (if (x.isEmpty()) "" else "  [$x]")) }

    // ---- RFC 4180 corner cases
    val r = CsvImport.rows("﻿a,b,c\r\n\"x, y\",\"he said \"\"hi\"\"\",\"line1\nline2\"\n\n1,,3")
    check("CSV: BOM, quotes, escaped quotes, newline in field, empty line, empty field",
        r == listOf(listOf("a", "b", "c"), listOf("x, y", "he said \"hi\"", "line1\nline2"), listOf("1", "", "3")), r.toString())

    // ---- Google Password Manager / Chrome (cert hash in the android:// URL is kept)
    val certB64 = java.util.Base64.getUrlEncoder().encodeToString(ByteArray(32) { it.toByte() })
    val gpm = """name,url,username,password,note
accounts.google.com,https://accounts.google.com/,budi@gmail.com,rahasia-1,
com.instagram.android,android://$certB64@com.instagram.android/,budi_ig,ig-pass,"catatan, dengan koma"
,https://www.tokopedia.com/login,budi,"pa""ss",
"""
    val g = CsvImport.parse(gpm, now = 1L)
    check("GPM: format detected", g.format == "Google / Chrome")
    check("GPM: 3 logins", g.entries.size == 3)
    val ig = g.entries.first { it.username == "budi_ig" }
    check("GPM: android:// becomes a pinned app link", ig.apps == listOf(AppLink("com.instagram.android", (0 until 32).joinToString("") { "%02x".format(it) })) && ig.urls.isEmpty())
    check("GPM: notes with commas", ig.notes == "catatan, dengan koma")
    check("GPM: missing name falls back to the host", g.entries.first { it.username == "budi" }.title == "tokopedia.com")
    check("GPM: quotes inside the password", g.entries.first { it.username == "budi" }.password == "pa\"ss")

    // ---- Bitwarden (non-login rows skipped, favorite, folder as tag, androidapp:// unpinned, several URIs)
    val bw = """folder,favorite,type,name,notes,fields,reprompt,login_uri,login_username,login_password,login_totp
Bank,1,login,BCA,,,0,"androidapp://com.bca,https://klikbca.com",budi,bca-pass,
,,note,Catatan rahasia,isi,,0,,,,
Sosial,,login,X,,,0,https://x.com,budi,x-pass,JBSWY3DPEHPK3PXP
"""
    val b = CsvImport.parse(bw)
    check("Bitwarden: format detected, secure note skipped", b.format == "Bitwarden" && b.entries.size == 2 && b.skipped == 1)
    val bca = b.entries.first { it.title == "BCA" }
    check("Bitwarden: favorite + folder tag", bca.favorite && bca.tags == listOf("Bank"))
    check("Bitwarden: androidapp:// is an unpinned app link, web URI kept", bca.apps == listOf(AppLink("com.bca", "")) && bca.urls == listOf("https://klikbca.com"))
    check("Bitwarden: TOTP is not imported in v1", b.entries.all { it.totp == null })

    // ---- Firefox
    val ff = """"url","username","password","httpRealm","formActionOrigin","guid","timeCreated","timeLastUsed","timePasswordChanged"
"https://www.shopee.co.id","budi","shopee-1",,"https://shopee.co.id","{a}","1","2","3"
"""
    val f = CsvImport.parse(ff)
    check("Firefox: format + title from host", f.format == "Firefox" && f.entries.single().title == "shopee.co.id" && f.entries.single().password == "shopee-1")

    // ---- duplicates against the vault and within the file
    val existing = listOf(Entry(username = "budi@gmail.com", password = "rahasia-1", urls = listOf("https://accounts.google.com")))
    val again = CsvImport.parse(gpm + "accounts.google.com,https://accounts.google.com/,budi@gmail.com,rahasia-1,\n", existing)
    check("duplicates (already in vault, repeated in file) are skipped", again.entries.size == 2 && again.duplicates == 2, "${again.entries.size}/${again.duplicates}")

    // ---- garbage
    check("a CSV without a password column imports nothing", CsvImport.parse("a,b\n1,2\n").entries.isEmpty())
    check("empty file", CsvImport.parse("").entries.isEmpty())
    check("bad android:// is ignored", CsvImport.appFrom("android://notbase64!!@com.x.y/")?.certSha256 == "" && CsvImport.appFrom("android://x@not a pkg/") == null)

    println(if (fails == 0) "ALL CSV IMPORT TESTS PASSED" else "$fails FAILED")
    if (fails != 0) System.exit(1)
}
