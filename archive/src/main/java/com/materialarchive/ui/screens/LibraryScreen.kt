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
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.BookmarkBorder
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.History
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.materialarchive.app
import com.materialarchive.ui.TabBarClearance
import com.materialarchive.ui.components.ConnectedButtonGroup
import com.materialarchive.ui.components.GroupItem
import com.materialarchive.ui.components.MessagePanel
import com.materialarchive.ui.components.PageTitle
import com.materialarchive.ui.components.RatingBadge
import com.materialarchive.ui.theme.rememberTick
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.width
import androidx.compose.ui.Alignment
import androidx.compose.ui.text.style.TextOverflow

@Composable
fun LibraryScreen(
    onContinue: (Long) -> Unit,
    onOpenWork: (Long) -> Unit,
) {
    val a = app()
    val library by a.library.state.collectAsStateWithLifecycle()
    var tab by rememberSaveable { mutableIntStateOf(0) }
    val insets = WindowInsets.systemBars.asPaddingValues()
    val tick = rememberTick()

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(
            top = insets.calculateTopPadding(),
            bottom = insets.calculateBottomPadding() + TabBarClearance,
        ),
    ) {
        item(key = "title") { PageTitle("Pustaka", subtitle = "Tersimpan di ponsel ini saja") }
        item(key = "tabs") {
            ConnectedButtonGroup(
                options = listOf("Riwayat", "Disimpan"),
                selected = tab,
                modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
                onSelect = { tab = it },
            )
        }

        if (tab == 0) {
            val history = library.history
            if (history.isEmpty()) {
                item(key = "emptyHistory") {
                    MessagePanel(
                        icon = Icons.Rounded.History,
                        title = "Belum ada riwayat",
                        message = "Karya yang kamu baca akan muncul di sini, lengkap dengan posisi terakhirnya.",
                    )
                }
            } else {
                item(key = "hint") {
                    Text(
                        text = "Ketuk untuk lanjut membaca · tekan lama untuk detail karya",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(start = 24.dp, end = 24.dp, bottom = 8.dp),
                    )
                }
                itemsIndexed(history, key = { _, h -> "h-${h.workId}" }) { i, h ->
                    LibraryRow(
                        index = i,
                        count = history.size,
                        title = h.title,
                        author = h.author,
                        detail = "Bab ${h.chapterIndex + 1} dari ${h.chapterCount}" +
                            (if (h.chapterTitle.isNotBlank()) " · ${h.chapterTitle}" else ""),
                        rating = h.rating,
                        progress = h.workProgress,
                        removeLabel = "Hapus dari riwayat",
                        onClick = { onContinue(h.workId) },
                        onLongClick = {
                            tick()
                            onOpenWork(h.workId)
                        },
                        onRemove = { a.library.removeHistory(h.workId) },
                    )
                }
            }
        } else {
            val saved = library.saved
            if (saved.isEmpty()) {
                item(key = "emptySaved") {
                    MessagePanel(
                        icon = Icons.Rounded.BookmarkBorder,
                        title = "Belum ada karya tersimpan",
                        message = "Ketuk ikon simpan di halaman karya untuk menaruhnya di sini.",
                    )
                }
            } else {
                itemsIndexed(saved, key = { _, s -> "s-${s.id}" }) { i, s ->
                    LibraryRow(
                        index = i,
                        count = saved.size,
                        title = s.title,
                        author = s.author,
                        detail = listOf(s.fandom, s.chapters.takeIf { it.isNotBlank() }?.let { "Bab $it" }, s.words.takeIf { it.isNotBlank() }?.let { "$it kata" })
                            .filter { !it.isNullOrBlank() }
                            .joinToString(" · "),
                        rating = s.rating,
                        progress = null,
                        removeLabel = "Hapus dari simpanan",
                        onClick = { onOpenWork(s.id) },
                        onLongClick = null,
                        onRemove = { a.library.removeSaved(s.id) },
                    )
                }
            }
        }
    }
}

@Composable
private fun LibraryRow(
    index: Int,
    count: Int,
    title: String,
    author: String,
    detail: String,
    rating: com.materialarchive.data.Rating,
    progress: Float?,
    removeLabel: String,
    onClick: () -> Unit,
    onLongClick: (() -> Unit)?,
    onRemove: () -> Unit,
) {
    GroupItem(
        index = index,
        count = count,
        modifier = Modifier.padding(horizontal = 16.dp, vertical = 1.dp),
        onClick = onClick,
        onLongClick = onLongClick,
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = 16.dp, top = 12.dp, bottom = 12.dp, end = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            RatingBadge(rating, size = 40.dp)
            Spacer(Modifier.width(14.dp))
            Column(Modifier.weight(1f)) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleSmall,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    text = author,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.primary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                if (detail.isNotBlank()) {
                    Text(
                        text = detail,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                if (progress != null) {
                    Spacer(Modifier.height(8.dp))
                    LinearProgressIndicator(
                        progress = { progress },
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(5.dp),
                        strokeCap = StrokeCap.Round,
                    )
                }
            }
            IconButton(onClick = onRemove) {
                Icon(Icons.Rounded.Close, contentDescription = removeLabel, tint = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
    }
}
