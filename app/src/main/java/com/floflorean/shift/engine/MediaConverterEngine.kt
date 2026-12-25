package com.floflorean.shift.engine

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.ImageDecoder
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.pdf.PdfDocument
import android.graphics.pdf.PdfRenderer
import android.net.Uri
import android.os.Build
import android.os.ParcelFileDescriptor
import android.provider.OpenableColumns
import android.webkit.MimeTypeMap
import com.arthenica.ffmpegkit.FFmpegKit
import com.arthenica.ffmpegkit.FFprobeKit
import com.arthenica.ffmpegkit.ReturnCode
import com.floflorean.shift.data.ConversionHistoryItem
import com.floflorean.shift.data.ConversionOptions
import com.floflorean.shift.data.MediaKind
import com.floflorean.shift.data.OutputFormat
import com.floflorean.shift.data.PickedFile
import com.floflorean.shift.data.ScalePreset
import com.floflorean.shift.domain.FormatCatalog
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.FileOutputStream
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.util.UUID
import kotlin.coroutines.resume
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

/**
 * Hybrid conversion engine:
 * - Native Android ImageDecoder / Bitmap / PdfDocument / PdfRenderer for instant image & PDF conversions
 * - Maintained FFmpegKit (full-gpl) for Video, Audio, GIF, and exotic image formats (AVIF/TIFF/RAW/TGA)
 */
class MediaConverterEngine(context: Context) {

    private val appContext = context.applicationContext

    suspend fun inspectUri(uri: Uri): PickedFile? = withContext(Dispatchers.IO) {
        var displayName: String? = null
        var sizeBytes = 0L

        runCatching {
            appContext.contentResolver.query(
                uri,
                arrayOf(OpenableColumns.DISPLAY_NAME, OpenableColumns.SIZE),
                null,
                null,
                null
            )?.use { cursor ->
                if (cursor.moveToFirst()) {
                    val nameIdx = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                    val sizeIdx = cursor.getColumnIndex(OpenableColumns.SIZE)
                    if (nameIdx >= 0) displayName = cursor.getString(nameIdx)
                    if (sizeIdx >= 0 && !cursor.isNull(sizeIdx)) sizeBytes = cursor.getLong(sizeIdx)
                }
            }
        }

        val mime = appContext.contentResolver.getType(uri).orEmpty()
        var name = displayName?.takeIf { it.isNotBlank() }
            ?: uri.lastPathSegment?.substringAfterLast('/')?.takeIf { it.isNotBlank() }
            ?: "file"

        var ext = FormatCatalog.extractExtension(name)
        if (ext.isBlank() && mime.isNotBlank()) {
            val guessed = MimeTypeMap.getSingleton().getExtensionFromMimeType(mime).orEmpty()
            if (guessed.isNotBlank()) {
                ext = guessed.lowercase()
                name = "$name.$ext"
            }
        }

        val kind = FormatCatalog.detectKind(mime, name) ?: return@withContext null

        PickedFile(
            id = UUID.randomUUID().toString(),
            uriString = uri.toString(),
            displayName = name,
            sizeBytes = sizeBytes,
            mimeType = mime.ifBlank { "*/*" },
            extension = ext.ifBlank { kind.name.lowercase() },
            kind = kind
        )
    }

    suspend fun convertBatch(
        files: List<PickedFile>,
        options: ConversionOptions,
        autoSaveToDownloads: Boolean,
        onProgress: (index: Int, total: Int, fileName: String, fileProgress: Float) -> Unit
    ): Pair<List<ConversionHistoryItem>, List<String>> = withContext(Dispatchers.IO) {
        if (files.isEmpty()) return@withContext emptyList<ConversionHistoryItem>() to emptyList()

        // Special case: combine multiple images into a single multi-page PDF
        if (options.targetFormat == OutputFormat.PDF &&
            options.combineToSinglePdf &&
            files.size > 1 &&
            files.all { it.kind == MediaKind.IMAGE }
        ) {
            return@withContext try {
                val item = convertImagesToCombinedPdf(files, options, autoSaveToDownloads) { prog ->
                    onProgress(0, 1, files.first().displayName, prog)
                }
                OutputStorage.pruneOldOutputs(appContext)
                listOf(item) to emptyList()
            } catch (ce: CancellationException) {
                throw ce
            } catch (t: Throwable) {
                emptyList<ConversionHistoryItem>() to listOf(t.message ?: "Failed to create PDF")
            }
        }

        val results = mutableListOf<ConversionHistoryItem>()
        val errors = mutableListOf<String>()

        files.forEachIndexed { idx, file ->
            currentCoroutineContext().ensureActive()
            onProgress(idx, files.size, file.displayName, 0f)
            try {
                val produced = convertSingleFile(file, options, autoSaveToDownloads) { fileProg ->
                    onProgress(idx, files.size, file.displayName, fileProg)
                }
                results += produced
            } catch (ce: CancellationException) {
                throw ce
            } catch (t: Throwable) {
                errors += "${file.displayName}: ${t.message ?: "Conversion failed"}"
            }
        }

        OutputStorage.pruneOldOutputs(appContext)
        results to errors
    }

