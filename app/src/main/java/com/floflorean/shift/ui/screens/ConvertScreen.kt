package com.floflorean.shift.ui.screens

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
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
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.OpenInNew
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material.icons.rounded.ExpandLess
import androidx.compose.material.icons.rounded.ExpandMore
import androidx.compose.material.icons.rounded.FolderOpen
import androidx.compose.material.icons.rounded.PhotoLibrary
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material.icons.rounded.SwapHoriz
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.floflorean.shift.data.ConversionHistoryItem
import com.floflorean.shift.data.ConversionJobState
import com.floflorean.shift.data.ConversionPreset
import com.floflorean.shift.data.MediaKind
import com.floflorean.shift.data.OutputFormat
import com.floflorean.shift.data.PickedFile
import com.floflorean.shift.data.QualityLevel
import com.floflorean.shift.data.ScalePreset
import com.floflorean.shift.domain.FormatCatalog
import com.floflorean.shift.ui.ShiftUiState
import com.floflorean.shift.ui.components.rememberAppHaptics
import com.floflorean.shift.ui.components.tactileScale
import com.floflorean.shift.ui.theme.ShiftTheme
import com.floflorean.shift.ui.theme.ShiftType
import kotlin.math.roundToInt

@Composable
fun ConvertScreen(
    uiState: ShiftUiState,
    onPickAnyFiles: () -> Unit,
    onPickVisualMedia: () -> Unit,
    onPickWithPreset: (ConversionPreset) -> Unit,
    onRemoveFile: (String) -> Unit,
    onClearQueue: () -> Unit,
    onSelectFormat: (OutputFormat) -> Unit,
    onApplyPreset: (ConversionPreset) -> Unit,
    onSetQuality: (QualityLevel) -> Unit,
    onSetScale: (ScalePreset) -> Unit,
    onSetGifFps: (Int) -> Unit,
    onSetStripAudio: (Boolean) -> Unit,
    onSetCombinePdf: (Boolean) -> Unit,
    onToggleDeleteOriginal: (Boolean) -> Unit,
    onStartConvert: () -> Unit,
    onCancelConvert: () -> Unit,
    onShareResults: (List<ConversionHistoryItem>) -> Unit,
    onOpenResult: (ConversionHistoryItem) -> Unit,
    bottomContentPadding: Dp
) {
    val colors = ShiftTheme.colors
    val haptics = rememberAppHaptics()
    var optionsExpanded by rememberSaveable { mutableStateOf(false) }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(
            start = 16.dp,
            end = 16.dp,
            top = 16.dp,
            bottom = bottomContentPadding
        ),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        if (uiState.queuedFiles.isEmpty()) {
            item(key = "empty_picker") {
                EmptyPickerCard(
                    onPickAnyFiles = onPickAnyFiles,
                    onPickVisualMedia = onPickVisualMedia
                )
            }

            val pinnedPresets = uiState.presets.filter { it.pinned }.ifEmpty { uiState.presets.take(6) }
            if (pinnedPresets.isNotEmpty()) {
                item(key = "quick_presets_header") {
                    Text(
                        text = "Quick presets",
                        color = colors.textPrimary,
                        style = ShiftType.SectionTitle,
                        modifier = Modifier.padding(top = 4.dp, start = 4.dp)
                    )
                }

                item(key = "quick_presets_card") {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(16.dp))
                            .background(colors.surfaceCard)
                    ) {
                        pinnedPresets.forEachIndexed { idx, preset ->
                            if (idx > 0) {
                                HorizontalDivider(
                                    modifier = Modifier.padding(start = 68.dp),
                                    thickness = 0.5.dp,
                                    color = colors.divider
                                )
                            }
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable {
                                        haptics.tick()
                                        onPickWithPreset(preset)
                                    }
                                    .padding(horizontal = 16.dp, vertical = 13.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                FormatBadgePill(
                                    label = preset.targetFormat.badge,
                                    accent = false
                                )
                                Spacer(Modifier.width(12.dp))
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = preset.name,
                                        color = colors.textPrimary,
                                        style = ShiftType.RowTitle,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    Spacer(Modifier.height(2.dp))
                                    Text(
                                        text = FormatCatalog.presetSummary(preset),
                                        color = colors.textSecondary,
                                        style = ShiftType.Caption,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                                Icon(
                                    imageVector = Icons.Rounded.ChevronRight,
                                    contentDescription = null,
                                    tint = colors.textTertiary,
                                    modifier = Modifier.size(18.dp)
                                )
                            }
                        }
                    }
                }
            }
        } else {
            // Active queue card (Inset Grouped)
            item(key = "queue_header") {
                val totalBytes = uiState.queuedFiles.sumOf { it.sizeBytes }
                val countLabel = if (uiState.queuedFiles.size == 1) {
                    "1 file"
                } else {
                    "${uiState.queuedFiles.size} files"
                }
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(
                        text = if (totalBytes > 0L) "$countLabel · ${FormatCatalog.formatBytes(totalBytes)}" else countLabel,
                        color = colors.textPrimary,
                        style = ShiftType.SectionTitle
                    )
                    if (uiState.jobState !is ConversionJobState.Running) {
                        Text(
                            text = "Clear",
                            color = colors.textSecondary,
                            style = ShiftType.Caption.copy(fontWeight = FontWeight.Medium),
                            modifier = Modifier
                                .clip(CircleShape)
                                .clickable {
                                    haptics.tick()
                                    onClearQueue()
                                }
                                .padding(horizontal = 8.dp, vertical = 4.dp)
                        )
                    }
                }
            }

            item(key = "queue_card") {
                QueuedFilesCard(
                    files = uiState.queuedFiles,
                    canEdit = uiState.jobState !is ConversionJobState.Running,
                    onRemoveFile = onRemoveFile,
                    onAddMore = onPickAnyFiles
                )
            }

            val compatibleFormats = uiState.compatibleFormats
            if (compatibleFormats.isEmpty()) {
                item(key = "incompatible_notice") {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(16.dp))
                            .background(colors.amberSoft)
                            .padding(16.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.ErrorOutline,
                            contentDescription = null,
                            tint = colors.amber,
                            modifier = Modifier.size(20.dp)
                        )
                        Text(
                            text = "Mixed file types have no shared output format. Remove mismatched files to convert.",
                            color = colors.textPrimary,
                            style = ShiftType.Body
                        )
                    }
                }
            } else {
                // Matching presets quick strip
                val matchingPresets = uiState.matchingPresets
                if (matchingPresets.isNotEmpty() && uiState.jobState !is ConversionJobState.Running) {
                    item(key = "matching_presets") {
                        LazyRow(
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            items(matchingPresets, key = { it.id }) { preset ->
                                val isActive = uiState.activePresetName == preset.name &&
                                    uiState.selectedFormat == preset.targetFormat
                                val interaction = remember { MutableInteractionSource() }
                                Box(
                                    modifier = Modifier
                                        .height(34.dp)
                                        .tactileScale(interaction, 0.95f)
                                        .clip(CircleShape)
                                        .background(if (isActive) colors.accentSoft else colors.surfaceCard)
                                        .clickable(interactionSource = interaction, indication = null) {
                                            haptics.tick()
                                            onApplyPreset(preset)
                                        }
                                        .padding(horizontal = 14.dp),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Text(
                                        text = preset.name,
                                        color = if (isActive) colors.accentOnSoft else colors.textSecondary,
                                        style = ShiftType.Caption.copy(fontWeight = FontWeight.Medium)
                                    )
                                }
                            }
                        }
                    }
                }

                // Target Format Pills
                item(key = "format_selector") {
                    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Text(
                            text = "Convert to",
                            color = colors.textPrimary,
                            style = ShiftType.SectionTitle,
                            modifier = Modifier.padding(start = 4.dp)
                        )
                        LazyRow(
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            items(compatibleFormats, key = { it.name }) { fmt ->
                                val selected = uiState.selectedFormat == fmt
                                val interaction = remember { MutableInteractionSource() }
                                Box(
                                    modifier = Modifier
                                        .height(40.dp)
                                        .tactileScale(interaction, 0.94f)
                                        .clip(CircleShape)
                                        .background(if (selected) colors.accentSolid else colors.surfaceCard)
                                        .clickable(
                                            enabled = uiState.jobState !is ConversionJobState.Running,
                                            interactionSource = interaction,
                                            indication = null
                                        ) {
                                            haptics.tick()
                                            onSelectFormat(fmt)
                                        }
                                        .padding(horizontal = 18.dp),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Text(
                                        text = fmt.badge,
                                        color = if (selected) colors.onAccentSolid else colors.textPrimary,
                                        style = ShiftType.RowTitle.copy(fontWeight = FontWeight.SemiBold)
                                    )
                                }
                            }
                        }
                    }
                }

                // Inline Progressive Disclosure Options Card
                val selectedFormat = uiState.selectedFormat
                if (selectedFormat != null) {
                    val hasQuality = FormatCatalog.supportsQuality(selectedFormat)
                    val hasScale = FormatCatalog.supportsScale(selectedFormat)
                    val hasGifFps = selectedFormat == OutputFormat.GIF
                    val hasAudioStrip = uiState.queuedFiles.any {
                        FormatCatalog.supportsAudioStrip(it.kind, selectedFormat)
                    }
                    val hasCombinePdf = selectedFormat == OutputFormat.PDF &&
                        uiState.queuedFiles.size > 1 &&
                        uiState.queuedFiles.all { it.kind == MediaKind.IMAGE }

                    item(key = "options_card") {
                        OptionsCard(
                            expanded = optionsExpanded,
                            onToggleExpand = {
                                haptics.tick()
                                optionsExpanded = !optionsExpanded
                            },
                            enabled = uiState.jobState !is ConversionJobState.Running,
                            hasQuality = hasQuality,
                            hasScale = hasScale,
                            hasGifFps = hasGifFps,
                            hasAudioStrip = hasAudioStrip,
                            hasCombinePdf = hasCombinePdf,
                            quality = uiState.quality,
                            scale = uiState.scale,
                            gifFps = uiState.gifFps,
                            stripAudio = uiState.stripAudio,
                            combinePdf = uiState.combineToSinglePdf,
                            deleteOriginal = uiState.deleteOriginalAfterConvert,
                            onSetQuality = onSetQuality,
                            onSetScale = onSetScale,
                            onSetGifFps = onSetGifFps,
                            onSetStripAudio = onSetStripAudio,
                            onSetCombinePdf = onSetCombinePdf,
                            onToggleDeleteOriginal = onToggleDeleteOriginal
                        )
                    }
                }

                // Action / Progress / Result Slot
                item(key = "conversion_action_slot") {
                    when (val job = uiState.jobState) {
                        is ConversionJobState.Idle -> {
                            val target = uiState.selectedFormat
                            if (target != null) {
                                val ctaInteraction = remember { MutableInteractionSource() }
                                val ctaLabel = if (uiState.queuedFiles.size == 1) {
                                    "Convert to ${target.badge}"
                                } else {
                                    "Convert ${uiState.queuedFiles.size} files to ${target.badge}"
                                }
                                Box(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(52.dp)
                                        .tactileScale(ctaInteraction, 0.97f)
                                        .clip(CircleShape)
                                        .background(colors.accentSolid)
                                        .clickable(interactionSource = ctaInteraction, indication = null) {
                                            haptics.confirm()
                                            onStartConvert()
                                        },
                                    contentAlignment = Alignment.Center
                                ) {
                                    Text(
                                        text = ctaLabel,
                                        color = colors.onAccentSolid,
                                        style = ShiftType.SectionTitle
                                    )
                                }
                            }
                        }

                        is ConversionJobState.Running -> {
                            RunningProgressCard(
                                job = job,
                                onCancel = {
                                    haptics.tick()
                                    onCancelConvert()
                                }
                            )
                        }

                        is ConversionJobState.Completed -> {
                            CompletedResultCard(
                                results = job.results,
                                failedMessages = job.failedMessages,
                                onShareAll = {
                                    haptics.tick()
                                    onShareResults(job.results)
                                },
                                onOpenFirst = {
                                    haptics.tick()
                                    job.results.firstOrNull()?.let(onOpenResult)
                                },
                                onConvertMore = {
                                    haptics.tick()
                                    onClearQueue()
                                }
                            )
                        }

                        is ConversionJobState.Failed -> {
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(16.dp))
                                    .background(colors.coralSoft)
                                    .padding(16.dp),
                                verticalArrangement = Arrangement.spacedBy(12.dp)
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.ErrorOutline,
                                        contentDescription = null,
                                        tint = colors.coral,
                                        modifier = Modifier.size(20.dp)
                                    )
                                    Text(
                                        text = "Conversion failed",
                                        color = colors.textPrimary,
                                        style = ShiftType.SectionTitle
                                    )
                                }
                                Text(
                                    text = job.message,
                                    color = colors.textSecondary,
                                    style = ShiftType.Body
                                )
                                Box(
                                    modifier = Modifier
                                        .height(40.dp)
                                        .clip(CircleShape)
                                        .background(colors.surfaceHigh)
                                        .clickable {
                                            haptics.tick()
                                            onStartConvert()
                                        }
                                        .padding(horizontal = 18.dp),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Text(
                                        text = "Try again",
                                        color = colors.textPrimary,
                                        style = ShiftType.RowTitle
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun EmptyPickerCard(
    onPickAnyFiles: () -> Unit,
    onPickVisualMedia: () -> Unit
) {
    val colors = ShiftTheme.colors
    val haptics = rememberAppHaptics()
    val filesInteraction = remember { MutableInteractionSource() }
    val mediaInteraction = remember { MutableInteractionSource() }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(20.dp))
            .background(colors.surfaceCard)
            .padding(horizontal = 20.dp, vertical = 28.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Box(
            modifier = Modifier
                .size(52.dp)
                .clip(CircleShape)
                .background(colors.accentSoft),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                imageVector = Icons.Rounded.SwapHoriz,
                contentDescription = null,
                tint = colors.accent,
                modifier = Modifier.size(26.dp)
            )
        }
        Spacer(Modifier.height(14.dp))
        Text(
            text = "Convert media offline",
            color = colors.textPrimary,
            style = ShiftType.TitleNav
        )
        Spacer(Modifier.height(4.dp))
        Text(
            text = "Pick files here or share from any app",
            color = colors.textSecondary,
            style = ShiftType.Body
        )
        Spacer(Modifier.height(20.dp))
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(
                modifier = Modifier
                    .weight(1f)
                    .height(44.dp)
                    .tactileScale(mediaInteraction, 0.96f)
                    .clip(CircleShape)
                    .background(colors.accentSolid)
                    .clickable(interactionSource = mediaInteraction, indication = null) {
                        haptics.tick()
                        onPickVisualMedia()
                    },
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.Center
            ) {
                Icon(
                    imageVector = Icons.Rounded.PhotoLibrary,
                    contentDescription = null,
                    tint = colors.onAccentSolid,
                    modifier = Modifier.size(17.dp)
                )
                Spacer(Modifier.width(7.dp))
                Text(
                    text = "Photos & Video",
                    color = colors.onAccentSolid,
                    style = ShiftType.RowTitle.copy(fontWeight = FontWeight.SemiBold)
                )
            }
            Row(
                modifier = Modifier
                    .weight(1f)
                    .height(44.dp)
                    .tactileScale(filesInteraction, 0.96f)
                    .clip(CircleShape)
                    .background(colors.surfaceHigh)
                    .clickable(interactionSource = filesInteraction, indication = null) {
                        haptics.tick()
                        onPickAnyFiles()
                    },
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.Center
            ) {
                Icon(
                    imageVector = Icons.Rounded.FolderOpen,
                    contentDescription = null,
                    tint = colors.textPrimary,
                    modifier = Modifier.size(17.dp)
                )
                Spacer(Modifier.width(7.dp))
                Text(
                    text = "Any file",
                    color = colors.textPrimary,
                    style = ShiftType.RowTitle.copy(fontWeight = FontWeight.SemiBold)
                )
            }
        }
    }
}

