package com.materialarchive.ui.screens

import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.automirrored.rounded.List
import androidx.compose.material.icons.rounded.ExpandLess
import androidx.compose.material.icons.rounded.ExpandMore
import androidx.compose.material.icons.rounded.Image
import androidx.compose.material.icons.rounded.TextFields
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.Hyphens
import androidx.compose.ui.text.style.LineBreak
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.view.WindowCompat
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.compose.viewModel
import com.materialarchive.app
import com.materialarchive.data.Ao3Client
import com.materialarchive.data.AppSettings
import com.materialarchive.data.Block
import com.materialarchive.data.Chapter
import com.materialarchive.data.HistoryEntry
import com.materialarchive.data.LibraryRepository
import com.materialarchive.data.ParaStyle
import com.materialarchive.data.ReaderBg
import com.materialarchive.data.ReaderFont
import com.materialarchive.data.ReaderMode
import com.materialarchive.data.SettingsRepository
import com.materialarchive.data.WorkDetail
import com.materialarchive.data.userMessage
import com.materialarchive.ui.components.ConnectedButtonGroup
import com.materialarchive.ui.components.ErrorPanel
import com.materialarchive.ui.components.ExpressiveSlider
import com.materialarchive.ui.components.Group
import com.materialarchive.ui.components.GroupRow
import com.materialarchive.ui.components.LoadingPanel
import com.materialarchive.ui.components.MorphButton
import com.materialarchive.ui.components.SwitchRow
import com.materialarchive.ui.components.pressable
import com.materialarchive.ui.openInBrowser
import com.materialarchive.ui.theme.LocalMotionPrefs
import com.materialarchive.ui.theme.SansFlex
import com.materialarchive.ui.theme.SansFlexRounded
import com.materialarchive.ui.theme.SemiBold
import java.util.Locale
import kotlin.math.roundToInt
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

// =====================================================================
// ViewModel
// =====================================================================

