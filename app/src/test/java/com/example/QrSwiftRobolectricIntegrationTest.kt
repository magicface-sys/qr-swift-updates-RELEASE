package com.example

import android.content.Context
import android.graphics.Bitmap
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.example.data.local.AppDatabase
import com.example.data.local.HistoryRepository
import com.example.data.local.HistorySource
import com.example.domain.qr.BulkEntry
import com.example.domain.qr.QrCodeEngine
import com.example.domain.qr.QrContentClassifier
import com.example.domain.qr.QrContentType
import com.example.domain.qr.QrErrorCorrection
import com.example.domain.qr.QrExportManager
import com.example.ui.scanner.ScannerViewModel
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.async
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.util.zip.ZipInputStream

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class QrSwiftRobolectricIntegrationTest {

    private lateinit var context: Context
    private lateinit var database: AppDatabase
    private lateinit var historyRepository: HistoryRepository
    private lateinit var qrEngine: QrCodeEngine
    private lateinit var exportManager: QrExportManager

    @Before
    fun setUp() {
        context = ApplicationProvider.getApplicationContext()
        database = Room.inMemoryDatabaseBuilder(context, AppDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        historyRepository = HistoryRepository(database.historyDao())
        qrEngine = QrCodeEngine()
        exportManager = QrExportManager(context, qrEngine)
    }

    @After
    fun tearDown() {
        database.close()
    }

    @Test
    fun `encode and decode simple text url hindi urdu emoji multiline and long text`() {
        val payloads = listOf(
            "Hello QR Swift",
            "https://example.org/docs/qr-swift?mode=offline&version=1",
            "नमस्ते दुनिया — क्यूआर स्विफ्ट",
            "خوش آمدید — کیو آر سوئفٹ",
            "Line 1 🚀✨\n  Indented Line 2 🔥\nLine 3 — UTF-8 ✅",
            "Long payload test: " + "QRSwiftOffline1234567890-".repeat(45)
        )

        payloads.forEach { expected ->
            val encoded = qrEngine.generateQrBitmap(
                content = expected,
                sizePx = 512,
                errorCorrection = QrErrorCorrection.MEDIUM
            )
            assertTrue("Encoding failed for: $expected", encoded.isSuccess)
            val bitmap = encoded.getOrThrow()
            try {
                val decoded = qrEngine.decodeFromBitmap(bitmap)
                assertTrue("Decoding failed for: $expected", decoded.isSuccess)
                assertEquals(expected, decoded.getOrThrow())
            } finally {
                bitmap.recycle()
            }
        }
    }

    @Test
    fun `invalid empty and oversized inputs fail cleanly without crashing`() {
        assertTrue(qrEngine.generateQrBitmap("").isFailure)

        val oversized = "X".repeat(QrContentClassifier.MAX_QR_UTF8_BYTES + 1)
        val result = qrEngine.generateQrBitmap(oversized)
        assertTrue(result.isFailure)

        // Blank white image contains no QR code
        val blank = Bitmap.createBitmap(256, 256, Bitmap.Config.ARGB_8888)
        try {
            assertTrue(qrEngine.decodeFromBitmap(blank).isFailure)
        } finally {
            blank.recycle()
        }
    }

    @Test
    fun `gallery decoder safely downscales oversized bitmap and decodes qr`() {
        val content = "Gallery Downscale Test — नमस्ते 🚀"
        val largeBitmap = qrEngine.generateQrBitmap(content, sizePx = 1800).getOrThrow()
        try {
            val decoded = qrEngine.decodeFromBitmap(largeBitmap)
            assertTrue(decoded.isSuccess)
            assertEquals(content, decoded.getOrThrow())
        } finally {
            largeBitmap.recycle()
        }
    }

    @Test
    fun `bulk zip export handles 500 entries safely without path traversal`() = runTest {
        val entries = (1..500).map { i ->
            BulkEntry(
                index = i,
                label = if (i % 50 == 0) "../evil/$i" else "item-$i",
                content = when (i % 4) {
                    0 -> "https://example.com/qr/$i"
                    1 -> "नमस्ते #$i"
                    2 -> "خوش آمدید #$i"
                    else -> "Batch entry #$i ✨"
                },
                contentType = if (i % 4 == 0) QrContentType.URL else QrContentType.TEXT
            )
        }

        val zipBytes = ByteArrayOutputStream()
        var lastCompleted = 0
        val exportResult = exportManager.exportBulkZipToStream(
            entries = entries,
            outputStream = zipBytes,
            qrSizePx = 160,
            onProgress = { progress -> lastCompleted = progress.completed }
        )

        assertTrue("ZIP export failed: ${exportResult.exceptionOrNull()}", exportResult.isSuccess)
        val summary = exportResult.getOrThrow()
        assertEquals(500, summary.exportedCount)
        assertEquals(0, summary.failedCount)
        assertEquals(500, lastCompleted)

        // Inspect generated ZIP archive
        val names = mutableListOf<String>()
        var pngHeaderValidCount = 0
        ZipInputStream(ByteArrayInputStream(zipBytes.toByteArray())).use { zis ->
            while (true) {
                val entry = zis.nextEntry ?: break
                names.add(entry.name)
                assertFalse("Path traversal detected in ZIP entry: ${entry.name}", entry.name.contains(".."))
                assertFalse("Directory separator detected in ZIP entry: ${entry.name}", entry.name.contains("/"))
                if (entry.name.endsWith(".png")) {
                    val header = ByteArray(4)
                    val read = zis.read(header)
                    if (read == 4 && header[0] == 0x89.toByte() && header[1] == 0x50.toByte()) {
                        pngHeaderValidCount++
                    }
                }
                zis.closeEntry()
            }
        }

        assertEquals(501, names.size) // 500 PNGs + manifest.txt
        assertEquals(500, pngHeaderValidCount)
        assertTrue("manifest.txt" in names)
    }

    @Test
    fun `bulk pdf export renders 500 entries into valid multipage pdf`() = runTest {
        val entries = (1..500).map { i ->
            BulkEntry(
                index = i,
                label = "Asset #$i",
                content = "https://example.org/asset/$i",
                contentType = QrContentType.URL
            )
        }

        val pdfBytes = ByteArrayOutputStream()
        val exportResult = exportManager.exportBulkPdfToStream(
            entries = entries,
            outputStream = pdfBytes
        )

        assertTrue("PDF export failed: ${exportResult.exceptionOrNull()}", exportResult.isSuccess)
        val summary = exportResult.getOrThrow()
        assertEquals(500, summary.exportedCount)
        assertEquals(0, summary.failedCount)

        val bytes = pdfBytes.toByteArray()
        assertTrue("PDF output should be substantial", bytes.size > 10_000)
        val pdfText = String(bytes, Charsets.ISO_8859_1)
        assertTrue("Missing PDF 1.4 header", pdfText.startsWith("%PDF-1.4"))
        assertTrue("Expected 42 A4 pages for 500 QRs (12 per page)", pdfText.contains("/Count 42"))
        assertTrue("Missing PDF %%EOF trailer", pdfText.trimEnd().endsWith("%%EOF"))
    }

    @Test
    fun `bulk export supports mid-flight coroutine cancellation`() = runTest {
        val entries = (1..500).map { i ->
            BulkEntry(i, "item-$i", "https://example.org/cancel/$i", QrContentType.URL)
        }

        val out = ByteArrayOutputStream()
        var cancelledAt = -1
        val deferred = async {
            exportManager.exportBulkZipToStream(
                entries = entries,
                outputStream = out,
                qrSizePx = 160,
                onProgress = { progress ->
                    if (progress.completed >= 5 && cancelledAt == -1) {
                        cancelledAt = progress.completed
                        throw CancellationException("User cancelled")
                    }
                }
            )
        }

        val outcome = runCatching { deferred.await() }
        assertTrue(cancelledAt in 5..50)
        assertTrue(outcome.isFailure || outcome.getOrNull()?.isFailure == true)
    }

    @Test
    fun `room history persists entries supports delete and clear all`() = runTest {
        val id1 = historyRepository.saveEntry("https://example.com", HistorySource.SCANNED_CAMERA, 1000L)
        val id2 = historyRepository.saveEntry("नमस्ते", HistorySource.SCANNED_GALLERY, 2000L)
        val id3 = historyRepository.saveEntry("خوش آمدید", HistorySource.GENERATED, 3000L)

        val all = historyRepository.observeHistory().first()
        assertEquals(3, all.size)
        // Descending order by createdAt
        assertEquals(id3, all[0].id)
        assertEquals(id2, all[1].id)
        assertEquals(id1, all[2].id)

        historyRepository.deleteById(id2)
        val afterDelete = historyRepository.observeHistory().first()
        assertEquals(2, afterDelete.size)
        assertFalse(afterDelete.any { it.id == id2 })

        historyRepository.clearAll()
        val afterClear = historyRepository.observeHistory().first()
        assertTrue(afterClear.isEmpty())
    }

    @Test
    fun `getAllForExport and getAllContents return all records beyond 500 row UI limit`() = runTest {
        val total = 625
        val dao = database.historyDao()
        for (i in 1..total) {
            dao.insert(
                com.example.data.local.HistoryEntity(
                    content = "record-$i",
                    contentType = "TEXT",
                    source = HistorySource.GENERATED.name,
                    createdAt = if (i <= 10) 5_000L else i.toLong() * 100L, // tie-break test on createdAt
                    title = "",
                    isFavorite = false,
                    barcodeFormat = "QR_CODE"
                )
            )
        }

        // UI Flow remains capped at 500 rows
        assertEquals(500, historyRepository.observeHistory().first().size)
        assertEquals(total, historyRepository.observeCount().first())

        // Complete export pagination returns all 625 unique rows (even with tied timestamps)
        val exported = historyRepository.getAllForExport(pageSize = 200)
        assertEquals(total, exported.size)
        assertEquals(total, exported.map { it.content }.toSet().size)

        // Duplicate-detection set covers records older than 500
        val contents = historyRepository.getAllContents()
        assertEquals(total, contents.size)
        assertTrue(contents.contains("record-1"))
        assertTrue(contents.contains("record-$total"))
    }

    @Test
    fun `scanner viewmodel prevents rapid duplicate scans`() = runTest {
        val vm = ScannerViewModel(qrEngine, historyRepository)
        vm.onCameraQrDetected("https://example.com/same", nowMillis = 10_000L)
        assertNotNull(vm.uiState.value.activeResult)

        // Dismiss sheet and immediately receive same QR within cooldown window
        vm.dismissResult()
        vm.onCameraQrDetected("https://example.com/same", nowMillis = 11_000L)
        assertTrue(vm.uiState.value.duplicateSuppressedNotice)
        assertEquals(null, vm.uiState.value.activeResult)

        // After cooldown elapses, scanning the same QR opens again
        vm.onCameraQrDetected("https://example.com/same", nowMillis = 15_000L)
        assertNotNull(vm.uiState.value.activeResult)
    }
}
