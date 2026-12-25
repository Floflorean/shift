package com.floflorean.shift

import android.content.ClipData
import android.content.Intent
import android.graphics.Color
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.provider.MediaStore
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.IntentSenderRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.OpenInNew
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material.icons.rounded.ExpandLess
import androidx.compose.material.icons.rounded.ExpandMore
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.core.content.IntentCompat
import com.floflorean.shift.data.ConversionJobState
import com.floflorean.shift.data.ConversionOptions
import com.floflorean.shift.data.OutputFormat
import com.floflorean.shift.data.PickedFile
import com.floflorean.shift.data.QualityLevel
import com.floflorean.shift.data.ScalePreset
import com.floflorean.shift.data.ShiftRepository
import com.floflorean.shift.data.ShiftState
import com.floflorean.shift.domain.FormatCatalog
import com.floflorean.shift.engine.MediaConverterEngine
import com.floflorean.shift.engine.OutputStorage
import com.floflorean.shift.ui.components.rememberAppHaptics
import com.floflorean.shift.ui.components.tactileScale
import com.floflorean.shift.ui.screens.FormatBadgePill
import com.floflorean.shift.ui.screens.RunningProgressCard
import com.floflorean.shift.ui.screens.SegmentedChoiceRow
import com.floflorean.shift.ui.theme.ShiftTheme
import com.floflorean.shift.ui.theme.ShiftType
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * Translucent Quick Share Sheet overlay triggered from Android's system Share menu.
 * Lets you convert & share back in one tap without leaving your current app.
 */
class ShareConvertActivity : ComponentActivity() {

