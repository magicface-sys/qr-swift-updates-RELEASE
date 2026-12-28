package com.example.domain.qr

import android.content.Context
import android.net.Uri
import android.util.Xml
import androidx.core.content.FileProvider
import com.example.data.local.HistoryEntity
import com.example.data.local.HistorySource
import com.example.security.SecurityMonitorEngine
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.xmlpull.v1.XmlPullParser
import java.io.BufferedOutputStream
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.FileOutputStream
import java.io.InputStream
import java.io.OutputStream
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.zip.ZipEntry
import java.util.zip.ZipInputStream
import java.util.zip.ZipOutputStream

data class TransferQrRecord(
    val content: String,
    val contentType: String = QrContentClassifier.classify(content).type.name,
    val source: String = HistorySource.GENERATED.name,
    val timestamp: Long = System.currentTimeMillis()
)

data class DataImportResult(
    val records: List<TransferQrRecord>,
    val skippedDuplicates: Int,
    val skippedInvalid: Int,
    val detectedFormat: String
)

data class DataExportArtifact(
    val fileName: String,
    val mimeType: String,
    val recordCount: Int,
    val shareUri: Uri? = null
)

/**
 * Pure-Kotlin high-accuracy Import & Export manager for BigBee Picker v2.0.0.
 * Supports RFC 4180 CSV (UTF-8 BOM), native OpenXML Excel (.xlsx) read & write,
 * TXT import, vector A4 PDF export, and high-res PNG ZIP archive export.
 */
