package com.materialarchive.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.SearchOff
import androidx.compose.material3.LargeTopAppBar
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.compose.viewModel
import com.materialarchive.app
import com.materialarchive.data.Ao3Client
import com.materialarchive.data.FandomLetter
import com.materialarchive.data.userMessage
import com.materialarchive.ui.components.BackButton
import com.materialarchive.ui.components.ErrorPanel
import com.materialarchive.ui.components.GroupRow
import com.materialarchive.ui.components.LoadingPanel
import com.materialarchive.ui.components.MessagePanel
import com.materialarchive.ui.components.PillTextField
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.text.NumberFormat
import java.util.Locale

class FandomsVm(private val client: Ao3Client, private val medium: String) : ViewModel() {

    data class State(
        val letters: List<FandomLetter> = emptyList(),
        val loading: Boolean = true,
        val refreshing: Boolean = false,
        val error: String? = null,
    )

    private val _state = MutableStateFlow(State())
    val state: StateFlow<State> = _state.asStateFlow()
    private var job: Job? = null

    init {
        load(force = false)
    }

    fun load(force: Boolean) {
        if (job?.isActive == true) return
        _state.update {
            it.copy(loading = it.letters.isEmpty(), refreshing = force && it.letters.isNotEmpty(), error = null)
        }
        job = viewModelScope.launch {
            try {
                _state.value = State(letters = client.fandoms(medium, force), loading = false)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                _state.update { it.copy(loading = false, refreshing = false, error = e.userMessage()) }
            }
        }
    }
}

private val idNumber: NumberFormat = NumberFormat.getIntegerInstance(Locale.forLanguageTag("id-ID"))

fun formatCount(n: Int): String = idNumber.format(n)

@Composable
fun FandomsScreen(
    medium: String,
    onBack: () -> Unit,
    onOpenTag: (name: String, id: String) -> Unit,
) {
    val a = app()
    val vm = viewModel { FandomsVm(a.client, medium) }
    val state by vm.state.collectAsStateWithLifecycle()
    val scrollBehavior = TopAppBarDefaults.exitUntilCollapsedScrollBehavior()
    var query by rememberSaveable { mutableStateOf("") }
    val listState = rememberLazyListState()

    val filtered = remember(state.letters, query) {
        val q = query.trim()
        if (q.isEmpty()) state.letters
        else state.letters.mapNotNull { l ->
            val f = l.fandoms.filter { it.name.contains(q, ignoreCase = true) }
            if (f.isEmpty()) null else l.copy(fandoms = f)
        }
    }

    Scaffold(
        modifier = Modifier.nestedScroll(scrollBehavior.nestedScrollConnection),
        topBar = {
            LargeTopAppBar(
                title = { Text(mediumLabel(medium), maxLines = 1, overflow = TextOverflow.Ellipsis) },
                navigationIcon = { BackButton(onBack) },
                scrollBehavior = scrollBehavior,
            )
        },
    ) { padding ->
        PullToRefreshBox(
            isRefreshing = state.refreshing,
            onRefresh = { vm.load(force = true) },
            modifier = Modifier
                .fillMaxSize()
                .padding(top = padding.calculateTopPadding()),
        ) {
            LazyColumn(
                state = listState,
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(bottom = padding.calculateBottomPadding() + 24.dp),
            ) {
                item(key = "filter") {
                    PillTextField(
                        value = query,
                        onValueChange = { query = it },
                        placeholder = "Saring fandom",
                        imeAction = ImeAction.Done,
                        modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
                    )
                }
                when {
                    state.loading -> item(key = "loading") { LoadingPanel() }
                    state.letters.isEmpty() && state.error != null -> item(key = "error") {
                        ErrorPanel(state.error.orEmpty()) { vm.load(force = true) }
                    }

                    filtered.isEmpty() -> item(key = "empty") {
                        MessagePanel(
                            icon = Icons.Rounded.SearchOff,
                            title = "Tidak ada yang cocok",
                            message = if (query.isBlank()) "Kategori ini belum punya fandom." else "Coba kata lain.",
                        )
                    }

                    else -> filtered.forEachIndexed { li, letter ->
                        stickyHeader(key = "h-$li-${letter.letter}") {
                            Text(
                                text = letter.letter,
                                style = MaterialTheme.typography.titleMedium,
                                color = MaterialTheme.colorScheme.primary,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .background(MaterialTheme.colorScheme.surface)
                                    .padding(start = 24.dp, top = 14.dp, bottom = 8.dp),
                            )
                        }
                        itemsIndexed(
                            letter.fandoms,
                            key = { i, f -> "f-$li-$i-${f.tagId}" },
                        ) { i, f ->
                            GroupRow(
                                title = f.name,
                                index = i,
                                count = letter.fandoms.size,
                                modifier = Modifier.padding(horizontal = 16.dp, vertical = 1.dp),
                                subtitle = if (f.count > 0) "${formatCount(f.count)} karya" else null,
                                onClick = { onOpenTag(f.name, f.tagId) },
                            )
                        }
                    }
                }
            }
        }
    }
}
