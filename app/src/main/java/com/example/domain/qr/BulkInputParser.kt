package com.example.domain.qr

import java.io.ByteArrayOutputStream
import java.io.InputStream

data class BulkEntry(
    val index: Int,
    val label: String,
    val content: String,
    val contentType: QrContentType
)

data class BulkEntryError(
    val lineNumber: Int,
    val preview: String,
    val reason: String
)

data class BulkParseResult(
    val entries: List<BulkEntry>,
    val duplicateCount: Int,
    val skippedEmptyCount: Int,
    val errors: List<BulkEntryError>,
    val totalRawRows: Int
)

object BulkInputParser {

    /** Maximum accepted TXT/CSV file size (5 MB) to protect memory against malformed uploads. */
    const val MAX_IMPORT_FILE_BYTES = 5 * 1024 * 1024

    /** Maximum entries supported per batch operation (well above 500-entry target). */
    const val MAX_BATCH_ENTRIES = 2000

    private val COMMON_CSV_HEADERS = setOf(
        "content", "text", "url", "link", "value", "data", "qr", "qr_content", "label", "name", "title"
    )

    /**
     * Safely reads an InputStream enforcing MAX_IMPORT_FILE_BYTES before decoding UTF-8.
     */
    fun readBoundedUtf8(inputStream: InputStream, maxBytes: Int = MAX_IMPORT_FILE_BYTES): Result<String> {
        return runCatching {
            val buffer = ByteArray(8192)
            val output = ByteArrayOutputStream()
            var totalRead = 0
            while (true) {
                val read = inputStream.read(buffer)
                if (read == -1) break
                totalRead += read
                if (totalRead > maxBytes) {
                    throw IllegalArgumentException(
                        "File exceeds maximum supported size of ${maxBytes / (1024 * 1024)} MB."
                    )
                }
                output.write(buffer, 0, read)
            }
            var text = output.toString(Charsets.UTF_8.name())
            // Strip UTF-8 BOM if present
            if (text.startsWith("\uFEFF")) {
                text = text.substring(1)
            }
            text
        }
    }

    /**
     * Parses line-by-line plain text (manual entry or .txt import).
     */
    fun parseLines(
        rawText: String,
        skipDuplicates: Boolean = true,
        maxEntries: Int = MAX_BATCH_ENTRIES
    ): BulkParseResult {
        val normalized = rawText.replace("\r\n", "\n").replace("\r", "\n")
        val rawLines = normalized.split("\n")
        return buildEntriesFromRawRows(
            rawRows = rawLines.mapIndexed { idx, line ->
                RawRow(lineNumber = idx + 1, label = "", content = line.trim())
            },
            skipDuplicates = skipDuplicates,
            maxEntries = maxEntries
        )
    }

