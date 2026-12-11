package com.materialarchive.ui.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.expandHorizontally
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkHorizontally
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.ripple
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.ProgressBarRangeInfo
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.progressBarRangeInfo
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.setProgress
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.materialarchive.ui.theme.LocalMotionPrefs
import com.materialarchive.ui.theme.SansFlex
import com.materialarchive.ui.theme.SansFlexRounded
import com.materialarchive.ui.theme.Weight650
import com.materialarchive.ui.theme.bouncy
import com.materialarchive.ui.theme.rememberTick
import com.materialforu.design.tokens.Shapes
import com.materialarchive.ui.theme.snappy
import kotlin.math.abs
import kotlin.math.roundToInt

// =====================================================================
// Judul
// =====================================================================

@Composable
fun PageTitle(title: String, modifier: Modifier = Modifier, subtitle: String? = null) {
    Column(modifier.padding(start = 20.dp, top = 28.dp, end = 20.dp, bottom = 12.dp)) {
        Text(
            text = title,
            fontFamily = SansFlex,
            fontWeight = Weight650,
            fontSize = 34.sp,
            lineHeight = 40.sp,
            letterSpacing = (-0.5).sp,
            color = MaterialTheme.colorScheme.onSurface,
        )
        if (subtitle != null) {
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodyLarge,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(top = 4.dp),
            )
        }
    }
}

@Composable
fun SectionLabel(text: String, modifier: Modifier = Modifier) {
    Text(
        text = text,
        style = MaterialTheme.typography.labelLarge.copy(fontSize = 14.sp),
        color = MaterialTheme.colorScheme.primary,
        modifier = modifier.padding(start = 20.dp, top = 24.dp, end = 20.dp, bottom = 10.dp),
    )
}

// =====================================================================
// Tekan
// =====================================================================

/**
 * Mengecil saat ditekan dengan pegas [bouncy], ripple dipotong ke [shape], mendukung tekan lama.
 * Getaran tekan lama mengikuti setelan getaran.
 */
@Composable
fun Modifier.pressable(
    shape: Shape,
    onClick: () -> Unit,
    onLongClick: (() -> Unit)? = null,
    pressedScale: Float = 0.97f,
    enabled: Boolean = true,
    role: Role? = Role.Button,
    onClickLabel: String? = null,
): Modifier {
    val interaction = remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()
    val scale by animateFloatAsState(
        targetValue = if (pressed && enabled) pressedScale else 1f,
        animationSpec = bouncy(),
        label = "pressScale",
    )
    val haptics = LocalMotionPrefs.current.haptics
    return this
        .graphicsLayer {
            scaleX = scale
            scaleY = scale
        }
        .clip(shape)
        .combinedClickable(
            interactionSource = interaction,
            indication = ripple(),
            enabled = enabled,
            onClickLabel = onClickLabel,
            role = role,
            onLongClick = onLongClick,
            hapticFeedbackEnabled = haptics,
            onClick = onClick,
        )
}

// =====================================================================
// Grup baris tersambung
// =====================================================================

val GroupOuterCorner = Shapes.ROW_GROUP_OUTER.dp
val GroupInnerCorner = Shapes.ROW_GROUP_INNER.dp
val GroupGap = Shapes.ROW_GROUP_GAP.dp

/** Sudut luar 28 dp di ujung grup, 4 dp di antara baris. */
fun groupShape(index: Int, count: Int, outer: Dp = GroupOuterCorner, inner: Dp = GroupInnerCorner): Shape {
    val top = if (index <= 0) outer else inner
    val bottom = if (index >= count - 1) outer else inner
    return RoundedCornerShape(topStart = top, topEnd = top, bottomStart = bottom, bottomEnd = bottom)
}

/** Wadah grup: kolom dengan jarak 2 dp dan margin 16 dp kiri-kanan. */
@Composable
fun Group(modifier: Modifier = Modifier, content: @Composable ColumnScope.() -> Unit) {
    Column(
        modifier = modifier.padding(horizontal = 16.dp),
        verticalArrangement = Arrangement.spacedBy(GroupGap),
        content = content,
    )
}

