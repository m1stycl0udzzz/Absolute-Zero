package com.example.export

import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.core.content.FileProvider
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream

object ExportShareHelper {

    fun sanitizeFileName(raw: String, fallback: String = "export"): String {
        val cleaned = raw.trim()
            .replace(Regex("[\\\\/:*?\"<>|]"), "_")
            .replace(Regex("\\s+"), " ")
            .trim()
            .take(64)
        return cleaned.ifEmpty { fallback }
    }

    fun createTempExportFile(
        context: Context,
        fileName: String,
        subdir: String = "exports"
    ): File {
        val dir = File(context.cacheDir, subdir).apply { mkdirs() }
        val safeName = sanitizeFileName(fileName, "export.bin")
        val target = File(dir, safeName)
        if (target.exists()) target.delete()
        return target
    }

    fun uriForCacheFile(context: Context, file: File): Uri =
        FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)

    suspend fun copyFileToContentUri(
        context: Context,
        sourceFile: File,
        destUri: Uri
    ): Result<Unit> = withContext(Dispatchers.IO) {
        runCatching {
            val out = context.contentResolver.openOutputStream(destUri)
                ?: throw IllegalStateException("Could not open destination file.")
            out.use { output ->
                FileInputStream(sourceFile).use { input ->
                    input.copyTo(output, bufferSize = 16 * 1024)
                }
            }
            Unit
        }
    }

    suspend fun writeBytesToContentUri(
        context: Context,
        bytes: ByteArray,
        destUri: Uri
    ): Result<Unit> = withContext(Dispatchers.IO) {
        runCatching {
            val out = context.contentResolver.openOutputStream(destUri)
                ?: throw IllegalStateException("Could not open destination file.")
            out.use { output ->
                output.write(bytes)
                output.flush()
            }
        }
    }

    suspend fun writeBytesToCacheFile(
        context: Context,
        bytes: ByteArray,
        fileName: String,
        subdir: String = "exports"
    ): File = withContext(Dispatchers.IO) {
        val file = createTempExportFile(context, fileName, subdir)
        FileOutputStream(file).use { out ->
            out.write(bytes)
            out.flush()
        }
        file
    }

    fun shareFile(
        context: Context,
        file: File,
        mimeType: String,
        chooserTitle: String,
        subject: String = ""
    ) {
        val uri = uriForCacheFile(context, file)
        val intent = Intent(Intent.ACTION_SEND).apply {
            type = mimeType
            putExtra(Intent.EXTRA_STREAM, uri)
            if (subject.isNotBlank()) putExtra(Intent.EXTRA_SUBJECT, subject)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        val chooser = Intent.createChooser(intent, chooserTitle).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        context.startActivity(chooser)
    }
}