    /**
     * Parses RFC 4180 CSV content.
     * Supports single-column CSV (content) or two+ column CSV (content, label) and automatically
     * skips a recognized header row (e.g., "content,label" or "url,name").
     */
    fun parseCsv(
        rawCsv: String,
        skipDuplicates: Boolean = true,
        maxEntries: Int = MAX_BATCH_ENTRIES
    ): BulkParseResult {
        val parsedRows = mutableListOf<Pair<Int, List<String>>>()
        val parseErrors = mutableListOf<BulkEntryError>()

        val normalized = rawCsv.replace("\r\n", "\n").replace("\r", "\n")
        val currentRow = mutableListOf<String>()
        val currentField = StringBuilder()
        var inQuotes = false
        var rowStartLine = 1
        var currentLine = 1
        var i = 0

        while (i < normalized.length) {
            val ch = normalized[i]
            if (inQuotes) {
                if (ch == '"') {
                    if (i + 1 < normalized.length && normalized[i + 1] == '"') {
                        currentField.append('"')
                        i += 2
                        continue
                    } else {
                        inQuotes = false
                    }
                } else {
                    if (ch == '\n') currentLine++
                    currentField.append(ch)
                }
            } else {
                when (ch) {
                    '"' -> {
                        if (currentField.isEmpty()) {
                            inQuotes = true
                        } else {
                            currentField.append(ch)
                        }
                    }
                    ',' -> {
                        currentRow.add(currentField.toString())
                        currentField.clear()
                    }
                    '\n' -> {
                        currentRow.add(currentField.toString())
                        currentField.clear()
                        parsedRows.add(rowStartLine to currentRow.toList())
                        currentRow.clear()
                        currentLine++
                        rowStartLine = currentLine
                    }
                    else -> currentField.append(ch)
                }
            }
            i++
        }

        if (inQuotes) {
            parseErrors.add(
                BulkEntryError(
                    lineNumber = rowStartLine,
                    preview = currentField.toString().take(48),
                    reason = "Unclosed quotation mark in CSV row."
                )
            )
        } else if (currentField.isNotEmpty() || currentRow.isNotEmpty()) {
            currentRow.add(currentField.toString())
            parsedRows.add(rowStartLine to currentRow.toList())
        }

        // Detect and skip header row if the first non-empty row matches standard header names
        var startIndex = 0
        if (parsedRows.isNotEmpty()) {
            val firstCells = parsedRows.first().second.map { it.trim().lowercase() }
            if (firstCells.isNotEmpty() && firstCells.first() in COMMON_CSV_HEADERS) {
                startIndex = 1
            }
        }

        val rawRows = parsedRows.drop(startIndex).map { (lineNum, cols) ->
            val primary = cols.getOrNull(0)?.trim().orEmpty()
            val label = cols.getOrNull(1)?.trim().orEmpty()
            RawRow(lineNumber = lineNum, label = label, content = primary)
        }

        val base = buildEntriesFromRawRows(
            rawRows = rawRows,
            skipDuplicates = skipDuplicates,
            maxEntries = maxEntries
        )
        return base.copy(errors = parseErrors + base.errors)
    }

    private data class RawRow(
        val lineNumber: Int,
        val label: String,
        val content: String
    )

    private fun buildEntriesFromRawRows(
        rawRows: List<RawRow>,
        skipDuplicates: Boolean,
        maxEntries: Int
    ): BulkParseResult {
        val entries = mutableListOf<BulkEntry>()
        val errors = mutableListOf<BulkEntryError>()
        val seen = HashSet<String>()
        var duplicateCount = 0
        var skippedEmpty = 0

        for (row in rawRows) {
            if (row.content.isEmpty()) {
                skippedEmpty++
                continue
            }

            if (row.content.contains('\u0000')) {
                errors.add(
                    BulkEntryError(
                        lineNumber = row.lineNumber,
                        preview = row.content.replace("\u0000", "").take(48),
                        reason = "Contains invalid null byte character."
                    )
                )
                continue
            }

            val utf8Bytes = QrContentClassifier.utf8ByteLength(row.content)
            if (utf8Bytes > QrContentClassifier.MAX_QR_UTF8_BYTES) {
                errors.add(
                    BulkEntryError(
                        lineNumber = row.lineNumber,
                        preview = row.content.take(48),
                        reason = "Exceeds QR limit ($utf8Bytes / ${QrContentClassifier.MAX_QR_UTF8_BYTES} UTF-8 bytes)."
                    )
                )
                continue
            }

            val isDuplicate = !seen.add(row.content)
            if (isDuplicate) {
                duplicateCount++
                if (skipDuplicates) {
                    continue
                }
            }

            if (entries.size >= maxEntries) {
                errors.add(
                    BulkEntryError(
                        lineNumber = row.lineNumber,
                        preview = row.content.take(48),
                        reason = "Maximum batch limit of $maxEntries entries reached."
                    )
                )
                break
            }

            val classification = QrContentClassifier.classify(row.content)
            val resolvedLabel = row.label.ifBlank {
                row.content.lineSequence().firstOrNull()?.take(42).orEmpty()
            }

            entries.add(
                BulkEntry(
                    index = entries.size + 1,
                    label = resolvedLabel,
                    content = row.content,
                    contentType = classification.type
                )
            )
        }

        return BulkParseResult(
            entries = entries,
            duplicateCount = duplicateCount,
            skippedEmptyCount = skippedEmpty,
            errors = errors,
            totalRawRows = rawRows.size
        )
    }
}