    private lateinit var repository: ShiftRepository
    private lateinit var engine: MediaConverterEngine

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.dark(Color.TRANSPARENT),
            navigationBarStyle = SystemBarStyle.dark(Color.TRANSPARENT)
        )
        requestHighestRefreshRate()

        repository = ShiftRepository(this)
        engine = MediaConverterEngine(this)
        val incomingUris = extractSharedUris(intent)

        if (incomingUris.isEmpty()) {
            finish()
            return
        }

        setContent {
            val scope = rememberCoroutineScope()
            val haptics = rememberAppHaptics()

            var appState by remember { mutableStateOf<ShiftState?>(null) }
            var files by remember { mutableStateOf<List<PickedFile>>(emptyList()) }
            var inspectDone by remember { mutableStateOf(false) }

            var selectedFormat by remember { mutableStateOf<OutputFormat?>(null) }
            var quality by remember { mutableStateOf(QualityLevel.BALANCED) }
            var scale by remember { mutableStateOf(ScalePreset.ORIGINAL) }
            var deleteOriginal by remember { mutableStateOf(false) }
            var optionsExpanded by remember { mutableStateOf(false) }
            var jobState by remember { mutableStateOf<ConversionJobState>(ConversionJobState.Idle) }
            var activeJob by remember { mutableStateOf<Job?>(null) }

            val trashLauncher = rememberLauncherForActivityResult(
                contract = ActivityResultContracts.StartIntentSenderForResult()
            ) { /* System trash confirmation finished */ }

            LaunchedEffect(Unit) {
                val loaded = repository.load()
                appState = loaded
                deleteOriginal = loaded.deleteOriginalAfterConvert
                val inspected = incomingUris.mapNotNull { engine.inspectUri(it) }
                files = inspected
                selectedFormat = FormatCatalog.defaultTargetFormatFor(inspected)
                inspectDone = true
            }

            fun runConversion(options: ConversionOptions) {
                val loaded = appState ?: return
                if (files.isEmpty()) return
                activeJob?.cancel()
                activeJob = scope.launch {
                    jobState = ConversionJobState.Running(
                        currentIndex = 0,
                        totalCount = files.size,
                        currentFileName = files.first().displayName,
                        fileProgress = 0f,
                        overallProgress = 0f
                    )
                    try {
                        val (results, errors) = engine.convertBatch(
                            files = files,
                            options = options,
                            autoSaveToDownloads = loaded.autoSaveToDownloads
                        ) { idx, total, name, fileProg ->
                            val overall = ((idx + fileProg) / total.coerceAtLeast(1).toFloat()).coerceIn(0f, 1f)
                            jobState = ConversionJobState.Running(idx, total, name, fileProg, overall)
                        }
                        if (results.isEmpty() && errors.isNotEmpty()) {
                            haptics.reject()
                            jobState = ConversionJobState.Failed(errors.first())
                        } else {
                            haptics.confirm()
                            val updatedState = loaded.copy(
                                history = (results + loaded.history).take(120),
                                deleteOriginalAfterConvert = deleteOriginal
                            )
                            appState = updatedState
                            repository.save(updatedState)
                            jobState = ConversionJobState.Completed(results, errors)

                            if (deleteOriginal && errors.isEmpty() && results.isNotEmpty()) {
                                val outcome = withContext(Dispatchers.IO) {
                                    OutputStorage.deleteOriginalUris(this@ShareConvertActivity, incomingUris)
                                }
                                if (outcome.needsTrashConfirmUris.isNotEmpty() && Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                                    runCatching {
                                        val pi = MediaStore.createTrashRequest(
                                            contentResolver,
                                            outcome.needsTrashConfirmUris,
                                            true
                                        )
                                        trashLauncher.launch(IntentSenderRequest.Builder(pi.intentSender).build())
                                    }
                                }
                            }
                        }
                    } catch (_: CancellationException) {
                        jobState = ConversionJobState.Idle
                    } catch (t: Throwable) {
                        haptics.reject()
                        jobState = ConversionJobState.Failed(t.message ?: "Conversion failed")
                    }
                }
            }

            fun openInFullApp() {
                val fullIntent = Intent(this@ShareConvertActivity, MainActivity::class.java).apply {
                    putParcelableArrayListExtra(MainActivity.EXTRA_HANDOFF_URIS, ArrayList(incomingUris))
                    addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                    val clip = ClipData.newRawUri("Shift media", incomingUris.first())
                    for (i in 1 until incomingUris.size) {
                        clip.addItem(ClipData.Item(incomingUris[i]))
                    }
                    clipData = clip
                }
                startActivity(fullIntent)
                finish()
            }

            val isDark = appState?.isDarkAmoled ?: true
            ShiftTheme(darkAmoled = isDark) {
                val colors = ShiftTheme.colors
                val presets = appState?.presets.orEmpty()
                val compatible = remember(files) { FormatCatalog.compatibleFormatsForFiles(files) }
                val pinnedPresets = remember(presets, files) {
                    FormatCatalog.matchingPresets(presets, files).filter { it.pinned }.take(8)
                }

                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .clickable(
                            interactionSource = remember { MutableInteractionSource() },
                            indication = null
                        ) {
                            if (jobState !is ConversionJobState.Running) {
                                finish()
                            }
                        },
                    contentAlignment = Alignment.BottomCenter
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp))
                            .background(if (colors.isDark) colors.surfaceCard else colors.surface)
                            .clickable(
                                interactionSource = remember { MutableInteractionSource() },
                                indication = null
                            ) { /* consume sheet clicks */ }
                            .navigationBarsPadding()
                            .padding(horizontal = 20.dp, vertical = 12.dp),
                        verticalArrangement = Arrangement.spacedBy(14.dp)
                    ) {
                        // Drag handle
                        Box(
                            modifier = Modifier
                                .align(Alignment.CenterHorizontally)
                                .width(36.dp)
                                .height(4.dp)
                                .clip(CircleShape)
                                .background(colors.dividerStrong)
                        )

                        if (!inspectDone) {
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(120.dp),
                                contentAlignment = Alignment.Center
                            ) {
                                CircularProgressIndicator(
                                    color = colors.accent,
                                    modifier = Modifier.size(28.dp),
                                    strokeWidth = 2.5.dp
                                )
                            }
                        } else if (files.isEmpty()) {
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(vertical = 12.dp),
                                verticalArrangement = Arrangement.spacedBy(12.dp)
                            ) {
                                Text(
                                    text = "Unsupported file",
                                    color = colors.textPrimary,
                                    style = ShiftType.TitleNav
                                )
                                Text(
                                    text = "Shift converts images, videos, audio files, and PDFs.",
                                    color = colors.textSecondary,
                                    style = ShiftType.Body
                                )
                                Box(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(46.dp)
                                        .clip(CircleShape)
                                        .background(colors.surfaceHigh)
                                        .clickable { finish() },
                                    contentAlignment = Alignment.Center
                                ) {
                                    Text("Close", color = colors.textPrimary, style = ShiftType.RowTitle)
                                }
                            }
                        } else {
                            // Header with file summary + open full app + close
                            val totalBytes = files.sumOf { it.sizeBytes }
                            val primaryBadge = files.first().extension.uppercase().take(4)
                                .ifBlank { files.first().kind.label.uppercase() }
                            val titleText = if (files.size == 1) {
                                files.first().displayName
                            } else {
                                "${files.size} ${files.first().kind.label.lowercase()} files"
                            }

                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                FormatBadgePill(label = primaryBadge, accent = true)
                                Spacer(Modifier.width(12.dp))
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = titleText,
                                        color = colors.textPrimary,
                                        style = ShiftType.RowTitle.copy(fontWeight = FontWeight.SemiBold),
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    val sub = buildString {
                                        append("Shift")
                                        if (totalBytes > 0L) {
                                            append(" · ")
                                            append(FormatCatalog.formatBytes(totalBytes))
                                        }
                                    }
                                    Text(
                                        text = sub,
                                        color = colors.textSecondary,
                                        style = ShiftType.Caption
                                    )
                                }
                                if (jobState !is ConversionJobState.Running) {
                                    Box(
                                        modifier = Modifier
                                            .size(36.dp)
                                            .clip(CircleShape)
                                            .clickable {
                                                haptics.tick()
                                                openInFullApp()
                                            },
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Icon(
                                            imageVector = Icons.AutoMirrored.Rounded.OpenInNew,
                                            contentDescription = "Open in Shift",
                                            tint = colors.textSecondary,
                                            modifier = Modifier.size(18.dp)
                                        )
                                    }
                                    Box(
                                        modifier = Modifier
                                            .size(36.dp)
                                            .clip(CircleShape)
                                            .clickable { finish() },
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Icon(
                                            imageVector = Icons.Rounded.Close,
                                            contentDescription = "Close",
                                            tint = colors.textTertiary,
                                            modifier = Modifier.size(19.dp)
                                        )
                                    }
                                }
                            }

                            HorizontalDivider(thickness = 0.5.dp, color = colors.divider)

                            when (val state = jobState) {
                                is ConversionJobState.Idle -> {
                                    if (compatible.isEmpty()) {
                                        Text(
                                            text = "Selected files have different types with no shared output format.",
                                            color = colors.amber,
                                            style = ShiftType.Body
                                        )
                                    } else {
                                        // 1-Tap Pinned Presets
                                        if (pinnedPresets.isNotEmpty()) {
                                            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                                Text(
                                                    text = "One-tap presets",
                                                    color = colors.textSecondary,
                                                    style = ShiftType.Caption
                                                )
                                                LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                                    items(pinnedPresets, key = { it.id }) { preset ->
                                                        val interaction = remember { MutableInteractionSource() }
                                                        Box(
                                                            modifier = Modifier
                                                                .height(38.dp)
                                                                .tactileScale(interaction, 0.94f)
                                                                .clip(CircleShape)
                                                                .background(colors.accentSoft)
                                                                .clickable(interactionSource = interaction, indication = null) {
                                                                    haptics.confirm()
                                                                    runConversion(
                                                                        ConversionOptions(
                                                                            targetFormat = preset.targetFormat,
                                                                            quality = preset.quality,
                                                                            scale = preset.scale,
                                                                            gifFps = preset.gifFps,
                                                                            stripAudio = preset.stripAudio,
                                                                            combineToSinglePdf = preset.combineToSinglePdf,
                                                                            presetName = preset.name
                                                                        )
                                                                    )
                                                                }
                                                                .padding(horizontal = 15.dp),
                                                            contentAlignment = Alignment.Center
                                                        ) {
                                                            Text(
                                                                text = preset.name,
                                                                color = colors.accentOnSoft,
                                                                style = ShiftType.Caption.copy(fontWeight = FontWeight.SemiBold)
                                                            )
                                                        }
                                                    }
                                                }
                                            }
                                        }

                                        // Format Selector Pills
                                        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                            Text(
                                                text = "Format",
                                                color = colors.textSecondary,
                                                style = ShiftType.Caption
                                            )
                                            LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                                items(compatible, key = { it.name }) { fmt ->
                                                    val active = selectedFormat == fmt
                                                    val interaction = remember { MutableInteractionSource() }
                                                    Box(
                                                        modifier = Modifier
                                                            .height(38.dp)
                                                            .tactileScale(interaction, 0.94f)
                                                            .clip(CircleShape)
                                                            .background(if (active) colors.accentSolid else colors.surfaceHigh)
                                                            .clickable(interactionSource = interaction, indication = null) {
                                                                haptics.tick()
                                                                selectedFormat = fmt
                                                            }
                                                            .padding(horizontal = 16.dp),
                                                        contentAlignment = Alignment.Center
                                                    ) {
                                                        Text(
                                                            text = fmt.badge,
                                                            color = if (active) colors.onAccentSolid else colors.textPrimary,
                                                            style = ShiftType.RowTitle.copy(fontWeight = FontWeight.SemiBold)
                                                        )
                                                    }
                                                }
                                            }
                                        }

                                        // Collapsible Quality, Scale & Auto-Delete
                                        val target = selectedFormat
                                        if (target != null) {
                                            Column(
                                                modifier = Modifier
                                                    .fillMaxWidth()
                                                    .clip(RoundedCornerShape(14.dp))
                                                    .background(colors.surfaceHigh)
                                            ) {
                                                Row(
                                                    modifier = Modifier
                                                        .fillMaxWidth()
                                                        .clickable {
                                                            haptics.tick()
                                                            optionsExpanded = !optionsExpanded
                                                        }
                                                        .padding(horizontal = 14.dp, vertical = 11.dp),
                                                    verticalAlignment = Alignment.CenterVertically,
                                                    horizontalArrangement = Arrangement.SpaceBetween
                                                ) {
                                                    val summary = buildList {
                                                        if (FormatCatalog.supportsQuality(target)) add(quality.label)
                                                        if (FormatCatalog.supportsScale(target)) add(scale.label)
                                                        if (deleteOriginal) add("Delete original")
                                                    }.joinToString(" · ")
                                                    Text(
                                                        text = if (summary.isNotEmpty()) "Options · $summary" else "Options",
                                                        color = colors.textSecondary,
                                                        style = ShiftType.Caption.copy(fontWeight = FontWeight.Medium)
                                                    )
                                                    Icon(
                                                        imageVector = if (optionsExpanded) Icons.Rounded.ExpandLess else Icons.Rounded.ExpandMore,
                                                        contentDescription = null,
                                                        tint = colors.textTertiary,
                                                        modifier = Modifier.size(18.dp)
                                                    )
                                                }
                                                AnimatedVisibility(
                                                    visible = optionsExpanded,
                                                    enter = expandVertically(tween(160)) + fadeIn(tween(120)),
                                                    exit = shrinkVertically(tween(140)) + fadeOut(tween(100))
                                                ) {
                                                    Column(
                                                        modifier = Modifier
                                                            .fillMaxWidth()
                                                            .padding(start = 14.dp, end = 14.dp, bottom = 14.dp),
                                                        verticalArrangement = Arrangement.spacedBy(12.dp)
                                                    ) {
                                                        if (FormatCatalog.supportsQuality(target)) {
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
                                                        if (FormatCatalog.supportsScale(target)) {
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
                                                        Row(
                                                            modifier = Modifier.fillMaxWidth(),
                                                            verticalAlignment = Alignment.CenterVertically,
                                                            horizontalArrangement = Arrangement.SpaceBetween
                                                        ) {
                                                            Text(
                                                                text = "Delete original after converting",
                                                                color = colors.textPrimary,
                                                                style = ShiftType.RowTitle
                                                            )
                                                            Switch(
                                                                checked = deleteOriginal,
                                                                onCheckedChange = { checked ->
                                                                    haptics.toggle(checked)
                                                                    deleteOriginal = checked
                                                                    appState?.let { st ->
                                                                        val next = st.copy(deleteOriginalAfterConvert = checked)
                                                                        appState = next
                                                                        scope.launch { repository.save(next) }
                                                                    }
                                                                },
                                                                colors = SwitchDefaults.colors(
                                                                    checkedThumbColor = androidx.compose.ui.graphics.Color.White,
                                                                    checkedTrackColor = colors.accentSolid,
                                                                    uncheckedThumbColor = colors.textSecondary,
                                                                    uncheckedTrackColor = colors.surfaceCard,
                                                                    uncheckedBorderColor = androidx.compose.ui.graphics.Color.Transparent
                                                                )
                                                            )
                                                        }
                                                    }
                                                }
                                            }
                                        }

                                        if (target != null) {
                                            val ctaInteraction = remember { MutableInteractionSource() }
                                            Box(
                                                modifier = Modifier
                                                    .fillMaxWidth()
                                                    .height(50.dp)
                                                    .tactileScale(ctaInteraction, 0.97f)
                                                    .clip(CircleShape)
                                                    .background(colors.accentSolid)
                                                    .clickable(interactionSource = ctaInteraction, indication = null) {
                                                        haptics.confirm()
                                                        runConversion(
                                                            ConversionOptions(
                                                                targetFormat = target,
                                                                quality = quality,
                                                                scale = scale
                                                            )
                                                        )
                                                    },
                                                contentAlignment = Alignment.Center
                                            ) {
                                                Text(
                                                    text = "Convert to ${target.badge}",
                                                    color = colors.onAccentSolid,
                                                    style = ShiftType.SectionTitle
                                                )
                                            }
                                        }
                                    }
                                }

                                is ConversionJobState.Running -> {
                                    RunningProgressCard(
                                        job = state,
                                        onCancel = {
                                            haptics.tick()
                                            activeJob?.cancel()
                                        }
                                    )
                                }

                                is ConversionJobState.Completed -> {
                                    val totalIn = state.results.sumOf { it.inputBytes }
                                    val totalOut = state.results.sumOf { it.outputBytes }
                                    val delta = FormatCatalog.formatSizeDelta(totalIn, totalOut)
                                    val savedDownloads = state.results.any { it.savedToDownloads }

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
                                                text = if (state.results.size == 1) {
                                                    state.results.first().outputName
                                                } else {
                                                    "Converted ${state.results.size} files"
                                                },
                                                color = colors.textPrimary,
                                                style = ShiftType.SectionTitle,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                            val line = buildString {
                                                if (totalIn > 0L) {
                                                    append(FormatCatalog.formatBytes(totalIn))
                                                    append(" → ")
                                                }
                                                append(FormatCatalog.formatBytes(totalOut))
                                                if (delta != null) {
                                                    append(" · ")
                                                    append(delta)
                                                }
                                                if (savedDownloads) append(" · Downloads/Shift")
                                            }
                                            Text(
                                                text = line,
                                                color = colors.textSecondary,
                                                style = ShiftType.Caption
                                            )
                                        }
                                    }

                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                                    ) {
                                        val shareInteraction = remember { MutableInteractionSource() }
                                        Row(
                                            modifier = Modifier
                                                .weight(1f)
                                                .height(48.dp)
                                                .tactileScale(shareInteraction, 0.96f)
                                                .clip(CircleShape)
                                                .background(colors.accentSolid)
                                                .clickable(interactionSource = shareInteraction, indication = null) {
                                                    haptics.tick()
                                                    OutputStorage.shareOutputs(this@ShareConvertActivity, state.results)
                                                },
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.Center
                                        ) {
                                            Icon(
                                                imageVector = Icons.Rounded.Share,
                                                contentDescription = null,
                                                tint = colors.onAccentSolid,
                                                modifier = Modifier.size(18.dp)
                                            )
                                            Spacer(Modifier.width(7.dp))
                                            Text(
                                                text = "Share",
                                                color = colors.onAccentSolid,
                                                style = ShiftType.SectionTitle
                                            )
                                        }

                                        Box(
                                            modifier = Modifier
                                                .height(48.dp)
                                                .clip(CircleShape)
                                                .background(colors.surfaceHigh)
                                                .clickable { finish() }
                                                .padding(horizontal = 24.dp),
                                            contentAlignment = Alignment.Center
                                        ) {
                                            Text(
                                                text = "Done",
                                                color = colors.textPrimary,
                                                style = ShiftType.SectionTitle
                                            )
                                        }
                                    }
                                }

                                is ConversionJobState.Failed -> {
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
                                            text = state.message,
                                            color = colors.textPrimary,
                                            style = ShiftType.Body
                                        )
                                    }
                                    Box(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .height(46.dp)
                                            .clip(CircleShape)
                                            .background(colors.surfaceHigh)
                                            .clickable { jobState = ConversionJobState.Idle },
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Text("Back", color = colors.textPrimary, style = ShiftType.RowTitle)
                                    }
                                }
                            }
                        }

                        Spacer(Modifier.height(2.dp))
                    }
                }
            }
        }
    }

    private fun extractSharedUris(intent: Intent?): List<Uri> {
        if (intent == null) return emptyList()
        return when (intent.action) {
            Intent.ACTION_SEND -> {
                val single = IntentCompat.getParcelableExtra(intent, Intent.EXTRA_STREAM, Uri::class.java)
                listOfNotNull(single)
            }
            Intent.ACTION_SEND_MULTIPLE -> {
                IntentCompat.getParcelableArrayListExtra(intent, Intent.EXTRA_STREAM, Uri::class.java)
                    .orEmpty()
            }
            else -> emptyList()
        }
    }

    private fun requestHighestRefreshRate() {
        runCatching {
            val activeDisplay = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                display
            } else {
                @Suppress("DEPRECATION")
                windowManager.defaultDisplay
            }
            val currentMode = activeDisplay?.mode ?: return
            val bestMode = activeDisplay.supportedModes
                .filter {
                    it.physicalWidth == currentMode.physicalWidth &&
                        it.physicalHeight == currentMode.physicalHeight
                }
                .maxByOrNull { it.refreshRate }
            if (bestMode != null && bestMode.refreshRate > 60f) {
                val attrs = window.attributes
                attrs.preferredDisplayModeId = bestMode.modeId
                window.attributes = attrs
            }
        }
    }
}
