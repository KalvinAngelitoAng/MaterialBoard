package com.materialarchive.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CloudOff
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.Schedule
import androidx.compose.material.icons.rounded.TaskAlt
import androidx.compose.material.icons.rounded.Visibility
import androidx.compose.material.icons.rounded.Warning
import androidx.compose.material3.ContainedLoadingIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.LoadingIndicator
import androidx.compose.material3.MaterialShapes
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.toShape
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.materialarchive.data.Rating
import com.materialarchive.data.WorkBlurb
import com.materialarchive.ui.theme.SansFlexRounded

// =====================================================================
// Loading dan pesan
// =====================================================================

@Composable
fun LoadingPanel(modifier: Modifier = Modifier) {
    Box(
        modifier = modifier
            .fillMaxWidth()
            .padding(vertical = 64.dp),
        contentAlignment = Alignment.Center,
    ) {
        ContainedLoadingIndicator(modifier = Modifier.size(72.dp))
    }
}

@Composable
fun LoadingFooter(modifier: Modifier = Modifier) {
    Box(
        modifier = modifier
            .fillMaxWidth()
            .padding(vertical = 20.dp),
        contentAlignment = Alignment.Center,
    ) {
        LoadingIndicator(modifier = Modifier.size(48.dp))
    }
}

@Composable
fun MessagePanel(
    icon: ImageVector,
    title: String,
    message: String,
    modifier: Modifier = Modifier,
    actionLabel: String? = null,
    onAction: (() -> Unit)? = null,
) {
    Column(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 32.dp, vertical = 40.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Box(
            modifier = Modifier
                .size(104.dp)
                .clip(MaterialShapes.SoftBurst.toShape())
                .background(MaterialTheme.colorScheme.primaryContainer),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                icon,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onPrimaryContainer,
                modifier = Modifier.size(40.dp),
            )
        }
        Spacer(Modifier.height(20.dp))
        Text(
            text = title,
            style = MaterialTheme.typography.titleLarge,
            color = MaterialTheme.colorScheme.onSurface,
            textAlign = TextAlign.Center,
        )
        Spacer(Modifier.height(8.dp))
        Text(
            text = message,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center,
        )
        if (actionLabel != null && onAction != null) {
            Spacer(Modifier.height(24.dp))
            MorphButton(text = actionLabel, onClick = onAction)
        }
    }
}

@Composable
fun ErrorPanel(message: String, modifier: Modifier = Modifier, onRetry: () -> Unit) {
    MessagePanel(
        icon = Icons.Rounded.CloudOff,
        title = "Ada kendala",
        message = message,
        modifier = modifier,
        actionLabel = "Coba lagi",
        onAction = onRetry,
    )
}

// =====================================================================
// Badge rating
// =====================================================================

private data class RatingColors(val container: Color, val content: Color)