    private suspend fun convertSingleFile(
        file: PickedFile,
        options: ConversionOptions,
        autoSaveToDownloads: Boolean,
        onFileProgress: (Float) -> Unit
    ): List<ConversionHistoryItem> {
        val uri = Uri.parse(file.uriString)
        return when {
            file.kind == MediaKind.PDF -> convertPdfToImages(file, uri, options, autoSaveToDownloads, onFileProgress)
            file.kind == MediaKind.IMAGE && options.targetFormat == OutputFormat.PDF -> {
                listOf(convertImagesToCombinedPdf(listOf(file), options, autoSaveToDownloads, onFileProgress))
            }
            file.kind == MediaKind.IMAGE -> {
                listOf(convertImageHybrid(file, uri, options, autoSaveToDownloads, onFileProgress))
            }
            else -> {
                listOf(convertWithFfmpeg(file, uri, options, autoSaveToDownloads, onFileProgress))
            }
        }
    }

    private suspend fun convertImageHybrid(
        file: PickedFile,
        uri: Uri,
        options: ConversionOptions,
        autoSaveToDownloads: Boolean,
        onFileProgress: (Float) -> Unit
    ): ConversionHistoryItem {
        val startMs = System.currentTimeMillis()
        onFileProgress(0.15f)
        val decoded = decodeBitmapSafely(uri, options.scale)

        if (decoded == null) {
            // Exotic image format (AVIF on old API, TIFF, TGA, PSD, RAW) -> fallback to FFmpeg
            return convertWithFfmpeg(file, uri, options, autoSaveToDownloads, onFileProgress)
        }

        try {
            onFileProgress(0.55f)
            val desiredName = FormatCatalog.buildOutputFileName(file.displayName, options)
            val outFile = OutputStorage.createUniqueOutputFile(appContext, desiredName)
            writeBitmapToFormat(decoded, outFile, options)
            onFileProgress(0.92f)

            val savedDownloads = if (autoSaveToDownloads) {
                OutputStorage.mirrorToDownloads(appContext, outFile, outFile.name, options.targetFormat.mimeType)
            } else {
                false
            }
            onFileProgress(1f)

            return ConversionHistoryItem(
                id = UUID.randomUUID().toString(),
                sourceName = file.displayName,
                outputName = outFile.name,
                outputFilePath = outFile.absolutePath,
                outputMime = options.targetFormat.mimeType,
                sourceKind = file.kind,
                targetFormat = options.targetFormat,
                inputBytes = file.sizeBytes,
                outputBytes = outFile.length(),
                durationMs = (System.currentTimeMillis() - startMs).coerceAtLeast(1L),
                presetName = options.presetName,
                timestampEpochMs = System.currentTimeMillis(),
                savedToDownloads = savedDownloads
            )
        } finally {
            if (!decoded.isRecycled) decoded.recycle()
        }
    }

