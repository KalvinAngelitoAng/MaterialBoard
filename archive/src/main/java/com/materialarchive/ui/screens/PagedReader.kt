package com.materialarchive.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.PagerState
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.zIndex
import com.materialarchive.data.AppSettings
import com.materialarchive.data.Block
import com.materialarchive.data.Chapter
import com.materialarchive.data.ParaStyle
import com.materialarchive.ui.components.LoadingPanel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.launch
import kotlinx.coroutines.yield

// =====================================================================
// Model halaman
// =====================================================================

/** Isi halaman. [body] = indeks paragraf isi bab, −1 untuk judul/catatan/penutup. */
sealed interface PageEntry {
    val body: Int

    data class Title(val heading: ChapterHeading) : PageEntry {
        override val body: Int get() = -1
    }

    data class Label(val text: String) : PageEntry {
        override val body: Int get() = -1
    }

    data class Text(
        val text: AnnotatedString,
        val style: ParaStyle,
        val note: Boolean,
        override val body: Int,
    ) : PageEntry

    data class Rule(override val body: Int) : PageEntry

    data class Image(val block: Block.Image, override val body: Int) : PageEntry

    data object Footer : PageEntry {
        override val body: Int get() = -1
    }
}

/** [firstBody] = paragraf isi pertama di halaman (atau paragraf berikutnya bila halaman hanya berisi judul/catatan). */
class Page(val entries: List<PageEntry>, val firstBody: Int)

private val PAGE_PAD_H = 24.dp
private val PAGE_PAD_TOP = 104.dp
private val PAGE_PAD_BOTTOM = 112.dp
private const val PAGE_FILL = 0.97f

/** Urutan isi bab untuk mode halaman: judul, catatan, isi, catatan akhir, penutup. */
private fun flatten(chapter: Chapter, heading: ChapterHeading, showNotes: Boolean): List<PageEntry> = buildList {
    add(PageEntry.Title(heading))
    fun addNotes(label: String, blocks: List<Block>) {
        if (blocks.isEmpty()) return
        add(PageEntry.Label(label))
        blocks.forEach { b ->
            when (b) {
                is Block.Para -> add(PageEntry.Text(b.text, b.style, note = true, body = -1))
                Block.Rule -> add(PageEntry.Rule(-1))
                is Block.Image -> add(PageEntry.Image(b, -1))
            }
        }
    }
    if (showNotes) {
        addNotes("RINGKASAN", chapter.summary)
        addNotes("CATATAN PENULIS", chapter.notes)
    }
    chapter.body.forEachIndexed { i, b ->
        when (b) {
            is Block.Para -> add(PageEntry.Text(b.text, b.style, note = false, body = i))
            Block.Rule -> add(PageEntry.Rule(i))
            is Block.Image -> add(PageEntry.Image(b, i))
        }
    }
    if (showNotes) addNotes("CATATAN AKHIR", chapter.endNotes)
    add(PageEntry.Footer)
}

private fun AnnotatedString.trimEndSpace(): AnnotatedString {
    var e = length
    while (e > 0 && this[e - 1].isWhitespace()) e--
    return if (e == length) this else subSequence(0, e)
}

private fun AnnotatedString.trimStartSpace(): AnnotatedString {
    var s = 0
    while (s < length && this[s].isWhitespace()) s++
    return if (s == 0) this else subSequence(s, length)
}

/**
 * Membagi isi bab menjadi halaman. Setiap paragraf diukur dengan [TextMeasurer] memakai gaya yang
 * SAMA PERSIS dengan yang digambar, lalu dipotong di batas baris. Setiap potongan diukur ulang dan
 * dikurangi per baris bila masih terlalu tinggi, sehingga teks tidak pernah keluar halaman.
 */
