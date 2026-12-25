package com.floflorean.shift.ui.screens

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
import androidx.compose.material.icons.outlined.PushPin
import androidx.compose.material.icons.rounded.PushPin
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.floflorean.shift.data.ConversionPreset
import com.floflorean.shift.data.MediaKind
import com.floflorean.shift.domain.FormatCatalog
import com.floflorean.shift.ui.ShiftUiState
import com.floflorean.shift.ui.components.rememberAppHaptics
import com.floflorean.shift.ui.components.tactileScale
import com.floflorean.shift.ui.theme.ShiftTheme
import com.floflorean.shift.ui.theme.ShiftType

@Composable
fun PresetsScreen(
    uiState: ShiftUiState,
    onSelectFilter: (MediaKind?) -> Unit,
    onTogglePin: (String) -> Unit,
    onEditPreset: (ConversionPreset) -> Unit,
    bottomContentPadding: Dp
) {
    val colors = ShiftTheme.colors
    val haptics = rememberAppHaptics()

    val filtered = remember(uiState.presets, uiState.presetFilter) {
        val base = if (uiState.presetFilter == null) {
            uiState.presets
        } else {
            uiState.presets.filter { uiState.presetFilter in it.sourceKinds }
        }
        base.sortedWith(compareByDescending<ConversionPreset> { it.pinned }.thenBy { it.name })
    }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(
            start = 16.dp,
            end = 16.dp,
            top = 16.dp,
            bottom = bottomContentPadding
        ),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        item(key = "preset_filter_row") {
            val filters: List<Pair<String, MediaKind?>> = listOf(
                "All" to null,
                "Image" to MediaKind.IMAGE,
                "Video" to MediaKind.VIDEO,
                "Audio" to MediaKind.AUDIO,
                "PDF" to MediaKind.PDF
            )
            LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                items(filters, key = { it.first }) { (label, kind) ->
                    val selected = uiState.presetFilter == kind
                    val interaction = remember { MutableInteractionSource() }
                    Box(
                        modifier = Modifier
                            .height(34.dp)
                            .tactileScale(interaction, 0.95f)
                            .clip(CircleShape)
                            .background(if (selected) colors.accentSoft else colors.surfaceCard)
                            .clickable(interactionSource = interaction, indication = null) {
                                haptics.tick()
                                onSelectFilter(kind)
                            }
                            .padding(horizontal = 14.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = label,
                            color = if (selected) colors.accentOnSoft else colors.textSecondary,
                            style = ShiftType.Caption.copy(fontWeight = FontWeight.Medium)
                        )
                    }
                }
            }
        }

        item(key = "preset_hint") {
            Text(
                text = "Pinned presets appear first in the Quick Share Sheet.",
                color = colors.textSecondary,
                style = ShiftType.Caption,
                modifier = Modifier.padding(horizontal = 4.dp)
            )
        }

        if (filtered.isNotEmpty()) {
            item(key = "presets_grouped_card") {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(16.dp))
                        .background(colors.surfaceCard)
                ) {
                    filtered.forEachIndexed { idx, preset ->
                        if (idx > 0) {
                            HorizontalDivider(
                                modifier = Modifier.padding(start = 72.dp),
                                thickness = 0.5.dp,
                                color = colors.divider
                            )
                        }
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable {
                                    haptics.tick()
                                    onEditPreset(preset)
                                }
                                .padding(start = 16.dp, end = 8.dp, top = 12.dp, bottom = 12.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            FormatBadgePill(
                                label = preset.targetFormat.badge,
                                accent = preset.pinned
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
                            Box(
                                modifier = Modifier
                                    .size(40.dp)
                                    .clip(CircleShape)
                                    .clickable {
                                        haptics.toggle(!preset.pinned)
                                        onTogglePin(preset.id)
                                    },
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(
                                    imageVector = if (preset.pinned) Icons.Rounded.PushPin else Icons.Outlined.PushPin,
                                    contentDescription = if (preset.pinned) "Unpin preset" else "Pin preset",
                                    tint = if (preset.pinned) colors.accent else colors.textTertiary,
                                    modifier = Modifier.size(18.dp)
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}
