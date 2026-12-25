package com.floflorean.shift.engine

import android.content.ContentValues
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.DocumentsContract
import android.provider.MediaStore
import androidx.core.content.FileProvider
import com.floflorean.shift.data.ConversionHistoryItem
import java.io.File

data class OriginalDeleteResult(
    val deletedDirectlyCount: Int = 0,
    val needsTrashConfirmUris: List<Uri> = emptyList(),
    val failedCount: Int = 0
)

/**
 * Handles saving converted files into private app outputs (for instant FileProvider sharing/history)
 * and optionally mirroring to public Downloads/Shift via MediaStore (zero permissions on API 29+).
 */
object OutputStorage {

    private const val MAX_CACHED_OUTPUTS = 80

    fun outputsDir(context: Context): File =
        File(context.filesDir, "outputs").apply { mkdirs() }

    fun stagingDir(context: Context): File =
        File(context.cacheDir, "staging").apply { mkdirs() }

    fun createUniqueOutputFile(context: Context, desiredName: String): File {
        val dir = outputsDir(context)
        val dot = desiredName.lastIndexOf('.')
        val stem = if (dot > 0) desiredName.substring(0, dot) else desiredName
        val ext = if (dot > 0) desiredName.substring(dot) else ""
        var candidate = File(dir, desiredName)
        var counter = 2
        while (candidate.exists()) {
            candidate = File(dir, "${stem}_$counter$ext")
            counter++
        }
        return candidate
    }

    /**
     * Copies a converted file to public Downloads/Shift on Android 10+ (API 29+) using MediaStore.
     * Returns true if mirrored to public Downloads.
     */
    fun mirrorToDownloads(context: Context, sourceFile: File, displayName: String, mimeType: String): Boolean {
        if (!sourceFile.exists() || sourceFile.length() <= 0L) return false
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            runCatching {
                val values = ContentValues().apply {
                    put(MediaStore.Downloads.DISPLAY_NAME, displayName)
                    put(MediaStore.Downloads.MIME_TYPE, mimeType)
                    put(MediaStore.Downloads.RELATIVE_PATH, "${Environment.DIRECTORY_DOWNLOADS}/Shift")
                    put(MediaStore.Downloads.IS_PENDING, 1)
                }
                val resolver = context.contentResolver
                val uri = resolver.insert(MediaStore.Downloads.EXTERNAL_CONTENT_URI, values)
                    ?: return false
                resolver.openOutputStream(uri)?.use { out ->
                    sourceFile.inputStream().use { input -> input.copyTo(out) }
                } ?: return false
                values.clear()
                values.put(MediaStore.Downloads.IS_PENDING, 0)
                resolver.update(uri, values, null, null)
                true
            }.getOrDefault(false)
        } else {
            false
        }
    }

    fun pruneOldOutputs(context: Context) {
        runCatching {
            val files = outputsDir(context).listFiles() ?: return
            if (files.size <= MAX_CACHED_OUTPUTS) return
            files.sortedBy { it.lastModified() }
                .take(files.size - MAX_CACHED_OUTPUTS)
                .forEach { it.delete() }
        }
    }

    fun shareOutputs(context: Context, items: List<ConversionHistoryItem>): Boolean {
        val valid = items.mapNotNull { item ->
            val f = File(item.outputFilePath)
            if (f.exists()) item to f else null
        }
        if (valid.isEmpty()) return false

        val authority = "${context.packageName}.fileprovider"
        val intent = if (valid.size == 1) {
            val (item, file) = valid.first()
            val uri = FileProvider.getUriForFile(context, authority, file)
            Intent(Intent.ACTION_SEND).apply {
                type = item.outputMime
                putExtra(Intent.EXTRA_STREAM, uri)
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            }
        } else {
            val uris = ArrayList<Uri>(valid.size)
            valid.forEach { (_, file) ->
                uris.add(FileProvider.getUriForFile(context, authority, file))
            }
            val commonMime = if (valid.map { it.first.outputMime.substringBefore('/') }.distinct().size == 1) {
                "${valid.first().first.outputMime.substringBefore('/')}/*"
            } else {
                "*/*"
            }
            Intent(Intent.ACTION_SEND_MULTIPLE).apply {
                type = commonMime
                putParcelableArrayListExtra(Intent.EXTRA_STREAM, uris)
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            }
        }

        val chooser = Intent.createChooser(intent, "Share converted media").apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        context.startActivity(chooser)
        return true
    }

    fun openOutput(context: Context, item: ConversionHistoryItem): Boolean {
        val file = File(item.outputFilePath)
        if (!file.exists()) return false
        val uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)
        val intent = Intent(Intent.ACTION_VIEW).apply {
            setDataAndType(uri, item.outputMime)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        return runCatching {
            context.startActivity(Intent.createChooser(intent, item.outputName).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
            true
        }.getOrDefault(false)
    }

    /**
     * Attempts to delete original source files after a verified conversion.
     * - SAF documents supporting delete are removed immediately via DocumentsContract.
     * - MediaStore URIs on Android 11+ (API 30+) that require system confirmation are collected
     *   in [OriginalDeleteResult.needsTrashConfirmUris] for MediaStore.createTrashRequest().
     * - Read-only third-party FileProvider URIs are counted in [OriginalDeleteResult.failedCount].
     */
    fun deleteOriginalUris(context: Context, uris: List<Uri>): OriginalDeleteResult {
        var deletedDirectly = 0
        val needsConfirm = mutableListOf<Uri>()
        var failed = 0
        val resolver = context.contentResolver

        for (uri in uris.distinct()) {
            // 1. SAF Document URI (e.g. Files app / Downloads)
            if (DocumentsContract.isDocumentUri(context, uri)) {
                val deleted = runCatching { DocumentsContract.deleteDocument(resolver, uri) }.getOrDefault(false)
                if (deleted) {
                    deletedDirectly++
                    continue
                }
            }

            // 2. MediaStore URI on Android 11+ -> request safe native Trash confirmation
            val isMediaStore = uri.authority == MediaStore.AUTHORITY ||
                uri.toString().startsWith("content://media/")
            if (isMediaStore && Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                needsConfirm += uri
                continue
            }

            // 3. Direct ContentResolver delete fallback (API 26-29 or writable provider)
            val rows = runCatching { resolver.delete(uri, null, null) }.getOrDefault(0)
            if (rows > 0) {
                deletedDirectly++
            } else {
                failed++
            }
        }

        return OriginalDeleteResult(
            deletedDirectlyCount = deletedDirectly,
            needsTrashConfirmUris = needsConfirm,
            failedCount = failed
        )
    }
}