private suspend fun paginate(
    entries: List<PageEntry>,
    measurer: TextMeasurer,
    settings: AppSettings,
    density: Density,
    widthPx: Int,
    limitPx: Float,
): List<Page> {
    // Semua ukuran dp dibulatkan ke piksel persis seperti modifier padding/height/Spacer saat digambar.
    val gapPx = with(density) { paragraphGap(settings).roundToPx().toFloat() }
    val quoteInsetPx = with(density) { QuoteBarWidth.roundToPx() + QuoteBarGap.roundToPx() }
    val titleGapPx = with(density) { TITLE_GAP_DP.dp.roundToPx().toFloat() }
    val ruleH = with(density) { RULE_HEIGHT_DP.dp.roundToPx().toFloat() }
    val imageH = with(density) { IMAGE_HEIGHT_DP.dp.roundToPx().toFloat() }
    val footerH = with(density) { FOOTER_HEIGHT_DP.dp.roundToPx().toFloat() }
    val black = Color.Black

    fun measure(text: AnnotatedString, style: TextStyle, width: Int): androidx.compose.ui.text.TextLayoutResult =
        measurer.measure(
            text = text,
            style = style,
            constraints = Constraints(maxWidth = width.coerceAtLeast(1)),
            density = density,
        )

    val pages = ArrayList<Page>()
    var current = ArrayList<PageEntry>()
    var used = 0f
    var nextBody = 0
    var pageFirstBody = -1

    fun closePage() {
        if (current.isEmpty()) return
        pages += Page(current, if (pageFirstBody >= 0) pageFirstBody else nextBody)
        current = ArrayList()
        used = 0f
        pageFirstBody = -1
    }

    fun add(entry: PageEntry, height: Float) {
        val gap = if (current.isEmpty()) 0f else gapPx
        current += entry
        used += gap + height
        if (entry.body >= 0) {
            if (pageFirstBody < 0) pageFirstBody = entry.body
            nextBody = entry.body + 1
        }
    }

    fun placeFixed(entry: PageEntry, height: Float) {
        if (current.isNotEmpty() && used + gapPx + height > limitPx) closePage()
        add(entry, height)
    }

    var counter = 0
    for (entry in entries) {
        if (++counter % 8 == 0) yield()
        when (entry) {
            is PageEntry.Title -> {
                val label = measure(AnnotatedString(entry.heading.label), chapterLabelStyle(black), widthPx)
                val title = measure(AnnotatedString(entry.heading.title), chapterTitleStyle(settings, black), widthPx)
                placeFixed(entry, label.size.height + titleGapPx + title.size.height)
            }

            is PageEntry.Label -> {
                val h = measure(AnnotatedString(entry.text), chapterLabelStyle(black), widthPx).size.height.toFloat()
                placeFixed(entry, h)
            }

            is PageEntry.Rule -> placeFixed(entry, ruleH)
            is PageEntry.Image -> placeFixed(entry, imageH)
            PageEntry.Footer -> placeFixed(entry, footerH)

            is PageEntry.Text -> {
                val style = paraTextStyle(settings, entry.style, black, entry.note)
                val width = if (entry.style == ParaStyle.Quote) widthPx - quoteInsetPx else widthPx
                var rest = entry.text
                var guard = 0
                while (rest.isNotEmpty() && guard++ < 10_000) {
                    val gap = if (current.isEmpty()) 0f else gapPx
                    val avail = limitPx - used - gap
                    val layout = measure(rest, style, width)
                    val fullH = layout.size.height.toFloat()
                    if (fullH <= avail) {
                        add(entry.copy(text = rest), fullH)
                        break
                    }
                    var lines = 0
                    while (lines < layout.lineCount && layout.getLineBottom(lines) <= avail) lines++
                    if (lines == 0) {
                        if (current.isNotEmpty()) {
                            closePage()
                            continue
                        }
                        // Satu baris lebih tinggi dari halaman: tetap ditaruh supaya tidak berulang tanpa akhir.
                        lines = 1
                    }
                    if (lines >= layout.lineCount) {
                        add(entry.copy(text = rest), fullH)
                        break
                    }

                    fun chunkAt(lineCount: Int): Pair<AnnotatedString, Int> {
                        val end = layout.getLineEnd(lineCount - 1).coerceIn(1, rest.length)
                        var piece = rest.subSequence(0, end).trimEndSpace()
                        val midWord = end < rest.length && rest[end - 1].isLetter() && rest[end].isLetter()
                        if (midWord) piece = buildAnnotatedString {
                            append(piece)
                            append("-")
                        }
                        return piece to end
                    }

                    var (piece, end) = chunkAt(lines)
                    var pieceH = measure(piece, style, width).size.height.toFloat()
                    while (pieceH > avail && lines > 1) {
                        lines--
                        val c = chunkAt(lines)
                        piece = c.first
                        end = c.second
                        pieceH = measure(piece, style, width).size.height.toFloat()
                    }
                    if (pieceH > avail && current.isNotEmpty()) {
                        closePage()
                        continue
                    }
                    add(entry.copy(text = piece), pieceH)
                    closePage()
                    if (end >= rest.length) break
                    rest = rest.subSequence(end, rest.length).trimStartSpace()
                }
            }
        }
    }
    closePage()
    if (pages.isEmpty()) pages += Page(listOf(PageEntry.Footer), 0)
    return pages
}

