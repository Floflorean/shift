package com.floflorean.shift.ui

import android.app.Application
import android.net.Uri
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.floflorean.shift.data.ConversionHistoryItem
import com.floflorean.shift.data.ConversionJobState
import com.floflorean.shift.data.ConversionOptions
import com.floflorean.shift.data.ConversionPreset
import com.floflorean.shift.data.MediaKind
import com.floflorean.shift.data.OutputFormat
import com.floflorean.shift.data.PickedFile
import com.floflorean.shift.data.QualityLevel
import com.floflorean.shift.data.ScalePreset
import com.floflorean.shift.data.ShiftRepository
import com.floflorean.shift.data.ShiftState
import com.floflorean.shift.domain.FormatCatalog
import com.floflorean.shift.engine.MediaConverterEngine
import com.floflorean.shift.engine.OutputStorage
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.withContext
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.io.File
import java.util.UUID

enum class ShiftTab(val label: String) {
    CONVERT("Convert"),
    PRESETS("Presets"),
    HISTORY("History")
}

data class ShiftNotice(
    val message: String,
    val allowUndo: Boolean = false
)

data class ShiftUiState(
    val isLoading: Boolean = true,
    val isDarkAmoled: Boolean = true,
    val autoSaveToDownloads: Boolean = true,
    val deleteOriginalAfterConvert: Boolean = false,
    val activeTab: ShiftTab = ShiftTab.CONVERT,
    val queuedFiles: List<PickedFile> = emptyList(),
    val selectedFormat: OutputFormat? = null,
    val quality: QualityLevel = QualityLevel.BALANCED,
    val scale: ScalePreset = ScalePreset.ORIGINAL,
    val gifFps: Int = 12,
    val stripAudio: Boolean = false,
    val combineToSinglePdf: Boolean = true,
    val activePresetName: String? = null,
    val pendingPreset: ConversionPreset? = null,
    val jobState: ConversionJobState = ConversionJobState.Idle,
    val presets: List<ConversionPreset> = emptyList(),
    val presetFilter: MediaKind? = null,
    val history: List<ConversionHistoryItem> = emptyList()
) {
    val compatibleFormats: List<OutputFormat>
        get() = FormatCatalog.compatibleFormatsForFiles(queuedFiles)

    val matchingPresets: List<ConversionPreset>
        get() = FormatCatalog.matchingPresets(presets, queuedFiles)

    val totalSavedBytes: Long
        get() = history.sumOf { item ->
            if (item.inputBytes > 0L && item.outputBytes > 0L && item.inputBytes > item.outputBytes) {
                item.inputBytes - item.outputBytes
            } else {
                0L
            }
        }
}

class ShiftViewModel(application: Application) : AndroidViewModel(application) {

    private val repository = ShiftRepository(application)
    private val engine = MediaConverterEngine(application)

    private val _uiState = MutableStateFlow(ShiftUiState())
    val uiState: StateFlow<ShiftUiState> = _uiState.asStateFlow()

    private val _notices = MutableSharedFlow<ShiftNotice>(extraBufferCapacity = 4)
    val notices: SharedFlow<ShiftNotice> = _notices.asSharedFlow()

    private val _pendingTrashUris = MutableSharedFlow<List<Uri>>(extraBufferCapacity = 2)
    val pendingTrashUris: SharedFlow<List<Uri>> = _pendingTrashUris.asSharedFlow()

    private var conversionJob: Job? = null
    private var undoStateSnapshot: ShiftState? = null

    init {
        viewModelScope.launch {
            val loaded = repository.load()
            _uiState.update {
                it.copy(
                    isLoading = false,
                    isDarkAmoled = loaded.isDarkAmoled,
                    autoSaveToDownloads = loaded.autoSaveToDownloads,
                    deleteOriginalAfterConvert = loaded.deleteOriginalAfterConvert,
                    presets = loaded.presets,
                    history = loaded.history
                )
            }
        }
    }

    fun refreshFromDisk() {
        viewModelScope.launch {
            val loaded = repository.load()
            _uiState.update {
                it.copy(
                    isDarkAmoled = loaded.isDarkAmoled,
                    autoSaveToDownloads = loaded.autoSaveToDownloads,
                    deleteOriginalAfterConvert = loaded.deleteOriginalAfterConvert,
                    presets = loaded.presets,
                    history = loaded.history
                )
            }
        }
    }