class QrDataTransferManager(
    private val context: Context,
    private val qrExportManager: QrExportManager
) {

    companion object {
        private const val TRANSFER_DIR = "qr_transfers"
        private const val MAX_FILE_BYTES = 5 * 1024 * 1024
        private const val MAX_UNCOMPRESSED_XML_BYTES = 10 * 1024 * 1024
        private const val MAX_RECORDS = 2000

        private val HEADER_NAMES = setOf(
            "content", "qr_content", "text", "url", "link", "value", "data", "qr"
        )

        /**
         * Exports records to RFC 4180 UTF-8 CSV (with UTF-8 BOM for native Excel Hindi/Urdu/Emoji fidelity).
         */
        fun encodeCsvBytes(records: List<TransferQrRecord>): ByteArray {
            val sb = StringBuilder(records.size * 64 + 64)
            // UTF-8 BOM ensures Excel opens multilingual UTF-8 without mojibake
            sb.append('\uFEFF')
            sb.append("content,type,source,timestamp\r\n")
            records.forEach { rec ->
                // Neutralize spreadsheet formula injection (=, +, -, @) in text a scanned QR could control.
                sb.append(csvEscape(neutralizeFormula(rec.content)))
                sb.append(',')
                sb.append(csvEscape(neutralizeFormula(rec.contentType)))
                sb.append(',')
                sb.append(csvEscape(neutralizeFormula(rec.source)))
                sb.append(',')
                sb.append(rec.timestamp)
                sb.append("\r\n")
            }
            return sb.toString().toByteArray(Charsets.UTF_8)
        }

        /**
         * Parses RFC 4180 CSV into TransferQrRecords while preserving multiline text, quotes, and Unicode.
         */
        fun decodeCsv(rawCsv: String, skipDuplicates: Boolean = true): DataImportResult {
            val cleaned = rawCsv.removePrefix("\uFEFF")
                .replace("\r\n", "\n")
                .replace("\r", "\n")

            val rows = mutableListOf<List<String>>()
            val currentRow = mutableListOf<String>()
            val currentCell = StringBuilder()
            var inQuotes = false
            var i = 0
            while (i < cleaned.length) {
                val ch = cleaned[i]
                if (inQuotes) {
                    if (ch == '"') {
                        if (i + 1 < cleaned.length && cleaned[i + 1] == '"') {
                            currentCell.append('"')
                            i += 2
                            continue
                        } else {
                            inQuotes = false
                        }
                    } else {
                        currentCell.append(ch)
                    }
                } else {
                    when (ch) {
                        '"' -> if (currentCell.isEmpty()) inQuotes = true else currentCell.append(ch)
                        ',' -> {
                            currentRow.add(currentCell.toString())
                            currentCell.clear()
                        }
                        '\n' -> {
                            currentRow.add(currentCell.toString())
                            currentCell.clear()
                            rows.add(currentRow.toList())
                            currentRow.clear()
                        }
                        else -> currentCell.append(ch)
                    }
                }
                i++
            }
            if (currentCell.isNotEmpty() || currentRow.isNotEmpty()) {
                currentRow.add(currentCell.toString())
                rows.add(currentRow.toList())
            }

            return buildRecordsFromTable(rows, skipDuplicates, "CSV")
        }

        /**
         * Generates a standards-compliant OpenXML Excel (.xlsx) workbook with inline UTF-8 strings.
         * Opens natively in Microsoft Excel, Google Sheets, and LibreOffice Calc with zero external dependencies.
         */
        fun encodeXlsxBytes(records: List<TransferQrRecord>): ByteArray {
            val baos = ByteArrayOutputStream(8192)
            ZipOutputStream(BufferedOutputStream(baos)).use { zip ->
                writeZipUtf8(zip, "[Content_Types].xml", CONTENT_TYPES_XML)
                writeZipUtf8(zip, "_rels/.rels", ROOT_RELS_XML)
                writeZipUtf8(zip, "xl/workbook.xml", WORKBOOK_XML)
                writeZipUtf8(zip, "xl/_rels/workbook.xml.rels", WORKBOOK_RELS_XML)
                writeZipUtf8(zip, "xl/styles.xml", STYLES_XML)
                writeZipUtf8(zip, "xl/worksheets/sheet1.xml", buildWorksheetXml(records))
            }
            return baos.toByteArray()
        }

        /**
         * Safely decodes an OpenXML Excel (.xlsx) file supporting both sharedStrings and inlineStr cells.
         * Enforces strict entry size caps (zip-bomb protection) and disables external XML entities.
         */
        fun decodeXlsxBytes(bytes: ByteArray, skipDuplicates: Boolean = true): Result<DataImportResult> {
            return runCatching {
                if (bytes.size > MAX_FILE_BYTES) {
                    throw IllegalArgumentException("Excel file exceeds maximum 5 MB limit.")
                }
                var sharedStringsBytes: ByteArray? = null
                var firstSheetBytes: ByteArray? = null

                ZipInputStream(ByteArrayInputStream(bytes)).use { zis ->
                    var totalUncompressed = 0L
                    var entry = zis.nextEntry
                    while (entry != null) {
                        val name = entry.name.lowercase(Locale.US)
                        if (!entry.isDirectory && (
                                name == "xl/sharedstrings.xml" ||
                                    name == "xl/worksheets/sheet1.xml" ||
                                    (firstSheetBytes == null && name.startsWith("xl/worksheets/sheet") && name.endsWith(".xml"))
                                )
                        ) {
                            val entryBytes = readBoundedEntry(zis, MAX_UNCOMPRESSED_XML_BYTES - totalUncompressed.toInt())
                            totalUncompressed += entryBytes.size
                            if (totalUncompressed > MAX_UNCOMPRESSED_XML_BYTES) {
                                throw IllegalArgumentException("Uncompressed spreadsheet exceeds safe size limit.")
                            }
                            if (name == "xl/sharedstrings.xml") {
                                sharedStringsBytes = entryBytes
                            } else if (name == "xl/worksheets/sheet1.xml" || firstSheetBytes == null) {
                                firstSheetBytes = entryBytes
                            }
                        }
                        zis.closeEntry()
                        entry = zis.nextEntry
                    }
                }

                val sheetBytes = firstSheetBytes
                    ?: throw IllegalArgumentException("No worksheet found inside the .xlsx workbook.")

                val sharedStrings = sharedStringsBytes?.let { parseSharedStringsXml(it) } ?: emptyList()
                val tableRows = parseWorksheetXml(sheetBytes, sharedStrings)
                buildRecordsFromTable(tableRows, skipDuplicates, "Excel (.xlsx)")
            }
        }

        private fun buildRecordsFromTable(
            rows: List<List<String>>,
            skipDuplicates: Boolean,
            formatLabel: String
        ): DataImportResult {
            var startIdx = 0
            if (rows.isNotEmpty()) {
                val firstCell = rows.first().firstOrNull()?.trim()?.lowercase(Locale.US).orEmpty()
                if (firstCell in HEADER_NAMES) {
                    startIdx = 1
                }
            }

            val seen = HashSet<String>()
            val results = mutableListOf<TransferQrRecord>()
            var duplicates = 0
            var invalid = 0

            for (row in rows.drop(startIdx)) {
                val content = restoreNeutralized(row.getOrNull(0)?.trim().orEmpty())
                if (content.isEmpty()) continue

                if (content.contains('\u0000') ||
                    QrContentClassifier.utf8ByteLength(content) > QrContentClassifier.MAX_QR_UTF8_BYTES
                ) {
                    invalid++
                    continue
                }

                if (!seen.add(content)) {
                    duplicates++
                    if (skipDuplicates) continue
                }

                if (results.size >= MAX_RECORDS) break

                val rawType = row.getOrNull(1)?.trim().orEmpty()
                val resolvedType = QrContentType.entries.firstOrNull { it.name.equals(rawType, ignoreCase = true) }?.name
                    ?: QrContentClassifier.classify(content).type.name

                val rawSource = row.getOrNull(2)?.trim().orEmpty()
                val resolvedSource = HistorySource.entries.firstOrNull { it.name.equals(rawSource, ignoreCase = true) }?.name
                    ?: HistorySource.GENERATED.name

                val parsedTimestamp = row.getOrNull(3)?.trim()?.toLongOrNull()
                    ?.takeIf { it > 0L }
                    ?: System.currentTimeMillis()

                results.add(
                    TransferQrRecord(
                        content = content,
                        contentType = resolvedType,
                        source = resolvedSource,
                        timestamp = parsedTimestamp
                    )
                )
            }

            return DataImportResult(
                records = results,
                skippedDuplicates = duplicates,
                skippedInvalid = invalid,
                detectedFormat = formatLabel
            )
        }

        private fun parseSharedStringsXml(xmlBytes: ByteArray): List<String> {
            val strings = mutableListOf<String>()
            val parser = Xml.newPullParser()
            parser.setFeature(XmlPullParser.FEATURE_PROCESS_NAMESPACES, false)
            parser.setInput(ByteArrayInputStream(xmlBytes), "UTF-8")

            var inSi = false
            var inT = false
            val current = StringBuilder()
            var event = parser.eventType
            while (event != XmlPullParser.END_DOCUMENT) {
                when (event) {
                    XmlPullParser.START_TAG -> {
                        val tag = parser.name.substringAfter(':')
                        if (tag == "si") {
                            inSi = true
                            current.clear()
                        } else if (inSi && tag == "t") {
                            inT = true
                        }
                    }
                    XmlPullParser.TEXT -> {
                        if (inSi && inT) {
                            current.append(parser.text ?: "")
                        }
                    }
                    XmlPullParser.END_TAG -> {
                        val tag = parser.name.substringAfter(':')
                        if (tag == "t") {
                            inT = false
                        } else if (tag == "si") {
                            inSi = false
                            strings.add(current.toString())
                        }
                    }
                }
                event = parser.next()
            }
            return strings
        }

        private fun parseWorksheetXml(
            xmlBytes: ByteArray,
            sharedStrings: List<String>
        ): List<List<String>> {
            val rows = mutableListOf<List<String>>()
            val parser = Xml.newPullParser()
            parser.setFeature(XmlPullParser.FEATURE_PROCESS_NAMESPACES, false)
            parser.setInput(ByteArrayInputStream(xmlBytes), "UTF-8")

            var currentRow = mutableListOf<String>()
            var inRow = false
            var inCell = false
            var cellType = ""
            var cellColIndex = -1
            var inValueTag = false
            var inInlineTextTag = false
            val cellBuffer = StringBuilder()

            var event = parser.eventType
            while (event != XmlPullParser.END_DOCUMENT) {
                when (event) {
                    XmlPullParser.START_TAG -> {
                        val tag = parser.name.substringAfter(':')
                        when (tag) {
                            "row" -> {
                                inRow = true
                                currentRow = mutableListOf()
                            }
                            "c" -> if (inRow) {
                                inCell = true
                                cellType = parser.getAttributeValue(null, "t").orEmpty()
                                val ref = parser.getAttributeValue(null, "r").orEmpty()
                                cellColIndex = parseColumnIndex(ref)
                                cellBuffer.clear()
                            }
                            "v" -> if (inCell) inValueTag = true
                            "t" -> if (inCell) inInlineTextTag = true
                        }
                    }
                    XmlPullParser.TEXT -> {
                        if (inCell && (inValueTag || inInlineTextTag)) {
                            cellBuffer.append(parser.text ?: "")
                        }
                    }
                    XmlPullParser.END_TAG -> {
                        val tag = parser.name.substringAfter(':')
                        when (tag) {
                            "v" -> inValueTag = false
                            "t" -> inInlineTextTag = false
                            "c" -> if (inCell) {
                                val rawValue = cellBuffer.toString()
                                val resolved = when (cellType) {
                                    "s" -> rawValue.trim().toIntOrNull()?.let { idx ->
                                        sharedStrings.getOrNull(idx).orEmpty()
                                    }.orEmpty()
                                    else -> rawValue
                                }
                                if (cellColIndex >= 0) {
                                    while (currentRow.size < cellColIndex) {
                                        currentRow.add("")
                                    }
                                    if (cellColIndex < currentRow.size) {
                                        currentRow[cellColIndex] = resolved
                                    } else {
                                        currentRow.add(resolved)
                                    }
                                } else {
                                    currentRow.add(resolved)
                                }
                                inCell = false
                            }
                            "row" -> if (inRow) {
                                if (currentRow.any { it.isNotBlank() }) {
                                    rows.add(currentRow)
                                }
                                inRow = false
                                if (rows.size > MAX_RECORDS + 5) break
                            }
                        }
                    }
                }
                event = parser.next()
            }
            return rows
        }

        private fun parseColumnIndex(cellRef: String): Int {
            if (cellRef.isEmpty()) return -1
            var col = 0
            var foundLetter = false
            for (ch in cellRef) {
                if (ch in 'A'..'Z') {
                    col = col * 26 + (ch - 'A' + 1)
                    foundLetter = true
                } else if (ch in 'a'..'z') {
                    col = col * 26 + (ch - 'a' + 1)
                    foundLetter = true
                } else {
                    break
                }
            }
            return if (foundLetter) col - 1 else -1
        }

        private fun buildWorksheetXml(records: List<TransferQrRecord>): String {
            val sb = StringBuilder(records.size * 180 + 512)
            sb.append("<?xml version=\"1.0\" encoding=\"UTF-8\" standalone=\"yes\"?>")
            sb.append("<worksheet xmlns=\"http://schemas.openxmlformats.org/spreadsheetml/2006/main\">")
            sb.append("<sheetData>")
            // Header row (row 1)
            sb.append("<row r=\"1\">")
            sb.append(inlineStringCell("A1", "content"))
            sb.append(inlineStringCell("B1", "type"))
            sb.append(inlineStringCell("C1", "source"))
            sb.append(inlineStringCell("D1", "timestamp"))
            sb.append("</row>")

            records.forEachIndexed { idx, rec ->
                val rowNum = idx + 2
                sb.append("<row r=\"").append(rowNum).append("\">")
                sb.append(inlineStringCell("A$rowNum", rec.content))
                sb.append(inlineStringCell("B$rowNum", rec.contentType))
                sb.append(inlineStringCell("C$rowNum", rec.source))
                sb.append("<c r=\"D").append(rowNum).append("\"><v>").append(rec.timestamp).append("</v></c>")
                sb.append("</row>")
            }
            sb.append("</sheetData></worksheet>")
            return sb.toString()
        }

        private fun inlineStringCell(ref: String, value: String): String {
            val escaped = xmlEscape(value)
            return "<c r=\"$ref\" t=\"inlineStr\"><is><t xml:space=\"preserve\">$escaped</t></is></c>"
        }

        private fun xmlEscape(text: String): String {
            val sb = StringBuilder(text.length + 16)
            for (ch in text) {
                val code = ch.code
                val validXmlChar = code == 0x9 || code == 0xA || code == 0xD ||
                    (code in 0x20..0xD7FF) || (code in 0xE000..0xFFFD)
                if (!validXmlChar) continue
                when (ch) {
                    '&' -> sb.append("&amp;")
                    '<' -> sb.append("&lt;")
                    '>' -> sb.append("&gt;")
                    '"' -> sb.append("&quot;")
                    '\'' -> sb.append("&apos;")
                    else -> sb.append(ch)
                }
            }
            return sb.toString()
        }

        private fun neutralizeFormula(value: String): String =
            SecurityMonitorEngine.sanitizeSpreadsheetCell(value).first

        /** Reverses [neutralizeFormula] so exported files re-import with their original text. */
        private fun restoreNeutralized(value: String): String =
            if (value.length >= 2 && value[0] == '\'' && value[1] in "=+-@\t\r") value.substring(1) else value

        private fun csvEscape(value: String): String {
            val needsQuotes = value.any { it == ',' || it == '"' || it == '\n' || it == '\r' }
            return if (needsQuotes) {
                "\"${value.replace("\"", "\"\"")}\""
            } else {
                value
            }
        }

        private fun writeZipUtf8(zip: ZipOutputStream, entryName: String, content: String) {
            zip.putNextEntry(ZipEntry(entryName))
            zip.write(content.toByteArray(Charsets.UTF_8))
            zip.closeEntry()
        }

        private fun readBoundedEntry(input: InputStream, maxBytes: Int): ByteArray {
            val buffer = ByteArray(8192)
            val out = ByteArrayOutputStream()
            var total = 0
            while (true) {
                val read = input.read(buffer)
                if (read == -1) break
                total += read
                if (total > maxBytes) {
                    throw IllegalArgumentException("File exceeds safe size limit.")
                }
                out.write(buffer, 0, read)
            }
            return out.toByteArray()
        }

        private const val CONTENT_TYPES_XML = """<?xml version="1.0" encoding="UTF-8" standalone="yes"?>
<Types xmlns="http://schemas.openxmlformats.org/package/2006/content-types">
  <Default Extension="rels" ContentType="application/vnd.openxmlformats-package.relationships+xml"/>
  <Default Extension="xml" ContentType="application/xml"/>
  <Override PartName="/xl/workbook.xml" ContentType="application/vnd.openxmlformats-officedocument.spreadsheetml.sheet.main+xml"/>
  <Override PartName="/xl/worksheets/sheet1.xml" ContentType="application/vnd.openxmlformats-officedocument.spreadsheetml.worksheet+xml"/>
  <Override PartName="/xl/styles.xml" ContentType="application/vnd.openxmlformats-officedocument.spreadsheetml.styles+xml"/>
</Types>"""

        private const val ROOT_RELS_XML = """<?xml version="1.0" encoding="UTF-8" standalone="yes"?>
<Relationships xmlns="http://schemas.openxmlformats.org/package/2006/relationships">
  <Relationship Id="rId1" Type="http://schemas.openxmlformats.org/officeDocument/2006/relationships/officeDocument" Target="xl/workbook.xml"/>
</Relationships>"""

        private const val WORKBOOK_XML = """<?xml version="1.0" encoding="UTF-8" standalone="yes"?>
<workbook xmlns="http://schemas.openxmlformats.org/spreadsheetml/2006/main" xmlns:r="http://schemas.openxmlformats.org/officeDocument/2006/relationships">
  <sheets>
    <sheet name="Switz Data" sheetId="1" r:id="rId1"/>
  </sheets>
</workbook>"""

        private const val WORKBOOK_RELS_XML = """<?xml version="1.0" encoding="UTF-8" standalone="yes"?>
<Relationships xmlns="http://schemas.openxmlformats.org/package/2006/relationships">
  <Relationship Id="rId1" Type="http://schemas.openxmlformats.org/officeDocument/2006/relationships/worksheet" Target="worksheets/sheet1.xml"/>
  <Relationship Id="rId2" Type="http://schemas.openxmlformats.org/officeDocument/2006/relationships/styles" Target="styles.xml"/>
</Relationships>"""

        private const val STYLES_XML = """<?xml version="1.0" encoding="UTF-8" standalone="yes"?>
<styleSheet xmlns="http://schemas.openxmlformats.org/spreadsheetml/2006/main">
  <fonts count="1"><font><sz val="11"/><name val="Calibri"/></font></fonts>
  <fills count="1"><fill><patternFill patternType="none"/></fill></fills>
  <borders count="1"><border/></borders>
  <cellXfs count="1"><xf fontId="0" fillId="0" borderId="0"/></cellXfs>
</styleSheet>"""
    }

    private val fileProviderAuthority: String
        get() = "${context.packageName}.fileprovider"

    suspend fun cleanupStaleTempFiles() = withContext(Dispatchers.IO) {
        val dir = File(context.cacheDir, TRANSFER_DIR)
        if (!dir.exists() || !dir.isDirectory) return@withContext
        val cutoff = System.currentTimeMillis() - 60 * 60 * 1000L
        dir.listFiles()?.forEach { file ->
            if (file.isFile && file.lastModified() < cutoff) {
                runCatching { file.delete() }
            }
        }
    }

    suspend fun importFromStream(
        inputStream: InputStream,
        fileNameHint: String = "",
        skipDuplicates: Boolean = true
    ): Result<DataImportResult> = withContext(Dispatchers.IO) {
        try {
            val rawBytes = inputStream.use { readBoundedEntry(it, MAX_FILE_BYTES) }
            val isZipMagic = rawBytes.size >= 4 &&
                rawBytes[0] == 0x50.toByte() &&
                rawBytes[1] == 0x4B.toByte() &&
                rawBytes[2] == 0x03.toByte() &&
                rawBytes[3] == 0x04.toByte()

            val lowerName = fileNameHint.lowercase(Locale.US)
            val result = when {
                isZipMagic || lowerName.endsWith(".xlsx") -> {
                    decodeXlsxBytes(rawBytes, skipDuplicates).getOrThrow()
                }
                lowerName.endsWith(".txt") -> {
                    val parsed = BulkInputParser.parseLines(
                        rawText = rawBytes.toString(Charsets.UTF_8).removePrefix("\uFEFF"),
                        skipDuplicates = skipDuplicates,
                        maxEntries = MAX_RECORDS
                    )
                    DataImportResult(
                        records = parsed.entries.map { entry ->
                            TransferQrRecord(
                                content = entry.content,
                                contentType = entry.contentType.name,
                                source = HistorySource.GENERATED.name
                            )
                        },
                        skippedDuplicates = parsed.duplicateCount,
                        skippedInvalid = parsed.errors.size,
                        detectedFormat = "TXT"
                    )
                }
                else -> {
                    decodeCsv(rawBytes.toString(Charsets.UTF_8), skipDuplicates)
                }
            }
            Result.success(result)
        } catch (e: kotlinx.coroutines.CancellationException) {
            throw e
        } catch (e: Throwable) {
            Result.failure(e)
        }
    }

    suspend fun exportCsvToStream(
        entities: List<HistoryEntity>,
        outputStream: OutputStream
    ): Result<DataExportArtifact> = withContext(Dispatchers.IO) {
        try {
            val records = entities.map { it.toTransferRecord() }
            val bytes = encodeCsvBytes(records)
            outputStream.write(bytes)
            outputStream.flush()
            Result.success(
                DataExportArtifact(
                    fileName = timestampedName("QRSwift_Data", "csv"),
                    mimeType = "text/csv",
                    recordCount = records.size
                )
            )
        } catch (e: kotlinx.coroutines.CancellationException) {
            throw e
        } catch (e: Throwable) {
            Result.failure(e)
        }
    }

    suspend fun exportXlsxToStream(
        entities: List<HistoryEntity>,
        outputStream: OutputStream
    ): Result<DataExportArtifact> = withContext(Dispatchers.IO) {
        try {
            val records = entities.map { it.toTransferRecord() }
            val bytes = encodeXlsxBytes(records)
            outputStream.write(bytes)
            outputStream.flush()
            Result.success(
                DataExportArtifact(
                    fileName = timestampedName("QRSwift_Data", "xlsx"),
                    mimeType = "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet",
                    recordCount = records.size
                )
            )
        } catch (e: kotlinx.coroutines.CancellationException) {
            throw e
        } catch (e: Throwable) {
            Result.failure(e)
        }
    }

    suspend fun exportPdfToStream(
        entities: List<HistoryEntity>,
        outputStream: OutputStream
    ): Result<DataExportArtifact> = withContext(Dispatchers.IO) {
        val bulkEntries = entities.toBulkEntries()
        qrExportManager.exportBulkPdfToStream(bulkEntries, outputStream).map { res ->
            DataExportArtifact(
                fileName = timestampedName("QRSwift_Data", "pdf"),
                mimeType = "application/pdf",
                recordCount = res.exportedCount
            )
        }
    }

    suspend fun exportPngBundleToStream(
        entities: List<HistoryEntity>,
        outputStream: OutputStream
    ): Result<DataExportArtifact> = withContext(Dispatchers.IO) {
        val bulkEntries = entities.toBulkEntries()
        qrExportManager.exportBulkZipToStream(bulkEntries, outputStream).map { res ->
            DataExportArtifact(
                fileName = timestampedName("QRSwift_Images", "zip"),
                mimeType = "application/zip",
                recordCount = res.exportedCount
            )
        }
    }

    suspend fun createShareableExport(
        entities: List<HistoryEntity>,
        format: ExportDataFormat
    ): Result<DataExportArtifact> = withContext(Dispatchers.IO) {
        val dir = File(context.cacheDir, TRANSFER_DIR).apply { if (!exists()) mkdirs() }
        val fileName = timestampedName("QRSwift_Export", format.extension)
        val target = File(dir, fileName)
        try {
            val artifact = when (format) {
                ExportDataFormat.CSV -> {
                    FileOutputStream(target).use { exportCsvToStream(entities, it).getOrThrow() }
                }
                ExportDataFormat.EXCEL -> {
                    FileOutputStream(target).use { exportXlsxToStream(entities, it).getOrThrow() }
                }
                ExportDataFormat.PDF -> {
                    FileOutputStream(target).use { exportPdfToStream(entities, it).getOrThrow() }
                }
                ExportDataFormat.PNG_IMAGES -> {
                    FileOutputStream(target).use { exportPngBundleToStream(entities, it).getOrThrow() }
                }
            }
            val uri = FileProvider.getUriForFile(context, fileProviderAuthority, target)
            Result.success(artifact.copy(fileName = fileName, shareUri = uri))
        } catch (e: kotlinx.coroutines.CancellationException) {
            runCatching { target.delete() }
            throw e
        } catch (e: Throwable) {
            runCatching { target.delete() }
            Result.failure(e)
        }
    }

    private fun HistoryEntity.toTransferRecord() = TransferQrRecord(
        content = content,
        contentType = contentType,
        source = source,
        timestamp = createdAt
    )

    private fun List<HistoryEntity>.toBulkEntries(): List<BulkEntry> =
        mapIndexed { idx, entity ->
            BulkEntry(
                index = idx + 1,
                label = entity.content.lineSequence().firstOrNull()?.take(42).orEmpty(),
                content = entity.content,
                contentType = QrContentType.entries.firstOrNull { it.name == entity.contentType }
                    ?: QrContentType.TEXT
            )
        }

    private fun timestampedName(prefix: String, extension: String): String {
        val stamp = SimpleDateFormat("yyyyMMdd_HHmmss", Locale.US).format(Date())
        return "${prefix}_$stamp.$extension"
    }
}

enum class ExportDataFormat(
    val displayName: String,
    val description: String,
    val extension: String,
    val mimeType: String
) {
    CSV(
        displayName = "CSV (.csv)",
        description = "Universal UTF-8 spreadsheet table",
        extension = "csv",
        mimeType = "text/csv"
    ),
    EXCEL(
        displayName = "Excel (.xlsx)",
        description = "Native Excel & Google Sheets workbook",
        extension = "xlsx",
        mimeType = "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet"
    ),
    PDF(
        displayName = "PDF Sheet (.pdf)",
        description = "Printable vector A4 QR code cards",
        extension = "pdf",
        mimeType = "application/pdf"
    ),
    PNG_IMAGES(
        displayName = "PNG Images (.zip)",
        description = "High-resolution QR PNG images archive",
        extension = "zip",
        mimeType = "application/zip"
    )
}