/** Halaman awal: halaman tempat paragraf [block] dimulai, atau halaman terakhir sebelum paragraf itu. */
private fun startPage(pages: List<Page>, block: Int): Int {
    if (block <= 0) return 0
    val exact = pages.indexOfFirst { it.firstBody == block }
    if (exact >= 0) return exact
    return pages.indexOfLast { it.firstBody <= block }.coerceAtLeast(0)
}

// =====================================================================
// Komponen
// =====================================================================

@Composable
fun PagedReader(
    chapter: Chapter,
    heading: ChapterHeading,
    settings: AppSettings,
    colors: ReaderColors,
    flip: Boolean,
    startBlock: () -> Int,
    hasNext: Boolean,
    onNext: () -> Unit,
    onToggleBars: () -> Unit,
    onBarsVisible: (Boolean) -> Unit,
    onPosition: (block: Int, fraction: Float) -> Unit,
    onSave: (block: Int, fraction: Float) -> Unit,
) {
    BoxWithConstraints(
        Modifier
            .fillMaxSize()
            .background(colors.background),
    ) {
        val density = LocalDensity.current
        val widthPx = constraints.maxWidth
        val heightPx = constraints.maxHeight
        val measurer = rememberTextMeasurer(cacheSize = 0)
        var pages by remember { mutableStateOf<List<Page>?>(null) }
        var generation by remember { mutableIntStateOf(0) }
        val currentStart by rememberUpdatedState(startBlock)

        LaunchedEffect(
            chapter, widthPx, heightPx, density,
            settings.fontSize, settings.lineHeight, settings.readerFont, settings.justify, settings.showNotes,
        ) {
            pages = null
            val areaW = widthPx - with(density) { PAGE_PAD_H.roundToPx() * 2 }
            val areaH = heightPx - with(density) { PAGE_PAD_TOP.roundToPx() + PAGE_PAD_BOTTOM.roundToPx() }
            if (areaW <= 0 || areaH <= 0) return@LaunchedEffect
            val result = paginate(
                entries = flatten(chapter, heading, settings.showNotes),
                measurer = measurer,
                settings = settings,
                density = density,
                widthPx = areaW,
                limitPx = areaH * PAGE_FILL,
            )
            generation++
            pages = result
        }

        val p = pages
        if (p == null) {
            Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) { LoadingPanel() }
        } else {
            key(generation) {
                PagerContent(
                    pages = p,
                    initialPage = remember { startPage(p, currentStart()) },
                    settings = settings,
                    colors = colors,
                    flip = flip,
                    hasNext = hasNext,
                    onNext = onNext,
                    onToggleBars = onToggleBars,
                    onBarsVisible = onBarsVisible,
                    onPosition = onPosition,
                    onSave = onSave,
                )
            }
        }
    }
}