@Composable
private fun QueuedFilesCard(
    files: List<PickedFile>,
    canEdit: Boolean,
    onRemoveFile: (String) -> Unit,
    onAddMore: () -> Unit
) {
    val colors = ShiftTheme.colors
    val haptics = rememberAppHaptics()

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(16.dp))
            .background(colors.surfaceCard)
    ) {
        files.forEachIndexed { idx, file ->
            if (idx > 0) {
                HorizontalDivider(
                    modifier = Modifier.padding(start = 68.dp),
                    thickness = 0.5.dp,
                    color = colors.divider
                )
            }
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(start = 16.dp, end = 8.dp, top = 11.dp, bottom = 11.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                FormatBadgePill(
                    label = file.extension.uppercase().take(4).ifBlank { file.kind.label.uppercase() },
                    accent = false
                )
                Spacer(Modifier.width(12.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = file.displayName,
                        color = colors.textPrimary,
                        style = ShiftType.RowTitle,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    if (file.sizeBytes > 0L) {
                        Spacer(Modifier.height(2.dp))
                        Text(
                            text = "${file.kind.label} · ${FormatCatalog.formatBytes(file.sizeBytes)}",
                            color = colors.textSecondary,
                            style = ShiftType.Caption
                        )
                    }
                }
                if (canEdit) {
                    Box(
                        modifier = Modifier
                            .size(36.dp)
                            .clip(CircleShape)
                            .clickable {
                                haptics.tick()
                                onRemoveFile(file.id)
                            },
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Close,
                            contentDescription = "Remove file",
                            tint = colors.textTertiary,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                }
            }
        }

        if (canEdit) {
            HorizontalDivider(
                thickness = 0.5.dp,
                color = colors.divider
            )
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable {
                        haptics.tick()
                        onAddMore()
                    }
                    .padding(horizontal = 16.dp, vertical = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.Center
            ) {
                Icon(
                    imageVector = Icons.Rounded.Add,
                    contentDescription = null,
                    tint = colors.accent,
                    modifier = Modifier.size(17.dp)
                )
                Spacer(Modifier.width(6.dp))
                Text(
                    text = "Add more files",
                    color = colors.accent,
                    style = ShiftType.RowTitle
                )
            }
        }
    }
}

@Composable
private fun OptionsCard(
    expanded: Boolean,
    onToggleExpand: () -> Unit,
    enabled: Boolean,
    hasQuality: Boolean,
    hasScale: Boolean,
    hasGifFps: Boolean,
    hasAudioStrip: Boolean,
    hasCombinePdf: Boolean,
    quality: QualityLevel,
    scale: ScalePreset,
    gifFps: Int,
    stripAudio: Boolean,
    combinePdf: Boolean,
    deleteOriginal: Boolean,
    onSetQuality: (QualityLevel) -> Unit,
    onSetScale: (ScalePreset) -> Unit,
    onSetGifFps: (Int) -> Unit,
    onSetStripAudio: (Boolean) -> Unit,
    onSetCombinePdf: (Boolean) -> Unit,
    onToggleDeleteOriginal: (Boolean) -> Unit
) {
    val colors = ShiftTheme.colors
    val haptics = rememberAppHaptics()

    val summaryParts = buildList {
        if (hasQuality) add(quality.label)
        if (hasScale) add(scale.label)
        if (hasGifFps) add("$gifFps fps")
        if (hasAudioStrip && stripAudio) add("Muted")
        if (hasCombinePdf && combinePdf) add("Single PDF")
        if (deleteOriginal) add("Delete original")
    }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(16.dp))
            .background(colors.surfaceCard)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clickable(enabled = enabled, onClick = onToggleExpand)
                .padding(horizontal = 16.dp, vertical = 14.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = "Options",
                    color = colors.textPrimary,
                    style = ShiftType.RowTitle
                )
                if (summaryParts.isNotEmpty()) {
                    Spacer(Modifier.height(2.dp))
                    Text(
                        text = summaryParts.joinToString(" · "),
                        color = colors.textSecondary,
                        style = ShiftType.Caption
                    )
                }
            }
            Icon(
                imageVector = if (expanded) Icons.Rounded.ExpandLess else Icons.Rounded.ExpandMore,
                contentDescription = null,
                tint = colors.textTertiary,
                modifier = Modifier.size(20.dp)
            )
        }

        AnimatedVisibility(
            visible = expanded,
            enter = expandVertically(tween(180)) + fadeIn(tween(140)),
            exit = shrinkVertically(tween(160)) + fadeOut(tween(120))
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(start = 16.dp, end = 16.dp, bottom = 16.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                HorizontalDivider(thickness = 0.5.dp, color = colors.divider)

                if (hasQuality) {
                    SegmentedChoiceRow(
                        label = "Quality",
                        options = QualityLevel.entries.map { it.label },
                        selectedIndex = QualityLevel.entries.indexOf(quality),
                        enabled = enabled,
                        onSelect = { idx ->
                            haptics.tick()
                            onSetQuality(QualityLevel.entries[idx])
                        }
                    )
                }

                if (hasScale) {
                    SegmentedChoiceRow(
                        label = "Scale",
                        options = ScalePreset.entries.map { it.label },
                        selectedIndex = ScalePreset.entries.indexOf(scale),
                        enabled = enabled,
                        onSelect = { idx ->
                            haptics.tick()
                            onSetScale(ScalePreset.entries[idx])
                        }
                    )
                }

                if (hasGifFps) {
                    val fpsValues = listOf(8, 12, 18)
                    val idx = fpsValues.indexOf(gifFps).let { if (it < 0) 1 else it }
                    SegmentedChoiceRow(
                        label = "Frame rate",
                        options = fpsValues.map { "$it fps" },
                        selectedIndex = idx,
                        enabled = enabled,
                        onSelect = { chosen ->
                            haptics.tick()
                            onSetGifFps(fpsValues[chosen])
                        }
                    )
                }

                if (hasAudioStrip) {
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
                            enabled = enabled,
                            onCheckedChange = {
                                haptics.toggle(it)
                                onSetStripAudio(it)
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

                if (hasCombinePdf) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(
                            text = "Combine into one PDF",
                            color = colors.textPrimary,
                            style = ShiftType.RowTitle
                        )
                        Switch(
                            checked = combinePdf,
                            enabled = enabled,
                            onCheckedChange = {
                                haptics.toggle(it)
                                onSetCombinePdf(it)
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
                    Column(modifier = Modifier.weight(1f).padding(end = 12.dp)) {
                        Text(
                            text = "Delete original after converting",
                            color = colors.textPrimary,
                            style = ShiftType.RowTitle
                        )
                        Text(
                            text = "Moves gallery media to Trash or deletes SAF files",
                            color = colors.textSecondary,
                            style = ShiftType.Caption
                        )
                    }
                    Switch(
                        checked = deleteOriginal,
                        enabled = enabled,
                        onCheckedChange = {
                            haptics.toggle(it)
                            onToggleDeleteOriginal(it)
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
        }
    }
}

@Composable
fun SegmentedChoiceRow(
    label: String,
    options: List<String>,
    selectedIndex: Int,
    enabled: Boolean = true,
    onSelect: (Int) -> Unit
) {
    val colors = ShiftTheme.colors
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(
            text = label,
            color = colors.textSecondary,
            style = ShiftType.Caption
        )
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clip(CircleShape)
                .background(colors.surfaceHigh)
                .padding(3.dp),
            horizontalArrangement = Arrangement.spacedBy(2.dp)
        ) {
            options.forEachIndexed { idx, title ->
                val active = idx == selectedIndex
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .height(34.dp)
                        .clip(CircleShape)
                        .background(if (active) colors.accentSolid else Color.Transparent)
                        .clickable(enabled = enabled) { onSelect(idx) },
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = title,
                        color = if (active) colors.onAccentSolid else colors.textSecondary,
                        style = ShiftType.Caption.copy(
                            fontWeight = if (active) FontWeight.SemiBold else FontWeight.Medium
                        ),
                        maxLines = 1
                    )
                }
            }
        }
    }
}

@Composable
fun RunningProgressCard(
    job: ConversionJobState.Running,
    onCancel: () -> Unit
) {
    val colors = ShiftTheme.colors
    val animatedProgress by animateFloatAsState(
        targetValue = job.overallProgress.coerceIn(0.02f, 1f),
        animationSpec = tween(durationMillis = 160),
        label = "convertProgress"
    )
    val trackColor = colors.surfaceHigh
    val fillColor = colors.accent

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(16.dp))
            .background(colors.surfaceCard)
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = if (job.totalCount > 1) {
                        "Converting ${job.currentIndex + 1} of ${job.totalCount}"
                    } else {
                        "Converting"
                    },
                    color = colors.textPrimary,
                    style = ShiftType.SectionTitle
                )
                Spacer(Modifier.height(2.dp))
                Text(
                    text = job.currentFileName,
                    color = colors.textSecondary,
                    style = ShiftType.Caption,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            Text(
                text = "${(job.overallProgress * 100f).roundToInt()}%",
                color = colors.accent,
                style = ShiftType.SectionTitle
            )
        }

        // Zero-recomposition GPU Canvas bar
        Canvas(
            modifier = Modifier
                .fillMaxWidth()
                .height(6.dp)
        ) {
            val r = size.height / 2f
            drawRoundRect(
                color = trackColor,
                cornerRadius = CornerRadius(r, r)
            )
            drawRoundRect(
                color = fillColor,
                size = Size(size.width * animatedProgress, size.height),
                cornerRadius = CornerRadius(r, r)
            )
        }

        Box(
            modifier = Modifier
                .align(Alignment.End)
                .height(34.dp)
                .clip(CircleShape)
                .background(colors.surfaceHigh)
                .clickable(onClick = onCancel)
                .padding(horizontal = 16.dp),
            contentAlignment = Alignment.Center
        ) {
            Text(
                text = "Cancel",
                color = colors.textSecondary,
                style = ShiftType.Caption.copy(fontWeight = FontWeight.Medium)
            )
        }
    }
}