/** Satu baris grup dengan isi bebas. */
@Composable
fun GroupItem(
    index: Int,
    count: Int,
    modifier: Modifier = Modifier,
    color: Color = MaterialTheme.colorScheme.surfaceContainerLow,
    onClick: (() -> Unit)? = null,
    onLongClick: (() -> Unit)? = null,
    content: @Composable () -> Unit,
) {
    val shape = groupShape(index, count)
    val base = modifier.fillMaxWidth()
    val clickable = if (onClick != null) {
        base.pressable(shape = shape, onClick = onClick, onLongClick = onLongClick, pressedScale = 0.98f)
    } else {
        base.clip(shape)
    }
    Box(clickable.background(color)) { content() }
}

/** Isi baris grup bebas dengan padding standar 16×12 dp. */
@Composable
fun GroupBlock(
    index: Int,
    count: Int,
    modifier: Modifier = Modifier,
    onClick: (() -> Unit)? = null,
    content: @Composable ColumnScope.() -> Unit,
) {
    GroupItem(index = index, count = count, modifier = modifier, onClick = onClick) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 12.dp),
            content = content,
        )
    }
}

/**
 * Baris grup standar. Urutan parameter: (title, index, count, modifier, subtitle, …, onClick).
 * Subjudul selalu ditulis dengan nama: `GroupRow("Judul", 0, 2, subtitle = "…")`.
 */
@Composable
fun GroupRow(
    title: String,
    index: Int,
    count: Int,
    modifier: Modifier = Modifier,
    subtitle: String? = null,
    icon: ImageVector? = null,
    iconTint: Color = MaterialTheme.colorScheme.onSurfaceVariant,
    titleColor: Color = MaterialTheme.colorScheme.onSurface,
    subtitleMaxLines: Int = 2,
    leading: (@Composable () -> Unit)? = null,
    trailing: (@Composable () -> Unit)? = null,
    onLongClick: (() -> Unit)? = null,
    onClick: (() -> Unit)? = null,
) {
    GroupItem(index = index, count = count, modifier = modifier, onClick = onClick, onLongClick = onLongClick) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = 64.dp)
                .padding(horizontal = 16.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            if (leading != null) {
                leading()
                Spacer(Modifier.width(16.dp))
            } else if (icon != null) {
                Icon(icon, contentDescription = null, tint = iconTint, modifier = Modifier.size(24.dp))
                Spacer(Modifier.width(16.dp))
            }
            Column(Modifier.weight(1f)) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.bodyLarge.copy(fontWeight = FontWeight.Medium),
                    color = titleColor,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
                if (!subtitle.isNullOrEmpty()) {
                    Text(
                        text = subtitle,
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = subtitleMaxLines,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
            if (trailing != null) {
                Spacer(Modifier.width(12.dp))
                trailing()
            }
        }
    }
}

@Composable
fun SwitchRow(
    title: String,
    checked: Boolean,
    index: Int,
    count: Int,
    modifier: Modifier = Modifier,
    subtitle: String? = null,
    icon: ImageVector? = null,
    enabled: Boolean = true,
    onCheckedChange: (Boolean) -> Unit,
) {
    val tick = rememberTick()
    GroupRow(
        title = title,
        index = index,
        count = count,
        modifier = modifier.semantics(mergeDescendants = true) {},
        subtitle = subtitle,
        icon = icon,
        trailing = {
            Switch(
                checked = checked,
                enabled = enabled,
                onCheckedChange = { tick(); onCheckedChange(it) },
            )
        },
        onClick = if (enabled) {
            { tick(); onCheckedChange(!checked) }
        } else {
            null
        },
    )
}

// =====================================================================
// Grup tombol tersambung
// =====================================================================

/**
 * Tinggi 48 dp, jarak 2 dp, ujung luar penuh membulat, sudut dalam 8 dp → penuh saat dipilih.
 * Segmen terpilih melebar ×1,18 dengan warna primary dan ✓.
 */