    fun setTab(tab: ShiftTab) {
        _uiState.update { it.copy(activeTab = tab) }
    }

    fun toggleTheme(darkAmoled: Boolean) {
        _uiState.update { it.copy(isDarkAmoled = darkAmoled) }
        persistCurrentState()
    }

    fun toggleAutoSave(enabled: Boolean) {
        _uiState.update { it.copy(autoSaveToDownloads = enabled) }
        persistCurrentState()
        emitNotice(
            if (enabled) "Auto-save to Downloads/Shift enabled"
            else "Auto-save to Downloads paused"
        )
    }

    fun toggleDeleteOriginal(enabled: Boolean) {
        _uiState.update { it.copy(deleteOriginalAfterConvert = enabled) }
        persistCurrentState()
        emitNotice(
            if (enabled) "Original files will be deleted after conversion"
            else "Original files will be kept"
        )
    }

    fun armPresetForPicker(preset: ConversionPreset) {
        _uiState.update { it.copy(pendingPreset = preset) }
    }

    fun addUris(uris: List<Uri>, replaceQueue: Boolean = false) {
        if (uris.isEmpty()) return
        viewModelScope.launch {
            val inspected = uris.mapNotNull { engine.inspectUri(it) }
            if (inspected.isEmpty()) {
                emitNotice("Unsupported file type")
                return@launch
            }
            val skipped = uris.size - inspected.size
            if (skipped > 0) {
                emitNotice("Skipped $skipped unsupported file${if (skipped == 1) "" else "s"}")
            }

            _uiState.update { current ->
                val merged = if (replaceQueue) {
                    inspected
                } else {
                    val existingUris = current.queuedFiles.map { it.uriString }.toSet()
                    current.queuedFiles + inspected.filterNot { it.uriString in existingUris }
                }
                val compatible = FormatCatalog.compatibleFormatsForFiles(merged)
                val armed = current.pendingPreset
                val canApplyArmed = armed != null &&
                    merged.all { it.kind in armed.sourceKinds } &&
                    armed.targetFormat in compatible

                val nextFormat = when {
                    canApplyArmed -> armed!!.targetFormat
                    current.selectedFormat != null && current.selectedFormat in compatible -> current.selectedFormat
                    else -> FormatCatalog.defaultTargetFormatFor(merged)
                }

                current.copy(
                    activeTab = ShiftTab.CONVERT,
                    queuedFiles = merged,
                    selectedFormat = nextFormat,
                    quality = if (canApplyArmed) armed!!.quality else current.quality,
                    scale = if (canApplyArmed) armed!!.scale else current.scale,
                    gifFps = if (canApplyArmed) armed!!.gifFps else current.gifFps,
                    stripAudio = if (canApplyArmed) armed!!.stripAudio else current.stripAudio,
                    combineToSinglePdf = if (canApplyArmed) armed!!.combineToSinglePdf else current.combineToSinglePdf,
                    activePresetName = if (canApplyArmed) armed!!.name else null,
                    pendingPreset = null,
                    jobState = ConversionJobState.Idle
                )
            }
        }
    }

    fun removeQueuedFile(fileId: String) {
        _uiState.update { current ->
            val remaining = current.queuedFiles.filterNot { it.id == fileId }
            val compatible = FormatCatalog.compatibleFormatsForFiles(remaining)
            val nextFormat = when {
                remaining.isEmpty() -> null
                current.selectedFormat in compatible -> current.selectedFormat
                else -> FormatCatalog.defaultTargetFormatFor(remaining)
            }
            current.copy(
                queuedFiles = remaining,
                selectedFormat = nextFormat,
                jobState = ConversionJobState.Idle
            )
        }
    }

    fun clearQueue() {
        cancelConversion()
        _uiState.update {
            it.copy(
                queuedFiles = emptyList(),
                selectedFormat = null,
                activePresetName = null,
                pendingPreset = null,
                jobState = ConversionJobState.Idle
            )
        }
    }

