package com.floflorean.shift.domain

import com.floflorean.shift.data.ConversionOptions
import com.floflorean.shift.data.ConversionPreset
import com.floflorean.shift.data.MediaKind
import com.floflorean.shift.data.OutputFormat
import com.floflorean.shift.data.PickedFile
import com.floflorean.shift.data.QualityLevel
import com.floflorean.shift.data.ScalePreset
import java.util.Locale
import kotlin.math.abs
import kotlin.math.roundToInt

/**
 * Pure domain logic for format detection, compatibility matrices, default presets,
 * filename generation, and FFmpeg argument construction.
 */
object FormatCatalog {

    private val imageExtensions = setOf(
        "jpg", "jpeg", "jfif", "png", "webp", "heic", "heif", "avif",
        "bmp", "gif", "ico", "tif", "tiff", "tga", "psd", "dng", "cr2", "nef", "arw"
    )

    private val videoExtensions = setOf(
        "mp4", "m4v", "mkv", "webm", "mov", "avi", "3gp", "3gpp",
        "flv", "wmv", "mpg", "mpeg", "ts", "mts", "m2ts", "ogv", "vob"
    )

    private val audioExtensions = setOf(
        "mp3", "m4a", "m4b", "aac", "wav", "flac", "ogg", "oga",
        "opus", "wma", "aiff", "aif", "amr", "ape", "alac"
    )

    fun detectKind(mimeType: String?, fileName: String?): MediaKind? {
        val ext = extractExtension(fileName)
        if (ext == "pdf") return MediaKind.PDF
        if (ext in videoExtensions) return MediaKind.VIDEO
        if (ext in audioExtensions) return MediaKind.AUDIO
        if (ext in imageExtensions) return MediaKind.IMAGE

        val mime = mimeType?.lowercase(Locale.ROOT).orEmpty()
        return when {
            mime == "application/pdf" -> MediaKind.PDF
            mime.startsWith("video/") -> MediaKind.VIDEO
            mime.startsWith("audio/") -> MediaKind.AUDIO
            mime.startsWith("image/") -> MediaKind.IMAGE
            else -> null
        }
    }

    fun extractExtension(fileName: String?): String {
        if (fileName.isNullOrBlank()) return ""
        val clean = fileName.substringAfterLast('/').substringAfterLast('\\')
        val dot = clean.lastIndexOf('.')
        if (dot <= 0 || dot == clean.lastIndex) return ""
        return clean.substring(dot + 1).lowercase(Locale.ROOT)
    }

    fun baseNameWithoutExtension(fileName: String): String {
        val clean = fileName.substringAfterLast('/').substringAfterLast('\\').trim()
        val dot = clean.lastIndexOf('.')
        val stem = if (dot > 0) clean.substring(0, dot) else clean
        return sanitizeFileStem(stem).ifBlank { "converted" }
    }

    fun sanitizeFileStem(raw: String): String {
        return raw.replace(Regex("[^A-Za-z0-9._\\- ()]"), "_")
            .replace(Regex("\\s+"), " ")
            .trim()
            .take(80)
    }

    fun compatibleFormats(kind: MediaKind): List<OutputFormat> = when (kind) {
        MediaKind.IMAGE -> listOf(
            OutputFormat.JPG,
            OutputFormat.PNG,
            OutputFormat.WEBP,
            OutputFormat.PDF,
            OutputFormat.BMP,
            OutputFormat.ICO
        )
        MediaKind.VIDEO -> listOf(
            OutputFormat.MP4,
            OutputFormat.MP3,
            OutputFormat.GIF,
            OutputFormat.M4A,
            OutputFormat.WEBM,
            OutputFormat.MKV,
            OutputFormat.MOV,
            OutputFormat.WAV,
            OutputFormat.FLAC,
            OutputFormat.OGG
        )
        MediaKind.AUDIO -> listOf(
            OutputFormat.MP3,
            OutputFormat.M4A,
            OutputFormat.WAV,
            OutputFormat.FLAC,
            OutputFormat.OGG
        )
        MediaKind.PDF -> listOf(
            OutputFormat.PNG,
            OutputFormat.JPG,
            OutputFormat.WEBP
        )
    }