class ReaderVm(
    private val client: Ao3Client,
    private val library: LibraryRepository,
    val workId: Long,
    private val requestedChapter: Int,
) : ViewModel() {

    data class State(
        val detail: WorkDetail? = null,
        /** Bab yang sedang tampil (berubah hanya setelah bab baru berhasil dimuat). */
        val chapterIndex: Int = 0,
        val chapter: Chapter? = null,
        val loading: Boolean = true,
        val error: String? = null,
        /**
         * Bertambah saat bab mulai dimuat dan saat selesai dimuat. UI memakai key(token, mode) untuk
         * membuat ulang state daftar/pager; posisi dari token lama diabaikan.
         */
        val token: Int = 0,
    )

    private val _state = MutableStateFlow(State())
    val state: StateFlow<State> = _state.asStateFlow()

    /**
     * Posisi terkini di bab yang tampil (indeks paragraf isi + offset). Diperbarui langsung oleh UI,
     * dipakai saat mode baca berganti atau halaman dihitung ulang. Bukan state Compose.
     */
    var anchorBlock: Int = 0
        private set
    var anchorOffset: Int = 0
        private set

    /** Bab yang terakhir diminta beserta posisi awalnya (untuk "Coba lagi"). */
    private var targetIndex = 0
    private var targetBlock = 0
    private var targetOffset = 0

    private var job: Job? = null

    init {
        job = viewModelScope.launch {
            library.awaitLoaded()
            loadWork()
        }
    }

    private suspend fun loadWork() {
        _state.update { it.copy(loading = true, error = null) }
        try {
            val detail = client.work(workId)
            val progress = library.progressFor(workId)
            val count = detail.chapterList.size.coerceAtLeast(1)
            val wanted = if (requestedChapter >= 0) requestedChapter else progress?.chapterIndex ?: 0
            val index = wanted.coerceIn(0, count - 1)
            _state.update { it.copy(detail = detail, chapterIndex = index) }
            val restore = progress?.takeIf { it.chapterIndex == index }
            loadChapter(index, restore?.itemIndex ?: 0, restore?.itemOffset ?: 0)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            _state.update { it.copy(loading = false, error = e.userMessage()) }
        }
    }

    private suspend fun loadChapter(index: Int, startBlock: Int, startOffset: Int) {
        val detail = _state.value.detail ?: return
        targetIndex = index
        targetBlock = startBlock
        targetOffset = startOffset
        // Token naik dulu: penyimpanan posisi dari pembaca bab lama (mis. saat dibuang) diabaikan.
        _state.update { it.copy(loading = true, error = null, token = it.token + 1) }
        try {
            val ref = detail.chapterList.getOrNull(index)
            val chapter = client.chapter(
                workId = workId,
                chapterId = ref?.id ?: 0L,
                isFirst = index == 0,
                isLast = index >= detail.chapterList.lastIndex,
                workTitle = detail.title,
            )
            val block = startBlock.coerceIn(0, (chapter.body.size - 1).coerceAtLeast(0))
            anchorBlock = block
            anchorOffset = if (block == startBlock) startOffset.coerceAtLeast(0) else 0
            _state.update {
                it.copy(chapter = chapter, chapterIndex = index, loading = false, token = it.token + 1)
            }
            val fraction = if (chapter.body.isEmpty()) 0f else block.toFloat() / chapter.body.size
            persist(_state.value, block, anchorOffset, fraction)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            _state.update { it.copy(loading = false, error = e.userMessage()) }
        }
    }

    fun openChapter(index: Int) {
        val detail = _state.value.detail ?: return
        if (index !in detail.chapterList.indices) return
        job?.cancel()
        job = viewModelScope.launch { loadChapter(index, 0, 0) }
    }

    fun retry() {
        job?.cancel()
        job = viewModelScope.launch {
            if (_state.value.detail == null) loadWork() else loadChapter(targetIndex, targetBlock, targetOffset)
        }
    }

    /** Posisi langsung (tanpa menulis ke disk). [token] mencegah posisi bab lama tercatat di bab baru. */
    fun updateAnchor(token: Int, block: Int, offset: Int) {
        if (token != _state.value.token) return
        anchorBlock = block
        anchorOffset = offset
        targetBlock = block
        targetOffset = offset
    }

    /** Simpan progres ke pustaka. Diabaikan bila [token] sudah usang. */
    fun save(token: Int, block: Int, offset: Int, fraction: Float) {
        val s = _state.value
        if (token != s.token || s.chapter == null || s.loading) return
        anchorBlock = block
        anchorOffset = offset
        persist(s, block, offset, fraction)
    }

    private fun persist(s: State, block: Int, offset: Int, fraction: Float) {
        val detail = s.detail ?: return
        val chapter = s.chapter ?: return
        library.saveProgress(
            HistoryEntry(
                workId = workId,
                title = detail.title,
                author = detail.author,
                fandom = detail.fandoms.joinToString(", ") { it.name },
                rating = detail.rating,
                chapterIndex = s.chapterIndex,
                chapterCount = detail.chapterList.size.coerceAtLeast(1),
                chapterTitle = chapter.title,
                itemIndex = block,
                itemOffset = offset,
                fraction = fraction.coerceIn(0f, 1f),
                updatedAt = System.currentTimeMillis(),
            ),
        )
    }
}

// =====================================================================
// Gaya teks pembaca (dipakai bersama oleh mode Gulir dan pembagian halaman)
// =====================================================================

data class ReaderColors(val background: Color, val text: Color, val dim: Color, val accent: Color, val card: Color)

@Composable
fun readerColors(bg: ReaderBg): ReaderColors {
    val scheme = MaterialTheme.colorScheme
    return when (bg) {
        ReaderBg.Theme -> ReaderColors(scheme.surface, scheme.onSurface, scheme.onSurfaceVariant, scheme.primary, scheme.surfaceContainerLow)
        ReaderBg.Paper -> ReaderColors(Color(0xFFF4ECDD), Color(0xFF3A2E22), Color(0xFF7A6A58), Color(0xFF8A5A2B), Color(0xFFEBE0CC))
        ReaderBg.Night -> ReaderColors(Color(0xFF000000), Color(0xFFCFCBC4), Color(0xFF8A867F), Color(0xFFB9A6E0), Color(0xFF141414))
    }
}

