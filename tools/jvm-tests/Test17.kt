import com.materialboard.mbui.*
import com.nekokeys.keyboard.*
import java.io.File

/**
 * Japanese input: romaji -> kana (Gboard rules), kana -> kanji conversion quality, the candidate list
 * (partial phrases, kana forms, numbers, single kanji, completions), learning, and speed.
 * Needs board/src/main/assets/ja_dict.bin + ja_conn.bin (python3 tools/build_japanese.py path/to/mozc).
 * Optional argument: path to Mozc's src/data/dictionary_oss/evaluation.tsv for the Mozc regression set.
 */
fun main(args: Array<String>) {
    var fails = 0
    fun check(n: String, ok: Boolean, x: String = "") { if (!ok) fails++; println((if (ok) "PASS " else "FAIL ") + n + (if (x.isEmpty()) "" else "  [$x]")) }

    // ---------- romaji ----------
    fun kana(s: String, flush: Boolean = true): String { val c = JaComposer(); for (ch in s) c.type(ch); if (flush) c.flush(); return c.display }
    val rom = listOf(
        "nihongo" to "にほんご", "konnichiha" to "こんにちは", "konnnichiha" to "こんにちは", "konna" to "こんな",
        "kanji" to "かんじ", "kitte" to "きって", "matcha" to "まっちゃ", "shinnyuu" to "しんにゅう", "honn" to "ほん",
        "kyou" to "きょう", "sha" to "しゃ", "sya" to "しゃ", "chi" to "ち", "ti" to "ち", "tsu" to "つ", "tu" to "つ",
        "fu" to "ふ", "hu" to "ふ", "ja" to "じゃ", "zya" to "じゃ", "jya" to "じゃ", "ra-men" to "らーめん",
        "xtu" to "っ", "ltu" to "っ", "xa" to "ぁ", "la" to "ぁ", "n'i" to "んい", "kan'i" to "かんい", "wo" to "を",
        "thi" to "てぃ", "dhi" to "でぃ", "fa" to "ふぁ", "vu" to "ゔ", "kka" to "っか", "ssha" to "っしゃ",
        "tokyo" to "ときょ", "toukyou" to "とうきょう", "hon" to "ほん", "z/" to "・", "z." to "…", "kya" to "きゃ",
        "onnna" to "おんな", "minna" to "みんな", "sanpo" to "さんぽ", "tenki" to "てんき", "denwa" to "でんわ"
    )
    for ((r, k) in rom) check("romaji $r -> $k", kana(r) == k, kana(r))
    check("pending consonant is shown", kana("kyouk", false) == "きょうk")
    check("n is shown until it is decided", kana("hon", false) == "ほn" && kana("hon") == "ほん")
    check("the reused n of nn is hidden", kana("honn", false) == "ほん")
    run {
        val c = JaComposer(); for (ch in "kyouha") c.type(ch); c.backspace()
        check("backspace removes the last kana", c.display == "きょう", c.display)
        c.type('k'); c.backspace(); check("backspace removes a pending letter", c.display == "きょう")
        val d = JaComposer(); for (ch in "hello") d.type(ch); d.flush()
        check("letters as typed are kept", d.raw == "hello", d.raw)
        val e = JaComposer(); for (ch in "honn") e.type(ch); e.backspace()
        check("backspace after nn removes ん", e.display == "ほ", e.display)
        val f = JaComposer(); for (ch in "kyouhaii") f.type(ch); f.dropKana(4)
        check("dropKana keeps the rest", f.display == "いい", f.display)
    }

    // ---------- layout ----------
    for (nr in listOf(true, false)) {
        val rows = Layouts.lettersJa(nr)
        check("Japanese layout rows are full width (number row $nr)", rows.all { r -> Math.abs(r.sumOf { it.weight.toDouble() } - 10.0) < 1e-3 })
        check("ー, 、 and 。 keys", rows.flatten().map { it.label }.containsAll(listOf("ー", "、", "。")))
        check("no accented letters in Japanese", rows.flatten().none { k -> k.alts.any { it in listOf("à", "é", "ñ") } })
    }
    check("Japanese symbol pages are full width", listOf(Layouts.symbols1(true), Layouts.symbols2(true), Layouts.numpad(true)).all { p ->
        p.all { r -> Math.abs(r.sumOf { it.weight.toDouble() } - 10.0) < 1e-3 } } && Layouts.symbols1(true).flatten().any { it.label == "あいう" })

    // ---------- dictionary + conversion ----------
    val A = "board/src/main/assets/"
    val t0 = System.nanoTime()
    val dict = JaDict.open(File(A + "ja_dict.bin"), File(A + "ja_conn.bin"))
    check("dictionary opens", dict != null)
    if (dict == null) { println("$fails FAILED"); System.exit(1) }
    println("open: ${(System.nanoTime() - t0) / 1_000_000} ms, ${dict!!.size} readings")
    val conv = JaConverter(dict, JaHistory(null))

    val sents = listOf(
        "きょうはいいてんきですね" to "今日はいい天気ですね", "わたしのなまえはたなかです" to "私の名前は田中です",
        "にほんごをべんきょうしています" to "日本語を勉強しています", "えきまでどのくらいかかりますか" to "駅までどのくらいかかりますか",
        "よろしくおねがいします" to "よろしくお願いします", "いまなんじですか" to "今何時ですか", "ごはんをたべました" to "ご飯を食べました",
        "ともだちとえいがをみにいきました" to "友達と映画を見に行きました", "かいしゃにいく" to "会社に行く",
        "でんしゃがおくれています" to "電車が遅れています", "しゅくだいがおわらない" to "宿題が終わらない",
        "あたまがいたい" to "頭が痛い", "へやをそうじする" to "部屋を掃除する", "みずをのみたい" to "水を飲みたい",
        "とうきょうにすんでいます" to "東京に住んでいます", "しごとがいそがしい" to "仕事が忙しい", "このほんはおもしろい" to "この本は面白い",
        "でんわばんごうをおしえてください" to "電話番号を教えてください", "たんじょうびおめでとう" to "誕生日おめでとう",
        "らいねんにほんにりょこうしたい" to "来年日本に旅行したい", "せんせいにしつもんする" to "先生に質問する",
        "いっしょにかえりましょう" to "一緒に帰りましょう", "たのしみにしています" to "楽しみにしています",
        "しんぱいしないでください" to "心配しないでください", "だいじょうぶですか" to "大丈夫ですか", "かれはやさしいひとです" to "彼は優しい人です",
        "にもつをおくる" to "荷物を送る", "しけんにごうかくした" to "試験に合格した", "へんじがおそくなってすみません" to "返事が遅くなってすみません",
        "おつかれさまでした" to "お疲れ様でした", "かいものにいってきます" to "買い物に行ってきます", "じかんがない" to "時間がない",
        "おんがくをきくのがすきです" to "音楽を聞くのが好きです", "まいにちうんどうしている" to "毎日運動している",
        "もうすこしゆっくりはなしてください" to "もう少しゆっくり話してください", "てつだってくれてありがとう" to "手伝ってくれてありがとう",
        "あとでれんらくします" to "後で連絡します", "しりょうをかくにんしてください" to "資料を確認してください",
        "けいざいがせいちょうしている" to "経済が成長している", "せかいでいちばんたかいやま" to "世界で一番高い山",
        // harder ones (homophones, kana-vs-kanji preferences): these are what learning and the candidate list are for
        "あしたはあめがふるかもしれません" to "明日は雨が降るかもしれません", "これはなんですか" to "これは何ですか",
        "かんじをおぼえるのはむずかしい" to "漢字を覚えるのは難しい", "きのうはよくねむれなかった" to "昨日はよく眠れなかった",
        "あさごはんをつくる" to "朝ご飯を作る", "さむいのでまどをしめてください" to "寒いので窓を閉めてください",
        "びょういんにいかなければならない" to "病院に行かなければならない", "くうこうまでくるまでおくります" to "空港まで車で送ります",
        "このみせのらーめんはおいしい" to "この店のラーメンはおいしい", "しゃしんをとってもいいですか" to "写真を撮ってもいいですか",
        "かぜをひいた" to "風邪をひいた", "けいたいでんわをなくした" to "携帯電話をなくした", "かいぎはなんじからですか" to "会議は何時からですか",
        "おなかがすいた" to "お腹が空いた", "かぞくはよにんです" to "家族は四人です", "ありがとうございます" to "ありがとうございます"
    )
    var ok = 0; var top5 = 0; var totMs = 0.0
    for ((r, want) in sents) {
        val t = System.nanoTime()
        val got = conv.convert(r)
        totMs += (System.nanoTime() - t) / 1e6
        if (got == want) ok++
        else {
            val inList = conv.candidates(r, false).take(5).any { it.text == want }
            if (inList) top5++
            println("   $r: got $got, want $want${if (inList) " (in top 5)" else ""}")
        }
    }
    println("sentences: top-1 $ok / ${sents.size}, +$top5 more in top 5, avg ${"%.1f".format(totMs / sents.size)} ms")
    check("sentence conversion: at least 75% top-1", ok * 100 >= sents.size * 75, "$ok/${sents.size}")
    check("sentence conversion: at least 85% in top 5", (ok + top5) * 100 >= sents.size * 85)

    // ---------- candidate list ----------
    val c1 = conv.candidates("きょうはいいてんき", true)
    check("best sentence first", c1[0].text == "今日はいい天気", c1[0].text)
    check("first phrase offered (commits only きょうは)", c1.any { it.text == "今日は" && it.consumed == 4 })
    check("first word offered", c1.any { it.text == "今日" && it.consumed == 3 })
    check("katakana and half-width offered", c1.any { it.text == "キョウハイイテンキ" } && c1.any { it.text == "ｷｮｳﾊｲｲﾃﾝｷ" })
    val c2 = conv.candidates("ありが", true)
    check("completion while typing: ありが -> ありがとう", c2.take(4).any { it.text == "ありがとう" }, c2.take(6).joinToString { it.text })
    check("no completions after the convert key", conv.candidates("ありが", false).none { it.kind == JaCand.PREDICT })
    val c3 = conv.candidates("かんじ", false)
    check("かんじ offers 漢字 and 感じ", c3.take(8).any { it.text == "漢字" } && c3.take(8).any { it.text == "感じ" })
    check("single kanji for かん", conv.candidates("かん", false).let { l -> l.any { it.text == "缶" } && l.any { it.kind == JaCand.KANJI } })
    val num = conv.candidates("2025", false).map { it.text }
    check("number forms", num.containsAll(listOf("2025", "２０２５", "二千二十五", "二〇二五")), num.toString())
    check("kanji numbers", JaText.kanjiNumber("10000") == "一万" && JaText.kanjiNumber("1234") == "千二百三十四" && JaText.kanjiNumber("110") == "百十")
    val c4 = conv.candidates("3じ", false)
    check("digits inside a reading: 3じ -> 3時", c4.take(5).any { it.text == "3時" }, c4.take(5).joinToString { it.text })
    val c5 = conv.candidates("へっぉ", true, raw = "hello")
    check("as typed: hello", c5.any { it.text == "hello" && it.kind == JaCand.RAW } && c5.any { it.text == "Hello" })
    val c6 = conv.candidates("きょう", true, tail = "k")
    check("pending letters stay after the conversion", c6[0].text.endsWith("k"), c6[0].text)
    check("punctuation converts with the text", conv.convert("ありがとう。") == "ありがとう。")
    check("symbols: まる -> ○", conv.candidates("まる", false).any { it.text == "○" })

    // ---------- learning ----------
    val hist = JaHistory(null)
    val conv2 = JaConverter(dict, hist)
    val before = conv2.convert("あめがふる")
    val pick = conv2.candidates("ふる", false).first { it.text == "降る" }
    conv2.learn(pick, true)
    val after = conv2.convert("あめがふる")
    check("a picked word wins next time", after == "雨が降る", "$before -> $after")
    check("a picked word is first for its reading", conv2.candidates("ふる", false)[0].text == "降る")
    hist.learn("ねこ", "ネコ", 2)
    check("learned katakana word comes first", conv2.candidates("ねこ", true)[0].text == "ネコ")
    hist.learnNext("今日", "は", "は")
    check("next-word suggestion", conv2.following("今日").any { it.text == "は" })
    hist.learn("しんがたあいふぉん", "新型アイフォン", 2)
    check("learned phrase not in the dictionary", conv2.candidates("しんがたあいふぉん", true).any { it.text == "新型アイフォン" })
    val tmp = File.createTempFile("jah", ".tsv"); tmp.delete()
    val h3 = JaHistory(tmp); h3.learn("ふる", "降る", 3); h3.learnNext("今日", "は", "は"); h3.save()
    val h4 = JaHistory(tmp)
    check("history survives a restart", h4.count("ふる", "降る") == 3 && h4.following("今日", 3).isNotEmpty())
    tmp.writeText("garbage\tline\nw\tx\n\u0000\n"); check("broken history file is ignored", JaHistory(tmp).size() == 0)
    tmp.delete()
    val big = JaHistory(null); for (i in 0 until 6000) big.learn("よみ$i", "語$i")
    check("history is bounded", big.size() <= 4000)

    // ---------- speed ----------
    val long = "きのうはともだちといっしょにしんじゅくのえいがかんでおもしろいえいがをみてからばんごはんをたべました"
    var worst = 0.0
    repeat(3) {
        val t = System.nanoTime(); conv.candidates(long, true); worst = maxOf(worst, (System.nanoTime() - t) / 1e6)
    }
    println("long sentence (${long.length} kana): ${conv.convert(long)}  worst ${"%.1f".format(worst)} ms")
    check("long sentence candidates under 150 ms on a PC", worst < 150)
    var keyMax = 0.0
    val typed = StringBuilder()
    for (ch in "watashihanihongonobenkyouwotsuduketeimasu") {
        val c = JaComposer(); typed.append(ch); for (x in typed) c.type(x)
        val t = System.nanoTime(); conv.candidates(c.kana, true, c.raw, c.pendingShown); keyMax = maxOf(keyMax, (System.nanoTime() - t) / 1e6)
    }
    println("per keystroke worst: ${"%.1f".format(keyMax)} ms")

    // ---------- Mozc regression set ----------
    val ev = args.getOrNull(0)?.let { File(it) }
    if (ev != null && ev.isFile) {
        var t = 0; var g = 0; var in10 = 0
        for (l in ev.readLines()) {
            val p = l.split("\t"); if (p.size < 5 || !p[0].startsWith("OK") || p[3] != "Conversion Match") continue
            t++
            val re = Regex(p[4])
            if (re.containsMatchIn(conv.convert(p[1]))) g++ else if (conv.candidates(p[1], false).take(10).any { re.containsMatchIn(it.text) }) in10++
        }
        println("Mozc evaluation (Conversion Match): top-1 $g / $t, +$in10 in top 10")
        check("Mozc evaluation: at least 85% top-1", g * 100 >= t * 85)
    }

    println(if (fails == 0) "ALL PASSED" else "$fails FAILED")
    if (fails > 0) System.exit(1)
}