    /**
     * Returns output formats compatible with ALL selected files.
     * Preserves canonical priority order of the first file's kind.
     */
    fun compatibleFormatsForFiles(files: List<PickedFile>): List<OutputFormat> {
        if (files.isEmpty()) return emptyList()
        val kinds = files.map { it.kind }.distinct()
        var intersection = compatibleFormats(kinds.first())
        for (i in 1 until kinds.size) {
            val allowed = compatibleFormats(kinds[i]).toSet()
            intersection = intersection.filter { it in allowed }
        }
        return intersection
    }

    fun defaultTargetFormatFor(files: List<PickedFile>): OutputFormat? {
        if (files.isEmpty()) return null
        val available = compatibleFormatsForFiles(files)
        if (available.isEmpty()) return null
        val firstExt = files.first().extension.lowercase(Locale.ROOT)
        // Prefer a different format than the first input when possible (e.g., PNG -> JPG, HEIC -> JPG, MP4 -> MP4/MP3)
        return when (files.first().kind) {
            MediaKind.IMAGE -> {
                if (firstExt == "jpg" || firstExt == "jpeg") {
                    available.firstOrNull { it == OutputFormat.WEBP } ?: available.first()
                } else {
                    available.firstOrNull { it == OutputFormat.JPG } ?: available.first()
                }
            }
            MediaKind.VIDEO -> available.firstOrNull { it == OutputFormat.MP4 } ?: available.first()
            MediaKind.AUDIO -> {
                if (firstExt == "mp3") {
                    available.firstOrNull { it == OutputFormat.M4A } ?: available.first()
                } else {
                    available.firstOrNull { it == OutputFormat.MP3 } ?: available.first()
                }
            }
            MediaKind.PDF -> available.firstOrNull { it == OutputFormat.PNG } ?: available.first()
        }
    }

    fun matchingPresets(
        presets: List<ConversionPreset>,
        files: List<PickedFile>
    ): List<ConversionPreset> {
        if (files.isEmpty()) return presets.sortedByDescending { it.pinned }
        val kinds = files.map { it.kind }.toSet()
        return presets
            .filter { preset -> kinds.all { it in preset.sourceKinds } }
            .sortedWith(compareByDescending<ConversionPreset> { it.pinned }.thenBy { it.name })
    }

    fun buildOutputFileName(
        sourceFileName: String,
        options: ConversionOptions,
        pageIndex: Int? = null
    ): String {
        val stem = baseNameWithoutExtension(sourceFileName)
        val scaleSuffix = if (options.scale != ScalePreset.ORIGINAL && supportsScale(options.targetFormat)) {
            "_${(options.scale.ratio * 100).roundToInt()}pct"
        } else {
            ""
        }
        val pageSuffix = if (pageIndex != null) "_p$pageIndex" else ""
        return "${stem}${scaleSuffix}${pageSuffix}.${options.targetFormat.ext}"
    }

    fun supportsScale(format: OutputFormat): Boolean = when (format) {
        OutputFormat.JPG,
        OutputFormat.PNG,
        OutputFormat.WEBP,
        OutputFormat.BMP,
        OutputFormat.MP4,
        OutputFormat.MKV,
        OutputFormat.WEBM,
        OutputFormat.MOV,
        OutputFormat.GIF -> true
        OutputFormat.ICO,
        OutputFormat.PDF,
        OutputFormat.MP3,
        OutputFormat.M4A,
        OutputFormat.WAV,
        OutputFormat.FLAC,
        OutputFormat.OGG -> false
    }

    fun supportsQuality(format: OutputFormat): Boolean = when (format) {
        OutputFormat.PNG,
        OutputFormat.BMP,
        OutputFormat.ICO,
        OutputFormat.WAV,
        OutputFormat.FLAC -> false
        else -> true
    }

    fun supportsAudioStrip(sourceKind: MediaKind, targetFormat: OutputFormat): Boolean {
        return sourceKind == MediaKind.VIDEO && targetFormat.outputKind == MediaKind.VIDEO
    }

    fun imageQualityValue(level: QualityLevel): Int = when (level) {
        QualityLevel.HIGH -> 92
        QualityLevel.BALANCED -> 82
        QualityLevel.COMPACT -> 68
    }