fun readerFontFamily(font: ReaderFont): FontFamily = when (font) {
    ReaderFont.Serif -> FontFamily.Serif
    ReaderFont.Sans -> SansFlex
    ReaderFont.Mono -> FontFamily.Monospace
}

/** Gaya paragraf. Pembagian halaman WAJIB memakai fungsi ini juga supaya ukuran sama persis. */
fun paraTextStyle(settings: AppSettings, style: ParaStyle, color: Color, note: Boolean = false): TextStyle {
    val scale = if (note) 0.9f else 1f
    val size = settings.fontSize * scale * (if (style == ParaStyle.Heading) 1.2f else 1f)
    val align = when (style) {
        ParaStyle.Center -> TextAlign.Center
        ParaStyle.End -> TextAlign.End
        ParaStyle.Heading -> TextAlign.Start
        else -> if (settings.justify) TextAlign.Justify else TextAlign.Start
    }
    return TextStyle(
        color = color,
        fontSize = size.sp,
        lineHeight = (size * settings.lineHeight).sp,
        fontFamily = readerFontFamily(settings.readerFont),
        fontWeight = if (style == ParaStyle.Heading) FontWeight.Bold else null,
        textAlign = align,
        hyphens = Hyphens.Auto,
        lineBreak = LineBreak.Paragraph,
    )
}

fun chapterLabelStyle(color: Color): TextStyle = TextStyle(
    color = color,
    fontFamily = SansFlexRounded,
    fontWeight = SemiBold,
    fontSize = 13.sp,
    lineHeight = 18.sp,
    letterSpacing = 1.sp,
)

fun chapterTitleStyle(settings: AppSettings, color: Color): TextStyle {
    val size = settings.fontSize * 1.5f
    return TextStyle(
        color = color,
        fontFamily = SansFlex,
        fontWeight = SemiBold,
        fontSize = size.sp,
        lineHeight = (size * 1.25f).sp,
        letterSpacing = (-0.3).sp,
    )
}

/** Jarak antar-paragraf = ukuran huruf × 0,7 dp. */
fun paragraphGap(settings: AppSettings): Dp = (settings.fontSize * 0.7f).dp

val QuoteBarWidth = 3.dp
val QuoteBarGap = 14.dp

/** Lebar kutipan dikurangi 17 dp (garis 3 dp + celah 14 dp). */
val QuoteInset: Dp = QuoteBarWidth + QuoteBarGap

const val TITLE_GAP_DP = 6
const val RULE_HEIGHT_DP = 40
const val IMAGE_HEIGHT_DP = 64
const val FOOTER_HEIGHT_DP = 190

data class ChapterHeading(val label: String, val title: String)

@Composable
fun ChapterTitleView(heading: ChapterHeading, settings: AppSettings, colors: ReaderColors, modifier: Modifier = Modifier) {
    Column(modifier.fillMaxWidth()) {
        BasicText(heading.label, style = chapterLabelStyle(colors.accent))
        Spacer(Modifier.height(TITLE_GAP_DP.dp))
        BasicText(heading.title, style = chapterTitleStyle(settings, colors.text))
    }
}

@Composable
fun NoteLabelView(text: String, colors: ReaderColors, modifier: Modifier = Modifier) {
    BasicText(text, modifier = modifier.fillMaxWidth(), style = chapterLabelStyle(colors.dim))
}

/** Satu paragraf/garis/gambar. Tinggi garis dan gambar tetap supaya pembagian halaman akurat. */
@Composable
fun BlockView(
    block: Block,
    settings: AppSettings,
    colors: ReaderColors,
    modifier: Modifier = Modifier,
    note: Boolean = false,
) {
    when (block) {
        is Block.Para -> ParaView(block.text, block.style, settings, colors, modifier, note)
        Block.Rule -> Box(
            modifier = modifier
                .fillMaxWidth()
                .height(RULE_HEIGHT_DP.dp),
            contentAlignment = Alignment.Center,
        ) {
            Box(
                Modifier
                    .width(72.dp)
                    .height(1.dp)
                    .background(colors.dim.copy(alpha = 0.6f)),
            )
        }

        is Block.Image -> ImageCard(block, colors, modifier)
    }
}