@Composable
private fun CompletedResultCard(
    results: List<ConversionHistoryItem>,
    failedMessages: List<String>,
    onShareAll: () -> Unit,
    onOpenFirst: () -> Unit,
    onConvertMore: () -> Unit
) {
    val colors = ShiftTheme.colors
    val shareInteraction = remember { MutableInteractionSource() }
    val openInteraction = remember { MutableInteractionSource() }

    val totalIn = results.sumOf { it.inputBytes }
    val totalOut = results.sumOf { it.outputBytes }
    val delta = FormatCatalog.formatSizeDelta(totalIn, totalOut)
    val savedDownloads = results.any { it.savedToDownloads }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(16.dp))
            .background(colors.surfaceCard)
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Icon(
                imageVector = Icons.Rounded.CheckCircle,
                contentDescription = null,
                tint = colors.accent,
                modifier = Modifier.size(22.dp)
            )
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = if (results.size == 1) {
                        results.first().outputName
                    } else {
                        "Converted ${results.size} files"
                    },
                    color = colors.textPrimary,
                    style = ShiftType.SectionTitle,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                val sizeLine = buildString {
                    if (totalIn > 0L) {
                        append(FormatCatalog.formatBytes(totalIn))
                        append(" → ")
                    }
                    append(FormatCatalog.formatBytes(totalOut))
                    if (delta != null) {
                        append(" · ")
                        append(delta)
                    }
                }
                Text(
                    text = if (savedDownloads) "$sizeLine · Downloads/Shift" else sizeLine,
                    color = colors.textSecondary,
                    style = ShiftType.Caption
                )
            }
        }

        if (failedMessages.isNotEmpty()) {
            Text(
                text = "${failedMessages.size} failed: ${failedMessages.first()}",
                color = colors.coral,
                style = ShiftType.Caption
            )
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(
                modifier = Modifier
                    .weight(1f)
                    .height(44.dp)
                    .tactileScale(shareInteraction, 0.96f)
                    .clip(CircleShape)
                    .background(colors.accentSolid)
                    .clickable(interactionSource = shareInteraction, indication = null, onClick = onShareAll),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.Center
            ) {
                Icon(
                    imageVector = Icons.Rounded.Share,
                    contentDescription = null,
                    tint = colors.onAccentSolid,
                    modifier = Modifier.size(17.dp)
                )
                Spacer(Modifier.width(6.dp))
                Text(
                    text = "Share",
                    color = colors.onAccentSolid,
                    style = ShiftType.RowTitle.copy(fontWeight = FontWeight.SemiBold)
                )
            }

            if (results.size == 1) {
                Row(
                    modifier = Modifier
                        .weight(1f)
                        .height(44.dp)
                        .tactileScale(openInteraction, 0.96f)
                        .clip(CircleShape)
                        .background(colors.surfaceHigh)
                        .clickable(interactionSource = openInteraction, indication = null, onClick = onOpenFirst),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.Center
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Rounded.OpenInNew,
                        contentDescription = null,
                        tint = colors.textPrimary,
                        modifier = Modifier.size(17.dp)
                    )
                    Spacer(Modifier.width(6.dp))
                    Text(
                        text = "Open",
                        color = colors.textPrimary,
                        style = ShiftType.RowTitle.copy(fontWeight = FontWeight.SemiBold)
                    )
                }
            }
        }

        Box(
            modifier = Modifier
                .align(Alignment.CenterHorizontally)
                .clip(CircleShape)
                .clickable(onClick = onConvertMore)
                .padding(horizontal = 14.dp, vertical = 6.dp)
        ) {
            Text(
                text = "Convert another file",
                color = colors.textSecondary,
                style = ShiftType.Caption.copy(fontWeight = FontWeight.Medium)
            )
        }
    }
}

@Composable
fun FormatBadgePill(
    label: String,
    accent: Boolean,
    modifier: Modifier = Modifier
) {
    val colors = ShiftTheme.colors
    Box(
        modifier = modifier
            .width(44.dp)
            .height(28.dp)
            .clip(RoundedCornerShape(8.dp))
            .background(if (accent) colors.accentSoft else colors.neutralBadgeBg),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = label,
            color = if (accent) colors.accentOnSoft else colors.neutralBadgeFg,
            style = ShiftType.Micro.copy(fontWeight = FontWeight.SemiBold),
            maxLines = 1
        )
    }
}