    /**
     * Builds safe argv array for FFmpegKit.executeWithArgumentsAsync().
     * Avoids shell escaping bugs and guarantees even dimensions for H.264/VP9 codecs.
     */
    fun buildFfmpegArgs(
        inputPath: String,
        outputPath: String,
        options: ConversionOptions
    ): Array<String> {
        val args = mutableListOf("-y", "-i", inputPath)
        val scaleRatio = options.scale.ratio
        val ratioStr = String.format(Locale.US, "%.2f", scaleRatio)

        when (options.targetFormat) {
            OutputFormat.MP4, OutputFormat.MKV, OutputFormat.MOV -> {
                if (options.scale != ScalePreset.ORIGINAL) {
                    args += listOf(
                        "-vf",
                        "scale=max(2\\,trunc(iw*$ratioStr/2)*2):max(2\\,trunc(ih*$ratioStr/2)*2)"
                    )
                } else {
                    // Ensure even dimensions even on odd-sized screen recordings
                    args += listOf("-vf", "scale=trunc(iw/2)*2:trunc(ih/2)*2")
                }
                val crf = when (options.quality) {
                    QualityLevel.HIGH -> "20"
                    QualityLevel.BALANCED -> "24"
                    QualityLevel.COMPACT -> "29"
                }
                val audioBitrate = when (options.quality) {
                    QualityLevel.HIGH -> "192k"
                    QualityLevel.BALANCED -> "128k"
                    QualityLevel.COMPACT -> "96k"
                }
                args += listOf(
                    "-c:v", "libx264",
                    "-preset", "fast",
                    "-crf", crf,
                    "-pix_fmt", "yuv420p"
                )
                if (options.stripAudio) {
                    args += "-an"
                } else {
                    args += listOf("-c:a", "aac", "-b:a", audioBitrate)
                }
                if (options.targetFormat == OutputFormat.MP4 || options.targetFormat == OutputFormat.MOV) {
                    args += listOf("-movflags", "+faststart")
                }
            }

            OutputFormat.WEBM -> {
                if (options.scale != ScalePreset.ORIGINAL) {
                    args += listOf(
                        "-vf",
                        "scale=max(2\\,trunc(iw*$ratioStr/2)*2):max(2\\,trunc(ih*$ratioStr/2)*2)"
                    )
                }
                val crf = when (options.quality) {
                    QualityLevel.HIGH -> "28"
                    QualityLevel.BALANCED -> "33"
                    QualityLevel.COMPACT -> "38"
                }
                val audioBitrate = when (options.quality) {
                    QualityLevel.HIGH -> "160k"
                    QualityLevel.BALANCED -> "128k"
                    QualityLevel.COMPACT -> "96k"
                }
                args += listOf(
                    "-c:v", "libvpx-vp9",
                    "-crf", crf,
                    "-b:v", "0",
                    "-deadline", "realtime",
                    "-cpu-used", "4"
                )
                if (options.stripAudio) {
                    args += "-an"
                } else {
                    args += listOf("-c:a", "libopus", "-b:a", audioBitrate)
                }
            }

            OutputFormat.GIF -> {
                val fps = options.gifFps.coerceIn(5, 24)
                val maxWidth = when (options.quality) {
                    QualityLevel.HIGH -> 720
                    QualityLevel.BALANCED -> 540
                    QualityLevel.COMPACT -> 380
                }
                val scaledExpr = if (options.scale != ScalePreset.ORIGINAL) {
                    "min(trunc(iw*$ratioStr)\\,$maxWidth)"
                } else {
                    "min(iw\\,$maxWidth)"
                }
                val filter = "fps=$fps,scale=$scaledExpr:-1:flags=lanczos,split[s0][s1];" +
                    "[s0]palettegen=max_colors=128[p];[s1][p]paletteuse=dither=bayer"
                args += listOf("-vf", filter, "-loop", "0")
            }

            OutputFormat.MP3 -> {
                val bitrate = when (options.quality) {
                    QualityLevel.HIGH -> "320k"
                    QualityLevel.BALANCED -> "192k"
                    QualityLevel.COMPACT -> "128k"
                }
                args += listOf("-vn", "-c:a", "libmp3lame", "-b:a", bitrate)
            }

            OutputFormat.M4A -> {
                val bitrate = when (options.quality) {
                    QualityLevel.HIGH -> "256k"
                    QualityLevel.BALANCED -> "160k"
                    QualityLevel.COMPACT -> "128k"
                }
                args += listOf("-vn", "-c:a", "aac", "-b:a", bitrate, "-movflags", "+faststart")
            }

            OutputFormat.WAV -> {
                args += listOf("-vn", "-c:a", "pcm_s16le")
            }

            OutputFormat.FLAC -> {
                args += listOf("-vn", "-c:a", "flac")
            }

            OutputFormat.OGG -> {
                val bitrate = when (options.quality) {
                    QualityLevel.HIGH -> "192k"
                    QualityLevel.BALANCED -> "128k"
                    QualityLevel.COMPACT -> "96k"
                }
                args += listOf("-vn", "-c:a", "libopus", "-b:a", bitrate)
            }

            // Fallback image transcode via FFmpeg (for AVIF, TIFF, TGA, PSD, RAW, etc.)
            OutputFormat.JPG, OutputFormat.PNG, OutputFormat.WEBP, OutputFormat.BMP, OutputFormat.ICO -> {
                if (options.scale != ScalePreset.ORIGINAL) {
                    args += listOf("-vf", "scale=trunc(iw*$ratioStr):trunc(ih*$ratioStr)")
                }
                when (options.targetFormat) {
                    OutputFormat.JPG -> {
                        val q = when (options.quality) {
                            QualityLevel.HIGH -> "2"
                            QualityLevel.BALANCED -> "5"
                            QualityLevel.COMPACT -> "10"
                        }
                        args += listOf("-frames:v", "1", "-q:v", q)
                    }
                    OutputFormat.WEBP -> {
                        args += listOf(
                            "-frames:v", "1",
                            "-quality", imageQualityValue(options.quality).toString()
                        )
                    }
                    else -> {
                        args += listOf("-frames:v", "1")
                    }
                }
            }

            OutputFormat.PDF -> {
                // Handled natively by PdfDocument
            }
        }

        args += outputPath
        return args.toTypedArray()
    }

