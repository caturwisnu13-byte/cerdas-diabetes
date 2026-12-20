package com.example.ui.patient

import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.pdf.PdfRenderer
import android.net.Uri
import android.os.ParcelFileDescriptor
import androidx.core.content.FileProvider
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.util.Locale

object EducationMediaHelper {

    private const val MEDIA_CACHE_DIR = "education_media"
    private const val MAX_RENDERED_PDF_PAGES = 20

    /**
     * Validates external URLs strictly to http/https schemes with a valid host before launching.
     * Blocks javascript:, file:, content:, intent:, and malformed URIs.
     */
    fun openExternalLinkSafely(context: Context, rawUrl: String): Result<Unit> {
        val trimmed = rawUrl.trim()
        if (trimmed.isBlank()) {
            return Result.failure(IllegalArgumentException("Tautan materi tidak tersedia."))
        }
        val uri = try {
            Uri.parse(trimmed)
        } catch (_: Exception) {
            return Result.failure(IllegalArgumentException("Format tautan tidak valid."))
        }
        val scheme = uri.scheme?.lowercase(Locale.US).orEmpty()
        val host = uri.host.orEmpty()
        if ((scheme != "https" && scheme != "http") || host.isBlank()) {
            return Result.failure(IllegalArgumentException("Tautan hanya mendukung protokol http:// atau https:// yang aman."))
        }

        return try {
            val intent = Intent(Intent.ACTION_VIEW, uri).apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            context.startActivity(intent)
            Result.success(Unit)
        } catch (_: ActivityNotFoundException) {
            Result.failure(IllegalStateException("Tidak ada browser yang tersedia untuk membuka tautan."))
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    /**
     * Writes decoded attachment bytes strictly inside cacheDir/education_media with filename sanitization
     * and canonical path confinement check.
     */
    suspend fun writeAttachmentToConfinedCache(
        context: Context,
        fileName: String,
        bytes: ByteArray
    ): File = withContext(Dispatchers.IO) {
        val baseDir = File(context.cacheDir, MEDIA_CACHE_DIR)
        if (!baseDir.exists()) {
            baseDir.mkdirs()
        }
        val safeName = sanitizeFileName(fileName)
        val target = File(baseDir, safeName)
        val canonicalBase = baseDir.canonicalPath
        val canonicalTarget = target.canonicalPath
        require(canonicalTarget.startsWith(canonicalBase + File.separator)) {
            "Path file lampiran tidak valid."
        }
        target.writeBytes(bytes)
        target
    }

    fun openCachedFileExternally(
        context: Context,
        file: File,
        mimeType: String
    ): Result<Unit> {
        return try {
            val authority = "${context.packageName}.fileprovider"
            val contentUri = FileProvider.getUriForFile(context, authority, file)
            val intent = Intent(Intent.ACTION_VIEW).apply {
                setDataAndType(contentUri, mimeType.ifBlank { "*/*" })
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            context.startActivity(intent)
            Result.success(Unit)
        } catch (_: ActivityNotFoundException) {
            Result.failure(IllegalStateException("Tidak ada aplikasi di HP untuk membuka jenis file ($mimeType)."))
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    suspend fun decodeSampledBitmap(
        bytes: ByteArray,
        maxDimensionPx: Int = 1600
    ): Bitmap? = withContext(Dispatchers.Default) {
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeByteArray(bytes, 0, bytes.size, bounds)
        if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return@withContext null

        var sampleSize = 1
        while ((bounds.outWidth / sampleSize) > maxDimensionPx || (bounds.outHeight / sampleSize) > maxDimensionPx) {
            sampleSize *= 2
        }
        val decodeOpts = BitmapFactory.Options().apply { inSampleSize = sampleSize }
        BitmapFactory.decodeByteArray(bytes, 0, bytes.size, decodeOpts)
    }

    suspend fun renderPdfPages(
        pdfFile: File,
        maxPages: Int = MAX_RENDERED_PDF_PAGES
    ): Result<List<Bitmap>> = withContext(Dispatchers.IO) {
        try {
            val pages = mutableListOf<Bitmap>()
            ParcelFileDescriptor.open(pdfFile, ParcelFileDescriptor.MODE_READ_ONLY).use { pfd ->
                PdfRenderer(pfd).use { renderer ->
                    val count = minOf(renderer.pageCount, maxPages)
                    for (index in 0 until count) {
                        renderer.openPage(index).use { page ->
                            val targetWidth = 1080
                            val scale = targetWidth.toFloat() / page.width.coerceAtLeast(1)
                            val targetHeight = (page.height * scale).toInt().coerceIn(200, 2200)
                            val bitmap = Bitmap.createBitmap(targetWidth, targetHeight, Bitmap.Config.ARGB_8888)
                            Canvas(bitmap).drawColor(Color.WHITE)
                            page.render(bitmap, null, null, PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY)
                            pages += bitmap
                        }
                    }
                }
            }
            Result.success(pages)
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    fun formatFileSize(bytes: Long?): String {
        if (bytes == null || bytes <= 0L) return ""
        return when {
            bytes < 1024L -> "$bytes B"
            bytes < 1024L * 1024L -> String.format(Locale.US, "%.1f KB", bytes / 1024.0)
            else -> String.format(Locale.US, "%.2f MB", bytes / (1024.0 * 1024.0))
        }
    }

    private fun sanitizeFileName(raw: String): String {
        val base = raw.trim().ifBlank { "lampiran_edukasi" }
            .replace(Regex("[^a-zA-Z0-9._-]"), "_")
            .take(80)
        return if (base.startsWith(".")) "file$base" else base
    }
}
