package com.materialarchive.ui.screens

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.systemBars
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ManageSearch
import androidx.compose.material.icons.rounded.SearchOff
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.material3.pulltorefresh.PullToRefreshDefaults
import androidx.compose.material3.pulltorefresh.rememberPullToRefreshState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.compose.viewModel
import com.materialarchive.app
import com.materialarchive.data.Ao3Client
import com.materialarchive.data.CompleteFilter
import com.materialarchive.data.SortOrder
import com.materialarchive.data.WorkBlurb
import com.materialarchive.data.WorkSource
import com.materialarchive.data.userMessage
import com.materialarchive.ui.TabBarClearance
import com.materialarchive.ui.components.BackButton
import com.materialarchive.ui.components.ConnectedButtonGroup
import com.materialarchive.ui.components.ErrorPanel
import com.materialarchive.ui.components.LoadingFooter
import com.materialarchive.ui.components.LoadingPanel
import com.materialarchive.ui.components.MessagePanel
import com.materialarchive.ui.components.PageTitle
import com.materialarchive.ui.components.PillTextField
import com.materialarchive.ui.components.WorkCard
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/** Daftar karya berhalaman untuk tag ([WorkSource.Tag]) dan pencarian ([WorkSource.Search]). */
class WorkListVm(private val client: Ao3Client, initial: WorkSource?) : ViewModel() {

    data class State(
        val source: WorkSource? = null,
        val sort: SortOrder = SortOrder.Updated,
        val filter: CompleteFilter = CompleteFilter.All,
        val works: List<WorkBlurb> = emptyList(),
        val total: Int? = null,
        val page: Int = 0,
        val hasNext: Boolean = false,
        val loading: Boolean = false,
        val refreshing: Boolean = false,
        val loadingMore: Boolean = false,
        val error: String? = null,
        val pageError: String? = null,
    )

    private val _state = MutableStateFlow(
        State(source = initial, sort = if (initial is WorkSource.Search) SortOrder.Relevance else SortOrder.Updated),
    )
    val state: StateFlow<State> = _state.asStateFlow()
    private var job: Job? = null

    init {
        if (initial != null) reload(force = false)
    }

    val sortOptions: List<SortOrder>
        get() = if (_state.value.source is WorkSource.Search) SortOrder.entries
        else SortOrder.entries.filter { it != SortOrder.Relevance }

    fun search(query: String) {
        val q = query.trim()
        if (q.isEmpty()) return
        val current = _state.value
        if (current.source == WorkSource.Search(q) && current.works.isNotEmpty() && current.error == null) return
        _state.update {
            it.copy(
                source = WorkSource.Search(q),
                sort = if (it.source is WorkSource.Search) it.sort else SortOrder.Relevance,
            )
        }
        reload(force = false)
    }

    fun setSort(sort: SortOrder) {
        if (sort == _state.value.sort) return
        _state.update { it.copy(sort = sort) }
        reload(force = false)
    }

    fun setFilter(filter: CompleteFilter) {
        if (filter == _state.value.filter) return
        _state.update { it.copy(filter = filter) }
        reload(force = false)
    }

    fun refresh() = reload(force = true)

    fun retry() = reload(force = true)