    fun selectFormat(format: OutputFormat) {
        _uiState.update {
            it.copy(
                selectedFormat = format,
                activePresetName = null,
                jobState = if (it.jobState is ConversionJobState.Completed || it.jobState is ConversionJobState.Failed) {
                    ConversionJobState.Idle
                } else {
                    it.jobState
                }
            )
        }
    }

    fun setQuality(quality: QualityLevel) {
        _uiState.update { it.copy(quality = quality, activePresetName = null) }
    }

    fun setScale(scale: ScalePreset) {
        _uiState.update { it.copy(scale = scale, activePresetName = null) }
    }

    fun setGifFps(fps: Int) {
        _uiState.update { it.copy(gifFps = fps, activePresetName = null) }
    }

    fun setStripAudio(strip: Boolean) {
        _uiState.update { it.copy(stripAudio = strip, activePresetName = null) }
    }

    fun setCombineToSinglePdf(combine: Boolean) {
        _uiState.update { it.copy(combineToSinglePdf = combine) }
    }

    fun applyPreset(preset: ConversionPreset) {
        _uiState.update { current ->
            current.copy(
                selectedFormat = preset.targetFormat,
                quality = preset.quality,
                scale = preset.scale,
                gifFps = preset.gifFps,
                stripAudio = preset.stripAudio,
                combineToSinglePdf = preset.combineToSinglePdf,
                activePresetName = preset.name,
                jobState = ConversionJobState.Idle
            )
        }
    }

    fun startConversion() {
        val state = _uiState.value
        val target = state.selectedFormat ?: return
        val files = state.queuedFiles
        if (files.isEmpty()) return

        val options = ConversionOptions(
            targetFormat = target,
            quality = state.quality,
            scale = state.scale,
            gifFps = state.gifFps,
            stripAudio = state.stripAudio,
            combineToSinglePdf = state.combineToSinglePdf,
            presetName = state.activePresetName
        )

        conversionJob?.cancel()
        conversionJob = viewModelScope.launch {
            _uiState.update {
                it.copy(
                    jobState = ConversionJobState.Running(
                        currentIndex = 0,
                        totalCount = files.size,
                        currentFileName = files.first().displayName,
                        fileProgress = 0f,
                        overallProgress = 0f
                    )
                )
            }
            try {
                val (results, errors) = engine.convertBatch(
                    files = files,
                    options = options,
                    autoSaveToDownloads = state.autoSaveToDownloads
                ) { idx, total, name, fileProg ->
                    val overall = ((idx + fileProg) / total.coerceAtLeast(1).toFloat()).coerceIn(0f, 1f)
                    _uiState.update {
                        it.copy(
                            jobState = ConversionJobState.Running(
                                currentIndex = idx,
                                totalCount = total,
                                currentFileName = name,
                                fileProgress = fileProg,
                                overallProgress = overall
                            )
                        )
                    }
                }

                if (results.isEmpty() && errors.isNotEmpty()) {
                    _uiState.update { it.copy(jobState = ConversionJobState.Failed(errors.first())) }
                } else {
                    _uiState.update { current ->
                        val updatedHistory = (results + current.history).take(120)
                        current.copy(
                            history = updatedHistory,
                            jobState = ConversionJobState.Completed(results, errors)
                        )
                    }
                    persistCurrentState()

                    if (state.deleteOriginalAfterConvert && errors.isEmpty() && results.isNotEmpty()) {
                        val sourceUris = files.map { Uri.parse(it.uriString) }
                        val deleteOutcome = withContext(Dispatchers.IO) {
                            OutputStorage.deleteOriginalUris(getApplication(), sourceUris)
                        }
                        if (deleteOutcome.needsTrashConfirmUris.isNotEmpty()) {
                            _pendingTrashUris.tryEmit(deleteOutcome.needsTrashConfirmUris)
                        } else if (deleteOutcome.deletedDirectlyCount > 0) {
                            val n = deleteOutcome.deletedDirectlyCount
                            emitNotice("Deleted $n original file${if (n == 1) "" else "s"}")
                        } else if (deleteOutcome.failedCount > 0) {
                            emitNotice("Original file is protected by its source app")
                        }
                    }
                }
            } catch (_: CancellationException) {
                _uiState.update { it.copy(jobState = ConversionJobState.Idle) }
                emitNotice("Conversion cancelled")
            } catch (t: Throwable) {
                _uiState.update {
                    it.copy(jobState = ConversionJobState.Failed(t.message ?: "Conversion failed"))
                }
            }
        }
    }

