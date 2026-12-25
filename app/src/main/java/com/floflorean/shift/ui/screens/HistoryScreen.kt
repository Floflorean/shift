package com.floflorean.shift.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.floflorean.shift.data.ConversionHistoryItem
import com.floflorean.shift.domain.FormatCatalog
import com.floflorean.shift.ui.ShiftUiState
import com.floflorean.shift.ui.components.rememberAppHaptics
import com.floflorean.shift.ui.theme.ShiftTheme
import com.floflorean.shift.ui.theme.ShiftType

@Composable
fun HistoryScreen(
    uiState: ShiftUiState,
    onOpenItem: (ConversionHistoryItem) -> Unit,
    onShareItem: (ConversionHistoryItem) -> Unit,
    onDeleteItem: (String) -> Unit,
    bottomContentPadding: Dp
) {
    val colors = ShiftTheme.colors
    val haptics = rememberAppHaptics()

    if (uiState.history.isEmpty()) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(bottom = bottomContentPadding),
            contentAlignment = Alignment.Center
        ) {
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                modifier = Modifier.padding(horizontal = 32.dp)
            ) {
                Box(
                    modifier = Modifier
                        .size(52.dp)
                        .clip(CircleShape)
                        .background(colors.surfaceCard),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Rounded.History,
                        contentDescription = null,
                        tint = colors.textTertiary,
                        modifier = Modifier.size(24.dp)
                    )
                }
                Spacer(Modifier.height(14.dp))
                Text(
                    text = "No conversions yet",
                    color = colors.textPrimary,
                    style = ShiftType.SectionTitle
                )
                Spacer(Modifier.height(4.dp))
                Text(
                    text = "Converted files appear here for quick sharing.",
                    color = colors.textSecondary,
                    style = ShiftType.Body
                )
            }
        }
        return
    }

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
        // Optical Hero Header ("Steve Jobs Rule" — 16 · 6 · 11 · 16 cadence)
        item(key = "history_hero") {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 4.dp)
            ) {
                Text(
                    text = "Converted files",
                    color = colors.textSecondary,
                    style = ShiftType.Caption
                )
                Spacer(Modifier.height(2.dp))
                Text(
                    text = uiState.history.size.toString(),
                    color = colors.textPrimary,
                    style = ShiftType.DisplayHero
                )
                Spacer(Modifier.height(10.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    if (uiState.totalSavedBytes > 0L) {
                        Box(
                            modifier = Modifier
                                .clip(CircleShape)
                                .background(colors.accentSoft)
                                .padding(horizontal = 12.dp, vertical = 5.dp)
                        ) {
                            Text(
                                text = "Saved ${FormatCatalog.formatBytes(uiState.totalSavedBytes)}",
                                color = colors.accentOnSoft,
                                style = ShiftType.Caption.copy(fontWeight = FontWeight.Medium)
                            )
                        }
                    }
                    Box(
                        modifier = Modifier
                            .clip(CircleShape)
                            .background(colors.surfaceCard)
                            .padding(horizontal = 12.dp, vertical = 5.dp)
                    ) {
                        Text(
                            text = if (uiState.autoSaveToDownloads) "Downloads/Shift" else "App storage",
                            color = colors.textSecondary,
                            style = ShiftType.Caption
                        )
                    }
                }
            }
        }

        // Inset Grouped History List
        item(key = "history_list") {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(16.dp))
                    .background(colors.surfaceCard)
            ) {
                uiState.history.forEachIndexed { idx, item ->
                    if (idx > 0) {
                        HorizontalDivider(
                            modifier = Modifier.padding(start = 72.dp),
                            thickness = 0.5.dp,
                            color = colors.divider
                        )
                    }
                    val delta = FormatCatalog.formatSizeDelta(item.inputBytes, item.outputBytes)
                    val meta = buildString {
                        append(FormatCatalog.formatBytes(item.outputBytes))
                        if (delta != null) {
                            append(" · ")
                            append(delta)
                        }
                        append(" · ")
                        append(formatRelativeTime(item.timestampEpochMs))
                    }
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable {
                                haptics.tick()
                                onOpenItem(item)
                            }
                            .padding(start = 16.dp, end = 6.dp, top = 12.dp, bottom = 12.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        FormatBadgePill(
                            label = item.targetFormat.badge,
                            accent = false
                        )
                        Spacer(Modifier.width(12.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = item.outputName,
                                color = colors.textPrimary,
                                style = ShiftType.RowTitle,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Spacer(Modifier.height(2.dp))
                            Text(
                                text = meta,
                                color = colors.textSecondary,
                                style = ShiftType.Caption,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        Box(
                            modifier = Modifier
                                .size(38.dp)
                                .clip(CircleShape)
                                .clickable {
                                    haptics.tick()
                                    onShareItem(item)
                                },
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Share,
                                contentDescription = "Share file",
                                tint = colors.accent,
                                modifier = Modifier.size(18.dp)
                            )
                        }
                        Box(
                            modifier = Modifier
                                .size(38.dp)
                                .clip(CircleShape)
                                .clickable {
                                    haptics.tick()
                                    onDeleteItem(item.id)
                                },
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.DeleteOutline,
                                contentDescription = "Remove item",
                                tint = colors.textTertiary,
                                modifier = Modifier.size(18.dp)
                            )
                        }
                    }
                }
            }
        }
    }
}

private fun formatRelativeTime(timestampMs: Long): String {
    val diffSec = ((System.currentTimeMillis() - timestampMs) / 1000L).coerceAtLeast(0L)
    return when {
        diffSec < 60L -> "Just now"
        diffSec < 3600L -> "${diffSec / 60L}m ago"
        diffSec < 86_400L -> "${diffSec / 3600L}h ago"
        else -> "${diffSec / 86_400L}d ago"
    }
}