    private suspend fun convertImagesToCombinedPdf(
        files: List<PickedFile>,
        options: ConversionOptions,
        autoSaveToDownloads: Boolean,
        onFileProgress: (Float) -> Unit
    ): ConversionHistoryItem {
        val startMs = System.currentTimeMillis()
        val pdfDocument = PdfDocument()
        var totalInputBytes = 0L

        try {
            val maxEdge = when (options.quality) {
                com.floflorean.shift.data.QualityLevel.HIGH -> 2400
                com.floflorean.shift.data.QualityLevel.BALANCED -> 1800
                com.floflorean.shift.data.QualityLevel.COMPACT -> 1280
            }
            val paint = Paint(Paint.FILTER_BITMAP_FLAG or Paint.ANTI_ALIAS_FLAG)

            files.forEachIndexed { idx, file ->
                currentCoroutineContext().ensureActive()
                totalInputBytes += file.sizeBytes
                val bmp = decodeBitmapSafely(Uri.parse(file.uriString), ScalePreset.ORIGINAL, maxEdge)
                    ?: error("Could not decode ${file.displayName}")
                try {
                    val pageInfo = PdfDocument.PageInfo.Builder(bmp.width, bmp.height, idx + 1).create()
                    val page = pdfDocument.startPage(pageInfo)
                    page.canvas.drawColor(Color.WHITE)
                    page.canvas.drawBitmap(bmp, 0f, 0f, paint)
                    pdfDocument.finishPage(page)
                } finally {
                    if (!bmp.isRecycled) bmp.recycle()
                }
                onFileProgress((idx + 1).toFloat() / (files.size + 1).toFloat())
            }

            val desiredName = FormatCatalog.buildOutputFileName(sourceFileName = files.first().displayName, options = options)
            val outFile = OutputStorage.createUniqueOutputFile(appContext, desiredName)
            FileOutputStream(outFile).use { fos ->
                pdfDocument.writeTo(fos)
            }

            val savedDownloads = if (autoSaveToDownloads) {
                OutputStorage.mirrorToDownloads(appContext, outFile, outFile.name, OutputFormat.PDF.mimeType)
            } else {
                false
            }
            onFileProgress(1f)

            val sourceLabel = if (files.size == 1) {
                files.first().displayName
            } else {
                "${files.size} images"
            }

            return ConversionHistoryItem(
                id = UUID.randomUUID().toString(),
                sourceName = sourceLabel,
                outputName = outFile.name,
                outputFilePath = outFile.absolutePath,
                outputMime = OutputFormat.PDF.mimeType,
                sourceKind = MediaKind.IMAGE,
                targetFormat = OutputFormat.PDF,
                inputBytes = totalInputBytes,
                outputBytes = outFile.length(),
                durationMs = (System.currentTimeMillis() - startMs).coerceAtLeast(1L),
                presetName = options.presetName,
                timestampEpochMs = System.currentTimeMillis(),
                savedToDownloads = savedDownloads
            )
        } finally {
            pdfDocument.close()
        }
    }

    private suspend fun convertPdfToImages(
        file: PickedFile,
        uri: Uri,
        options: ConversionOptions,
        autoSaveToDownloads: Boolean,
        onFileProgress: (Float) -> Unit
    ): List<ConversionHistoryItem> {
        val startMs = System.currentTimeMillis()
        val stagedPdf = copyUriToStaging(uri, "pdf")
        val results = mutableListOf<ConversionHistoryItem>()

        try {
            ParcelFileDescriptor.open(stagedPdf, ParcelFileDescriptor.MODE_READ_ONLY).use { pfd ->
                PdfRenderer(pfd).use { renderer ->
                    val pageCount = renderer.pageCount
                    if (pageCount <= 0) error("PDF has no pages")

                    val renderScale = when (options.quality) {
                        com.floflorean.shift.data.QualityLevel.HIGH -> 2.5f
                        com.floflorean.shift.data.QualityLevel.BALANCED -> 2.0f
                        com.floflorean.shift.data.QualityLevel.COMPACT -> 1.4f
                    } * options.scale.ratio

                    for (i in 0 until pageCount) {
                        currentCoroutineContext().ensureActive()
                        renderer.openPage(i).use { page ->
                            val rawW = (page.width * renderScale).roundToInt().coerceAtLeast(64)
                            val rawH = (page.height * renderScale).roundToInt().coerceAtLeast(64)
                            val capFactor = min(1f, 2600f / max(rawW, rawH).toFloat())
                            val w = (rawW * capFactor).roundToInt().coerceAtLeast(64)
                            val h = (rawH * capFactor).roundToInt().coerceAtLeast(64)

                            val bmp = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
                            try {
                                bmp.eraseColor(Color.WHITE)
                                page.render(bmp, null, null, PdfRenderer.Page.RENDER_MODE_FOR_PRINT)
                                val pageNumber = if (pageCount > 1) i + 1 else null
                                val desiredName = FormatCatalog.buildOutputFileName(file.displayName, options, pageNumber)
                                val outFile = OutputStorage.createUniqueOutputFile(appContext, desiredName)
                                writeBitmapToFormat(bmp, outFile, options)
                                val savedDownloads = if (autoSaveToDownloads) {
                                    OutputStorage.mirrorToDownloads(appContext, outFile, outFile.name, options.targetFormat.mimeType)
                                } else {
                                    false
                                }
                                results += ConversionHistoryItem(
                                    id = UUID.randomUUID().toString(),
                                    sourceName = if (pageCount > 1) "${file.displayName} (p.${i + 1})" else file.displayName,
                                    outputName = outFile.name,
                                    outputFilePath = outFile.absolutePath,
                                    outputMime = options.targetFormat.mimeType,
                                    sourceKind = MediaKind.PDF,
                                    targetFormat = options.targetFormat,
                                    inputBytes = file.sizeBytes / pageCount.coerceAtLeast(1),
                                    outputBytes = outFile.length(),
                                    durationMs = (System.currentTimeMillis() - startMs).coerceAtLeast(1L),
                                    presetName = options.presetName,
                                    timestampEpochMs = System.currentTimeMillis(),
                                    savedToDownloads = savedDownloads
                                )
                            } finally {
                                if (!bmp.isRecycled) bmp.recycle()
                            }
                        }
                        onFileProgress((i + 1).toFloat() / pageCount.toFloat())
                    }
                }
            }
            return results
        } finally {
            stagedPdf.delete()
        }
    }

