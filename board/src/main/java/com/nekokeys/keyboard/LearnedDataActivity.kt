package com.nekokeys.keyboard

import com.materialboard.mbui.*

import android.app.Activity
import android.app.AlertDialog
import android.content.res.ColorStateList
import android.graphics.Color
import android.graphics.drawable.GradientDrawable
import android.os.Bundle
import android.text.Editable
import android.text.InputType
import android.text.TextWatcher
import android.view.Gravity
import android.view.MenuItem
import android.view.View
import android.view.ViewGroup
import android.widget.BaseAdapter
import android.widget.Button
import android.widget.CheckBox
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.ListView
import android.widget.TextView
import android.widget.Toast

/**
 * Shows everything the keyboard learned from typing and lets the user fix it:
 *  - tab "Kata": new words (not in the dictionaries) -> delete, optionally block, or add by hand
 *  - tab "Pasangan": "word -> next word" pairs -> delete
 *  - tab "Diblokir": words deleted with "don't learn again" -> unblock
 * Runs in the same process as the keyboard, so it edits the very same [Predictor] the keyboard uses.
 */
class LearnedDataActivity : Activity() {
    // materialBoard colors (the palette chosen in Tampilan, light or dark)
    private val t by lazy { themeOf(Prefs(this)) }
    private val BG get() = t.surface
    private val CARD get() = t.surfaceLow
    private val LINE get() = t.surfaceHighest
    private val SEL get() = t.secondaryContainer
    private val TEXT get() = t.onSurface
    private val SUB get() = t.onSurfaceVariant
    private val ACC get() = t.primary
    private val ON_ACC get() = t.onPrimary
    private val ERR get() = if (t.dark) 0xFF93000A.toInt() else 0xFFBA1A1A.toInt()       // M3 error / error container
    private val ON_ERR get() = if (t.dark) 0xFFFFDAD6.toInt() else Color.WHITE
    private lateinit var tabGroup: MbButtonGroup

    /** One list row. [id] is unique inside its tab. */
    private class Row(val first: String, val second: String?, val count: Int) {
        val id: String = if (second == null) first else first + "\u0000" + second
    }

    private lateinit var predictor: Predictor
    private lateinit var summary: TextView
    private lateinit var hint: TextView
    private lateinit var empty: TextView
    private lateinit var list: ListView
    private lateinit var search: EditText
    private lateinit var sortBtn: Button
    private lateinit var selectBtn: Button
    private lateinit var actBtn: Button
    private lateinit var addBtn: Button

    private var words: List<Row> = emptyList()
    private var pairs: List<Row> = emptyList()
    private var blockedRows: List<Row> = emptyList()
    private var loaded = false
    private var shown: List<Row> = emptyList()
    private val selected = HashSet<String>()
    private var tab = 0          // 0 = words, 1 = pairs, 2 = blocked
    private var sort = 0         // 0 = most used first, 1 = least used first, 2 = A-Z
    private var query = ""