    fun formatBytes(bytes: Long): String {
        if (bytes <= 0L) return "0 B"
        val kb = 1024.0
        val mb = kb * 1024.0
        val gb = mb * 1024.0
        return when {
            bytes >= gb -> String.format(Locale.US, "%.2f GB", bytes / gb)
            bytes >= mb -> String.format(Locale.US, "%.1f MB", bytes / mb)
            bytes >= kb -> String.format(Locale.US, "%.0f KB", bytes / kb)
            else -> "$bytes B"
        }
    }

    /**
     * Returns e.g. "-64%" or "+12%" or null when sizes are unavailable.
     */
    fun formatSizeDelta(inputBytes: Long, outputBytes: Long): String? {
        if (inputBytes <= 0L || outputBytes <= 0L) return null
        val pct = (((outputBytes - inputBytes).toDouble() / inputBytes.toDouble()) * 100.0).roundToInt()
        if (abs(pct) < 1) return "0%"
        return if (pct < 0) "$pct%" else "+$pct%"
    }

    fun presetSummary(preset: ConversionPreset): String {
        val parts = mutableListOf<String>()
        val kindsText = if (preset.sourceKinds.size == 1) {
            preset.sourceKinds.first().label
        } else {
            preset.sourceKinds.joinToString(" / ") { it.label }
        }
        parts += "$kindsText → ${preset.targetFormat.badge}"
        if (supportsScale(preset.targetFormat) && preset.scale != ScalePreset.ORIGINAL) {
            parts += preset.scale.label
        }
        if (supportsQuality(preset.targetFormat)) {
            parts += preset.quality.label
        }
        if (preset.targetFormat == OutputFormat.GIF) {
            parts += "${preset.gifFps} fps"
        }
        if (preset.stripAudio) {
            parts += "Muted"
        }
        return parts.joinToString(" · ")
    }