@Composable
private fun ratingColors(rating: Rating): RatingColors {
    val dark = MaterialTheme.colorScheme.surface.luminance() < 0.5f
    return when (rating) {
        Rating.General -> if (dark) RatingColors(Color(0xFF2E5E30), Color(0xFFC8E6C9))
        else RatingColors(Color(0xFFC8E6C9), Color(0xFF1B5E20))

        Rating.Teen -> if (dark) RatingColors(Color(0xFF5C4A00), Color(0xFFFFE08A))
        else RatingColors(Color(0xFFFFE08A), Color(0xFF4A3800))

        Rating.Mature -> if (dark) RatingColors(Color(0xFF7A3E00), Color(0xFFFFD8B5))
        else RatingColors(Color(0xFFFFD0A8), Color(0xFF6B3300))

        Rating.Explicit -> if (dark) RatingColors(Color(0xFF8C1D18), Color(0xFFFFDAD6))
        else RatingColors(Color(0xFFFFCDD2), Color(0xFF8C1D18))

        Rating.NotRated -> RatingColors(
            MaterialTheme.colorScheme.surfaceContainerHighest,
            MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

/** Bentuk MaterialShapes berbeda per rating: G Cookie12, T Cookie9, M Cookie6, E Cookie4, ? Clover4. */
@Composable
fun RatingBadge(rating: Rating, modifier: Modifier = Modifier, size: Dp = 44.dp) {
    val colors = ratingColors(rating)
    val shape = when (rating) {
        Rating.General -> MaterialShapes.Cookie12Sided.toShape()
        Rating.Teen -> MaterialShapes.Cookie9Sided.toShape()
        Rating.Mature -> MaterialShapes.Cookie6Sided.toShape()
        Rating.Explicit -> MaterialShapes.Cookie4Sided.toShape()
        Rating.NotRated -> MaterialShapes.Clover4Leaf.toShape()
    }
    Box(
        modifier = modifier
            .size(size)
            .clip(shape)
            .background(colors.container)
            .semantics { contentDescription = "Rating: ${rating.label}" },
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = rating.short,
            color = colors.content,
            fontFamily = SansFlexRounded,
            fontWeight = FontWeight.Bold,
            fontSize = (size.value * 0.4f).sp,
        )
    }
}

// =====================================================================
// Chip kecil
// =====================================================================

@Composable
fun SmallChip(
    text: String,
    modifier: Modifier = Modifier,
    container: Color = MaterialTheme.colorScheme.surfaceContainerHighest,
    content: Color = MaterialTheme.colorScheme.onSurfaceVariant,
    icon: ImageVector? = null,
    onClick: (() -> Unit)? = null,
) {
    val shape = RoundedCornerShape(10.dp)
    val base = if (onClick != null) {
        modifier.pressable(shape = shape, onClick = onClick, pressedScale = 0.92f)
    } else {
        modifier.clip(shape)
    }
    Row(
        modifier = base
            .background(container)
            .padding(horizontal = 10.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (icon != null) {
            Icon(icon, contentDescription = null, tint = content, modifier = Modifier.size(14.dp))
            Spacer(Modifier.width(4.dp))
        }
        Text(
            text = text,
            color = content,
            style = MaterialTheme.typography.labelMedium,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

@Composable
private fun StatLabel(icon: ImageVector?, text: String, description: String) {
    if (text.isBlank()) return
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier.semantics(mergeDescendants = true) { contentDescription = "$description $text" },
    ) {
        if (icon != null) {
            Icon(
                icon,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.size(14.dp),
            )
            Spacer(Modifier.width(3.dp))
        } else {
            Text(
                text = "$description ",
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        Text(
            text = text,
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

// =====================================================================
// Kartu karya
// =====================================================================

@Composable
fun WorkCard(
    work: WorkBlurb,
    index: Int,
    count: Int,
    modifier: Modifier = Modifier,
    onClick: () -> Unit,
) {
    GroupItem(index = index, count = count, modifier = modifier, onClick = onClick) {
        Column(Modifier.padding(16.dp)) {
            Row(verticalAlignment = Alignment.Top) {
                RatingBadge(work.rating, size = 44.dp)
                Spacer(Modifier.width(14.dp))
                Column(Modifier.weight(1f)) {
                    Text(
                        text = work.title,
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Text(
                        text = work.author,
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.primary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    if (work.fandoms.isNotEmpty()) {
                        Text(
                            text = work.fandoms.joinToString(", "),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
                Spacer(Modifier.width(8.dp))
                Column(horizontalAlignment = Alignment.End) {
                    Icon(
                        imageVector = if (work.complete) Icons.Rounded.TaskAlt else Icons.Rounded.Schedule,
                        contentDescription = if (work.complete) "Selesai" else "Berlanjut",
                        tint = if (work.complete) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(18.dp),
                    )
                    if (work.date.isNotBlank()) {
                        Spacer(Modifier.height(4.dp))
                        Text(
                            text = work.date,
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            }

            val chips = buildList {
                addAll(work.tags.take(6))
            }
            if (work.hasWarnings || chips.isNotEmpty()) {
                Spacer(Modifier.height(10.dp))
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    if (work.hasWarnings) {
                        SmallChip(
                            text = "Peringatan",
                            icon = Icons.Rounded.Warning,
                            container = MaterialTheme.colorScheme.errorContainer,
                            content = MaterialTheme.colorScheme.onErrorContainer,
                        )
                    }
                    chips.forEach { SmallChip(text = it) }
                    val more = work.tags.size - chips.size
                    if (more > 0) SmallChip(text = "+$more")
                }
            }

            if (work.summary.isNotBlank()) {
                Spacer(Modifier.height(10.dp))
                Text(
                    text = work.summary,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 4,
                    overflow = TextOverflow.Ellipsis,
                )
            }

            Spacer(Modifier.height(10.dp))
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(14.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                StatLabel(null, work.words, "Kata")
                StatLabel(null, work.chapters, "Bab")
                StatLabel(Icons.Rounded.Favorite, work.kudos, "Kudos")
                StatLabel(Icons.Rounded.Visibility, work.hits, "Hits")
            }
        }
    }
}

/** Nilai statistik besar + label kecil (grid statistik di halaman karya). */
@Composable
fun StatCell(value: String, label: String, modifier: Modifier = Modifier) {
    Column(modifier.padding(vertical = 6.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        Text(
            text = value.ifBlank { "–" },
            style = MaterialTheme.typography.titleLarge,
            color = MaterialTheme.colorScheme.onSurface,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
        Text(
            text = label,
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 1,
        )
    }
}
