package com.materialvault.autofill

/**
 * One view of the screen, independent of Android so the parser runs in JVM tests (fixtures are JSON). On the phone it
 * is built from AssistStructure.ViewNode by StructureReader.
 */
class FNode(
    val id: Any?,                                  // AutofillId on Android, a string in tests
    val className: String? = null,
    val idEntry: String? = null,
    val hint: String? = null,
    val autofillHints: List<String> = emptyList(),
    val inputType: Int = 0,
    val autofillType: Int = 0,                     // View.AUTOFILL_TYPE_TEXT = 1
    val htmlTag: String? = null,
    val htmlAttrs: Map<String, String> = emptyMap(),
    val webDomain: String? = null,
    val webScheme: String? = null,
    val visible: Boolean = true,
    val important: Int = 0,                        // View.IMPORTANT_FOR_AUTOFILL_*
    val focused: Boolean = false,
    val value: String? = null,                     // current text (used on save)
    val children: List<FNode> = emptyList(),
)

class ParsedFields(
    val username: FNode?,
    val password: FNode?,
    /** All password-type fields, in screen order (sign-up and change-password screens have several). */
    val passwords: List<FNode>,
    /** The page has a field marked as a new password (sign-up / change password). */
    val newPassword: Boolean,
    /** webDomain of the frame the password (or username) field is in; null for native apps. */
    val webDomain: String?,
) {
    val fillIds: List<Any> get() = listOfNotNull(username?.id, password?.id)
}

/**
 * Finds the username and password fields of a login screen. Order of evidence, as in the plan:
 *   1. autofillHints  2. inputType  3. HTML info (type, autocomplete)  4. id/hint words ("user", "email", "sandi", "pass" …)
 * No password field means "not a login screen" (null), except a first-step username screen that says so explicitly
 * with an autofill hint or autocomplete="username" (two-step logins such as Google or Microsoft).
 */
object FieldParser {
    private enum class Kind { PASSWORD, NEW_PASSWORD, USERNAME, IGNORE, TEXT, UNKNOWN }

    // InputType constants (android.text.InputType), duplicated so this file has no Android dependency
    private const val CLASS_MASK = 0x0000000f
    private const val VAR_MASK = 0x00000ff0
    private const val CLASS_TEXT = 1
    private const val CLASS_NUMBER = 2
    private const val VAR_PASSWORD = 0x80
    private const val VAR_VISIBLE_PASSWORD = 0x90
    private const val VAR_WEB_PASSWORD = 0xe0
    private const val VAR_EMAIL = 0x20
    private const val VAR_WEB_EMAIL = 0xd0
    private const val VAR_URI = 0x10
    private const val VAR_NUM_PASSWORD = 0x10
    private const val AUTOFILL_TYPE_TEXT = 1
    private const val IMPORTANT_NO = 2
    private const val IMPORTANT_NO_EXCLUDE = 8
    private const val IMPORTANT_YES_EXCLUDE = 4

    private val PASS_WORDS = listOf("password", "passwort", "passwd", "passcode", "sandi", "katasandi", "kata_sandi", "pwd", "contraseña", "senha", "mot de passe")
    private val USER_WORDS = listOf("username", "user_name", "userid", "user_id", "user", "login", "email", "e-mail", "surel", "akun", "account",
        "phone", "telepon", "nomor hp", "no hp", "nohp", "ponsel", "handphone", "msisdn", "identifier")
    private val IGNORE_WORDS = listOf("search", "cari", "otp", "captcha", "promo", "voucher", "coupon", "kupon", "verification code", "kode verifikasi", "query")

    private class Field(val node: FNode, val kind: Kind, val domain: String?, val strongUser: Boolean)

    fun parse(roots: List<FNode>): ParsedFields? {
        val fields = ArrayList<Field>()
        for (r in roots) walk(r, null, false, fields)
        val pw = fields.filter { it.kind == Kind.PASSWORD || it.kind == Kind.NEW_PASSWORD }
        val hasNew = pw.any { it.kind == Kind.NEW_PASSWORD } || pw.size >= 2
        // fill the current password; on a sign-up page (only new passwords) the first one is used for saving
        val target = pw.firstOrNull { it.kind == Kind.PASSWORD } ?: pw.firstOrNull()
        if (target == null) {
            val strong = fields.lastOrNull { it.kind == Kind.USERNAME && it.strongUser } ?: return null
            return ParsedFields(strong.node, null, emptyList(), false, strong.domain)
        }
        val idx = fields.indexOf(target)
        val before = fields.subList(0, idx)
        // the username is the closest username-looking field before the password; else the closest plain text field
        val user = before.lastOrNull { it.kind == Kind.USERNAME && it.domain == target.domain }
            ?: before.lastOrNull { it.kind == Kind.TEXT && it.domain == target.domain }
            ?: fields.drop(idx + 1).firstOrNull { it.kind == Kind.USERNAME && it.domain == target.domain }   // username below the password (rare)
        return ParsedFields(user?.node, target.node, pw.map { it.node }, hasNew, target.domain)
    }

