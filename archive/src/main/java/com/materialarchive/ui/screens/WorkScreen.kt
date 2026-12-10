package com.materialarchive.ui.screens

import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.Animatable
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.MenuBook
import androidx.compose.material.icons.rounded.Bookmark
import androidx.compose.material.icons.rounded.BookmarkBorder
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.FavoriteBorder
import androidx.compose.material.icons.rounded.OpenInBrowser
import androidx.compose.material.icons.rounded.Schedule
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material.icons.rounded.TaskAlt
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.compose.viewModel
import com.materialarchive.app
import com.materialarchive.data.Ao3Client
import com.materialarchive.data.Block
import com.materialarchive.data.SavedWork
import com.materialarchive.data.TagLink
import com.materialarchive.data.WorkDetail
import com.materialarchive.data.userMessage
import com.materialarchive.ui.components.BackButton
import com.materialarchive.ui.components.ErrorPanel
import com.materialarchive.ui.components.Group
import com.materialarchive.ui.components.GroupBlock
import com.materialarchive.ui.components.GroupRow
import com.materialarchive.ui.components.LoadingPanel
import com.materialarchive.ui.components.MorphFab
import com.materialarchive.ui.components.RatingBadge
import com.materialarchive.ui.components.SectionLabel
import com.materialarchive.ui.components.SmallChip
import com.materialarchive.ui.components.StatCell
import com.materialarchive.ui.openInBrowser
import com.materialarchive.ui.shareText
import com.materialarchive.ui.theme.LocalMotionPrefs
import com.materialarchive.ui.theme.rememberTick
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

class WorkVm(private val client: Ao3Client, val workId: Long) : ViewModel() {

    data class State(
        val detail: WorkDetail? = null,
        val loading: Boolean = true,
        val refreshing: Boolean = false,
        val error: String? = null,
        val kudosBusy: Boolean = false,
        val kudosSent: Boolean = false,
    )

    private val _state = MutableStateFlow(State())
    val state: StateFlow<State> = _state.asStateFlow()

    private val _messages = Channel<String>(Channel.BUFFERED)
    val messages: Flow<String> = _messages.receiveAsFlow()

    private var job: Job? = null

    init {
        load(force = false)
    }

    fun load(force: Boolean) {
        if (job?.isActive == true) return
        _state.update {
            it.copy(loading = it.detail == null, refreshing = force && it.detail != null, error = null)
        }
        job = viewModelScope.launch {
            try {
                val detail = client.work(workId, force)
                _state.update { it.copy(detail = detail, loading = false, refreshing = false) }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                _state.update { it.copy(loading = false, refreshing = false, error = e.userMessage()) }
                if (_state.value.detail != null) _messages.trySend(e.userMessage())
            }
        }
    }

    fun kudos() {
        if (_state.value.kudosBusy) return
        _state.update { it.copy(kudosBusy = true) }
        viewModelScope.launch {
            try {
                val message = client.kudos(workId)
                _state.update { it.copy(kudosBusy = false, kudosSent = true) }
                _messages.trySend(message)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                _state.update { it.copy(kudosBusy = false) }
                _messages.trySend(e.userMessage())
            }
        }
    }
}