@Composable
fun ParaView(
    text: AnnotatedString,
    style: ParaStyle,
    settings: AppSettings,
    colors: ReaderColors,
    modifier: Modifier = Modifier,
    note: Boolean = false,
) {
    val textStyle = paraTextStyle(settings, style, if (note) colors.dim else colors.text, note)
    if (style == ParaStyle.Quote) {
        Row(modifier.height(IntrinsicSize.Min)) {
            Box(
                Modifier
                    .width(QuoteBarWidth)
                    .fillMaxHeight()
                    .background(colors.accent.copy(alpha = 0.45f), RoundedCornerShape(2.dp)),
            )
            Spacer(Modifier.width(QuoteBarGap))
            BasicText(text, style = textStyle)
        }
    } else {
        BasicText(text, modifier = modifier.fillMaxWidth(), style = textStyle)
    }
}

@Composable
private fun ImageCard(block: Block.Image, colors: ReaderColors, modifier: Modifier) {
    val context = LocalContext.current
    val shape = RoundedCornerShape(16.dp)
    Row(
        modifier = modifier
            .fillMaxWidth()
            .height(IMAGE_HEIGHT_DP.dp)
            .pressable(shape = shape, onClick = { openInBrowser(context, block.src) }, role = Role.Button)
            .background(colors.card)
            .padding(horizontal = 16.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(Icons.Rounded.Image, contentDescription = null, tint = colors.accent)
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Text("Gambar · ketuk untuk membuka", color = colors.text, style = MaterialTheme.typography.labelLarge, maxLines = 1)
            if (block.alt.isNotBlank()) {
                Text(
                    block.alt,
                    color = colors.dim,
                    style = MaterialTheme.typography.bodySmall,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
    }
}

/** Penutup bab, tinggi tetap 190 dp. */
@Composable
fun ChapterFooter(
    hasNext: Boolean,
    colors: ReaderColors,
    onNext: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(
        modifier = modifier
            .fillMaxWidth()
            .height(FOOTER_HEIGHT_DP.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        Text("✦   ✦   ✦", color = colors.dim, style = MaterialTheme.typography.titleMedium)
        Spacer(Modifier.height(24.dp))
        if (hasNext) {
            MorphButton(text = "Bab berikutnya", icon = Icons.AutoMirrored.Rounded.KeyboardArrowRight, onClick = onNext)
        } else {
            Text("Tamat untuk saat ini", color = colors.text, style = MaterialTheme.typography.titleMedium)
        }
    }
}

// =====================================================================
// Layar pembaca
// =====================================================================

@Composable
fun ReaderScreen(workId: Long, initialChapter: Int, onBack: () -> Unit) {
    val a = app()
    val vm = viewModel { ReaderVm(a.client, a.library, workId, initialChapter) }
    val state by vm.state.collectAsStateWithLifecycle()
    val settings by a.settings.state.collectAsStateWithLifecycle()
    val colors = readerColors(settings.readerBg)
    val motion = LocalMotionPrefs.current

    var barsVisible by rememberSaveable { mutableStateOf(true) }
    var showChapters by remember { mutableStateOf(false) }
    var showText by remember { mutableStateOf(false) }
    var fraction by remember { mutableFloatStateOf(0f) }

    val view = LocalView.current
    DisposableEffect(settings.keepScreenOn) {
        view.keepScreenOn = settings.keepScreenOn
        onDispose { view.keepScreenOn = false }
    }

    // Status/navigation bar icons follow the reader background, not the app theme: "Kertas" in a dark theme needs dark
    // icons, "Malam" in a light theme needs light ones, or the clock and battery disappear.
    val lightBars = colors.background.luminance() > 0.5f
    DisposableEffect(lightBars) {
        val window = view.context.findActivity()?.window
        val bars = window?.let { WindowCompat.getInsetsController(it, view) }
        val beforeStatus = bars?.isAppearanceLightStatusBars
        val beforeNav = bars?.isAppearanceLightNavigationBars
        bars?.isAppearanceLightStatusBars = lightBars
        bars?.isAppearanceLightNavigationBars = lightBars
        onDispose {
            if (bars != null && beforeStatus != null && beforeNav != null) {
                bars.isAppearanceLightStatusBars = beforeStatus
                bars.isAppearanceLightNavigationBars = beforeNav
            }
        }
    }

    val detail = state.detail
    val chapter = state.chapter
    val chapterCount = detail?.chapterList?.size ?: 0
    val hasNext = state.chapterIndex < chapterCount - 1
    val hasPrev = state.chapterIndex > 0

    Box(
        Modifier
            .fillMaxSize()
            .background(colors.background),
    ) {
        when {
            state.error != null && !state.loading -> Box(
                Modifier
                    .fillMaxSize()
                    .statusBarsPadding()
                    .padding(top = 64.dp),
                contentAlignment = Alignment.Center,
            ) {
                ErrorPanel(state.error.orEmpty()) { vm.retry() }
            }

            state.loading || detail == null || chapter == null -> Box(
                Modifier.fillMaxSize(),
                contentAlignment = Alignment.Center,
            ) { LoadingPanel() }

            else -> {
                val heading = ChapterHeading(
                    label = "BAB ${state.chapterIndex + 1} DARI ${chapterCount.coerceAtLeast(1)}",
                    title = chapter.title,
                )
                val token = state.token
                androidx.compose.runtime.key(token, settings.readerMode) {
                    when (settings.readerMode) {
                        ReaderMode.Scroll -> ScrollReader(
                            chapter = chapter,
                            heading = heading,
                            settings = settings,
                            colors = colors,
                            startBlock = vm.anchorBlock,
                            startOffset = vm.anchorOffset,
                            hasNext = hasNext,
                            onNext = { vm.openChapter(state.chapterIndex + 1) },
                            onToggleBars = { barsVisible = !barsVisible },
                            onBarsVisible = { barsVisible = it },
                            onPosition = { block, offset, f ->
                                fraction = f
                                vm.updateAnchor(token, block, offset)
                            },
                            onSave = { block, offset, f -> vm.save(token, block, offset, f) },
                        )

                        ReaderMode.Slide, ReaderMode.Flip -> PagedReader(
                            chapter = chapter,
                            heading = heading,
                            settings = settings,
                            colors = colors,
                            flip = settings.readerMode == ReaderMode.Flip,
                            startBlock = { vm.anchorBlock },
                            hasNext = hasNext,
                            onNext = { vm.openChapter(state.chapterIndex + 1) },
                            onToggleBars = { barsVisible = !barsVisible },
                            onBarsVisible = { barsVisible = it },
                            onPosition = { block, f ->
                                fraction = f
                                vm.updateAnchor(token, block, 0)
                            },
                            onSave = { block, f -> vm.save(token, block, 0, f) },
                        )
                    }
                }
            }
        }

        // ---------- Bar atas ----------
        val barShown by animateFloatAsState(
            targetValue = if (barsVisible) 1f else 0f,
            animationSpec = motion.screenSpec(),
            label = "bars",
        )
        if (barsVisible || barShown > 0.01f) {
            Row(
                modifier = Modifier
                    .align(Alignment.TopCenter)
                    .graphicsLayer {
                        alpha = barShown.coerceIn(0f, 1f)
                        translationY = -(1f - barShown) * size.height
                    }
                    .fillMaxWidth()
                    .background(colors.background.copy(alpha = 0.96f))
                    .statusBarsPadding()
                    .padding(horizontal = 4.dp, vertical = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                IconButton(onClick = onBack) {
                    Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Kembali", tint = colors.text)
                }
                Column(Modifier.weight(1f)) {
                    Text(
                        text = detail?.title.orEmpty(),
                        color = colors.dim,
                        style = MaterialTheme.typography.labelMedium,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Text(
                        text = chapter?.title ?: "Memuat…",
                        color = colors.text,
                        style = MaterialTheme.typography.titleSmall,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                IconButton(onClick = { showChapters = true }, enabled = detail != null) {
                    Icon(Icons.AutoMirrored.Rounded.List, contentDescription = "Daftar bab", tint = colors.text)
                }
            }

            // ---------- Toolbar mengambang ----------
            Row(
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .graphicsLayer {
                        alpha = barShown.coerceIn(0f, 1f)
                        translationY = (1f - barShown) * (size.height + 48f)
                    }
                    .navigationBarsPadding()
                    .padding(bottom = 16.dp)
                    .background(MaterialTheme.colorScheme.surfaceContainerHighest, CircleShape)
                    .padding(horizontal = 6.dp, vertical = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                IconButton(onClick = { vm.openChapter(state.chapterIndex - 1) }, enabled = hasPrev && !state.loading) {
                    Icon(Icons.AutoMirrored.Rounded.KeyboardArrowLeft, contentDescription = "Bab sebelumnya")
                }
                Text(
                    text = if (chapterCount > 0) {
                        "Bab ${state.chapterIndex + 1}/$chapterCount · ${(fraction * 100).roundToInt().coerceIn(0, 100)}%"
                    } else {
                        "—"
                    },
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.onSurface,
                    modifier = Modifier.padding(horizontal = 8.dp),
                )
                IconButton(onClick = { showText = true }) {
                    Icon(Icons.Rounded.TextFields, contentDescription = "Tampilan teks")
                }
                IconButton(onClick = { vm.openChapter(state.chapterIndex + 1) }, enabled = hasNext && !state.loading) {
                    Icon(Icons.AutoMirrored.Rounded.KeyboardArrowRight, contentDescription = "Bab berikutnya")
                }
            }
        }
    }

    if (showChapters && detail != null) {
        val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = false)
        ModalBottomSheet(
            onDismissRequest = { showChapters = false },
            sheetState = sheetState,
        ) {
            Text(
                text = "Daftar bab",
                style = MaterialTheme.typography.titleLarge,
                modifier = Modifier.padding(start = 24.dp, bottom = 12.dp),
            )
            val listState = rememberLazyListState(
                initialFirstVisibleItemIndex = (state.chapterIndex - 2).coerceAtLeast(0),
            )
            LazyColumn(
                state = listState,
                contentPadding = PaddingValues(bottom = 24.dp),
            ) {
                itemsIndexed(detail.chapterList, key = { i, c -> "s-$i-${c.id}" }) { i, ch ->
                    val current = i == state.chapterIndex
                    GroupRow(
                        title = ch.title.ifBlank { "Bab ${i + 1}" },
                        index = i,
                        count = detail.chapterList.size,
                        modifier = Modifier.padding(horizontal = 16.dp, vertical = 1.dp),
                        subtitle = ch.date.ifBlank { null },
                        titleColor = if (current) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface,
                        onClick = {
                            showChapters = false
                            if (!current) vm.openChapter(i)
                        },
                    )
                }
            }
        }
    }

    if (showText) {
        TextSettingsSheet(settings = settings, repo = a.settings, onDismiss = { showText = false })
    }
}

// =====================================================================
// Mode Gulir
// =====================================================================

@Composable
private fun ScrollReader(
    chapter: Chapter,
    heading: ChapterHeading,
    settings: AppSettings,
    colors: ReaderColors,
    startBlock: Int,
    startOffset: Int,
    hasNext: Boolean,
    onNext: () -> Unit,
    onToggleBars: () -> Unit,
    onBarsVisible: (Boolean) -> Unit,
    onPosition: (block: Int, offset: Int, fraction: Float) -> Unit,
    onSave: (block: Int, offset: Int, fraction: Float) -> Unit,
) {
    val showNotesCard = settings.showNotes && (chapter.summary.isNotEmpty() || chapter.notes.isNotEmpty())
    val showEndCard = settings.showNotes && chapter.endNotes.isNotEmpty()
    val headerCount = 1 + (if (showNotesCard) 1 else 0)
    val bodySize = chapter.body.size

    val listState = rememberLazyListState(
        initialFirstVisibleItemIndex = if (startBlock > 0 || startOffset > 0) headerCount + startBlock else 0,
        initialFirstVisibleItemScrollOffset = if (startBlock > 0 || startOffset > 0) startOffset else 0,
    )

    val currentOnPosition by rememberUpdatedState(onPosition)
    val currentOnSave by rememberUpdatedState(onSave)
    val currentOnBars by rememberUpdatedState(onBarsVisible)

    fun position(index: Int, offset: Int, atEnd: Boolean): Triple<Int, Int, Float> = when {
        bodySize == 0 -> Triple(0, 0, if (atEnd) 1f else 0f)
        index < headerCount -> Triple(0, 0, 0f)
        index >= headerCount + bodySize -> Triple(bodySize - 1, 0, 1f)
        else -> {
            val b = index - headerCount
            Triple(b, offset, if (atEnd) 1f else (b.toFloat() / bodySize).coerceIn(0f, 1f))
        }
    }

    LaunchedEffect(listState) {
        snapshotFlow {
            Triple(listState.firstVisibleItemIndex, listState.firstVisibleItemScrollOffset, !listState.canScrollForward)
        }
            .distinctUntilChanged()
            .collectLatest { (i, o, end) ->
                val (b, off, f) = position(i, o, end)
                currentOnPosition(b, off, f)
                delay(700)
                currentOnSave(b, off, f)
            }
    }

    DisposableEffect(Unit) {
        onDispose {
            val (b, off, f) = position(
                listState.firstVisibleItemIndex,
                listState.firstVisibleItemScrollOffset,
                !listState.canScrollForward,
            )
            currentOnSave(b, off, f)
        }
    }

    val connection = remember {
        object : NestedScrollConnection {
            private var accumulated = 0f
            override fun onPreScroll(available: Offset, source: NestedScrollSource): Offset {
                val dy = available.y
                if ((dy < 0f && accumulated > 0f) || (dy > 0f && accumulated < 0f)) accumulated = 0f
                accumulated += dy
                if (accumulated < -12f) {
                    currentOnBars(false)
                    accumulated = 0f
                } else if (accumulated > 12f) {
                    currentOnBars(true)
                    accumulated = 0f
                }
                return Offset.Zero
            }
        }
    }

    val gap = paragraphGap(settings)
    var notesOpen by rememberSaveable { mutableStateOf(true) }
    var endOpen by rememberSaveable { mutableStateOf(true) }

    LazyColumn(
        state = listState,
        modifier = Modifier
            .fillMaxSize()
            .nestedScroll(connection)
            .pointerInput(Unit) { detectTapGestures(onTap = { onToggleBars() }) },
        contentPadding = PaddingValues(start = 24.dp, end = 24.dp, top = 120.dp, bottom = 160.dp),
        verticalArrangement = Arrangement.spacedBy(gap),
    ) {
        item(key = "title") { ChapterTitleView(heading, settings, colors) }
        if (showNotesCard) {
            item(key = "notes") {
                NotesCard(
                    title = "Catatan",
                    open = notesOpen,
                    onToggle = { notesOpen = !notesOpen },
                    colors = colors,
                ) {
                    if (chapter.summary.isNotEmpty()) {
                        NoteLabelView("RINGKASAN", colors)
                        chapter.summary.forEach { BlockView(it, settings, colors, note = true) }
                    }
                    if (chapter.notes.isNotEmpty()) {
                        if (chapter.summary.isNotEmpty()) Spacer(Modifier.height(8.dp))
                        NoteLabelView("CATATAN PENULIS", colors)
                        chapter.notes.forEach { BlockView(it, settings, colors, note = true) }
                    }
                }
            }
        }
        itemsIndexed(chapter.body, key = { i, _ -> "b$i" }) { _, block ->
            BlockView(block, settings, colors)
        }
        if (showEndCard) {
            item(key = "end") {
                NotesCard(
                    title = "Catatan akhir",
                    open = endOpen,
                    onToggle = { endOpen = !endOpen },
                    colors = colors,
                ) {
                    chapter.endNotes.forEach { BlockView(it, settings, colors, note = true) }
                }
            }
        }
        item(key = "footer") { ChapterFooter(hasNext, colors, onNext) }
    }
}

@Composable
private fun NotesCard(
    title: String,
    open: Boolean,
    onToggle: () -> Unit,
    colors: ReaderColors,
    content: @Composable () -> Unit,
) {
    val shape = RoundedCornerShape(24.dp)
    Column(
        Modifier
            .fillMaxWidth()
            .background(colors.card, shape)
            .animateContentSize(),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .pressable(shape = shape, onClick = onToggle, pressedScale = 0.99f)
                .padding(horizontal = 18.dp, vertical = 14.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(title, color = colors.text, style = MaterialTheme.typography.titleSmall, modifier = Modifier.weight(1f))
            Icon(
                if (open) Icons.Rounded.ExpandLess else Icons.Rounded.ExpandMore,
                contentDescription = if (open) "Lipat" else "Buka",
                tint = colors.dim,
            )
        }
        if (open) {
            Column(
                modifier = Modifier.padding(start = 18.dp, end = 18.dp, bottom = 16.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) { content() }
        }
    }
}

// =====================================================================
// Lembar tampilan teks
// =====================================================================

@Composable
fun TextSettingsSheet(settings: AppSettings, repo: SettingsRepository, onDismiss: () -> Unit) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    ModalBottomSheet(onDismissRequest = onDismiss, sheetState = sheetState) {
        Column(
            Modifier
                .verticalScroll(rememberScrollState())
                .padding(bottom = 24.dp),
        ) {
            Text(
                "Tampilan teks",
                style = MaterialTheme.typography.titleLarge,
                modifier = Modifier.padding(start = 24.dp, bottom = 8.dp),
            )
            ReadingControls(settings, repo)
        }
    }
}

/** Kontrol membaca, dipakai di lembar pembaca dan di Setelan. */
@Composable
fun ReadingControls(settings: AppSettings, repo: SettingsRepository) {
    var fontSize by remember(settings.fontSize) { mutableFloatStateOf(settings.fontSize) }
    var lineHeight by remember(settings.lineHeight) { mutableFloatStateOf(settings.lineHeight) }

    Column(Modifier.padding(horizontal = 20.dp)) {
        ControlLabel("Mode baca")
        ConnectedButtonGroup(
            options = ReaderMode.entries.map { it.label },
            selected = settings.readerMode.ordinal,
            onSelect = { repo.setReaderMode(ReaderMode.entries[it]) },
        )

        ControlLabel("Ukuran huruf · ${fontSize.roundToInt()} sp")
        ExpressiveSlider(
            value = fontSize,
            onValueChange = {
                fontSize = it
                repo.setFontSize(it)
            },
            valueRange = 14f..28f,
            step = 1f,
        )

        ControlLabel("Jarak baris · ${String.format(Locale.forLanguageTag("id-ID"), "%.1f", lineHeight)}×")
        ExpressiveSlider(
            value = lineHeight,
            onValueChange = {
                lineHeight = it
                repo.setLineHeight(it)
            },
            valueRange = 1.2f..2.2f,
            step = 0.1f,
        )

        ControlLabel("Huruf")
        ConnectedButtonGroup(
            options = ReaderFont.entries.map { it.label },
            selected = settings.readerFont.ordinal,
            onSelect = { repo.setReaderFont(ReaderFont.entries[it]) },
        )

        ControlLabel("Latar")
        ConnectedButtonGroup(
            options = ReaderBg.entries.map { it.label },
            selected = settings.readerBg.ordinal,
            onSelect = { repo.setReaderBg(ReaderBg.entries[it]) },
        )
        Spacer(Modifier.height(16.dp))
    }
    Group {
        SwitchRow(
            title = "Rata kanan-kiri",
            checked = settings.justify,
            index = 0,
            count = 3,
            onCheckedChange = { repo.setJustify(it) },
        )
        SwitchRow(
            title = "Tampilkan catatan penulis",
            checked = settings.showNotes,
            index = 1,
            count = 3,
            subtitle = "Ringkasan bab, catatan awal, dan catatan akhir",
            onCheckedChange = { repo.setShowNotes(it) },
        )
        SwitchRow(
            title = "Layar tetap menyala",
            checked = settings.keepScreenOn,
            index = 2,
            count = 3,
            onCheckedChange = { repo.setKeepScreenOn(it) },
        )
    }
}

@Composable
private fun ControlLabel(text: String) {
    Text(
        text = text,
        style = MaterialTheme.typography.labelLarge,
        color = MaterialTheme.colorScheme.primary,
        modifier = Modifier.padding(top = 16.dp, bottom = 8.dp),
    )
}

private tailrec fun Context.findActivity(): Activity? = when (this) {
    is Activity -> this
    is ContextWrapper -> baseContext.findActivity()
    else -> null
}
