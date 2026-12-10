package com.materialarchive.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.systemBars
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.AutoStories
import androidx.compose.material.icons.rounded.Brush
import androidx.compose.material.icons.rounded.Category
import androidx.compose.material.icons.rounded.Movie
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.SportsEsports
import androidx.compose.material.icons.rounded.TheaterComedy
import androidx.compose.material.icons.rounded.Tv
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.material3.pulltorefresh.PullToRefreshDefaults
import androidx.compose.material3.pulltorefresh.rememberPullToRefreshState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.compose.viewModel
import com.materialarchive.app
import com.materialarchive.data.Ao3Client
import com.materialarchive.data.HistoryEntry
import com.materialarchive.data.Medium
import com.materialarchive.data.userMessage
import com.materialarchive.ui.TabBarClearance
import com.materialarchive.ui.components.ErrorPanel
import com.materialarchive.ui.components.Group
import com.materialarchive.ui.components.GroupRow
import com.materialarchive.ui.components.LoadingPanel
import com.materialarchive.ui.components.PageTitle
import com.materialarchive.ui.components.RatingBadge
import com.materialarchive.ui.components.SectionLabel
import com.materialarchive.ui.components.SmallChip
import com.materialarchive.ui.components.pressable
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

class HomeVm(private val client: Ao3Client) : ViewModel() {

    data class State(
        val media: List<Medium> = emptyList(),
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
            it.copy(loading = it.media.isEmpty(), refreshing = force && it.media.isNotEmpty(), error = null)
        }
        job = viewModelScope.launch {
            try {
                val media = client.media(force)
                _state.value = State(media = media, loading = false)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                _state.update { it.copy(loading = false, refreshing = false, error = e.userMessage()) }
            }
        }
    }
}

fun mediumIcon(name: String): ImageVector {
    val n = name.lowercase()
    return when {
        "anime" in n -> Icons.Rounded.AutoAwesome
        "book" in n || "literature" in n -> Icons.Rounded.AutoStories
        "cartoon" in n || "comic" in n -> Icons.Rounded.Brush
        "celebrit" in n || "real people" in n -> Icons.Rounded.Person
        "movie" in n -> Icons.Rounded.Movie
        "music" in n || "band" in n -> Icons.Rounded.MusicNote
        "theater" in n || "theatre" in n -> Icons.Rounded.TheaterComedy
        "tv" in n -> Icons.Rounded.Tv
        "game" in n -> Icons.Rounded.SportsEsports
        else -> Icons.Rounded.Category
    }
}

/** Nama kategori AO3 dalam bahasa Indonesia (nama asli tetap dipakai untuk URL). */
fun mediumLabel(name: String): String = when (name) {
    "Anime & Manga" -> "Anime & Manga"
    "Books & Literature" -> "Buku & Sastra"
    "Cartoons & Comics & Graphic Novels" -> "Kartun, Komik & Novel Grafis"
    "Celebrities & Real People" -> "Selebritas & Orang Nyata"
    "Movies" -> "Film"
    "Music & Bands" -> "Musik & Band"
    "Other Media" -> "Media Lain"
    "Theater" -> "Teater"
    "TV Shows" -> "Acara TV"
    "Video Games" -> "Gim Video"
    "Uncategorized Fandoms" -> "Fandom Tanpa Kategori"
    else -> name
}