@Composable
fun WorkScreen(
    workId: Long,
    onBack: () -> Unit,
    onRead: (chapterIndex: Int) -> Unit,
    onOpenTag: (name: String, id: String) -> Unit,
) {
    val a = app()
    val vm = viewModel { WorkVm(a.client, workId) }
    val state by vm.state.collectAsStateWithLifecycle()
    val library by a.library.state.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val snackbar = remember { SnackbarHostState() }
    val listState = rememberLazyListState()
    val scope = rememberCoroutineScope()
    val motion = LocalMotionPrefs.current
    val tick = rememberTick()
    val heart = remember { Animatable(1f) }
    val scrollBehavior = TopAppBarDefaults.pinnedScrollBehavior()

    val progress = library.history.firstOrNull { it.workId == workId }
    val saved = library.saved.any { it.id == workId }
    val fabExpanded by remember { derivedStateOf { listState.firstVisibleItemIndex == 0 } }

    LaunchedEffect(vm) {
        vm.messages.collect { snackbar.showSnackbar(it) }
    }

    Scaffold(
        modifier = Modifier.nestedScroll(scrollBehavior.nestedScrollConnection),
        snackbarHost = { SnackbarHost(snackbar) },
        topBar = {
            TopAppBar(
                title = {},
                navigationIcon = { BackButton(onBack) },
                scrollBehavior = scrollBehavior,
                actions = {
                    val detail = state.detail
                    IconButton(
                        onClick = {
                            tick()
                            scope.launch {
                                heart.animateTo(1.35f, motion.snappySpec())
                                heart.animateTo(1f, motion.bouncySpec())
                            }
                            vm.kudos()
                        },
                        enabled = detail != null && !state.kudosBusy,
                    ) {
                        Icon(
                            imageVector = if (state.kudosSent) Icons.Rounded.Favorite else Icons.Rounded.FavoriteBorder,
                            contentDescription = "Beri kudos",
                            tint = if (state.kudosSent) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.graphicsLayer {
                                scaleX = heart.value
                                scaleY = heart.value
                            },
                        )
                    }
                    IconButton(
                        onClick = {
                            if (detail != null) {
                                tick()
                                a.library.toggleSaved(detail.toSaved())
                            }
                        },
                        enabled = detail != null,
                    ) {
                        Icon(
                            imageVector = if (saved) Icons.Rounded.Bookmark else Icons.Rounded.BookmarkBorder,
                            contentDescription = if (saved) "Hapus dari pustaka" else "Simpan ke pustaka",
                            tint = if (saved) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    IconButton(
                        onClick = {
                            val title = detail?.title ?: "Karya AO3"
                            val by = detail?.author?.let { " oleh $it" }.orEmpty()
                            shareText(context, title, "$title$by\n${a.client.workUrl(workId)}")
                        },
                    ) {
                        Icon(Icons.Rounded.Share, contentDescription = "Bagikan")
                    }
                    IconButton(onClick = { openInBrowser(context, a.client.workUrl(workId)) }) {
                        Icon(Icons.Rounded.OpenInBrowser, contentDescription = "Buka di browser")
                    }
                },
            )
        },
        floatingActionButton = {
            val detail = state.detail
            if (detail != null) {
                val resumeIndex = progress?.chapterIndex?.coerceIn(0, (detail.chapterList.size - 1).coerceAtLeast(0))
                MorphFab(
                    text = if (resumeIndex != null) "Lanjut · Bab ${resumeIndex + 1}" else "Mulai membaca",
                    icon = Icons.AutoMirrored.Rounded.MenuBook,
                    expanded = fabExpanded,
                    onClick = { onRead(-1) },
                )
            }
        },
    ) { padding ->
        PullToRefreshBox(
            isRefreshing = state.refreshing,
            onRefresh = { vm.load(force = true) },
            modifier = Modifier
                .fillMaxSize()
                .padding(top = padding.calculateTopPadding()),
        ) {
            val detail = state.detail
            when {
                detail == null && state.loading -> LoadingPanel()
                detail == null -> ErrorPanel(state.error ?: "Karya tidak bisa dimuat.") { vm.load(force = true) }
                else -> WorkBody(
                    detail = detail,
                    currentChapter = progress?.chapterIndex,
                    listState = listState,
                    bottomPadding = padding.calculateBottomPadding(),
                    onOpenTag = onOpenTag,
                    onOpenChapter = onRead,
                )
            }
        }
    }
}

private fun WorkDetail.toSaved() = SavedWork(
    id = id,
    title = title,
    author = author,
    fandom = fandoms.joinToString(", ") { it.name },
    rating = rating,
    chapters = chapters,
    words = words,
    savedAt = System.currentTimeMillis(),
)

@Composable
private fun WorkBody(
    detail: WorkDetail,
    currentChapter: Int?,
    listState: androidx.compose.foundation.lazy.LazyListState,
    bottomPadding: androidx.compose.ui.unit.Dp,
    onOpenTag: (String, String) -> Unit,
    onOpenChapter: (Int) -> Unit,
) {
    var summaryOpen by rememberSaveable { mutableStateOf(false) }

    LazyColumn(
        state = listState,
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(bottom = bottomPadding + 96.dp),
    ) {
        // ---------- Header ----------
        item(key = "header") {
            Column(Modifier.padding(horizontal = 20.dp, vertical = 8.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    RatingBadge(detail.rating, size = 60.dp)
                    Spacer(Modifier.width(16.dp))
                    Column {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(
                                imageVector = if (detail.complete) Icons.Rounded.TaskAlt else Icons.Rounded.Schedule,
                                contentDescription = null,
                                tint = if (detail.complete) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.size(16.dp),
                            )
                            Spacer(Modifier.width(6.dp))
                            Text(
                                text = if (detail.complete) "Selesai" else "Berlanjut",
                                style = MaterialTheme.typography.labelLarge,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                        if (detail.ratingText.isNotBlank()) {
                            Text(
                                text = detail.ratingText,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                }
                Spacer(Modifier.height(16.dp))
                Text(
                    text = detail.title,
                    style = MaterialTheme.typography.headlineMedium,
                    color = MaterialTheme.colorScheme.onSurface,
                )
                Spacer(Modifier.height(4.dp))
                Text(
                    text = detail.author,
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.primary,
                )
                if (detail.fandoms.isNotEmpty()) {
                    Spacer(Modifier.height(4.dp))
                    Text(
                        text = detail.fandoms.joinToString(", ") { it.name },
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        }

        // ---------- Statistik ----------
        item(key = "stats") {
            Column(
                Modifier
                    .padding(horizontal = 16.dp, vertical = 8.dp)
                    .fillMaxWidth()
                    .background(MaterialTheme.colorScheme.surfaceContainerLow, RoundedCornerShape(28.dp))
                    .padding(vertical = 12.dp),
            ) {
                Row(Modifier.fillMaxWidth()) {
                    StatCell(detail.words, "Kata", Modifier.weight(1f))
                    StatCell(detail.chapters, "Bab", Modifier.weight(1f))
                    StatCell(detail.kudos.ifBlank { "0" }, "Kudos", Modifier.weight(1f))
                }
                Row(Modifier.fillMaxWidth()) {
                    StatCell(detail.hits, "Hits", Modifier.weight(1f))
                    StatCell(detail.bookmarks.ifBlank { "0" }, "Bookmark", Modifier.weight(1f))
                    StatCell(detail.comments.ifBlank { "0" }, "Komentar", Modifier.weight(1f))
                }
            }
        }

        item(key = "dates") {
            val parts = buildList {
                if (detail.published.isNotBlank()) add("Terbit ${detail.published}")
                if (detail.statusDate.isNotBlank()) {
                    add((if (detail.statusLabel.startsWith("Complete", true)) "Selesai " else "Diperbarui ") + detail.statusDate)
                }
                if (detail.language.isNotBlank()) add(detail.language)
            }
            if (parts.isNotEmpty()) {
                Text(
                    text = parts.joinToString(" · "),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(horizontal = 24.dp, vertical = 4.dp),
                )
            }
        }

        // ---------- Ringkasan ----------
        val summaryParas = detail.summary.filterIsInstance<Block.Para>()
        if (summaryParas.isNotEmpty()) {
            item(key = "summaryLabel") { SectionLabel("Ringkasan") }
            item(key = "summary") {
                val shown = if (summaryOpen) summaryParas else summaryParas.take(3)
                Column(
                    Modifier
                        .padding(horizontal = 24.dp)
                        .animateContentSize(),
                ) {
                    shown.forEach { p ->
                        Text(
                            text = p.text,
                            style = MaterialTheme.typography.bodyLarge,
                            color = MaterialTheme.colorScheme.onSurface,
                            modifier = Modifier.padding(bottom = 10.dp),
                        )
                    }
                    if (summaryParas.size > 3) {
                        TextButton(onClick = { summaryOpen = !summaryOpen }) {
                            Text(if (summaryOpen) "Tutup" else "Selengkapnya")
                        }
                    }
                }
            }
        }

        // ---------- Tag ----------
        val groups = listOf(
            "Peringatan" to detail.warnings,
            "Kategori" to detail.categories,
            "Fandom" to detail.fandoms,
            "Hubungan" to detail.relationships,
            "Karakter" to detail.characters,
            "Tag tambahan" to detail.freeforms,
        ).filter { it.second.isNotEmpty() }
        if (groups.isNotEmpty()) {
            item(key = "tagsLabel") { SectionLabel("Tag") }
            item(key = "tags") {
                Group {
                    groups.forEachIndexed { i, (label, tags) ->
                        TagGroup(
                            label = label,
                            tags = tags,
                            warning = label == "Peringatan",
                            index = i,
                            count = groups.size,
                            onOpenTag = onOpenTag,
                        )
                    }
                }
            }
        }

        if (detail.series.isNotEmpty()) {
            item(key = "seriesLabel") { SectionLabel("Seri") }
            item(key = "series") {
                Group {
                    detail.series.forEachIndexed { i, s -> GroupRow(title = s, index = i, count = detail.series.size) }
                }
            }
        }

        // ---------- Bab ----------
        item(key = "chaptersLabel") { SectionLabel("Bab (${detail.chapterList.size})") }
        itemsIndexed(detail.chapterList, key = { i, c -> "c-$i-${c.id}" }) { i, ch ->
            val isCurrent = currentChapter == i
            GroupRow(
                title = ch.title.ifBlank { "Bab ${i + 1}" },
                index = i,
                count = detail.chapterList.size,
                modifier = Modifier.padding(horizontal = 16.dp, vertical = 1.dp),
                subtitle = ch.date.ifBlank { null },
                titleColor = if (isCurrent) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface,
                leading = {
                    Box(
                        modifier = Modifier
                            .size(36.dp)
                            .background(
                                if (isCurrent) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.surfaceContainerHighest,
                                CircleShape,
                            ),
                        contentAlignment = Alignment.Center,
                    ) {
                        Text(
                            text = "${i + 1}",
                            style = MaterialTheme.typography.labelLarge,
                            color = if (isCurrent) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                },
                onClick = { onOpenChapter(i) },
            )
        }
    }
}

@Composable
private fun TagGroup(
    label: String,
    tags: List<TagLink>,
    warning: Boolean,
    index: Int,
    count: Int,
    onOpenTag: (String, String) -> Unit,
) {
    var expanded by rememberSaveable(label) { mutableStateOf(false) }
    val limit = 12
    val shown = if (expanded) tags else tags.take(limit)
    GroupBlock(index = index, count = count) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelLarge,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            fontWeight = FontWeight.Medium,
        )
        Spacer(Modifier.height(8.dp))
        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            shown.forEach { t ->
                val isWarning = warning && !t.name.equals("No Archive Warnings Apply", ignoreCase = true)
                SmallChip(
                    text = t.name,
                    container = if (isWarning) MaterialTheme.colorScheme.errorContainer else MaterialTheme.colorScheme.surfaceContainerHighest,
                    content = if (isWarning) MaterialTheme.colorScheme.onErrorContainer else MaterialTheme.colorScheme.onSurfaceVariant,
                    onClick = if (t.id.isNotBlank()) {
                        { onOpenTag(t.name, t.id) }
                    } else {
                        null
                    },
                )
            }
            if (!expanded && tags.size > limit) {
                SmallChip(
                    text = "+${tags.size - limit} lagi",
                    container = MaterialTheme.colorScheme.secondaryContainer,
                    content = MaterialTheme.colorScheme.onSecondaryContainer,
                    onClick = { expanded = true },
                )
            }
        }
    }
}