    private fun dp(v: Int) = (v * resources.displayMetrics.density).toInt()
    private fun dpf(v: Float) = v * resources.displayMetrics.density

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        title = "Data belajar"
        actionBar?.hide()
        predictor = Predictor.get(this)
        window.decorView.setBackgroundColor(BG)
        if (android.os.Build.VERSION.SDK_INT < 35) {     // Android 15+ draws edge to edge and ignores bar colors
            @Suppress("DEPRECATION") window.statusBarColor = BG
            @Suppress("DEPRECATION") window.navigationBarColor = BG
        }
        if (android.os.Build.VERSION.SDK_INT >= 30) {
            val light = android.view.WindowInsetsController.APPEARANCE_LIGHT_STATUS_BARS or android.view.WindowInsetsController.APPEARANCE_LIGHT_NAVIGATION_BARS
            window.insetsController?.setSystemBarsAppearance(if (t.dark) 0 else light, light)
        }

        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(16), dp(8), dp(16), dp(12))
        }
        setContentView(root)
        EdgeToEdge.padForSystemBars(root)
        root.addView(IconView(this, IconView.BACK, TEXT).apply { contentDescription = "Kembali"; setOnClickListener { finish() } },
            LinearLayout.LayoutParams(dp(48), dp(48)).apply { leftMargin = -dp(8); topMargin = dp(8) })
        root.addView(TextView(this).apply {
            text = "Data belajar"; textSize = 30f; setTextColor(TEXT); typeface = MbFont.get(this@LearnedDataActivity, 650)
            setPadding(dp(4), dp(12), 0, dp(8))
        })

        summary = label("Memuat…", 13f, SUB).apply { setPadding(dp(2), 0, 0, dp(8)) }
        root.addView(summary)

        tabGroup = MbButtonGroup(this, listOf("Kata", "Pasangan", "Diblokir")).apply {
            this.t = this@LearnedDataActivity.t; setInitial(0); onSelect = { switchTab(it) }
        }
        root.addView(tabGroup, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT))

        hint = label("", 12f, SUB).apply { setPadding(dp(2), dp(8), 0, dp(6)) }
        root.addView(hint)

        val bar = LinearLayout(this).apply { gravity = Gravity.CENTER_VERTICAL }
        search = EditText(this).apply {
            hint = "Cari…"
            setHintTextColor(SUB)
            setTextColor(TEXT)
            textSize = 15f
            setSingleLine()
            inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS
            typeface = MbFont.get(this@LearnedDataActivity, 400)
            background = rounded(LINE, 16f)
            setPadding(dp(16), dp(12), dp(16), dp(12))
            addTextChangedListener(object : TextWatcher {
                override fun beforeTextChanged(s: CharSequence?, a: Int, b: Int, c: Int) {}
                override fun onTextChanged(s: CharSequence?, a: Int, b: Int, c: Int) {}
                override fun afterTextChanged(e: Editable?) { query = e.toString().trim().lowercase(); applyFilter() }
            })
        }
        bar.addView(search, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
        sortBtn = Button(this).apply {
            isAllCaps = false
            stateListAnimator = null
            typeface = MbFont.get(this@LearnedDataActivity, 600, 40)
            textSize = 12f
            setTextColor(TEXT)
            background = rounded(SEL, 22f)
            setOnClickListener { sort = (sort + 1) % 3; applyFilter() }
        }
        bar.addView(sortBtn, LinearLayout.LayoutParams(dp(112), dp(44)).apply { leftMargin = dp(8) })
        root.addView(bar, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply { bottomMargin = dp(8) })

        val frame = android.widget.FrameLayout(this)
        list = ListView(this).apply {
            divider = null
            setSelector(android.R.color.transparent)
            adapter = Adapter()
            setOnItemClickListener { _, _, pos, _ ->
                val r = shown.getOrNull(pos) ?: return@setOnItemClickListener
                if (!selected.remove(r.id)) selected.add(r.id)
                (adapter as BaseAdapter).notifyDataSetChanged()
                updateBar()
            }
        }
        frame.addView(list, ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT)
        empty = label("", 14f, SUB).apply { gravity = Gravity.CENTER; setPadding(dp(24), dp(24), dp(24), dp(24)) }
        frame.addView(empty, android.widget.FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT))
        root.addView(frame, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f))

        val actions = LinearLayout(this).apply { gravity = Gravity.CENTER_VERTICAL }
        selectBtn = Button(this).apply {
            isAllCaps = false
            stateListAnimator = null
            typeface = MbFont.get(this@LearnedDataActivity, 600, 40)
            textSize = 13f
            setTextColor(TEXT)
            background = rounded(SEL, 22f)
            setOnClickListener { toggleSelectAll() }
        }
        addBtn = Button(this).apply {
            text = "Tambah"
            isAllCaps = false
            stateListAnimator = null
            typeface = MbFont.get(this@LearnedDataActivity, 600, 40)
            textSize = 13f
            setTextColor(TEXT)
            background = rounded(SEL, 22f)
            setOnClickListener { addWordDialog() }
        }
        actBtn = Button(this).apply {
            isAllCaps = false
            stateListAnimator = null
            typeface = MbFont.get(this@LearnedDataActivity, 600, 40)
            textSize = 14f
            setOnClickListener { confirmAction() }
        }
        actions.addView(selectBtn, LinearLayout.LayoutParams(0, dp(46), 1f))
        actions.addView(addBtn, LinearLayout.LayoutParams(0, dp(46), 0.7f).apply { leftMargin = dp(6) })
        actions.addView(actBtn, LinearLayout.LayoutParams(0, dp(46), 1.4f).apply { leftMargin = dp(6) })
        root.addView(actions, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply { topMargin = dp(8) })

        paintTabs()
        applyFilter()
        reload()
    }

    override fun onOptionsItemSelected(item: MenuItem): Boolean {
        if (item.itemId == android.R.id.home) { finish(); return true }
        return super.onOptionsItemSelected(item)
    }

    override fun onPause() {
        predictor.saveAsync()
        super.onPause()
    }

    // ---------- data ----------

    private fun reload() {
        Thread {
            predictor.awaitReady()
            val w = predictor.learnedWords().map { Row(it.first, null, it.second) }
            val p = predictor.learnedPairs().map { Row(it.prev, it.next, it.count) }
            val b = predictor.blockedWords().map { Row(it, null, 0) }
            runOnUiThread {
                if (isFinishing || isDestroyed) return@runOnUiThread
                words = w; pairs = p; blockedRows = b
                loaded = true
                selected.clear()
                applyFilter()
            }
        }.start()
    }

    /** Runs a change off the main thread, writes it to disk, then refreshes the lists. */
    private fun mutate(msg: (Int) -> String, op: () -> Int) {
        Thread {
            val n = op()
            predictor.saveBlocking()
            runOnUiThread {
                if (isFinishing || isDestroyed) return@runOnUiThread
                Toast.makeText(this, msg(n), Toast.LENGTH_SHORT).show()
                reload()
            }
        }.start()
    }

    // ---------- UI state ----------

    private fun current(): List<Row> = when (tab) { 0 -> words; 1 -> pairs; else -> blockedRows }

    private fun switchTab(i: Int) {
        if (tab == i) return
        tab = i
        selected.clear()
        paintTabs()
        applyFilter()
    }

    private fun paintTabs() {
        hint.text = when (tab) {
            0 -> "Kata yang tidak ada di kamus tapi pernah kamu ketik. Ketuk untuk memilih lalu hapus yang keliru, misalnya salah ketik yang terlanjur dipelajari."
            1 -> "Urutan dua kata yang pernah kamu ketik berurutan. Ini dipakai untuk menebak kata berikutnya. Hapus pasangan yang salah atau tidak kamu mau."
            else -> "Kata yang sudah kamu hapus dan tidak akan dipelajari lagi. Pilih lalu buka blokir kalau mau keyboard mempelajarinya lagi."
        }
        addBtn.visibility = if (tab == 0) View.VISIBLE else View.GONE
        sortBtn.visibility = if (tab == 2) View.GONE else View.VISIBLE
    }

    private fun applyFilter() {
        val q = query
        var rows = current().filter { q.isEmpty() || it.first.contains(q) || (it.second?.contains(q) == true) }
        rows = when {
            tab == 2 || sort == 2 -> rows.sortedWith(compareBy({ it.first }, { it.second ?: "" }))
            sort == 0 -> rows.sortedByDescending { it.count }
            else -> rows.sortedBy { it.count }
        }
        shown = rows
        selected.retainAll(current().map { it.id }.toSet())
        sortBtn.text = arrayOf("Terbanyak", "Tersedikit", "A–Z")[sort]
        (list.adapter as BaseAdapter).notifyDataSetChanged()
        summary.text = if (!loaded) "Memuat…" else
            "${words.size} kata baru  •  ${pairs.size} pasangan kata  •  ${blockedRows.size} diblokir"
        empty.text = when {
            !loaded -> "Memuat data…"
            shown.isNotEmpty() -> ""
            q.isNotEmpty() -> "Tidak ada hasil untuk \"$q\"."
            tab == 0 -> "Belum ada kata baru yang dipelajari."
            tab == 1 -> "Belum ada pasangan kata."
            else -> "Tidak ada kata yang diblokir."
        }
        empty.visibility = if (empty.text.isEmpty()) View.GONE else View.VISIBLE
        updateBar()
    }

    private fun updateBar() {
        val n = selected.size
        val allShown = shown.isNotEmpty() && shown.all { it.id in selected }
        selectBtn.text = if (allShown) "Batal pilih" else "Pilih semua (${shown.size})"
        selectBtn.isEnabled = shown.isNotEmpty()
        val danger = tab != 2
        actBtn.text = if (tab == 2) "Buka blokir ($n)" else "Hapus ($n)"
        actBtn.isEnabled = n > 0
        actBtn.alpha = if (n > 0) 1f else 0.45f
        actBtn.setTextColor(if (danger) ON_ERR else ON_ACC)
        actBtn.background = rounded(if (danger) ERR else ACC, 22f)
    }

    private fun toggleSelectAll() {
        val allShown = shown.isNotEmpty() && shown.all { it.id in selected }
        if (allShown) shown.forEach { selected.remove(it.id) } else shown.forEach { selected.add(it.id) }
        (list.adapter as BaseAdapter).notifyDataSetChanged()
        updateBar()
    }

    // ---------- actions ----------

    private fun confirmAction() {
        val rows = current().filter { it.id in selected }
        if (rows.isEmpty()) return
        when (tab) {
            0 -> {
                val box = CheckBox(this).apply {
                    text = "Jangan pelajari lagi"
                    isChecked = true
                    setTextColor(TEXT)
                    buttonTintList = ColorStateList.valueOf(ACC)
                }
                val wrap = LinearLayout(this).apply {
                    orientation = LinearLayout.VERTICAL
                    setPadding(dp(22), dp(8), dp(22), 0)
                    addView(label("Pasangan kata yang memuat kata ini ikut dihapus. Kalau \"jangan pelajari lagi\" dicentang, kata ini tidak akan masuk lagi walau kamu mengetiknya (bisa dibuka di tab Diblokir).", 13f, SUB))
                    addView(box, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply { topMargin = dp(10) })
                }
                AlertDialog.Builder(this)
                    .setTitle("Hapus ${rows.size} kata?")
                    .setView(wrap)
                    .setPositiveButton("Hapus") { _, _ ->
                        val ws = rows.map { it.first }
                        val block = box.isChecked
                        mutate({ "$it kata dihapus" }) { predictor.deleteWords(ws, block) }
                    }
                    .setNegativeButton("Batal", null)
                    .show()
            }
            1 -> AlertDialog.Builder(this)
                .setTitle("Hapus ${rows.size} pasangan kata?")
                .setMessage("Keyboard berhenti menebak kata berikutnya dari pasangan ini. Kalau kamu mengetiknya lagi nanti, pasangan itu bisa dipelajari ulang.")
                .setPositiveButton("Hapus") { _, _ ->
                    val ps = rows.map { it.first to (it.second ?: "") }
                    mutate({ "$it pasangan dihapus" }) { predictor.deletePairs(ps) }
                }
                .setNegativeButton("Batal", null)
                .show()
            else -> {
                val ws = rows.map { it.first }
                mutate({ "$it kata dibuka blokirnya" }) { predictor.unblock(ws) }
            }
        }
    }

    private fun addWordDialog() {
        val input = EditText(this).apply {
            hint = "Kata baru"
            setSingleLine()
            inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS
        }
        val wrap = LinearLayout(this).apply {
            setPadding(dp(22), dp(8), dp(22), 0)
            addView(input, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT))
        }
        AlertDialog.Builder(this)
            .setTitle("Tambah kata")
            .setView(wrap)
            .setPositiveButton("Tambah") { _, _ ->
                val w = input.text.toString()
                Thread {
                    val r = predictor.addWord(w)
                    if (r == 0) predictor.saveBlocking()
                    runOnUiThread {
                        if (isFinishing || isDestroyed) return@runOnUiThread
                        Toast.makeText(this, when (r) {
                            0 -> "Kata ditambahkan"
                            2 -> "Kata itu sudah ada di kamus"
                            else -> "Kata tidak valid (2–30 huruf, tanpa angka atau spasi)"
                        }, Toast.LENGTH_SHORT).show()
                        if (r == 0) reload()
                    }
                }.start()
            }
            .setNegativeButton("Batal", null)
            .show()
    }

    // ---------- list ----------

    private inner class Adapter : BaseAdapter() {
        override fun getCount() = shown.size
        override fun getItem(i: Int) = shown[i]
        override fun getItemId(i: Int) = i.toLong()

        override fun getView(i: Int, convert: View?, parent: ViewGroup?): View {
            // outer = transparent spacing (ListView ignores item margins), inner = the rounded row
            val outer = (convert as? LinearLayout) ?: LinearLayout(this@LearnedDataActivity).apply {
                setPadding(0, 0, 0, dp(5))
                val inner = LinearLayout(context).apply {
                    gravity = Gravity.CENTER_VERTICAL
                    setPadding(dp(12), dp(10), dp(14), dp(10))
                    val cb = CheckBox(context).apply {
                        isClickable = false
                        isFocusable = false
                        buttonTintList = ColorStateList.valueOf(ACC)
                    }
                    addView(cb, LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT))
                    addView(label("", 16f, TEXT), LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f).apply { leftMargin = dp(6) })
                    addView(label("", 13f, SUB))
                }
                addView(inner, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT))
            }
            val inner = outer.getChildAt(0) as LinearLayout
            val r = shown[i]
            val sel = r.id in selected
            (inner.getChildAt(0) as CheckBox).isChecked = sel
            (inner.getChildAt(1) as TextView).text = if (r.second == null) r.first else "${r.first}  \u2192  ${r.second}"
            (inner.getChildAt(2) as TextView).text = if (tab == 2) "" else "\u00D7${r.count}"
            inner.background = rounded(if (sel) SEL else CARD, if (sel) 28f else 16f)
            return outer
        }
    }

    // ---------- small UI kit ----------

    private fun rounded(color: Int, r: Float) = GradientDrawable().apply {
        setColor(color)
        cornerRadius = dpf(r)
    }

    private fun label(t: String, size: Float, color: Int) = TextView(this).apply {
        text = t
        textSize = size
        setTextColor(color)
        typeface = MbFont.get(this@LearnedDataActivity, 500)
    }
}