    private fun walk(n: FNode, inheritedDomain: String?, excluded: Boolean, out: MutableList<Field>) {
        if (!n.visible) return
        val domain = n.webDomain?.takeIf { it.isNotBlank() } ?: inheritedDomain
        val skipSelf = excluded || n.important == IMPORTANT_NO || n.important == IMPORTANT_NO_EXCLUDE
        if (!skipSelf && n.autofillType == AUTOFILL_TYPE_TEXT && n.id != null) {
            val (kind, strong) = classify(n)
            if (kind != Kind.IGNORE && kind != Kind.UNKNOWN) out.add(Field(n, kind, domain, strong || explicitUser(n)))
        }
        val exclChildren = excluded || n.important == IMPORTANT_NO_EXCLUDE || n.important == IMPORTANT_YES_EXCLUDE
        for (c in n.children) walk(c, domain, exclChildren, out)
    }

    /** The app or page says outright that this is a username field (autofill hint or autocomplete attribute). */
    private fun explicitUser(n: FNode): Boolean {
        if (n.autofillHints.any { it.lowercase() in setOf("username", "emailaddress", "email") }) return true
        val ac = n.htmlAttrs["autocomplete"]?.lowercase()?.split(' ')?.lastOrNull()
        return ac == "username" || ac == "email" || ac == "webauthn"
    }

    /** Returns the field kind and whether the username evidence is explicit (hint / autocomplete). */
    private fun classify(n: FNode): Pair<Kind, Boolean> {
        // 1. autofill hints
        for (h in n.autofillHints.map { it.lowercase() }) {
            when {
                h == "newpassword" || h == "new-password" -> return Kind.NEW_PASSWORD to false
                h == "password" || h == "current-password" -> return Kind.PASSWORD to false
                h == "username" || h == "emailaddress" || h == "email" || h == "phone" || h == "phonenumber" -> return Kind.USERNAME to true
                h.contains("otp") || h == "one-time-code" || h.startsWith("creditcard") || h.startsWith("postal") || h == "name" -> return Kind.IGNORE to false
            }
        }
        // 2. input type
        val cls = n.inputType and CLASS_MASK
        val v = n.inputType and VAR_MASK
        if (cls == CLASS_TEXT && (v == VAR_PASSWORD || v == VAR_VISIBLE_PASSWORD || v == VAR_WEB_PASSWORD)) return Kind.PASSWORD to false
        if (cls == CLASS_NUMBER && v == VAR_NUM_PASSWORD) return Kind.PASSWORD to false
        if (cls == CLASS_TEXT && (v == VAR_EMAIL || v == VAR_WEB_EMAIL)) return Kind.USERNAME to false
        // 3. HTML
        val tag = n.htmlTag?.lowercase()
        if (tag != null) {
            val type = n.htmlAttrs["type"]?.lowercase() ?: "text"
            val ac = n.htmlAttrs["autocomplete"]?.lowercase()?.split(' ')?.lastOrNull() ?: ""
            if (tag != "input" && tag != "textarea") return Kind.IGNORE to false
            if (type in setOf("hidden", "submit", "button", "checkbox", "radio", "file", "image", "reset", "range", "color", "date", "number")) return Kind.IGNORE to false
            when (ac) {
                "new-password" -> return Kind.NEW_PASSWORD to false
                "current-password" -> return Kind.PASSWORD to false
                "username", "email", "webauthn" -> return Kind.USERNAME to true
                "one-time-code", "cc-number", "cc-csc", "cc-exp" -> return Kind.IGNORE to false
            }
            if (type == "password") return Kind.PASSWORD to false
            if (type == "email" || type == "tel") return Kind.USERNAME to false
            if (type == "search") return Kind.IGNORE to false
        }
        if (cls == CLASS_TEXT && v == VAR_URI) return Kind.IGNORE to false
        // 4. words in ids, hints, names, labels
        val words = listOfNotNull(n.idEntry, n.hint, n.htmlAttrs["name"], n.htmlAttrs["id"], n.htmlAttrs["placeholder"],
            n.htmlAttrs["aria-label"], n.htmlAttrs["label"]).joinToString(" ").lowercase()
        if (words.isNotBlank()) {
            if (IGNORE_WORDS.any { words.contains(it) }) return Kind.IGNORE to false
            if (PASS_WORDS.any { words.contains(it) } || Regex("\\bpass\\b|_pass|pass_|passw").containsMatchIn(words)) {
                // a visible-text field named "password" is still a password field (custom views without inputType)
                return Kind.PASSWORD to false
            }
            if (USER_WORDS.any { words.contains(it) }) return Kind.USERNAME to false
        }
        return if (cls == CLASS_TEXT || cls == 0 || tag == "input") Kind.TEXT to false else Kind.UNKNOWN to false
    }
}
