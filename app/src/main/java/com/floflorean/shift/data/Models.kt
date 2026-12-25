package com.floflorean.shift.data

import kotlinx.serialization.Serializable

@Serializable
enum class MediaKind(val label: String) {
    IMAGE("Image"),
    VIDEO("Video"),
    AUDIO("Audio"),
    PDF("PDF")
}

@Serializable
enum class OutputFormat(
    val ext: String,
    val badge: String,
    val mimeType: String,
    val outputKind: MediaKind
) {
    JPG("jpg", "JPG", "image/jpeg", MediaKind.IMAGE),
    PNG("png", "PNG", "image/png", MediaKind.IMAGE),
    WEBP("webp", "WebP", "image/webp", MediaKind.IMAGE),
    BMP("bmp", "BMP", "image/bmp", MediaKind.IMAGE),
    ICO("ico", "ICO", "image/x-icon", MediaKind.IMAGE),
    PDF("pdf", "PDF", "application/pdf", MediaKind.PDF),

    MP4("mp4", "MP4", "video/mp4", MediaKind.VIDEO),
    MKV("mkv", "MKV", "video/x-matroska", MediaKind.VIDEO),
    WEBM("webm", "WebM", "video/webm", MediaKind.VIDEO),
    MOV("mov", "MOV", "video/quicktime", MediaKind.VIDEO),
    GIF("gif", "GIF", "image/gif", MediaKind.IMAGE),

    MP3("mp3", "MP3", "audio/mpeg", MediaKind.AUDIO),
    M4A("m4a", "M4A", "audio/mp4", MediaKind.AUDIO),
    WAV("wav", "WAV", "audio/wav", MediaKind.AUDIO),
    FLAC("flac", "FLAC", "audio/flac", MediaKind.AUDIO),
    OGG("ogg", "OGG", "audio/ogg", MediaKind.AUDIO)
}

@Serializable
enum class QualityLevel(val label: String) {
    HIGH("High"),
    BALANCED("Balanced"),
    COMPACT("Compact")
}

@Serializable
enum class ScalePreset(val label: String, val ratio: Float) {
    ORIGINAL("100%", 1.0f),
    SCALE_75("75%", 0.75f),
    SCALE_50("50%", 0.50f),
    SCALE_25("25%", 0.25f)
}

@Serializable
data class ConversionPreset(
    val id: String,
    val name: String,
    val sourceKinds: List<MediaKind>,
    val targetFormat: OutputFormat,
    val quality: QualityLevel = QualityLevel.BALANCED,
    val scale: ScalePreset = ScalePreset.ORIGINAL,
    val gifFps: Int = 12,
    val stripAudio: Boolean = false,
    val combineToSinglePdf: Boolean = true,
    val isBuiltIn: Boolean = false,
    val pinned: Boolean = false
)

@Serializable
data class ConversionHistoryItem(
    val id: String,
    val sourceName: String,
    val outputName: String,
    val outputFilePath: String,
    val outputMime: String,
    val sourceKind: MediaKind,
    val targetFormat: OutputFormat,
    val inputBytes: Long,
    val outputBytes: Long,
    val durationMs: Long,
    val presetName: String? = null,
    val timestampEpochMs: Long,
    val savedToDownloads: Boolean = true
)

@Serializable
data class ShiftState(
    val presets: List<ConversionPreset> = emptyList(),
    val history: List<ConversionHistoryItem> = emptyList(),
    val isDarkAmoled: Boolean = true,
    val autoSaveToDownloads: Boolean = true,
    val deleteOriginalAfterConvert: Boolean = false
)

data class PickedFile(
    val id: String,
    val uriString: String,
    val displayName: String,
    val sizeBytes: Long,
    val mimeType: String,
    val extension: String,
    val kind: MediaKind
)

data class ConversionOptions(
    val targetFormat: OutputFormat,
    val quality: QualityLevel = QualityLevel.BALANCED,
    val scale: ScalePreset = ScalePreset.ORIGINAL,
    val gifFps: Int = 12,
    val stripAudio: Boolean = false,
    val combineToSinglePdf: Boolean = true,
    val presetName: String? = null
)

sealed interface ConversionJobState {
    data object Idle : ConversionJobState
    data class Running(
        val currentIndex: Int,
        val totalCount: Int,
        val currentFileName: String,
        val fileProgress: Float,
        val overallProgress: Float
    ) : ConversionJobState
    data class Completed(
        val results: List<ConversionHistoryItem>,
        val failedMessages: List<String> = emptyList()
    ) : ConversionJobState
    data class Failed(val message: String) : ConversionJobState
}