@Composable
fun HomeScreen(
    onOpenSearch: () -> Unit,
    onOpenMedium: (String) -> Unit,
    onOpenTag: (name: String, id: String) -> Unit,
    onContinue: (Long) -> Unit,
) {
    val a = app()
    val vm = viewModel { HomeVm(a.client) }
    val state by vm.state.collectAsStateWithLifecycle()
    val library by a.library.state.collectAsStateWithLifecycle()
    val insets = WindowInsets.systemBars.asPaddingValues()
    val pullState = rememberPullToRefreshState()
    val recent = library.history.take(10)

    PullToRefreshBox(
        isRefreshing = state.refreshing,
        onRefresh = { vm.load(force = true) },
        state = pullState,
        modifier = Modifier.fillMaxSize(),
        indicator = {
            PullToRefreshDefaults.Indicator(
                state = pullState,
                isRefreshing = state.refreshing,
                modifier = Modifier
                    .align(Alignment.TopCenter)
                    .padding(top = insets.calculateTopPadding()),
            )
        },
    ) {
        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(
                top = insets.calculateTopPadding(),
                bottom = insets.calculateBottomPadding() + TabBarClearance,
            ),
        ) {
            item(key = "title") { PageTitle("Jelajah", subtitle = "Archive of Our Own") }
            item(key = "search") { FakeSearchBar(onOpenSearch) }

            if (recent.isNotEmpty()) {
                item(key = "continueLabel") { SectionLabel("Lanjutkan membaca") }
                item(key = "continue") {
                    LazyRow(
                        contentPadding = PaddingValues(horizontal = 16.dp),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        items(recent, key = { it.workId }) { entry ->
                            ContinueCard(entry) { onContinue(entry.workId) }
                        }
                    }
                }
            }

            when {
                state.loading -> item(key = "loading") { LoadingPanel() }
                state.media.isEmpty() && state.error != null -> item(key = "error") {
                    ErrorPanel(state.error.orEmpty()) { vm.load(force = true) }
                }

                else -> {
                    val popular = state.media.flatMap { it.topFandoms.take(2) }.take(14)
                    if (popular.isNotEmpty()) {
                        item(key = "popularLabel") { SectionLabel("Fandom populer") }
                        item(key = "popular") {
                            FlowRow(
                                modifier = Modifier.padding(horizontal = 16.dp),
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                verticalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                popular.forEach { f ->
                                    SmallChip(
                                        text = f.name,
                                        container = MaterialTheme.colorScheme.secondaryContainer,
                                        content = MaterialTheme.colorScheme.onSecondaryContainer,
                                        onClick = { onOpenTag(f.name, f.tagId) },
                                    )
                                }
                            }
                        }
                    }
                    item(key = "mediaLabel") { SectionLabel("Kategori") }
                    item(key = "media") {
                        Group {
                            state.media.forEachIndexed { i, m ->
                                GroupRow(
                                    title = mediumLabel(m.name),
                                    index = i,
                                    count = state.media.size,
                                    subtitle = m.topFandoms.take(3).joinToString(" · ") { it.name }
                                        .takeIf { it.isNotEmpty() },
                                    subtitleMaxLines = 1,
                                    icon = mediumIcon(m.name),
                                    iconTint = MaterialTheme.colorScheme.primary,
                                    onClick = { onOpenMedium(m.name) },
                                )
                            }
                        }
                    }
                    if (state.error != null) {
                        item(key = "refreshError") {
                            Text(
                                text = state.error.orEmpty(),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.error,
                                modifier = Modifier.padding(20.dp),
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun FakeSearchBar(onClick: () -> Unit) {
    Row(
        modifier = Modifier
            .padding(horizontal = 16.dp, vertical = 4.dp)
            .fillMaxWidth()
            .height(56.dp)
            .pressable(shape = CircleShape, onClick = onClick, role = Role.Button, onClickLabel = "Buka pencarian")
            .background(MaterialTheme.colorScheme.surfaceContainerHigh)
            .padding(horizontal = 18.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(Icons.Rounded.Search, contentDescription = null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
        Spacer(Modifier.width(14.dp))
        Text(
            text = "Cari karya, tag, atau penulis",
            style = MaterialTheme.typography.bodyLarge,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

@Composable
private fun ContinueCard(entry: HistoryEntry, onClick: () -> Unit) {
    val shape = RoundedCornerShape(28.dp)
    Column(
        modifier = Modifier
            .width(260.dp)
            .pressable(shape = shape, onClick = onClick, onClickLabel = "Lanjut membaca")
            .background(MaterialTheme.colorScheme.surfaceContainerLow)
            .padding(16.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            RatingBadge(entry.rating, size = 36.dp)
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                Text(
                    text = entry.title,
                    style = MaterialTheme.typography.titleSmall,
                    color = MaterialTheme.colorScheme.onSurface,
                    // Always two lines tall, so every card in the row has the same height (short titles too).
                    minLines = 2,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    text = entry.author,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.primary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
        Spacer(Modifier.height(12.dp))
        Text(
            text = "Bab ${entry.chapterIndex + 1} dari ${entry.chapterCount}",
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Spacer(Modifier.height(6.dp))
        LinearProgressIndicator(
            progress = { entry.workProgress },
            modifier = Modifier
                .fillMaxWidth()
                .height(6.dp),
            strokeCap = StrokeCap.Round,
        )
    }
}