    private suspend fun convertWithFfmpeg(
        file: PickedFile,
        uri: Uri,
        options: ConversionOptions,
        autoSaveToDownloads: Boolean,
        onFileProgress: (Float) -> Unit
    ): ConversionHistoryItem {
        val startMs = System.currentTimeMillis()
        val stagedInput = copyUriToStaging(uri, file.extension.ifBlank { "bin" })
        val desiredName = FormatCatalog.buildOutputFileName(file.displayName, options)
        val outFile = OutputStorage.createUniqueOutputFile(appContext, desiredName)

        try {
            val durationMs = probeDurationMs(stagedInput.absolutePath)
            val args = FormatCatalog.buildFfmpegArgs(
                inputPath = stagedInput.absolutePath,
                outputPath = outFile.absolutePath,
                options = options
            )

            val returnCodeError = suspendCancellableCoroutine<String?> { cont ->
                val session = FFmpegKit.executeWithArgumentsAsync(
                    args,
                    { completedSession ->
                        val rc = completedSession.returnCode
                        when {
                            ReturnCode.isSuccess(rc) -> {
                                if (cont.isActive) cont.resume(null)
                            }
                            ReturnCode.isCancel(rc) -> {
                                if (cont.isActive) cont.cancel(CancellationException("Conversion cancelled"))
                            }
                            else -> {
                                val failText = completedSession.failStackTrace
                                    ?.lineSequence()
                                    ?.lastOrNull { it.isNotBlank() }
                                    ?: "FFmpeg exited with code ${rc?.value ?: -1}"
                                if (cont.isActive) cont.resume(failText)
                            }
                        }
                    },
                    null,
                    { stats ->
                        if (durationMs > 0L) {
                            val currentMs = stats.time.toDouble()
                            val ratio = (currentMs / durationMs.toDouble()).toFloat().coerceIn(0f, 0.99f)
                            onFileProgress(ratio)
                        }
                    }
                )
                cont.invokeOnCancellation {
                    FFmpegKit.cancel(session.sessionId)
                }
            }

            if (returnCodeError != null) {
                outFile.delete()
                error(returnCodeError)
            }
            if (!outFile.exists() || outFile.length() <= 0L) {
                outFile.delete()
                error("Output file was empty")
            }

            val savedDownloads = if (autoSaveToDownloads) {
                OutputStorage.mirrorToDownloads(appContext, outFile, outFile.name, options.targetFormat.mimeType)
            } else {
                false
            }
            onFileProgress(1f)

            return ConversionHistoryItem(
                id = UUID.randomUUID().toString(),
                sourceName = file.displayName,
                outputName = outFile.name,
                outputFilePath = outFile.absolutePath,
                outputMime = options.targetFormat.mimeType,
                sourceKind = file.kind,
                targetFormat = options.targetFormat,
                inputBytes = file.sizeBytes.takeIf { it > 0L } ?: stagedInput.length(),
                outputBytes = outFile.length(),
                durationMs = (System.currentTimeMillis() - startMs).coerceAtLeast(1L),
                presetName = options.presetName,
                timestampEpochMs = System.currentTimeMillis(),
                savedToDownloads = savedDownloads
            )
        } finally {
            stagedInput.delete()
        }
    }

