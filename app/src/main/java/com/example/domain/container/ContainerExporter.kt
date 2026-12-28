package com.example.domain.container

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.pdf.PdfDocument
import android.net.Uri
import androidx.core.content.FileProvider
import com.example.domain.qr.ExportProgress
import com.example.domain.qr.QrContentClassifier
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import java.io.File
import java.io.OutputStream
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

data class ContainerExportResult(val exported: Int, val failed: Int, val fileName: String, val shareUri: Uri? = null)

/** Streams container QR codes into a ZIP of PNGs or a printable PDF sheet; memory stays flat for 500+ IDs. */
class ContainerExporter(
    private val context: Context,
    private val renderer: ContainerQrRenderer
) {
    private val dir get() = File(context.cacheDir, EXPORT_DIR)

    suspend fun cleanupStale() = withContext(Dispatchers.IO) {
        val cutoff = System.currentTimeMillis() - 60 * 60 * 1000L
        dir.listFiles()?.filter { it.lastModified() < cutoff }?.forEach { runCatching { it.delete() } }
    }

    suspend fun writeZip(
        ids: List<String>,
        style: ContainerQrStyle,
        out: OutputStream,
        onProgress: (ExportProgress) -> Unit
    ): Result<ContainerExportResult> = withContext(Dispatchers.IO) {
        try {
            var exported = 0
            var failed = 0
            val manifest = StringBuilder("BigBee Picker Container QR Export\nContainers: ${ids.size}\n---\n")
            ZipOutputStream(out.buffered()).use { zip ->
                ids.forEachIndexed { i, id ->
                    currentCoroutineContext().ensureActive()
                    val name = String.format(Locale.US, "%04d_%s.png", i + 1, QrContentClassifier.sanitizeFileSlug(id, 48))
                    val bitmap = renderer.render(id, style).getOrNull()
                    if (bitmap != null) {
                        try {
                            zip.putNextEntry(ZipEntry(name))
                            bitmap.compress(Bitmap.CompressFormat.PNG, 100, zip)
                            zip.closeEntry()
                            exported++
                            manifest.appendLine("${i + 1}. $id  [$name]")
                        } finally {
                            bitmap.recycle()
                        }
                    } else {
                        failed++
                        manifest.appendLine("${i + 1}. $id  [FAILED]")
                    }
                    onProgress(ExportProgress(exported + failed, ids.size, "Packing ZIP (${exported + failed} / ${ids.size})"))
                }
                zip.putNextEntry(ZipEntry("manifest.txt"))
                zip.write(manifest.toString().toByteArray(Charsets.UTF_8))
                zip.closeEntry()
            }
            Result.success(ContainerExportResult(exported, failed, "Switz_Containers_${ids.size}.zip"))
        } catch (e: kotlinx.coroutines.CancellationException) {
            throw e
        } catch (e: Throwable) {
            Result.failure(e)
        }
    }

    /** A4 sheet, 3 columns x 4 rows (12 labelled QR codes per page). */
    suspend fun writePdf(
        ids: List<String>,
        style: ContainerQrStyle,
        out: OutputStream,
        onProgress: (ExportProgress) -> Unit
    ): Result<ContainerExportResult> = withContext(Dispatchers.IO) {
        try {
            val pageW = 595
            val pageH = 842
            val cols = 3
            val rows = 4
            val margin = 28f
            val cellW = (pageW - 2 * margin) / cols
            val cellH = (pageH - 2 * margin) / rows
            val perPage = cols * rows
            val doc = PdfDocument()
            val paint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
            var exported = 0
            var failed = 0
            try {
                ids.chunked(perPage).forEachIndexed { pageIndex, chunk ->
                    currentCoroutineContext().ensureActive()
                    val page = doc.startPage(PdfDocument.PageInfo.Builder(pageW, pageH, pageIndex + 1).create())
                    chunk.forEachIndexed { slot, id ->
                        val bitmap = renderer.render(id, style).getOrNull()
                        if (bitmap != null) {
                            val col = slot % cols
                            val row = slot / cols
                            val left = margin + col * cellW + 6f
                            val top = margin + row * cellH + 6f
                            val box = minOf(cellW - 12f, cellH - 12f)
                            val ratio = bitmap.height.toFloat() / bitmap.width
                            val h = box * ratio
                            page.canvas.drawBitmap(bitmap, null, RectF(left, top, left + box, top + h), paint)
                            bitmap.recycle()
                            exported++
                        } else {
                            failed++
                        }
                    }
                    doc.finishPage(page)
                    onProgress(ExportProgress(exported + failed, ids.size, "Building PDF (${exported + failed} / ${ids.size})"))
                }
                if (ids.isEmpty()) doc.finishPage(doc.startPage(PdfDocument.PageInfo.Builder(pageW, pageH, 1).create()))
                doc.writeTo(out)
                out.flush()
            } finally {
                doc.close()
            }
            Result.success(ContainerExportResult(exported, failed, "Switz_Containers_${ids.size}.pdf"))
        } catch (e: kotlinx.coroutines.CancellationException) {
            throw e
        } catch (e: Throwable) {
            Result.failure(e)
        }
    }

    /** Writes a ZIP into the share cache and returns a FileProvider URI for the share sheet. */
    suspend fun zipToCache(
        ids: List<String>,
        style: ContainerQrStyle,
        onProgress: (ExportProgress) -> Unit
    ): Result<ContainerExportResult> = withContext(Dispatchers.IO) {
        dir.mkdirs()
        val stamp = SimpleDateFormat("yyyyMMdd_HHmmss", Locale.US).format(Date())
        val file = File(dir, "Switz_Containers_${ids.size}_$stamp.zip")
        try {
            val result = file.outputStream().use { writeZip(ids, style, it, onProgress) }
            result.fold(
                onSuccess = {
                    val uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)
                    Result.success(it.copy(shareUri = uri, fileName = file.name))
                },
                onFailure = {
                    runCatching { file.delete() }
                    Result.failure(it)
                }
            )
        } catch (e: kotlinx.coroutines.CancellationException) {
            runCatching { file.delete() }
            throw e
        } catch (e: Throwable) {
            runCatching { file.delete() }
            Result.failure(e)
        }
    }

    companion object {
        const val EXPORT_DIR = "container_exports"
    }
}