@Composable
fun ConnectedButtonGroup(
    options: List<String>,
    selected: Int,
    modifier: Modifier = Modifier,
    height: Dp = 48.dp,
    showCheck: Boolean = options.size <= 3,
    onSelect: (Int) -> Unit,
) {
    val tick = rememberTick()
    Row(
        modifier = modifier
            .fillMaxWidth()
            .height(height),
        horizontalArrangement = Arrangement.spacedBy(2.dp),
    ) {
        options.forEachIndexed { i, label ->
            val isSelected = i == selected
            val weight by animateFloatAsState(if (isSelected) 1.18f else 1f, bouncy(), label = "segWeight")
            val full = height / 2
            val innerAnim by animateDpAsState(if (isSelected) full else 8.dp, bouncy(), label = "segCorner")
            // Pegas boleh memantul melewati target; radius sudut tidak boleh negatif (Compose akan crash).
            val inner = innerAnim.coerceIn(0.dp, full)
            val start = if (i == 0) full else inner
            val end = if (i == options.lastIndex) full else inner
            val shape = RoundedCornerShape(topStart = start, bottomStart = start, topEnd = end, bottomEnd = end)
            val container by animateColorAsState(
                if (isSelected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.secondaryContainer,
                snappy(),
                label = "segColor",
            )
            val contentColor by animateColorAsState(
                if (isSelected) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSecondaryContainer,
                snappy(),
                label = "segContent",
            )
            Row(
                modifier = Modifier
                    .weight(weight)
                    .height(height)
                    .pressable(
                        shape = shape,
                        onClick = {
                            if (!isSelected) {
                                tick()
                                onSelect(i)
                            }
                        },
                        pressedScale = 0.94f,
                        role = Role.RadioButton,
                    )
                    .background(container)
                    .semantics { this.selected = isSelected }
                    .padding(horizontal = 8.dp),
                horizontalArrangement = Arrangement.Center,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                if (showCheck) {
                    AnimatedVisibility(
                        visible = isSelected,
                        enter = expandHorizontally() + fadeIn(),
                        exit = shrinkHorizontally() + fadeOut(),
                    ) {
                        Row {
                            Icon(
                                Icons.Rounded.Check,
                                contentDescription = null,
                                tint = contentColor,
                                modifier = Modifier.size(18.dp),
                            )
                            Spacer(Modifier.width(6.dp))
                        }
                    }
                }
                Text(
                    text = label,
                    color = contentColor,
                    style = if (options.size > 4) MaterialTheme.typography.labelMedium else MaterialTheme.typography.labelLarge,
                    maxLines = 1,
                    softWrap = false,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
    }
}

// =====================================================================
// Tombol
// =====================================================================

/** Pil 56 dp; saat ditekan sudut 28 → 14 dp dan mengecil ke 0,95, lalu memantul kembali. */
@Composable
fun MorphButton(
    text: String,
    modifier: Modifier = Modifier,
    icon: ImageVector? = null,
    enabled: Boolean = true,
    containerColor: Color = MaterialTheme.colorScheme.primary,
    contentColor: Color = MaterialTheme.colorScheme.onPrimary,
    onClick: () -> Unit,
) {
    val interaction = remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()
    val cornerAnim by animateDpAsState(if (pressed) 14.dp else 28.dp, bouncy(), label = "morphCorner")
    val corner = cornerAnim.coerceAtLeast(0.dp)
    val scale by animateFloatAsState(if (pressed) 0.95f else 1f, bouncy(), label = "morphScale")
    val tick = rememberTick()
    val shape = RoundedCornerShape(corner)
    val bg = if (enabled) containerColor else MaterialTheme.colorScheme.onSurface.copy(alpha = 0.12f)
    val fg = if (enabled) contentColor else MaterialTheme.colorScheme.onSurface.copy(alpha = 0.38f)
    Row(
        modifier = modifier
            .heightIn(min = 56.dp)
            .graphicsLayer {
                scaleX = scale
                scaleY = scale
            }
            .clip(shape)
            .background(bg)
            .clickable(
                interactionSource = interaction,
                indication = ripple(),
                enabled = enabled,
                role = Role.Button,
                onClick = { tick(); onClick() },
            )
            .padding(horizontal = 24.dp, vertical = 8.dp),
        horizontalArrangement = Arrangement.Center,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (icon != null) {
            Icon(icon, contentDescription = null, tint = fg, modifier = Modifier.size(20.dp))
            Spacer(Modifier.width(8.dp))
        }
        Text(text, color = fg, fontFamily = SansFlexRounded, fontWeight = FontWeight.Medium, fontSize = 16.sp)
    }
}

/** FAB primaryContainer: sudut 20 → 12 dp saat ditekan; label terlipat saat [expanded] false. */
@Composable
fun MorphFab(
    text: String,
    icon: ImageVector,
    expanded: Boolean,
    modifier: Modifier = Modifier,
    onClick: () -> Unit,
) {
    val interaction = remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()
    val cornerAnim by animateDpAsState(if (pressed) 12.dp else 20.dp, bouncy(), label = "fabCorner")
    val corner = cornerAnim.coerceAtLeast(0.dp)
    val scale by animateFloatAsState(if (pressed) 0.93f else 1f, bouncy(), label = "fabScale")
    val tick = rememberTick()
    val shape = RoundedCornerShape(corner)
    Row(
        modifier = modifier
            .height(56.dp)
            .widthIn(min = 56.dp)
            .graphicsLayer {
                scaleX = scale
                scaleY = scale
            }
            .shadow(6.dp, shape)
            .clip(shape)
            .background(MaterialTheme.colorScheme.primaryContainer)
            .clickable(
                interactionSource = interaction,
                indication = ripple(),
                role = Role.Button,
                onClick = { tick(); onClick() },
            )
            .semantics { contentDescription = text }
            .padding(horizontal = 16.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.Center,
    ) {
        Icon(icon, contentDescription = null, tint = MaterialTheme.colorScheme.onPrimaryContainer)
        AnimatedVisibility(
            visible = expanded,
            enter = expandHorizontally(bouncy()) + fadeIn(),
            exit = shrinkHorizontally(bouncy()) + fadeOut(),
        ) {
            Text(
                text = text,
                modifier = Modifier.padding(start = 12.dp, end = 4.dp),
                color = MaterialTheme.colorScheme.onPrimaryContainer,
                fontFamily = SansFlexRounded,
                fontWeight = FontWeight.Medium,
                fontSize = 16.sp,
                maxLines = 1,
            )
        }
    }
}

// =====================================================================
// Slider
// =====================================================================

/**
 * Trek 16 dp membulat; pegangan tegak 44 dp, lebar 4 dp (3 dp saat diseret), celah 6 dp di kedua sisi.
 * [step] > 0 membuat nilai melompat per langkah dengan getaran per langkah.
 */
@Composable
fun ExpressiveSlider(
    value: Float,
    onValueChange: (Float) -> Unit,
    valueRange: ClosedFloatingPointRange<Float>,
    modifier: Modifier = Modifier,
    step: Float = 0f,
    onValueChangeFinished: (() -> Unit)? = null,
) {
    val currentValue by rememberUpdatedState(value)
    val currentOnChange by rememberUpdatedState(onValueChange)
    val currentFinished by rememberUpdatedState(onValueChangeFinished)
    val currentRange by rememberUpdatedState(valueRange)
    val currentStep by rememberUpdatedState(step)
    val tick = rememberTick()
    val currentTick by rememberUpdatedState(tick)

    var dragging by remember { mutableStateOf(false) }
    val handleWidthAnim by animateDpAsState(if (dragging) 3.dp else 4.dp, snappy(), label = "handleW")
    val handleWidth = handleWidthAnim.coerceAtLeast(1.dp)

    val active = MaterialTheme.colorScheme.primary
    val inactive = MaterialTheme.colorScheme.secondaryContainer

    fun snap(raw: Float): Float {
        val r = currentRange
        val clamped = raw.coerceIn(r.start, r.endInclusive)
        val s = currentStep
        if (s <= 0f) return clamped
        val steps = ((clamped - r.start) / s).roundToInt()
        return (r.start + steps * s).coerceIn(r.start, r.endInclusive)
    }

    fun setFromX(x: Float, width: Float, edge: Float) {
        val r = currentRange
        val usable = (width - 2 * edge).coerceAtLeast(1f)
        val fraction = ((x - edge) / usable).coerceIn(0f, 1f)
        val next = snap(r.start + fraction * (r.endInclusive - r.start))
        if (abs(next - currentValue) > 1e-4f) {
            if (currentStep > 0f) currentTick()
            currentOnChange(next)
        }
    }

    Box(
        modifier = modifier
            .fillMaxWidth()
            .height(44.dp)
            .semantics {
                progressBarRangeInfo = ProgressBarRangeInfo(value.coerceIn(valueRange.start, valueRange.endInclusive), valueRange)
                setProgress { target ->
                    currentOnChange(snap(target))
                    currentFinished?.invoke()
                    true
                }
            }
            .pointerInput(Unit) {
                val edge = 22.dp.toPx()
                detectTapGestures(onTap = { o ->
                    setFromX(o.x, size.width.toFloat(), edge)
                    currentFinished?.invoke()
                })
            }
            .pointerInput(Unit) {
                val edge = 22.dp.toPx()
                detectHorizontalDragGestures(
                    onDragStart = { o ->
                        dragging = true
                        setFromX(o.x, size.width.toFloat(), edge)
                    },
                    onDragEnd = {
                        dragging = false
                        currentFinished?.invoke()
                    },
                    onDragCancel = {
                        dragging = false
                        currentFinished?.invoke()
                    },
                    onHorizontalDrag = { change, _ ->
                        change.consume()
                        setFromX(change.position.x, size.width.toFloat(), edge)
                    },
                )
            }
            .drawBehind {
                val edge = 22.dp.toPx()
                val trackH = 16.dp.toPx()
                val gap = 6.dp.toPx()
                val hw = handleWidth.toPx()
                val r = valueRange
                val span = (r.endInclusive - r.start).takeIf { it != 0f } ?: 1f
                val fraction = ((value - r.start) / span).coerceIn(0f, 1f)
                val usable = size.width - 2 * edge
                val cx = edge + fraction * usable
                val top = (size.height - trackH) / 2
                val radius = CornerRadius(trackH / 2, trackH / 2)
                val activeEnd = cx - hw / 2 - gap
                if (activeEnd > 0f) {
                    drawRoundRect(active, Offset(0f, top), Size(activeEnd, trackH), radius)
                }
                val inactiveStart = cx + hw / 2 + gap
                if (inactiveStart < size.width) {
                    drawRoundRect(inactive, Offset(inactiveStart, top), Size(size.width - inactiveStart, trackH), radius)
                }
                drawRoundRect(
                    active,
                    Offset(cx - hw / 2, 0f),
                    Size(hw, size.height),
                    CornerRadius(hw / 2, hw / 2),
                )
            },
    )
}

// =====================================================================
// Navigasi pil mengambang
// =====================================================================

@Immutable
data class NavItem(val label: String, val icon: ImageVector, val selectedIcon: ImageVector = icon)

/** Pil surfaceContainerHighest dengan bayangan 8 dp. Item terpilih = kapsul primary berlabel. */
@Composable
fun FloatingNavBar(
    items: List<NavItem>,
    current: Int,
    modifier: Modifier = Modifier,
    onSelect: (Int) -> Unit,
) {
    val tick = rememberTick()
    Row(
        modifier = modifier
            .shadow(8.dp, CircleShape)
            .clip(CircleShape)
            .background(MaterialTheme.colorScheme.surfaceContainerHighest)
            .padding(8.dp),
        horizontalArrangement = Arrangement.spacedBy(4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        items.forEachIndexed { i, item ->
            val selected = i == current
            val bg by animateColorAsState(
                if (selected) MaterialTheme.colorScheme.primary else Color.Transparent,
                snappy(),
                label = "navBg",
            )
            val fg by animateColorAsState(
                if (selected) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurfaceVariant,
                snappy(),
                label = "navFg",
            )
            Row(
                modifier = Modifier
                    .height(48.dp)
                    .pressable(
                        shape = CircleShape,
                        onClick = {
                            tick()
                            onSelect(i)
                        },
                        pressedScale = 0.9f,
                        role = Role.Tab,
                    )
                    .background(bg)
                    .semantics {
                        this.selected = selected
                        contentDescription = item.label
                    }
                    .padding(horizontal = 14.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Icon(
                    if (selected) item.selectedIcon else item.icon,
                    contentDescription = null,
                    tint = fg,
                    modifier = Modifier.size(24.dp),
                )
                AnimatedVisibility(
                    visible = selected,
                    enter = expandHorizontally(bouncy()) + fadeIn(),
                    exit = shrinkHorizontally(bouncy()) + fadeOut(),
                ) {
                    Text(
                        text = item.label,
                        color = fg,
                        style = MaterialTheme.typography.labelLarge,
                        maxLines = 1,
                        modifier = Modifier.padding(start = 8.dp, end = 4.dp),
                    )
                }
            }
        }
    }
}

// =====================================================================
// Swatch palet
// =====================================================================

/** 64 dp: atas primary, kiri-bawah secondaryContainer, kanan-bawah tertiaryContainer. */
@Composable
fun PaletteSwatch(
    primary: Color,
    secondary: Color,
    tertiary: Color,
    selected: Boolean,
    label: String,
    modifier: Modifier = Modifier,
    onClick: () -> Unit,
) {
    val cornerAnim by animateDpAsState(if (selected) 20.dp else 32.dp, bouncy(), label = "swatchCorner")
    val corner = cornerAnim.coerceAtLeast(4.dp)
    val ring by animateColorAsState(
        if (selected) MaterialTheme.colorScheme.primary else Color.Transparent,
        snappy(),
        label = "swatchRing",
    )
    val checkScale by animateFloatAsState(if (selected) 1f else 0f, bouncy(), label = "swatchCheck")
    val tick = rememberTick()
    val outer = RoundedCornerShape(corner)
    val innerShape = RoundedCornerShape((corner - 4.dp).coerceAtLeast(0.dp))
    Box(
        modifier = modifier
            .size(64.dp)
            .pressable(
                shape = outer,
                onClick = { tick(); onClick() },
                pressedScale = 0.92f,
                role = Role.RadioButton,
            )
            .border(2.dp, ring, outer)
            .padding(4.dp)
            .clip(innerShape)
            .semantics {
                this.selected = selected
                contentDescription = label
                role = Role.RadioButton
            }
            .drawBehind {
                val half = size.height / 2
                drawRect(primary, Offset.Zero, Size(size.width, half))
                drawRect(secondary, Offset(0f, half), Size(size.width / 2, size.height - half))
                drawRect(tertiary, Offset(size.width / 2, half), Size(size.width - size.width / 2, size.height - half))
            },
        contentAlignment = Alignment.Center,
    ) {
        Box(
            modifier = Modifier
                .size(24.dp)
                .graphicsLayer {
                    scaleX = checkScale
                    scaleY = checkScale
                    alpha = checkScale.coerceIn(0f, 1f)
                }
                .clip(CircleShape)
                .background(Color.White),
            contentAlignment = Alignment.Center,
        ) {
            Icon(Icons.Rounded.Check, contentDescription = null, tint = Color(0xFF1D1B20), modifier = Modifier.size(16.dp))
        }
    }
}

/** Pratinjau pegas: kotak yang memantul saat diketuk, memakai setelan gerak saat ini. */
@Composable
fun SpringPreview(modifier: Modifier = Modifier) {
    var toggled by remember { mutableStateOf(false) }
    val progress by animateFloatAsState(if (toggled) 1f else 0f, bouncy(), label = "previewOffset")
    val cornerAnim by animateDpAsState(if (toggled) 14.dp else 24.dp, bouncy(), label = "previewCorner")
    val corner = cornerAnim.coerceAtLeast(0.dp)
    val tick = rememberTick()
    val density = LocalDensity.current
    BoxWithConstraints(
        modifier = modifier
            .fillMaxWidth()
            .height(64.dp)
            .clip(RoundedCornerShape(32.dp))
            .background(MaterialTheme.colorScheme.surfaceContainerHigh)
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
                role = Role.Button,
                onClickLabel = "Coba pegas",
            ) {
                tick()
                toggled = !toggled
            }
            .padding(8.dp),
    ) {
        val travel = with(density) { (maxWidth - 48.dp).toPx() }
        Box(
            Modifier
                .size(48.dp)
                .graphicsLayer { translationX = progress * travel }
                .clip(RoundedCornerShape(corner))
                .background(MaterialTheme.colorScheme.primary),
        )
    }
}
