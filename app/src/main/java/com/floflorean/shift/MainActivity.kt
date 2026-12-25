package com.floflorean.shift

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
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.viewModels
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Tune
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material.icons.rounded.SwapHoriz
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.VerticalDivider
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color as ComposeColor
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.core.content.IntentCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.floflorean.shift.engine.OutputStorage
import com.floflorean.shift.ui.ShiftTab
import com.floflorean.shift.ui.ShiftViewModel
import com.floflorean.shift.ui.components.PresetEditorSheet
import com.floflorean.shift.ui.components.RadialThemeRevealHost
import com.floflorean.shift.ui.components.ThemeArtPill
import com.floflorean.shift.ui.components.rememberAppHaptics
import com.floflorean.shift.ui.components.tactileScale
import com.floflorean.shift.ui.screens.ConvertScreen
import com.floflorean.shift.ui.screens.HistoryScreen
import com.floflorean.shift.ui.screens.PresetsScreen
import com.floflorean.shift.ui.theme.ShiftTheme
import com.floflorean.shift.ui.theme.ShiftType
import kotlinx.coroutines.flow.collectLatest
import kotlin.math.roundToInt

class MainActivity : ComponentActivity() {

    private val viewModel: ShiftViewModel by viewModels()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.dark(Color.TRANSPARENT),
            navigationBarStyle = SystemBarStyle.dark(Color.TRANSPARENT)
        )
        requestHighestRefreshRate()
        ingestHandoffIntent(intent)

        setContent {
            val uiState by viewModel.uiState.collectAsStateWithLifecycle()
            val snackbarHostState = remember { SnackbarHostState() }
            val saveableStateHolder = rememberSaveableStateHolder()
            val haptics = rememberAppHaptics()
            val context = LocalContext.current

            var menuExpanded by remember { mutableStateOf(false) }
            var showPresetEditor by rememberSaveable { mutableStateOf(false) }
            var editingPresetId by rememberSaveable { mutableStateOf<String?>(null) }
            val editingPreset = editingPresetId?.let { id ->
                uiState.presets.firstOrNull { it.id == id }
            }

            LaunchedEffect(uiState.isDarkAmoled) {
                enableEdgeToEdge(
                    statusBarStyle = if (uiState.isDarkAmoled) {
                        SystemBarStyle.dark(Color.TRANSPARENT)
                    } else {
                        SystemBarStyle.light(Color.TRANSPARENT, Color.TRANSPARENT)
                    },
                    navigationBarStyle = if (uiState.isDarkAmoled) {
                        SystemBarStyle.dark(Color.TRANSPARENT)
                    } else {
                        SystemBarStyle.light(Color.TRANSPARENT, Color.TRANSPARENT)
                    }
                )
            }

            LaunchedEffect(Unit) {
                viewModel.notices.collectLatest { notice ->
                    val res = snackbarHostState.showSnackbar(
                        message = notice.message,
                        actionLabel = if (notice.allowUndo) "Undo" else null,
                        duration = if (notice.allowUndo) SnackbarDuration.Long else SnackbarDuration.Short
                    )
                    if (res == SnackbarResult.ActionPerformed && notice.allowUndo) {
                        viewModel.undo()
                    }
                }
            }

            // Always use */* with SAF so One UI / DocumentsUI never grays out valid media files
            val anyFilesLauncher = rememberLauncherForActivityResult(
                contract = ActivityResultContracts.OpenMultipleDocuments()
            ) { uris ->
                if (uris.isNotEmpty()) {
                    viewModel.addUris(uris)
                }
            }

            val visualMediaLauncher = rememberLauncherForActivityResult(
                contract = ActivityResultContracts.PickMultipleVisualMedia(maxItems = 30)
            ) { uris ->
                if (uris.isNotEmpty()) {
                    viewModel.addUris(uris)
                }
            }

            val trashRequestLauncher = rememberLauncherForActivityResult(
                contract = ActivityResultContracts.StartIntentSenderForResult()
            ) { /* System trash confirmation finished */ }

            LaunchedEffect(Unit) {
                viewModel.pendingTrashUris.collectLatest { uris ->
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R && uris.isNotEmpty()) {
                        runCatching {
                            val pi = MediaStore.createTrashRequest(context.contentResolver, uris, true)
                            trashRequestLauncher.launch(IntentSenderRequest.Builder(pi.intentSender).build())
                        }
                    }
                }
            }

            RadialThemeRevealHost(
                isDark = uiState.isDarkAmoled,
                onFlipTheme = { dark -> viewModel.toggleTheme(dark) }
            ) { triggerReveal ->
                ShiftTheme(darkAmoled = uiState.isDarkAmoled) {
                    val colors = ShiftTheme.colors

                    if (showPresetEditor) {
                        PresetEditorSheet(
                            preset = editingPreset,
                            onDismiss = { showPresetEditor = false },
                            onSave = { preset, isNew -> viewModel.savePreset(preset, isNew) },
                            onDelete = { id -> viewModel.deletePreset(id) }
                        )
                    }

                    Scaffold(
                        containerColor = colors.bg,
                        snackbarHost = {
                            SnackbarHost(
                                hostState = snackbarHostState,
                                modifier = Modifier.padding(bottom = 72.dp)
                            )
                        },
                        topBar = {
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .background(colors.bg)
                                    .statusBarsPadding()
                            ) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(52.dp)
                                        .padding(horizontal = 16.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    // Left 68x48dp slot wrapping 60x28dp ThemeArtPill
                                    ThemeArtPill(
                                        isDark = uiState.isDarkAmoled,
                                        onToggle = { center -> triggerReveal(center) }
                                    )

                                    // Optically dead-center title
                                    Text(
                                        text = "Shift",
                                        color = colors.textPrimary,
                                        style = ShiftType.TitleNav
                                    )

                                    // Right matched 68x48dp slot wrapping borderless 60x28dp (+ | ⋮) capsule
                                    Box(
                                        modifier = Modifier
                                            .width(68.dp)
                                            .height(48.dp),
                                        contentAlignment = Alignment.CenterEnd
                                    ) {
                                        Row(
                                            modifier = Modifier
                                                .width(60.dp)
                                                .height(28.dp)
                                                .clip(RoundedCornerShape(999.dp))
                                                .background(if (colors.isDark) colors.surfaceCard else colors.surfaceHigh),
                                            verticalAlignment = Alignment.CenterVertically
                                        ) {
                                            Box(
                                                modifier = Modifier
                                                    .weight(1f)
                                                    .fillMaxHeight(),
                                                contentAlignment = Alignment.Center
                                            ) {
                                                Icon(
                                                    imageVector = Icons.Rounded.Add,
                                                    contentDescription = null,
                                                    tint = if (uiState.isLoading) colors.textTertiary else colors.accent,
                                                    modifier = Modifier.size(17.dp)
                                                )
                                            }
                                            VerticalDivider(
                                                modifier = Modifier.height(14.dp),
                                                thickness = 0.5.dp,
                                                color = colors.dividerStrong
                                            )
                                            Box(
                                                modifier = Modifier
                                                    .weight(1f)
                                                    .fillMaxHeight(),
                                                contentAlignment = Alignment.Center
                                            ) {
                                                Icon(
                                                    imageVector = Icons.Rounded.MoreVert,
                                                    contentDescription = null,
                                                    tint = if (uiState.isLoading) colors.textTertiary else colors.textSecondary,
                                                    modifier = Modifier.size(16.dp)
                                                )
                                            }
                                        }

                                        Row(
                                            modifier = Modifier
                                                .width(60.dp)
                                                .fillMaxHeight()
                                        ) {
                                            Box(
                                                modifier = Modifier
                                                    .weight(1f)
                                                    .fillMaxHeight()
                                                    .semantics {
                                                        contentDescription = if (uiState.activeTab == ShiftTab.PRESETS) {
                                                            "Create preset"
                                                        } else {
                                                            "Add files"
                                                        }
                                                        role = Role.Button
                                                    }
                                                    .clickable(
                                                        enabled = !uiState.isLoading,
                                                        interactionSource = remember { MutableInteractionSource() },
                                                        indication = null
                                                    ) {
                                                        haptics.tick()
                                                        if (uiState.activeTab == ShiftTab.PRESETS) {
                                                            editingPresetId = null
                                                            showPresetEditor = true
                                                        } else {
                                                            anyFilesLauncher.launch(arrayOf("*/*"))
                                                        }
                                                    }
                                            )
                                            Box(
                                                modifier = Modifier
                                                    .weight(1f)
                                                    .fillMaxHeight()
                                                    .semantics {
                                                        contentDescription = "Options"
                                                        role = Role.Button
                                                    }
                                                    .clickable(
                                                        enabled = !uiState.isLoading,
                                                        interactionSource = remember { MutableInteractionSource() },
                                                        indication = null
                                                    ) {
                                                        haptics.tick()
                                                        menuExpanded = true
                                                    }
                                            )
                                        }

                                        DropdownMenu(
                                            expanded = menuExpanded,
                                            onDismissRequest = { menuExpanded = false },
                                            containerColor = if (colors.isDark) colors.surfaceHigh else colors.surface
                                        ) {
                                            DropdownMenuItem(
                                                text = {
                                                    Text(
                                                        text = "Auto-save to Downloads",
                                                        color = colors.textPrimary
                                                    )
                                                },
                                                trailingIcon = {
                                                    if (uiState.autoSaveToDownloads) {
                                                        Icon(
                                                            imageVector = Icons.Rounded.Check,
                                                            contentDescription = null,
                                                            tint = colors.accent,
                                                            modifier = Modifier.size(18.dp)
                                                        )
                                                    }
                                                },
                                                onClick = {
                                                    menuExpanded = false
                                                    viewModel.toggleAutoSave(!uiState.autoSaveToDownloads)
                                                }
                                            )
                                            DropdownMenuItem(
                                                text = {
                                                    Text(
                                                        text = "Delete original after converting",
                                                        color = colors.textPrimary
                                                    )
                                                },
                                                trailingIcon = {
                                                    if (uiState.deleteOriginalAfterConvert) {
                                                        Icon(
                                                            imageVector = Icons.Rounded.Check,
                                                            contentDescription = null,
                                                            tint = colors.accent,
                                                            modifier = Modifier.size(18.dp)
                                                        )
                                                    }
                                                },
                                                onClick = {
                                                    menuExpanded = false
                                                    viewModel.toggleDeleteOriginal(!uiState.deleteOriginalAfterConvert)
                                                }
                                            )
                                            DropdownMenuItem(
                                                text = { Text("New custom preset", color = colors.textPrimary) },
                                                onClick = {
                                                    menuExpanded = false
                                                    editingPresetId = null
                                                    showPresetEditor = true
                                                }
                                            )
                                            DropdownMenuItem(
                                                text = { Text("Restore default presets", color = colors.textPrimary) },
                                                onClick = {
                                                    menuExpanded = false
                                                    viewModel.resetDefaultPresets()
                                                }
                                            )
                                            if (uiState.history.isNotEmpty()) {
                                                HorizontalDivider(thickness = 0.5.dp, color = colors.divider)
                                                DropdownMenuItem(
                                                    text = { Text("Clear history", color = colors.coral) },
                                                    onClick = {
                                                        menuExpanded = false
                                                        viewModel.clearHistory()
                                                    }
                                                )
                                            }
                                        }
                                    }
                                }
                                HorizontalDivider(thickness = 0.5.dp, color = colors.divider)
                            }
                        }
                    ) { innerPadding ->
                        val navBottom = innerPadding.calculateBottomPadding()
                        val pillBottomPadding = if (navBottom > 24.dp) navBottom + 10.dp else maxOf(navBottom, 16.dp)
                        val bottomClearance = pillBottomPadding + 68.dp

                        Box(
                            modifier = Modifier
                                .fillMaxSize()
                                .padding(top = innerPadding.calculateTopPadding())
                        ) {
                            if (uiState.isLoading) {
                                Box(
                                    modifier = Modifier.fillMaxSize(),
                                    contentAlignment = Alignment.Center
                                ) {
                                    CircularProgressIndicator(color = colors.accent)
                                }
                            } else {
                                AnimatedContent(
                                    targetState = uiState.activeTab,
                                    transitionSpec = {
                                        (fadeIn(tween(160)) + scaleIn(initialScale = 0.985f, animationSpec = tween(160))) togetherWith
                                            fadeOut(tween(110))
                                    },
                                    label = "tabTransition",
                                    modifier = Modifier.fillMaxSize()
                                ) { tab ->
                                    saveableStateHolder.SaveableStateProvider(tab.name) {
                                        when (tab) {
                                            ShiftTab.CONVERT -> ConvertScreen(
                                                uiState = uiState,
                                                onPickAnyFiles = { anyFilesLauncher.launch(arrayOf("*/*")) },
                                                onPickVisualMedia = {
                                                    visualMediaLauncher.launch(
                                                        PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageAndVideo)
                                                    )
                                                },
                                                onPickWithPreset = { preset ->
                                                    viewModel.armPresetForPicker(preset)
                                                    anyFilesLauncher.launch(arrayOf("*/*"))
                                                },
                                                onRemoveFile = viewModel::removeQueuedFile,
                                                onClearQueue = viewModel::clearQueue,
                                                onSelectFormat = viewModel::selectFormat,
                                                onApplyPreset = viewModel::applyPreset,
                                                onSetQuality = viewModel::setQuality,
                                                onSetScale = viewModel::setScale,
                                                onSetGifFps = viewModel::setGifFps,
                                                onSetStripAudio = viewModel::setStripAudio,
                                                onSetCombinePdf = viewModel::setCombineToSinglePdf,
                                                onToggleDeleteOriginal = viewModel::toggleDeleteOriginal,
                                                onStartConvert = viewModel::startConversion,
                                                onCancelConvert = viewModel::cancelConversion,
                                                onShareResults = { items ->
                                                    OutputStorage.shareOutputs(context, items)
                                                },
                                                onOpenResult = { item ->
                                                    OutputStorage.openOutput(context, item)
                                                },
                                                bottomContentPadding = bottomClearance
                                            )

                                            ShiftTab.PRESETS -> PresetsScreen(
                                                uiState = uiState,
                                                onSelectFilter = viewModel::setPresetFilter,
                                                onTogglePin = viewModel::togglePinPreset,
                                                onEditPreset = { preset ->
                                                    editingPresetId = preset.id
                                                    showPresetEditor = true
                                                },
                                                bottomContentPadding = bottomClearance
                                            )

                                            ShiftTab.HISTORY -> HistoryScreen(
                                                uiState = uiState,
                                                onOpenItem = { item ->
                                                    OutputStorage.openOutput(context, item)
                                                },
                                                onShareItem = { item ->
                                                    OutputStorage.shareOutputs(context, listOf(item))
                                                },
                                                onDeleteItem = viewModel::deleteHistoryItem,
                                                bottomContentPadding = bottomClearance
                                            )
                                        }
                                    }
                                }

                                // Concentric Icon-Only Floating Pill Nav (Florean Mobile v2 — Instagram style)
                                val density = LocalDensity.current
                                var pillInnerWidthPx by remember { mutableIntStateOf(0) }
                                val selectedTabIdx = ShiftTab.entries.indexOf(uiState.activeTab).coerceAtLeast(0)
                                val animatedTabIdx by animateFloatAsState(
                                    targetValue = selectedTabIdx.toFloat(),
                                    animationSpec = spring(
                                        dampingRatio = 0.78f,
                                        stiffness = Spring.StiffnessMediumLow
                                    ),
                                    label = "floatingNavIndicator"
                                )

                                Box(
                                    modifier = Modifier
                                        .align(Alignment.BottomCenter)
                                        .fillMaxWidth()
                                        .background(
                                            Brush.verticalGradient(
                                                colors = listOf(
                                                    ComposeColor.Transparent,
                                                    colors.bg.copy(alpha = 0.82f),
                                                    colors.bg
                                                )
                                            )
                                        )
                                        .padding(start = 16.dp, end = 16.dp, top = 8.dp, bottom = pillBottomPadding),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Surface(
                                        shape = CircleShape,
                                        color = colors.floatingPillBg,
                                        shadowElevation = if (colors.isDark) 10.dp else 12.dp,
                                        tonalElevation = 0.dp,
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .height(48.dp)
                                    ) {
                                        Box(
                                            modifier = Modifier
                                                .fillMaxSize()
                                                .padding(4.dp)
                                                .onSizeChanged { pillInnerWidthPx = it.width }
                                        ) {
                                            if (pillInnerWidthPx > 0) {
                                                val itemWidthPx = pillInnerWidthPx / ShiftTab.entries.size.toFloat()
                                                Box(
                                                    modifier = Modifier
                                                        .width(with(density) { itemWidthPx.toDp() })
                                                        .fillMaxHeight()
                                                        .offset {
                                                            IntOffset(
                                                                (animatedTabIdx * itemWidthPx).roundToInt(),
                                                                0
                                                            )
                                                        }
                                                        .clip(CircleShape)
                                                        .background(colors.navIndicator)
                                                )
                                            }

                                            Row(
                                                modifier = Modifier.fillMaxSize(),
                                                verticalAlignment = Alignment.CenterVertically
                                            ) {
                                                FloatingNavItem(
                                                    label = ShiftTab.CONVERT.label,
                                                    icon = Icons.Rounded.SwapHoriz,
                                                    isSelected = uiState.activeTab == ShiftTab.CONVERT,
                                                    onClick = {
                                                        if (uiState.activeTab != ShiftTab.CONVERT) haptics.tick()
                                                        viewModel.setTab(ShiftTab.CONVERT)
                                                    },
                                                    modifier = Modifier.weight(1f)
                                                )
                                                FloatingNavItem(
                                                    label = ShiftTab.PRESETS.label,
                                                    icon = if (uiState.activeTab == ShiftTab.PRESETS) Icons.Rounded.Tune else Icons.Outlined.Tune,
                                                    isSelected = uiState.activeTab == ShiftTab.PRESETS,
                                                    onClick = {
                                                        if (uiState.activeTab != ShiftTab.PRESETS) haptics.tick()
                                                        viewModel.setTab(ShiftTab.PRESETS)
                                                    },
                                                    modifier = Modifier.weight(1f)
                                                )
                                                FloatingNavItem(
                                                    label = ShiftTab.HISTORY.label,
                                                    icon = Icons.Rounded.History,
                                                    isSelected = uiState.activeTab == ShiftTab.HISTORY,
                                                    onClick = {
                                                        if (uiState.activeTab != ShiftTab.HISTORY) haptics.tick()
                                                        viewModel.setTab(ShiftTab.HISTORY)
                                                    },
                                                    modifier = Modifier.weight(1f)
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
        }
    }

    override fun onResume() {
        super.onResume()
        viewModel.refreshFromDisk()
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        ingestHandoffIntent(intent)
    }

    private fun ingestHandoffIntent(intent: Intent?) {
        if (intent == null) return
        val handoff = IntentCompat.getParcelableArrayListExtra(intent, EXTRA_HANDOFF_URIS, Uri::class.java)
        if (!handoff.isNullOrEmpty()) {
            viewModel.addUris(handoff, replaceQueue = true)
            intent.removeExtra(EXTRA_HANDOFF_URIS)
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

    companion object {
        const val EXTRA_HANDOFF_URIS = "com.floflorean.shift.EXTRA_HANDOFF_URIS"
    }
}

@Composable
private fun FloatingNavItem(
    label: String,
    icon: ImageVector,
    isSelected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val colors = ShiftTheme.colors
    val interactionSource = remember { MutableInteractionSource() }
    val iconScale by animateFloatAsState(
        targetValue = if (isSelected) 1.06f else 1f,
        animationSpec = spring(
            dampingRatio = 0.72f,
            stiffness = Spring.StiffnessMedium
        ),
        label = "navIconScale"
    )

    Box(
        modifier = modifier
            .fillMaxHeight()
            .semantics {
                contentDescription = label
                role = Role.Tab
                selected = isSelected
            }
            .tactileScale(interactionSource, pressedScale = 0.91f)
            .clickable(interactionSource = interactionSource, indication = null, onClick = onClick),
        contentAlignment = Alignment.Center
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = colors.navIcon,
            modifier = Modifier
                .size(21.dp)
                .graphicsLayer {
                    scaleX = iconScale
                    scaleY = iconScale
                }
        )
    }
}
