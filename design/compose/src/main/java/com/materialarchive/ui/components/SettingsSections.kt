package com.materialarchive.ui.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.materialarchive.ui.theme.Palettes
import com.materialarchive.ui.theme.vector
import com.materialforu.design.tokens.Components as C
import com.materialforu.design.tokens.Level
import com.materialforu.design.tokens.SettingsText as S
import com.materialforu.design.tokens.SpringKind
import com.materialforu.design.tokens.Symbols
import com.materialforu.design.tokens.Palettes as TokenPalettes
import kotlin.math.roundToInt

// The shared settings sections (design/SETTINGS.md), drawn with the same sizes and labels as :design:view's
// SettingsKit, so materialArchive's Setelan reads like materialBoard's and materialVault's.

/** A row with a control under its title (button group, slider, preview). Same as SettingsKit.groupRow. */
@Composable
fun ControlRow(
    title: String?,
    subtitle: String?,
    index: Int,
    count: Int,
    modifier: Modifier = Modifier,
    content: @Composable () -> Unit,
) {
    GroupItem(index = index, count = count, modifier = modifier) {
        Column(Modifier.fillMaxWidth().padding(C.CONTROL_ROW_PADDING.dp)) {
            if (title != null) {
                Text(
                    title,
                    style = MaterialTheme.typography.bodyLarge.copy(fontWeight = FontWeight(C.ROW_TITLE_WEIGHT), fontSize = C.ROW_TITLE_SIZE.sp),
                    color = MaterialTheme.colorScheme.onSurface,
                )
            }
            if (subtitle != null) {
                Text(
                    subtitle,
                    style = MaterialTheme.typography.bodyMedium.copy(fontSize = C.ROW_SUBTITLE_SIZE.sp),
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(top = C.ROW_SUBTITLE_GAP.dp),
                )
            }
            if (title != null || subtitle != null) Spacer(Modifier.height(C.CONTROL_ROW_GAP.dp))
            content()
        }
    }
}

/** Title with the value on the right, the slider under it. Same as SettingsKit.sliderRow. */
@Composable
fun SliderRow(
    title: String,
    value: Int,
    unit: String,
    range: IntRange,
    index: Int,
    count: Int,
    step: Int = 1,
    onFinished: (Int) -> Unit,
) {
    var v by remember(value) { mutableFloatStateOf(value.toFloat()) }
    GroupItem(index = index, count = count) {
        Column(Modifier.fillMaxWidth().padding(start = C.CONTROL_ROW_PADDING.dp, end = C.CONTROL_ROW_PADDING.dp, top = C.CONTROL_ROW_PADDING.dp, bottom = 8.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    title,
                    style = MaterialTheme.typography.bodyLarge.copy(fontWeight = FontWeight(C.ROW_TITLE_WEIGHT), fontSize = C.ROW_TITLE_SIZE.sp),
                    color = MaterialTheme.colorScheme.onSurface,
                    modifier = Modifier.weight(1f),
                )
                Text(
                    "${v.roundToInt()}$unit",
                    style = MaterialTheme.typography.labelLarge.copy(fontSize = C.ROW_SUBTITLE_SIZE.sp),
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            ExpressiveSlider(
                value = v,
                onValueChange = { v = it },
                valueRange = range.first.toFloat()..range.last.toFloat(),
                step = step.toFloat(),
                onValueChangeFinished = { onFinished(v.roundToInt()) },
            )
        }
    }
}

/**
 * "Warna": every palette of tokens, 4 per row, swatch and label, in the same order as the View apps. Kustom is a hue
 * here ([customHue]).
 */
@Composable
fun PaletteGrid(selected: String, customHue: Float, modifier: Modifier = Modifier, onPick: (String) -> Unit) {
    val context = LocalContext.current
    val defs = Palettes.all.filter { it.id != TokenPalettes.DYNAMIC || Palettes.dynamicAvailable }
    val current = TokenPalettes.canonicalId(selected)
    Column(modifier.padding(horizontal = C.PAGE_MARGIN.dp).padding(top = 4.dp, bottom = 8.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        defs.chunked(C.SWATCH_COLUMNS).forEach { line ->
            Row(Modifier.fillMaxWidth()) {
                line.forEach { def ->
                    val (p, s, t) = remember(def.id, customHue) { Palettes.swatch(context, def, customHue) }
                    val chosen = current == def.id
                    Column(Modifier.weight(1f), horizontalAlignment = Alignment.CenterHorizontally) {
                        PaletteSwatch(primary = p, secondary = s, tertiary = t, selected = chosen, label = def.name, onClick = { onPick(def.id) })
                        Text(
                            def.name,
                            fontSize = C.SWATCH_LABEL_SIZE.sp,
                            fontWeight = FontWeight(if (chosen) 600 else 500),
                            color = if (chosen) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurfaceVariant,
                            textAlign = TextAlign.Center,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.padding(top = 4.dp),
                        )
                    }
                }
                repeat(C.SWATCH_COLUMNS - line.size) { Spacer(Modifier.weight(1f)) }
            }
        }
    }
}

/** "Mode": Ikuti HP / Terang / Gelap (0, 1, 2). */
@Composable
fun ModeRow(selected: Int, index: Int, count: Int, onSelect: (Int) -> Unit) {
    ControlRow(S.MODE, S.MODE_HINT, index, count) {
        ConnectedButtonGroup(options = S.MODE_OPTIONS, selected = selected.coerceIn(0, 2), onSelect = onSelect)
    }
}

/** "Hitam pekat". */
@Composable
fun AmoledRow(checked: Boolean, index: Int, count: Int, onChange: (Boolean) -> Unit) {
    SwitchRow(title = S.AMOLED, checked = checked, index = index, count = count, subtitle = S.AMOLED_HINT,
        icon = Symbols.Contrast.vector, onCheckedChange = onChange)
}

/** "Tingkat gerak": Penuh / Tenang / Mati. */
@Composable
fun LevelRow(selected: Int, index: Int, count: Int, onSelect: (Int) -> Unit) {
    ControlRow(S.LEVEL, S.LEVEL_HINT, index, count) {
        ConnectedButtonGroup(options = Level.entries.map { it.label }, selected = selected.coerceIn(0, 2), onSelect = onSelect)
    }
}

/** "Kecepatan" (index) and "Pantulan" (index + 1). */
@Composable
fun MotionSliders(speed: Int, bounce: Int, index: Int, count: Int, onSpeed: (Int) -> Unit, onBounce: (Int) -> Unit) {
    SliderRow(S.SPEED, speed, " %", SpringKind.SPEED_MIN..SpringKind.SPEED_MAX, index, count, step = 10, onFinished = onSpeed)
    SliderRow(S.BOUNCE, bounce, " %", SpringKind.BOUNCE_MIN..SpringKind.BOUNCE_MAX, index + 1, count, step = 5, onFinished = onBounce)
}

/** The spring preview with its hint. */
@Composable
fun SpringPreviewRow(index: Int, count: Int) {
    ControlRow(null, S.PREVIEW_HINT, index, count) { SpringPreview() }
}

/** "Getaran". */
@Composable
fun HapticsRow(checked: Boolean, index: Int, count: Int, onChange: (Boolean) -> Unit) {
    SwitchRow(title = S.HAPTICS, checked = checked, index = index, count = count, subtitle = S.HAPTICS_HINT,
        icon = Symbols.Vibration.vector, onCheckedChange = onChange)
}