    /** Muat ulang dari halaman 1 (urutan/filter berubah, tarik untuk muat ulang, atau cari baru). */
    private fun reload(force: Boolean) {
        val source = _state.value.source ?: return
        job?.cancel()
        _state.update {
            val keep = force && it.works.isNotEmpty()
            it.copy(
                works = if (keep) it.works else emptyList(),
                total = if (keep) it.total else null,
                page = if (keep) it.page else 0,
                hasNext = if (keep) it.hasNext else false,
                loading = !keep,
                refreshing = keep,
                loadingMore = false,
                error = null,
                pageError = null,
            )
        }
        val s = _state.value
        job = viewModelScope.launch {
            try {
                val page = client.works(source, s.sort, s.filter, page = 1, force = force)
                _state.update {
                    it.copy(
                        works = page.works.distinctBy { w -> w.id },
                        total = page.total ?: page.works.size.takeIf { !page.hasNext },
                        page = 1,
                        hasNext = page.hasNext,
                        loading = false,
                        refreshing = false,
                    )
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                _state.update { it.copy(loading = false, refreshing = false, error = e.userMessage()) }
            }
        }
    }

    /** Halaman berikutnya (gulir tanpa akhir). Tidak pernah mengulang otomatis setelah gagal. */
    fun loadNext() {
        val s = _state.value
        val source = s.source ?: return
        if (job?.isActive == true || !s.hasNext || s.pageError != null || s.page == 0) return
        _state.update { it.copy(loadingMore = true) }
        val next = s.page + 1
        job = viewModelScope.launch {
            try {
                val page = client.works(source, s.sort, s.filter, page = next)
                _state.update {
                    it.copy(
                        works = (it.works + page.works).distinctBy { w -> w.id },
                        page = next,
                        hasNext = page.hasNext,
                        total = page.total ?: it.total,
                        loadingMore = false,
                    )
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                _state.update { it.copy(loadingMore = false, pageError = e.userMessage()) }
            }
        }
    }

    fun retryPage() {
        _state.update { it.copy(pageError = null) }
        loadNext()
    }
}

/** Isi daftar karya yang dipakai layar tag dan layar cari. */
@Composable
private fun WorkListContent(
    vm: WorkListVm,
    state: WorkListVm.State,
    listState: LazyListState,
    contentPadding: PaddingValues,
    onOpenWork: (Long) -> Unit,
    modifier: Modifier = Modifier,
    header: LazyListScope.() -> Unit = {},
    emptyBeforeSearch: (LazyListScope.() -> Unit)? = null,
) {
    LaunchedEffect(listState, vm) {
        snapshotFlow {
            val info = listState.layoutInfo
            (info.visibleItemsInfo.lastOrNull()?.index ?: 0) to info.totalItemsCount
        }
            .distinctUntilChanged()
            .collect { (last, total) ->
                if (total > 0 && last >= total - 4) vm.loadNext()
            }
    }

    val pullState = rememberPullToRefreshState()
    PullToRefreshBox(
        isRefreshing = state.refreshing,
        onRefresh = { vm.refresh() },
        state = pullState,
        modifier = modifier.fillMaxSize(),
        indicator = {
            PullToRefreshDefaults.Indicator(
                state = pullState,
                isRefreshing = state.refreshing,
                modifier = Modifier
                    .align(Alignment.TopCenter)
                    .padding(top = contentPadding.calculateTopPadding()),
            )
        },
    ) {
        LazyColumn(
            state = listState,
            modifier = Modifier.fillMaxSize(),
            contentPadding = contentPadding,
        ) {
            header()
            if (state.source == null) {
                emptyBeforeSearch?.invoke(this)
                return@LazyColumn
            }
            item(key = "controls") {
                val options = vm.sortOptions
                Column(Modifier.padding(horizontal = 16.dp, vertical = 8.dp)) {
                    ConnectedButtonGroup(
                        options = options.map { it.label },
                        selected = options.indexOf(state.sort).coerceAtLeast(0),
                        height = 44.dp,
                        onSelect = { vm.setSort(options[it]) },
                    )
                    Spacer(Modifier.height(8.dp))
                    ConnectedButtonGroup(
                        options = CompleteFilter.entries.map { it.label },
                        selected = state.filter.ordinal,
                        height = 44.dp,
                        onSelect = { vm.setFilter(CompleteFilter.entries[it]) },
                    )
                }
            }
            if (state.total != null && !state.loading) {
                item(key = "total") {
                    Text(
                        text = "${formatCount(state.total)} karya",
                        style = MaterialTheme.typography.labelLarge,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(start = 24.dp, top = 8.dp, bottom = 8.dp),
                    )
                }
            }
            when {
                state.loading -> item(key = "loading") { LoadingPanel() }
                state.works.isEmpty() && state.error != null -> item(key = "error") {
                    ErrorPanel(state.error) { vm.retry() }
                }

                state.works.isEmpty() -> item(key = "empty") {
                    MessagePanel(
                        icon = Icons.Rounded.SearchOff,
                        title = "Tidak ada karya",
                        message = "Coba ganti urutan, filter, atau kata pencarian.",
                    )
                }

                else -> {
                    itemsIndexed(state.works, key = { _, w -> w.id }) { i, w ->
                        WorkCard(
                            work = w,
                            index = i,
                            count = state.works.size,
                            modifier = Modifier.padding(horizontal = 16.dp, vertical = 1.dp),
                            onClick = { onOpenWork(w.id) },
                        )
                    }
                    item(key = "footer") {
                        when {
                            state.loadingMore -> LoadingFooter()
                            state.pageError != null -> Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(20.dp),
                                horizontalAlignment = Alignment.CenterHorizontally,
                            ) {
                                Text(
                                    text = state.pageError,
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.error,
                                    textAlign = TextAlign.Center,
                                )
                                TextButton(onClick = { vm.retryPage() }) { Text("Coba lagi") }
                            }

                            !state.hasNext -> Text(
                                text = "Itu semua karyanya ✦",
                                style = MaterialTheme.typography.labelLarge,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                textAlign = TextAlign.Center,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(vertical = 28.dp),
                            )

                            else -> Spacer(Modifier.height(64.dp))
                        }
                    }
                }
            }
        }
    }
}

/** Karya per tag/fandom. */
@Composable
fun TagWorksScreen(
    name: String,
    tagId: String,
    onBack: () -> Unit,
    onOpenWork: (Long) -> Unit,
) {
    val a = app()
    val vm = viewModel { WorkListVm(a.client, WorkSource.Tag(name, tagId)) }
    val state by vm.state.collectAsStateWithLifecycle()
    val listState = rememberLazyListState()
    val scrollBehavior = TopAppBarDefaults.pinnedScrollBehavior()

    Scaffold(
        modifier = Modifier.nestedScroll(scrollBehavior.nestedScrollConnection),
        topBar = {
            TopAppBar(
                title = { Text(name, maxLines = 1, overflow = TextOverflow.Ellipsis) },
                navigationIcon = { BackButton(onBack) },
                scrollBehavior = scrollBehavior,
            )
        },
    ) { padding ->
        WorkListContent(
            vm = vm,
            state = state,
            listState = listState,
            contentPadding = PaddingValues(
                top = padding.calculateTopPadding(),
                bottom = padding.calculateBottomPadding() + 24.dp,
            ),
            onOpenWork = onOpenWork,
        )
    }
}

/** Tab Cari: pencarian AO3 (sintaks AO3 didukung, mis. `words>10000`, `-angst`). */
@Composable
fun SearchScreen(onOpenWork: (Long) -> Unit) {
    val a = app()
    val vm = viewModel { WorkListVm(a.client, null) }
    val state by vm.state.collectAsStateWithLifecycle()
    val listState = rememberLazyListState()
    val insets = WindowInsets.systemBars.asPaddingValues()
    var query by rememberSaveable { mutableStateOf("") }
    val keyboard = LocalSoftwareKeyboardController.current
    val focus = LocalFocusManager.current

    fun submit() {
        if (query.isBlank()) return
        keyboard?.hide()
        focus.clearFocus()
        vm.search(query)
    }

    WorkListContent(
        vm = vm,
        state = state,
        listState = listState,
        contentPadding = PaddingValues(
            top = insets.calculateTopPadding(),
            bottom = insets.calculateBottomPadding() + TabBarClearance,
        ),
        onOpenWork = onOpenWork,
        header = {
            item(key = "title") { PageTitle("Cari") }
            item(key = "field") {
                PillTextField(
                    value = query,
                    onValueChange = { query = it },
                    placeholder = "Judul, penulis, tag…",
                    onSubmit = { submit() },
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp),
                )
            }
        },
        emptyBeforeSearch = {
            item(key = "hint") {
                MessagePanel(
                    icon = Icons.AutoMirrored.Rounded.ManageSearch,
                    title = "Cari di AO3",
                    message = "Ketik lalu tekan Cari di keyboard. Sintaks AO3 didukung, misalnya " +
                        "words>10000, complete:true, atau -angst untuk mengecualikan tag.",
                )
            }
        },
    )
}