    private fun probeDurationMs(path: String): Long {
        return runCatching {
            val info = FFprobeKit.getMediaInformation(path).mediaInformation ?: return 0L
            val seconds = info.duration?.toDoubleOrNull() ?: return 0L
            (seconds * 1000.0).toLong().coerceAtLeast(0L)
        }.getOrDefault(0L)
    }

    private fun copyUriToStaging(uri: Uri, ext: String): File {
        val dir = OutputStorage.stagingDir(appContext)
        val safeExt = ext.replace(Regex("[^A-Za-z0-9]"), "").ifBlank { "bin" }
        val staged = File(dir, "in_${UUID.randomUUID()}.$safeExt")
        appContext.contentResolver.openInputStream(uri)?.use { input ->
            FileOutputStream(staged).use { output ->
                input.copyTo(output)
            }
        } ?: error("Unable to read source file")
        return staged
    }

    private fun decodeBitmapSafely(
        uri: Uri,
        scale: ScalePreset,
        maxLongEdge: Int = 6000
    ): Bitmap? {
        return runCatching {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                val source = ImageDecoder.createSource(appContext.contentResolver, uri)
                ImageDecoder.decodeBitmap(source) { decoder, info, _ ->
                    decoder.allocator = ImageDecoder.ALLOCATOR_SOFTWARE
                    val origW = info.size.width.coerceAtLeast(1)
                    val origH = info.size.height.coerceAtLeast(1)
                    var targetW = (origW * scale.ratio).roundToInt().coerceAtLeast(1)
                    var targetH = (origH * scale.ratio).roundToInt().coerceAtLeast(1)
                    val longest = max(targetW, targetH)
                    if (longest > maxLongEdge) {
                        val clamp = maxLongEdge.toFloat() / longest.toFloat()
                        targetW = (targetW * clamp).roundToInt().coerceAtLeast(1)
                        targetH = (targetH * clamp).roundToInt().coerceAtLeast(1)
                    }
                    if (targetW != origW || targetH != origH) {
                        decoder.setTargetSize(targetW, targetH)
                    }
                }
            } else {
                val raw = appContext.contentResolver.openInputStream(uri)?.use {
                    BitmapFactory.decodeStream(it)
                } ?: return null
                val origW = raw.width.coerceAtLeast(1)
                val origH = raw.height.coerceAtLeast(1)
                var targetW = (origW * scale.ratio).roundToInt().coerceAtLeast(1)
                var targetH = (origH * scale.ratio).roundToInt().coerceAtLeast(1)
                val longest = max(targetW, targetH)
                if (longest > maxLongEdge) {
                    val clamp = maxLongEdge.toFloat() / longest.toFloat()
                    targetW = (targetW * clamp).roundToInt().coerceAtLeast(1)
                    targetH = (targetH * clamp).roundToInt().coerceAtLeast(1)
                }
                if (targetW != origW || targetH != origH) {
                    val scaled = Bitmap.createScaledBitmap(raw, targetW, targetH, true)
                    if (scaled !== raw) raw.recycle()
                    scaled
                } else {
                    raw
                }
            }
        }.getOrNull()
    }

    private fun writeBitmapToFormat(bitmap: Bitmap, outFile: File, options: ConversionOptions) {
        val quality = FormatCatalog.imageQualityValue(options.quality)
        when (options.targetFormat) {
            OutputFormat.JPG -> {
                val flat = flattenAlphaOnWhite(bitmap)
                try {
                    FileOutputStream(outFile).use { fos ->
                        flat.compress(Bitmap.CompressFormat.JPEG, quality, fos)
                    }
                } finally {
                    if (flat !== bitmap && !flat.isRecycled) flat.recycle()
                }
            }
            OutputFormat.PNG -> {
                FileOutputStream(outFile).use { fos ->
                    bitmap.compress(Bitmap.CompressFormat.PNG, 100, fos)
                }
            }
            OutputFormat.WEBP -> {
                val fmt = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                    Bitmap.CompressFormat.WEBP_LOSSY
                } else {
                    @Suppress("DEPRECATION")
                    Bitmap.CompressFormat.WEBP
                }
                FileOutputStream(outFile).use { fos ->
                    bitmap.compress(fmt, quality, fos)
                }
            }
            OutputFormat.BMP -> {
                val flat = flattenAlphaOnWhite(bitmap)
                try {
                    FileOutputStream(outFile).use { fos ->
                        writeBmp24(flat, fos)
                    }
                } finally {
                    if (flat !== bitmap && !flat.isRecycled) flat.recycle()
                }
            }
            OutputFormat.ICO -> {
                FileOutputStream(outFile).use { fos ->
                    writeIco256(bitmap, fos)
                }
            }
            else -> error("Unsupported image format: ${options.targetFormat}")
        }
    }

    private fun flattenAlphaOnWhite(source: Bitmap): Bitmap {
        if (!source.hasAlpha()) return source
        val flat = Bitmap.createBitmap(source.width, source.height, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(flat)
        canvas.drawColor(Color.WHITE)
        canvas.drawBitmap(source, 0f, 0f, null)
        return flat
    }

    private fun writeBmp24(bitmap: Bitmap, out: FileOutputStream) {
        val w = bitmap.width
        val h = bitmap.height
        val rowBytes = w * 3
        val pad = (4 - (rowBytes % 4)) % 4
        val imageSize = (rowBytes + pad) * h
        val fileSize = 54 + imageSize

        val header = ByteBuffer.allocate(54).order(ByteOrder.LITTLE_ENDIAN).apply {
            put('B'.code.toByte())
            put('M'.code.toByte())
            putInt(fileSize)
            putShort(0)
            putShort(0)
            putInt(54)
            putInt(40)
            putInt(w)
            putInt(h)
            putShort(1)
            putShort(24)
            putInt(0)
            putInt(imageSize)
            putInt(2835)
            putInt(2835)
            putInt(0)
            putInt(0)
        }
        out.write(header.array())

        val pixels = IntArray(w)
        val rowBuffer = ByteArray(rowBytes + pad)
        for (y in h - 1 downTo 0) {
            bitmap.getPixels(pixels, 0, w, 0, y, w, 1)
            var idx = 0
            for (x in 0 until w) {
                val c = pixels[x]
                rowBuffer[idx++] = (c and 0xFF).toByte()
                rowBuffer[idx++] = ((c shr 8) and 0xFF).toByte()
                rowBuffer[idx++] = ((c shr 16) and 0xFF).toByte()
            }
            for (p in 0 until pad) {
                rowBuffer[idx++] = 0
            }
            out.write(rowBuffer)
        }
    }

    /**
     * Writes a standard PNG-embedded Windows ICO (256x256 square, aspect-ratio preserved).
     */
    private fun writeIco256(bitmap: Bitmap, out: FileOutputStream) {
        val iconSize = 256
        val square = Bitmap.createBitmap(iconSize, iconSize, Bitmap.Config.ARGB_8888)
        try {
            val canvas = Canvas(square)
            val scale = min(iconSize.toFloat() / bitmap.width, iconSize.toFloat() / bitmap.height)
            val dstW = bitmap.width * scale
            val dstH = bitmap.height * scale
            val left = (iconSize - dstW) / 2f
            val top = (iconSize - dstH) / 2f
            val paint = Paint(Paint.FILTER_BITMAP_FLAG or Paint.ANTI_ALIAS_FLAG)
            canvas.drawBitmap(bitmap, null, RectF(left, top, left + dstW, top + dstH), paint)

            val pngBytes = ByteArrayOutputStream().use { baos ->
                square.compress(Bitmap.CompressFormat.PNG, 100, baos)
                baos.toByteArray()
            }

            val header = ByteBuffer.allocate(22).order(ByteOrder.LITTLE_ENDIAN).apply {
                // ICONDIR (6 bytes)
                putShort(0) // reserved
                putShort(1) // type = 1 (ICO)
                putShort(1) // count = 1
                // ICONDIRENTRY (16 bytes)
                put(0) // width: 0 means 256
                put(0) // height: 0 means 256
                put(0) // color count
                put(0) // reserved
                putShort(1) // color planes
                putShort(32) // bits per pixel
                putInt(pngBytes.size) // image payload size
                putInt(22) // offset to PNG payload
            }
            out.write(header.array())
            out.write(pngBytes)
        } finally {
            if (!square.isRecycled) square.recycle()
        }
    }
}