@Composable
private fun PagerContent(
    pages: List<Page>,
    initialPage: Int,
    settings: AppSettings,
    colors: ReaderColors,
    flip: Boolean,
    hasNext: Boolean,
    onNext: () -> Unit,
    onToggleBars: () -> Unit,
    onBarsVisible: (Boolean) -> Unit,
    onPosition: (block: Int, fraction: Float) -> Unit,
    onSave: (block: Int, fraction: Float) -> Unit,
) {
    val pagerState = rememberPagerState(initialPage = initialPage.coerceIn(0, pages.lastIndex)) { pages.size }
    val scope = rememberCoroutineScope()
    val currentOnPosition by rememberUpdatedState(onPosition)
    val currentOnSave by rememberUpdatedState(onSave)
    val currentOnBars by rememberUpdatedState(onBarsVisible)
    val currentToggle by rememberUpdatedState(onToggleBars)

    fun position(page: Int): Pair<Int, Float> {
        val safe = page.coerceIn(0, pages.lastIndex)
        val f = if (pages.size <= 1) 1f else safe.toFloat() / pages.lastIndex
        return pages[safe].firstBody to f
    }

    LaunchedEffect(pagerState) {
        var first = true
        snapshotFlow { pagerState.currentPage }
            .distinctUntilChanged()
            .collectLatest { page ->
                if (!first) currentOnBars(false)
                first = false
                val (b, f) = position(page)
                currentOnPosition(b, f)
                delay(700)
                currentOnSave(b, f)
            }
    }

    DisposableEffect(Unit) {
        onDispose {
            val (b, f) = position(pagerState.currentPage)
            currentOnSave(b, f)
        }
    }

    Box(Modifier.fillMaxSize()) {
        HorizontalPager(
            state = pagerState,
            modifier = Modifier.fillMaxSize(),
            beyondViewportPageCount = 1,
            key = { it },
        ) { page ->
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .then(if (flip) Modifier.pageTurn(pagerState, page) else Modifier)
                    .background(colors.background)
                    .pointerInput(Unit) {
                        detectTapGestures(onTap = { o ->
                            val w = size.width
                            when {
                                o.x < w * 0.25f -> scope.launch {
                                    if (pagerState.currentPage > 0) pagerState.animateScrollToPage(pagerState.currentPage - 1)
                                }

                                o.x > w * 0.75f -> scope.launch {
                                    if (pagerState.currentPage < pages.lastIndex) pagerState.animateScrollToPage(pagerState.currentPage + 1)
                                }

                                else -> currentToggle()
                            }
                        })
                    },
            ) {
                PageView(pages[page], settings, colors, hasNext, onNext)
            }
        }
        BasicText(
            text = "${pagerState.currentPage + 1} / ${pages.size}",
            style = TextStyle(color = colors.dim, fontSize = 12.sp, textAlign = TextAlign.Center),
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .padding(bottom = 92.dp),
        )
    }
}

@Composable
private fun PageView(page: Page, settings: AppSettings, colors: ReaderColors, hasNext: Boolean, onNext: () -> Unit) {
    val gap = paragraphGap(settings)
    Column(
        Modifier
            .fillMaxSize()
            .padding(start = PAGE_PAD_H, end = PAGE_PAD_H, top = PAGE_PAD_TOP, bottom = PAGE_PAD_BOTTOM),
    ) {
        page.entries.forEachIndexed { i, e ->
            if (i > 0) Spacer(Modifier.height(gap))
            when (e) {
                is PageEntry.Title -> ChapterTitleView(e.heading, settings, colors)
                is PageEntry.Label -> NoteLabelView(e.text, colors)
                is PageEntry.Text -> ParaView(e.text, e.style, settings, colors, note = e.note)
                is PageEntry.Rule -> BlockView(Block.Rule, settings, colors)
                is PageEntry.Image -> BlockView(e.block, settings, colors)
                PageEntry.Footer -> ChapterFooter(hasNext, colors, onNext)
            }
        }
    }
}

/**
 * Efek halaman berputar seperti buku, sepenuhnya di graphicsLayer/drawWithContent (tanpa rekomposisi saat diseret).
 * o = (currentPage − page) + currentPageOffsetFraction.
 */
fun Modifier.pageTurn(state: PagerState, page: Int): Modifier = this
    .zIndex(-page.toFloat())
    .graphicsLayer {
        val o = (state.currentPage - page) + state.currentPageOffsetFraction
        translationX = o * size.width
        if (o > 0f) {
            transformOrigin = TransformOrigin(0f, 0.5f)
            rotationY = -90f * o.coerceAtMost(1f)
            cameraDistance = 14f * density
            alpha = if (o >= 0.98f) 0f else 1f
        } else {
            transformOrigin = TransformOrigin.Center
            rotationY = 0f
            alpha = 1f
        }
    }
    .drawWithContent {
        drawContent()
        val o = (state.currentPage - page) + state.currentPageOffsetFraction
        if (o > 0f && o < 1f) {
            drawRect(Color.Black.copy(alpha = (0.35f * o).coerceIn(0f, 1f)))
        } else if (o < 0f && o > -1f) {
            val strength = (4f * (1f + o) * (-o)).coerceIn(0f, 1f)
            drawRect(
                brush = Brush.horizontalGradient(
                    colors = listOf(Color.Black.copy(alpha = 0.45f * strength), Color.Transparent),
                    startX = 0f,
                    endX = size.width * 0.3f,
                ),
            )
        }
    }
