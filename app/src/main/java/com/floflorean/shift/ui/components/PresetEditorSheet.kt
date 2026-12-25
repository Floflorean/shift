package com.floflorean.shift.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.floflorean.shift.data.ConversionPreset
import com.floflorean.shift.data.MediaKind
import com.floflorean.shift.data.OutputFormat
import com.floflorean.shift.data.QualityLevel
import com.floflorean.shift.data.ScalePreset
import com.floflorean.shift.domain.FormatCatalog
import com.floflorean.shift.ui.screens.SegmentedChoiceRow
import com.floflorean.shift.ui.theme.ShiftTheme
import com.floflorean.shift.ui.theme.ShiftType

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PresetEditorSheet(
    preset: ConversionPreset?,
    onDismiss: () -> Unit,
    onSave: (ConversionPreset, isNew: Boolean) -> Unit,
    onDelete: (String) -> Unit
) {
    val colors = ShiftTheme.colors
    val haptics = rememberAppHaptics()
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)

    val isNew = preset == null
    var name by rememberSaveable(preset?.id) { mutableStateOf(preset?.name.orEmpty()) }
    var sourceKind by rememberSaveable(preset?.id) {
        mutableStateOf(preset?.sourceKinds?.firstOrNull() ?: MediaKind.VIDEO)
    }
    var targetFormat by rememberSaveable(preset?.id) {
        mutableStateOf(
            preset?.targetFormat ?: FormatCatalog.compatibleFormats(sourceKind).first()
        )
    }
    var quality by rememberSaveable(preset?.id) { mutableStateOf(preset?.quality ?: QualityLevel.BALANCED) }
    var scale by rememberSaveable(preset?.id) { mutableStateOf(preset?.scale ?: ScalePreset.ORIGINAL) }
    var gifFps by rememberSaveable(preset?.id) { mutableIntStateOf(preset?.gifFps ?: 12) }
    var stripAudio by rememberSaveable(preset?.id) { mutableStateOf(preset?.stripAudio ?: false) }
    var pinned by rememberSaveable(preset?.id) { mutableStateOf(preset?.pinned ?: true) }

    val availableTargets = remember(sourceKind) { FormatCatalog.compatibleFormats(sourceKind) }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = if (colors.isDark) colors.surfaceCard else colors.surface,
        shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp),
        dragHandle = {
            Box(
                modifier = Modifier
                    .padding(top = 12.dp, bottom = 8.dp)
                    .height(4.dp)
                    .fillMaxWidth(0.11f)
                    .clip(CircleShape)
                    .background(colors.dividerStrong)
            )
        }
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            Text(
                text = if (isNew) "New preset" else "Edit preset",
                color = colors.textPrimary,
                style = ShiftType.TitleNav
            )

            // Borderless filled input (Florean Mobile v2)
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text(
                    text = "Name",
                    color = colors.textSecondary,
                    style = ShiftType.Caption
                )
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(46.dp)
                        .clip(RoundedCornerShape(12.dp))
                        .background(colors.surfaceHigh)
                        .padding(horizontal = 14.dp),
                    contentAlignment = Alignment.CenterStart
                ) {
                    if (name.isEmpty()) {
                        Text(
                            text = "e.g. WhatsApp MP4 50%",
                            color = colors.textTertiary,
                            style = ShiftType.RowTitle
                        )
                    }
                    BasicTextField(
                        value = name,
                        onValueChange = { name = it.take(40) },
                        singleLine = true,
                        textStyle = ShiftType.RowTitle.copy(color = colors.textPrimary),
                        cursorBrush = SolidColor(colors.accent),
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            }

            SegmentedChoiceRow(
                label = "Source type",
                options = MediaKind.entries.map { it.label },
                selectedIndex = MediaKind.entries.indexOf(sourceKind),
                onSelect = { idx ->
                    haptics.tick()
                    val nextKind = MediaKind.entries[idx]
                    sourceKind = nextKind
                    val nextTargets = FormatCatalog.compatibleFormats(nextKind)
                    if (targetFormat !in nextTargets) {
                        targetFormat = nextTargets.first()
                    }
                }
            )

            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    text = "Output format",
                    color = colors.textSecondary,
                    style = ShiftType.Caption
                )
                LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    items(availableTargets, key = { it.name }) { fmt ->
                        val active = targetFormat == fmt
                        Box(
                            modifier = Modifier
                                .height(36.dp)
                                .clip(CircleShape)
                                .background(if (active) colors.accentSolid else colors.surfaceHigh)
                                .clickable {
                                    haptics.tick()
                                    targetFormat = fmt
                                }
                                .padding(horizontal = 16.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                text = fmt.badge,
                                color = if (active) colors.onAccentSolid else colors.textPrimary,
                                style = ShiftType.Caption.copy(fontWeight = FontWeight.SemiBold)
                            )
                        }
                    }
                }
            }

            if (FormatCatalog.supportsQuality(targetFormat)) {
                SegmentedChoiceRow(
                    label = "Quality",
                    options = QualityLevel.entries.map { it.label },
                    selectedIndex = QualityLevel.entries.indexOf(quality),
                    onSelect = { idx ->
                        haptics.tick()
                        quality = QualityLevel.entries[idx]
                    }
                )
            }

            if (FormatCatalog.supportsScale(targetFormat)) {
                SegmentedChoiceRow(
                    label = "Scale",
                    options = ScalePreset.entries.map { it.label },
                    selectedIndex = ScalePreset.entries.indexOf(scale),
                    onSelect = { idx ->
                        haptics.tick()
                        scale = ScalePreset.entries[idx]
                    }
                )
            }

            if (targetFormat == OutputFormat.GIF) {
                val fpsOptions = listOf(8, 12, 18)
                val idx = fpsOptions.indexOf(gifFps).let { if (it < 0) 1 else it }
                SegmentedChoiceRow(
                    label = "Frame rate",
                    options = fpsOptions.map { "$it fps" },
                    selectedIndex = idx,
                    onSelect = { chosen ->
                        haptics.tick()
                        gifFps = fpsOptions[chosen]
                    }
                )
            }

            if (FormatCatalog.supportsAudioStrip(sourceKind, targetFormat)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(
                        text = "Remove audio track",
                        color = colors.textPrimary,
                        style = ShiftType.RowTitle
                    )
                    Switch(
                        checked = stripAudio,
                        onCheckedChange = {
                            haptics.toggle(it)
                            stripAudio = it
                        },
                        colors = SwitchDefaults.colors(
                            checkedThumbColor = Color.White,
                            checkedTrackColor = colors.accentSolid,
                            uncheckedThumbColor = colors.textSecondary,
                            uncheckedTrackColor = colors.surfaceHigh,
                            uncheckedBorderColor = Color.Transparent
                        )
                    )
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(
                    text = "Pin to Quick Share Sheet",
                    color = colors.textPrimary,
                    style = ShiftType.RowTitle
                )
                Switch(
                    checked = pinned,
                    onCheckedChange = {
                        haptics.toggle(it)
                        pinned = it
                    },
                    colors = SwitchDefaults.colors(
                        checkedThumbColor = Color.White,
                        checkedTrackColor = colors.accentSolid,
                        uncheckedThumbColor = colors.textSecondary,
                        uncheckedTrackColor = colors.surfaceHigh,
                        uncheckedBorderColor = Color.Transparent
                    )
                )
            }

            val saveInteraction = remember { MutableInteractionSource() }
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 4.dp, bottom = 12.dp),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                if (!isNew && preset != null) {
                    Box(
                        modifier = Modifier
                            .height(48.dp)
                            .clip(CircleShape)
                            .background(colors.coralSoft)
                            .clickable {
                                haptics.reject()
                                onDelete(preset.id)
                                onDismiss()
                            }
                            .padding(horizontal = 20.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = "Delete",
                            color = colors.coral,
                            style = ShiftType.RowTitle.copy(fontWeight = FontWeight.SemiBold)
                        )
                    }
                }
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .height(48.dp)
                        .tactileScale(saveInteraction, 0.97f)
                        .clip(CircleShape)
                        .background(colors.accentSolid)
                        .clickable(interactionSource = saveInteraction, indication = null) {
                            haptics.confirm()
                            val finalName = name.trim().ifBlank { "To ${targetFormat.badge}" }
                            val result = ConversionPreset(
                                id = preset?.id ?: "",
                                name = finalName,
                                sourceKinds = listOf(sourceKind),
                                targetFormat = targetFormat,
                                quality = quality,
                                scale = scale,
                                gifFps = gifFps,
                                stripAudio = stripAudio,
                                isBuiltIn = preset?.isBuiltIn ?: false,
                                pinned = pinned
                            )
                            onSave(result, isNew)
                            onDismiss()
                        },
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = if (isNew) "Create preset" else "Save changes",
                        color = colors.onAccentSolid,
                        style = ShiftType.SectionTitle
                    )
                }
            }

            Spacer(Modifier.height(4.dp))
        }
    }
}