    fun cancelConversion() {
        conversionJob?.cancel()
        conversionJob = null
    }

    fun setPresetFilter(kind: MediaKind?) {
        _uiState.update { it.copy(presetFilter = kind) }
    }

    fun togglePinPreset(presetId: String) {
        _uiState.update { current ->
            val updated = current.presets.map {
                if (it.id == presetId) it.copy(pinned = !it.pinned) else it
            }
            current.copy(presets = updated)
        }
        persistCurrentState()
    }

    fun savePreset(preset: ConversionPreset, isNew: Boolean) {
        _uiState.update { current ->
            val normalized = if (isNew) {
                preset.copy(id = "custom_${UUID.randomUUID()}", isBuiltIn = false)
            } else {
                preset
            }
            val list = if (isNew) {
                listOf(normalized) + current.presets
            } else {
                current.presets.map { if (it.id == normalized.id) normalized else it }
            }
            current.copy(presets = list)
        }
        persistCurrentState()
        emitNotice(if (isNew) "Preset created" else "Preset updated")
    }

    fun deletePreset(presetId: String) {
        snapshotForUndo()
        _uiState.update { current ->
            current.copy(presets = current.presets.filterNot { it.id == presetId })
        }
        persistCurrentState()
        emitNotice("Preset deleted", allowUndo = true)
    }

    fun resetDefaultPresets() {
        snapshotForUndo()
        _uiState.update { current ->
            val customOnly = current.presets.filterNot { it.isBuiltIn }
            current.copy(presets = FormatCatalog.defaultPresets() + customOnly)
        }
        persistCurrentState()
        emitNotice("Default presets restored", allowUndo = true)
    }

    fun deleteHistoryItem(itemId: String) {
        snapshotForUndo()
        val removed = _uiState.value.history.firstOrNull { it.id == itemId }
        _uiState.update { current ->
            current.copy(history = current.history.filterNot { it.id == itemId })
        }
        if (removed != null) {
            runCatching { File(removed.outputFilePath).delete() }
        }
        persistCurrentState()
        emitNotice("Removed from history", allowUndo = true)
    }

    fun clearHistory() {
        if (_uiState.value.history.isEmpty()) return
        snapshotForUndo()
        _uiState.update { it.copy(history = emptyList()) }
        persistCurrentState()
        emitNotice("History cleared", allowUndo = true)
    }

    fun undo() {
        val prev = undoStateSnapshot ?: return
        undoStateSnapshot = null
        _uiState.update {
            it.copy(
                presets = prev.presets,
                history = prev.history,
                isDarkAmoled = prev.isDarkAmoled,
                autoSaveToDownloads = prev.autoSaveToDownloads,
                deleteOriginalAfterConvert = prev.deleteOriginalAfterConvert
            )
        }
        persistCurrentState()
    }

    private fun snapshotForUndo() {
        val s = _uiState.value
        undoStateSnapshot = ShiftState(
            presets = s.presets,
            history = s.history,
            isDarkAmoled = s.isDarkAmoled,
            autoSaveToDownloads = s.autoSaveToDownloads,
            deleteOriginalAfterConvert = s.deleteOriginalAfterConvert
        )
    }

    private fun persistCurrentState() {
        val s = _uiState.value
        val stateToSave = ShiftState(
            presets = s.presets,
            history = s.history,
            isDarkAmoled = s.isDarkAmoled,
            autoSaveToDownloads = s.autoSaveToDownloads,
            deleteOriginalAfterConvert = s.deleteOriginalAfterConvert
        )
        viewModelScope.launch {
            repository.save(stateToSave)
        }
    }

    private fun emitNotice(message: String, allowUndo: Boolean = false) {
        _notices.tryEmit(ShiftNotice(message, allowUndo))
    }
}
