package com.example.domain.qr

import android.content.ContentValues
import android.content.Context
import android.graphics.Bitmap
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import androidx.core.content.FileProvider
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import java.io.BufferedOutputStream
import java.io.File
import java.io.FileOutputStream
import java.io.OutputStream
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

data class ExportProgress(
    val completed: Int,
    val total: Int,
    val message: String
)

data class BulkExportResult(
    val exportedCount: Int,
    val failedCount: Int,
    val shareUri: Uri? = null,
    val fileName: String
)

class QrExportManager(
    private val context: Context,
    private val qrEngine: QrCodeEngine
) {

    companion object {
        private const val SHARED_QR_DIR = "shared_qr"
        private const val BULK_EXPORTS_DIR = "bulk_exports"
        private const val BATCH_SIZE = 20
        private const val STALE_CACHE_MS = 60 * 60 * 1000L // 1 hour
    }

    private val fileProviderAuthority: String
        get() = "${context.packageName}.fileprovider"

    /**
     * Cleans stale temporary share/export files from app cache so storage stays lean.
     */
    suspend fun cleanupStaleTempFiles() = withContext(Dispatchers.IO) {
        val now = System.currentTimeMillis()
        listOf(SHARED_QR_DIR, BULK_EXPORTS_DIR).forEach { subDir ->
            val dir = File(context.cacheDir, subDir)
            if (dir.exists() && dir.isDirectory) {
                dir.listFiles()?.forEach { file ->
                    if (file.isFile && (now - file.lastModified() > STALE_CACHE_MS)) {
                        runCatching { file.delete() }
                    }
                }
            }
        }
    }

    /**
     * Saves a single QR Bitmap as PNG.
     * On API 29+, writes directly to MediaStore Pictures/BigBee Picker with zero storage permissions.
     * On API 24-28, writes to app-private external Pictures directory without requiring WRITE_EXTERNAL_STORAGE.
     */
    suspend fun saveSinglePngToGallery(
        bitmap: Bitmap,
        labelHint: String
    ): Result<String> = withContext(Dispatchers.IO) {
        runCatching {
            val timestamp = SimpleDateFormat("yyyyMMdd_HHmmss", Locale.US).format(Date())
            val slug = QrContentClassifier.sanitizeFileSlug(labelHint, maxLength = 24)
            val fileName = "QRSwift_${slug}_${timestamp}.png"

            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                val values = ContentValues().apply {
                    put(MediaStore.Images.Media.DISPLAY_NAME, fileName)
                    put(MediaStore.Images.Media.MIME_TYPE, "image/png")
                    put(
                        MediaStore.Images.Media.RELATIVE_PATH,
                        "${Environment.DIRECTORY_PICTURES}/BigBee Picker"
                    )
                    put(MediaStore.Images.Media.IS_PENDING, 1)
                }

                val resolver = context.contentResolver
                val uri = resolver.insert(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, values)
                    ?: throw IllegalStateException("Unable to create gallery entry.")

                try {
                    resolver.openOutputStream(uri)?.use { out ->
                        if (!bitmap.compress(Bitmap.CompressFormat.PNG, 100, out)) {
                            throw IllegalStateException("PNG compression failed.")
                        }
                    } ?: throw IllegalStateException("Unable to open gallery stream.")

                    values.clear()
                    values.put(MediaStore.Images.Media.IS_PENDING, 0)
                    resolver.update(uri, values, null, null)
                } catch (t: Throwable) {
                    resolver.delete(uri, null, null)
                    throw t
                }
                "Pictures/BigBee Picker/$fileName"
            } else {
                val targetDir = context.getExternalFilesDir(Environment.DIRECTORY_PICTURES)
                    ?: File(context.cacheDir, SHARED_QR_DIR)
                if (!targetDir.exists()) targetDir.mkdirs()
                val outFile = safeConfinedFile(targetDir, fileName)
                FileOutputStream(outFile).use { out ->
                    if (!bitmap.compress(Bitmap.CompressFormat.PNG, 100, out)) {
                        throw IllegalStateException("PNG compression failed.")
                    }
                }
                outFile.name
            }
        }
    }

    /**
     * Writes a single QR PNG to the strictly scoped cacheDir/shared_qr/ folder
     * and returns a secure FileProvider content:// URI for Intent sharing.
     */
    suspend fun createShareablePngUri(
        bitmap: Bitmap,
        labelHint: String
    ): Result<Uri> = withContext(Dispatchers.IO) {
        runCatching {
            val dir = File(context.cacheDir, SHARED_QR_DIR).apply { if (!exists()) mkdirs() }
            val timestamp = System.currentTimeMillis()
            val slug = QrContentClassifier.sanitizeFileSlug(labelHint, maxLength = 24)
            val file = safeConfinedFile(dir, "qr_${slug}_${timestamp}.png")

            FileOutputStream(file).use { out ->
                if (!bitmap.compress(Bitmap.CompressFormat.PNG, 100, out)) {
                    throw IllegalStateException("Unable to encode PNG for sharing.")
                }
            }
            FileProvider.getUriForFile(context, fileProviderAuthority, file)
        }
    }

    /**
     * Streams a bulk ZIP archive containing individual PNGs and a manifest.txt summary.
     * Processes in small batches and immediately recycles each QR bitmap to keep peak RAM low
     * even for 500+ entries. Supports immediate coroutine cancellation.
     */
    suspend fun exportBulkZipToStream(
        entries: List<BulkEntry>,
        outputStream: OutputStream,
        qrSizePx: Int = 512,
        errorCorrection: QrErrorCorrection = QrErrorCorrection.MEDIUM,
        onProgress: (ExportProgress) -> Unit = {}
    ): Result<BulkExportResult> = withContext(Dispatchers.IO) {
        try {
            val total = entries.size
            var exported = 0
            var failed = 0
            val manifestBuilder = StringBuilder()
            manifestBuilder.appendLine("BigBee Picker Bulk Export Manifest")
            manifestBuilder.appendLine("Entries requested: $total")
            manifestBuilder.appendLine("Generated at: ${SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.US).format(Date())}")
            manifestBuilder.appendLine("---")

            ZipOutputStream(BufferedOutputStream(outputStream)).use { zipOut ->
                entries.chunked(BATCH_SIZE).forEach { batch ->
                    for (entry in batch) {
                        currentCoroutineContext().ensureActive()

                        val slug = QrContentClassifier.sanitizeFileSlug(entry.label, maxLength = 24)
                        val entryFileName = String.format(Locale.US, "qr_%04d_%s.png", entry.index, slug)

                        val bitmapResult = qrEngine.generateQrBitmap(
                            content = entry.content,
                            sizePx = qrSizePx,
                            errorCorrection = errorCorrection,
                            marginModules = 2
                        )

                        val bitmap = bitmapResult.getOrNull()
                        if (bitmap != null) {
                            try {
                                zipOut.putNextEntry(ZipEntry(entryFileName))
                                bitmap.compress(Bitmap.CompressFormat.PNG, 100, zipOut)
                                zipOut.closeEntry()
                                exported++
                                manifestBuilder.appendLine("${entry.index}. [$entryFileName] ${entry.label}")
                            } finally {
                                if (!bitmap.isRecycled) bitmap.recycle()
                            }
                        } else {
                            failed++
                            manifestBuilder.appendLine(
                                "${entry.index}. [FAILED] ${entry.label} — ${bitmapResult.exceptionOrNull()?.message ?: "Error"}"
                            )
                        }

                        val done = exported + failed
                        onProgress(
                            ExportProgress(
                                completed = done,
                                total = total,
                                message = "Packing ZIP ($done / $total)"
                            )
                        )
                    }
                }

                currentCoroutineContext().ensureActive()
                zipOut.putNextEntry(ZipEntry("manifest.txt"))
                zipOut.write(manifestBuilder.toString().toByteArray(Charsets.UTF_8))
                zipOut.closeEntry()
            }

            Result.success(
                BulkExportResult(
                    exportedCount = exported,
                    failedCount = failed,
                    fileName = "QRSwift_Bulk_${total}.zip"
                )
            )
        } catch (e: kotlinx.coroutines.CancellationException) {
            throw e
        } catch (e: Throwable) {
            Result.failure(e)
        }
    }

    /**
     * Convenience wrapper that exports a bulk ZIP into scoped cacheDir/bulk_exports/
     * and returns a secure FileProvider URI for sharing or inspection.
     */
    suspend fun exportBulkZipToCache(
        entries: List<BulkEntry>,
        qrSizePx: Int = 512,
        errorCorrection: QrErrorCorrection = QrErrorCorrection.MEDIUM,
        onProgress: (ExportProgress) -> Unit = {}
    ): Result<BulkExportResult> = withContext(Dispatchers.IO) {
        val dir = File(context.cacheDir, BULK_EXPORTS_DIR).apply { if (!exists()) mkdirs() }
        val timestamp = SimpleDateFormat("yyyyMMdd_HHmmss", Locale.US).format(Date())
        val fileName = "QRSwift_Bulk_${entries.size}_${timestamp}.zip"
        val outFile = safeConfinedFile(dir, fileName)

        try {
            val streamResult = FileOutputStream(outFile).use { fos ->
                exportBulkZipToStream(
                    entries = entries,
                    outputStream = fos,
                    qrSizePx = qrSizePx,
                    errorCorrection = errorCorrection,
                    onProgress = onProgress
                )
            }
            streamResult.map { res ->
                val uri = FileProvider.getUriForFile(context, fileProviderAuthority, outFile)
                res.copy(shareUri = uri, fileName = fileName)
            }.onFailure {
                runCatching { outFile.delete() }
            }
        } catch (e: kotlinx.coroutines.CancellationException) {
            runCatching { outFile.delete() }
            throw e
        } catch (t: Throwable) {
            runCatching { outFile.delete() }
            Result.failure(t)
        }
    }

    /**
     * Streams a standards-compliant, infinite-DPI multi-page A4 PDF 1.4 sheet
     * (3x4 grid = 12 vector QR cards per page). Draws crisp vector QR modules directly from
     * ZXing BitMatrix with horizontal run-length merging — zero bitmap RAM allocated per QR,
     * enabling fast, OOM-proof 500+ entry exports across all Android versions.
     */
    suspend fun exportBulkPdfToStream(
        entries: List<BulkEntry>,
        outputStream: OutputStream,
        errorCorrection: QrErrorCorrection = QrErrorCorrection.MEDIUM,
        onProgress: (ExportProgress) -> Unit = {}
    ): Result<BulkExportResult> = withContext(Dispatchers.IO) {
        try {
            val total = entries.size
            var exported = 0
            var failed = 0

            // Standard A4 dimensions in PDF points (72 dpi, origin at bottom-left)
            val pageWidth = 595f
            val pageHeight = 842f
            val marginX = 32f
            val topHeaderSpace = 58f
            val footerSpace = 34f
            val cols = 3
            val rows = 4
            val perPage = cols * rows
            val gapX = 14f
            val gapY = 14f

            val gridWidth = pageWidth - marginX * 2f
            val gridHeight = pageHeight - topHeaderSpace - footerSpace - 16f
            val cellWidth = (gridWidth - gapX * (cols - 1)) / cols
            val cellHeight = (gridHeight - gapY * (rows - 1)) / rows

            val pages = entries.chunked(perPage)
            val totalPages = pages.size.coerceAtLeast(1)

            // Object IDs:
            // 1: Catalog, 2: Pages, 3: Helvetica Regular, 4: Helvetica Bold
            // Per page p (0-based): pageObjId = 5 + p*2, contentObjId = 6 + p*2
            val pageObjIds = List(totalPages) { idx -> 5 + idx * 2 }
            val pageContentStreams = ArrayList<ByteArray>(totalPages)

            pages.forEachIndexed { pageIdx, pageEntries ->
                currentCoroutineContext().ensureActive()
                val sb = StringBuilder(32_768)

                // Page header
                sb.append("0.043 0.071 0.125 rg\n")
                sb.append("BT /F2 14 Tf %.2f %.2f Td (%s) Tj ET\n".format(
                    Locale.US, marginX, pageHeight - 30f, pdfEscape("BigBee Picker - Bulk Export")
                ))
                sb.append("0.392 0.455 0.545 rg\n")
                sb.append("BT /F1 9 Tf %.2f %.2f Td (%s) Tj ET\n".format(
                    Locale.US,
                    marginX,
                    pageHeight - 44f,
                    pdfEscape("Total: $total QR codes  |  Page ${pageIdx + 1} of $totalPages")
                ))

                pageEntries.forEachIndexed { slotIdx, entry ->
                    currentCoroutineContext().ensureActive()

                    val col = slotIdx % cols
                    val row = slotIdx / cols
                    val left = marginX + col * (cellWidth + gapX)
                    // Top of card in PDF bottom-left coordinates
                    val cardTop = pageHeight - topHeaderSpace - 8f - row * (cellHeight + gapY)
                    val cardBottom = cardTop - cellHeight

                    // Crisp card border
                    sb.append("0.796 0.835 0.882 RG 0.7 w\n")
                    sb.append("%.2f %.2f %.2f %.2f re S\n".format(
                        Locale.US, left, cardBottom, cellWidth, cellHeight
                    ))

                    val qrPadding = 10f
                    val labelSpace = 34f
                    val qrSize = minOf(cellWidth - qrPadding * 2f, cellHeight - qrPadding * 2f - labelSpace)
                    val qrLeft = left + (cellWidth - qrSize) / 2f
                    val qrTop = cardTop - qrPadding
                    val qrBottom = qrTop - qrSize

                    val matrixResult = qrEngine.encodeBitMatrix(
                        content = entry.content,
                        errorCorrection = errorCorrection,
                        marginModules = 1
                    )
                    val matrix = matrixResult.getOrNull()
                    if (matrix != null) {
                        val mWidth = matrix.width
                        val mHeight = matrix.height
                        val modW = qrSize / mWidth.toFloat()
                        val modH = qrSize / mHeight.toFloat()

                        // Draw black QR modules using horizontal run-length merging for compact crisp vector PDF
                        sb.append("0 0 0 rg\n")
                        for (my in 0 until mHeight) {
                            val pdfY = qrTop - (my + 1) * modH
                            var mx = 0
                            while (mx < mWidth) {
                                if (matrix[mx, my]) {
                                    val runStart = mx
                                    while (mx < mWidth && matrix[mx, my]) {
                                        mx++
                                    }
                                    val runW = (mx - runStart) * modW
                                    val pdfX = qrLeft + runStart * modW
                                    sb.append("%.2f %.2f %.2f %.2f re f\n".format(
                                        Locale.US, pdfX, pdfY, runW, modH + 0.05f
                                    ))
                                } else {
                                    mx++
                                }
                            }
                        }
                        exported++
                    } else {
                        failed++
                    }

                    // Index label
                    sb.append("0 0.4 1 rg\n")
                    sb.append("BT /F2 8.5 Tf %.2f %.2f Td (%s) Tj ET\n".format(
                        Locale.US, left + 10f, qrBottom - 12f, pdfEscape("#${entry.index}")
                    ))

                    // Safe printable caption
                    val safeCaption = toPdfPrintableAscii(entry.label, entry.index)
                    sb.append("0.118 0.161 0.231 rg\n")
                    sb.append("BT /F1 8 Tf %.2f %.2f Td (%s) Tj ET\n".format(
                        Locale.US, left + 10f, qrBottom - 24f, pdfEscape(safeCaption)
                    ))

                    val done = exported + failed
                    onProgress(
                        ExportProgress(
                            completed = done,
                            total = total,
                            message = "Rendering PDF ($done / $total)"
                        )
                    )
                }

                // Footer
                sb.append("0.392 0.455 0.545 rg\n")
                sb.append("BT /F1 8.5 Tf %.2f 16 Td (%s) Tj ET\n".format(
                    Locale.US, marginX, pdfEscape("Generated 100% offline with BigBee Picker")
                ))

                pageContentStreams.add(sb.toString().toByteArray(Charsets.ISO_8859_1))
            }

            // Write complete PDF 1.4 document with exact byte offsets in xref table
            val totalObjects = 4 + totalPages * 2
            val offsets = LongArray(totalObjects + 1)
            val buffered = BufferedOutputStream(outputStream)
            var bytesWritten = 0L

            fun writeBytes(data: ByteArray) {
                buffered.write(data)
                bytesWritten += data.size
            }

            fun writeAscii(text: String) {
                writeBytes(text.toByteArray(Charsets.ISO_8859_1))
            }

            fun beginObject(id: Int) {
                offsets[id] = bytesWritten
                writeAscii("$id 0 obj\n")
            }

            fun endObject() {
                writeAscii("endobj\n")
            }

            writeAscii("%PDF-1.4\n%\u00E2\u00E3\u00CF\u00D3\n")

            // 1: Catalog
            beginObject(1)
            writeAscii("<< /Type /Catalog /Pages 2 0 R >>\n")
            endObject()

            // 2: Pages
            beginObject(2)
            val kidsRef = pageObjIds.joinToString(" ") { "$it 0 R" }
            writeAscii("<< /Type /Pages /Kids [ $kidsRef ] /Count $totalPages >>\n")
            endObject()

            // 3: Helvetica
            beginObject(3)
            writeAscii("<< /Type /Font /Subtype /Type1 /BaseFont /Helvetica >>\n")
            endObject()

            // 4: Helvetica-Bold
            beginObject(4)
            writeAscii("<< /Type /Font /Subtype /Type1 /BaseFont /Helvetica-Bold >>\n")
            endObject()

            // Pages & Content Streams
            for (p in 0 until totalPages) {
                val pageId = 5 + p * 2
                val contentId = 6 + p * 2
                val streamBytes = pageContentStreams[p]

                beginObject(pageId)
                writeAscii(
                    "<< /Type /Page /Parent 2 0 R /MediaBox [0 0 595 842] " +
                        "/Resources << /Font << /F1 3 0 R /F2 4 0 R >> >> " +
                        "/Contents $contentId 0 R >>\n"
                )
                endObject()

                beginObject(contentId)
                writeAscii("<< /Length ${streamBytes.size} >>\nstream\n")
                writeBytes(streamBytes)
                writeAscii("\nendstream\n")
                endObject()
            }

            // Cross-reference table
            val xrefOffset = bytesWritten
            writeAscii("xref\n0 ${totalObjects + 1}\n")
            writeAscii("0000000000 65535 f \n")
            for (id in 1..totalObjects) {
                writeAscii(String.format(Locale.US, "%010d 00000 n \n", offsets[id]))
            }

            // Trailer
            writeAscii("trailer\n<< /Size ${totalObjects + 1} /Root 1 0 R >>\n")
            writeAscii("startxref\n$xrefOffset\n%%EOF\n")
            buffered.flush()

            Result.success(
                BulkExportResult(
                    exportedCount = exported,
                    failedCount = failed,
                    fileName = "QRSwift_Bulk_${total}.pdf"
                )
            )
        } catch (e: kotlinx.coroutines.CancellationException) {
            throw e
        } catch (e: Throwable) {
            Result.failure(e)
        }
    }

    private fun pdfEscape(text: String): String {
        val sb = StringBuilder(text.length + 8)
        for (ch in text) {
            when (ch) {
                '\\' -> sb.append("\\\\")
                '(' -> sb.append("\\(")
                ')' -> sb.append("\\)")
                '\n', '\r', '\t' -> sb.append(' ')
                else -> if (ch.code in 32..126) sb.append(ch)
            }
        }
        return sb.toString()
    }

    private fun toPdfPrintableAscii(label: String, index: Int): String {
        val cleaned = label
            .replace("\n", " ")
            .filter { it.code in 32..126 }
            .trim()
            .take(26)
        return if (cleaned.isNotEmpty()) cleaned else "UTF-8 QR Item #$index"
    }

    /**
     * Convenience wrapper that exports a bulk PDF into scoped cacheDir/bulk_exports/
     * and returns a secure FileProvider URI for sharing.
     */
    suspend fun exportBulkPdfToCache(
        entries: List<BulkEntry>,
        errorCorrection: QrErrorCorrection = QrErrorCorrection.MEDIUM,
        onProgress: (ExportProgress) -> Unit = {}
    ): Result<BulkExportResult> = withContext(Dispatchers.IO) {
        val dir = File(context.cacheDir, BULK_EXPORTS_DIR).apply { if (!exists()) mkdirs() }
        val timestamp = SimpleDateFormat("yyyyMMdd_HHmmss", Locale.US).format(Date())
        val fileName = "QRSwift_Bulk_${entries.size}_${timestamp}.pdf"
        val outFile = safeConfinedFile(dir, fileName)

        try {
            val streamResult = FileOutputStream(outFile).use { fos ->
                exportBulkPdfToStream(
                    entries = entries,
                    outputStream = fos,
                    errorCorrection = errorCorrection,
                    onProgress = onProgress
                )
            }
            streamResult.map { res ->
                val uri = FileProvider.getUriForFile(context, fileProviderAuthority, outFile)
                res.copy(shareUri = uri, fileName = fileName)
            }.onFailure {
                runCatching { outFile.delete() }
            }
        } catch (e: kotlinx.coroutines.CancellationException) {
            runCatching { outFile.delete() }
            throw e
        } catch (t: Throwable) {
            runCatching { outFile.delete() }
            Result.failure(t)
        }
    }

    /**
     * Enforces canonical directory confinement to prevent path traversal attacks.
     */
    private fun safeConfinedFile(baseDir: File, fileName: String): File {
        val safeName = fileName.replace("/", "_").replace("\\", "_").replace("..", "_")
        val canonicalBase = baseDir.canonicalFile
        val target = File(canonicalBase, safeName).canonicalFile
        val basePrefix = canonicalBase.path + File.separator
        if (!target.path.startsWith(basePrefix)) {
            throw SecurityException("Resolved export path escapes confined directory.")
        }
        return target
    }
}
