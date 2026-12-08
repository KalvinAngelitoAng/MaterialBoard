import com.materialvault.autofill.*
import com.materialvault.store.Json
import java.io.File

/**
 * materialVault M3: FieldParser on 20 login-screen fixtures (tools/vault/testdata/login_screens.json).
 *
 *   kotlinc -cp android.jar:... -d testout24 $(find vault/src/main/java/com/materialvault/{store,autofill} -name '*.kt' ...) tools/jvm-tests/Test24.kt
 *   (see tools/jvm-tests/README.md for the exact command)
 */
@Suppress("UNCHECKED_CAST")
fun main() {
    var fails = 0
    fun check(n: String, ok: Boolean, x: String = "") { if (!ok) fails++; println((if (ok) "PASS " else "FAIL ") + n + (if (x.isEmpty()) "" else "  [$x]")) }

    fun node(m: Map<String, Any?>): FNode {
        val html = m["html"] as? Map<String, Any?>
        return FNode(
            id = m["id"] as String,
            className = m["cls"] as? String,
            idEntry = m["idEntry"] as? String,
            hint = m["hint"] as? String,
            autofillHints = (m["hints"] as? List<String>) ?: emptyList(),
            inputType = (m["inputType"] as? Long)?.toInt() ?: 0,
            autofillType = (m["af"] as? Long)?.toInt() ?: 0,
            htmlTag = html?.get("tag") as? String,
            htmlAttrs = html?.filterKeys { it != "tag" }?.mapValues { it.value.toString() } ?: emptyMap(),
            webDomain = m["domain"] as? String,
            visible = m["visible"] as? Boolean ?: true,
            important = (m["important"] as? Long)?.toInt() ?: 0,
            children = (m["children"] as? List<Map<String, Any?>>)?.map(::node) ?: emptyList())
    }

    val root = Json.parse(File("tools/vault/testdata/login_screens.json").readText()) as Map<String, Any?>
    val screens = root["screens"] as List<Map<String, Any?>>
    check("20 fixtures", screens.size == 20, "${screens.size}")
    var right = 0
    for (s in screens) {
        val name = s["name"] as String
        val exp = s["expect"] as Map<String, Any?>?
        val got = FieldParser.parse(listOf(node(s["tree"] as Map<String, Any?>)))
        val ok = if (exp == null) got == null else got != null &&
            got.username?.id == exp["username"] && got.password?.id == exp["password"] &&
            (!exp.containsKey("domain") || got.webDomain == exp["domain"]) &&
            (!exp.containsKey("newPassword") || got.newPassword == exp["newPassword"])
        if (ok) right++
        check(name, ok, if (got == null) "null" else "u=${got.username?.id} p=${got.password?.id} d=${got.webDomain} new=${got.newPassword}")
    }
    check("all fixtures detect the right fields", right == screens.size, "$right/${screens.size}")

    // ---- the fill ids never include a field from another frame
    val mixed = FNode("root", webDomain = "bank.co.id", children = listOf(
        FNode("u", autofillType = 1, inputType = 33),
        FNode("frame", webDomain = "evil.example", children = listOf(FNode("p", autofillType = 1, inputType = 225)))))
    val r = FieldParser.parse(listOf(mixed))
    check("username from the top page is not paired with a password in a foreign frame", r?.password?.id == "p" && r.username == null && r.webDomain == "evil.example")

    println(if (fails == 0) "ALL FIELD PARSER TESTS PASSED" else "$fails FAILED")
    if (fails != 0) System.exit(1)
}