    fun defaultPresets(): List<ConversionPreset> = listOf(
        ConversionPreset(
            id = "builtin_jpg",
            name = "To JPG",
            sourceKinds = listOf(MediaKind.IMAGE, MediaKind.PDF),
            targetFormat = OutputFormat.JPG,
            quality = QualityLevel.HIGH,
            scale = ScalePreset.ORIGINAL,
            isBuiltIn = true,
            pinned = true
        ),
        ConversionPreset(
            id = "builtin_png",
            name = "To PNG",
            sourceKinds = listOf(MediaKind.IMAGE, MediaKind.PDF),
            targetFormat = OutputFormat.PNG,
            quality = QualityLevel.HIGH,
            scale = ScalePreset.ORIGINAL,
            isBuiltIn = true,
            pinned = true
        ),
        ConversionPreset(
            id = "builtin_webp",
            name = "To WebP",
            sourceKinds = listOf(MediaKind.IMAGE, MediaKind.PDF),
            targetFormat = OutputFormat.WEBP,
            quality = QualityLevel.BALANCED,
            scale = ScalePreset.ORIGINAL,
            isBuiltIn = true,
            pinned = true
        ),
        ConversionPreset(
            id = "builtin_img_pdf",
            name = "Images to PDF",
            sourceKinds = listOf(MediaKind.IMAGE),
            targetFormat = OutputFormat.PDF,
            quality = QualityLevel.HIGH,
            combineToSinglePdf = true,
            isBuiltIn = true,
            pinned = true
        ),
        ConversionPreset(
            id = "builtin_ico",
            name = "To ICO (256px)",
            sourceKinds = listOf(MediaKind.IMAGE),
            targetFormat = OutputFormat.ICO,
            quality = QualityLevel.HIGH,
            isBuiltIn = true,
            pinned = false
        ),
        ConversionPreset(
            id = "builtin_mp4",
            name = "To MP4",
            sourceKinds = listOf(MediaKind.VIDEO),
            targetFormat = OutputFormat.MP4,
            quality = QualityLevel.BALANCED,
            scale = ScalePreset.ORIGINAL,
            isBuiltIn = true,
            pinned = true
        ),
        ConversionPreset(
            id = "builtin_mp4_compact",
            name = "MP4 Compact (50%)",
            sourceKinds = listOf(MediaKind.VIDEO),
            targetFormat = OutputFormat.MP4,
            quality = QualityLevel.COMPACT,
            scale = ScalePreset.SCALE_50,
            isBuiltIn = true,
            pinned = true
        ),
        ConversionPreset(
            id = "builtin_gif",
            name = "Video to GIF",
            sourceKinds = listOf(MediaKind.VIDEO),
            targetFormat = OutputFormat.GIF,
            quality = QualityLevel.BALANCED,
            scale = ScalePreset.SCALE_75,
            gifFps = 12,
            isBuiltIn = true,
            pinned = true
        ),
        ConversionPreset(
            id = "builtin_mp3",
            name = "Extract MP3",
            sourceKinds = listOf(MediaKind.VIDEO, MediaKind.AUDIO),
            targetFormat = OutputFormat.MP3,
            quality = QualityLevel.BALANCED,
            isBuiltIn = true,
            pinned = true
        ),
        ConversionPreset(
            id = "builtin_m4a",
            name = "To M4A",
            sourceKinds = listOf(MediaKind.VIDEO, MediaKind.AUDIO),
            targetFormat = OutputFormat.M4A,
            quality = QualityLevel.BALANCED,
            isBuiltIn = true,
            pinned = false
        ),
        ConversionPreset(
            id = "builtin_wav",
            name = "To WAV",
            sourceKinds = listOf(MediaKind.VIDEO, MediaKind.AUDIO),
            targetFormat = OutputFormat.WAV,
            quality = QualityLevel.HIGH,
            isBuiltIn = true,
            pinned = false
        ),
        ConversionPreset(
            id = "builtin_flac",
            name = "To FLAC",
            sourceKinds = listOf(MediaKind.VIDEO, MediaKind.AUDIO),
            targetFormat = OutputFormat.FLAC,
            quality = QualityLevel.HIGH,
            isBuiltIn = true,
            pinned = false
        ),
        ConversionPreset(
            id = "builtin_ogg",
            name = "To OGG (Opus)",
            sourceKinds = listOf(MediaKind.VIDEO, MediaKind.AUDIO),
            targetFormat = OutputFormat.OGG,
            quality = QualityLevel.BALANCED,
            isBuiltIn = true,
            pinned = false
        ),
        ConversionPreset(
            id = "builtin_webm",
            name = "To WebM",
            sourceKinds = listOf(MediaKind.VIDEO),
            targetFormat = OutputFormat.WEBM,
            quality = QualityLevel.BALANCED,
            scale = ScalePreset.ORIGINAL,
            isBuiltIn = true,
            pinned = false
        )
    )
}
