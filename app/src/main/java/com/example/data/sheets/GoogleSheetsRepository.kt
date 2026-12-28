package com.example.data.sheets

import com.example.BuildConfig
import com.example.data.local.HistoryEntity
import com.example.security.SecurityMonitorEngine
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONArray
import org.json.JSONObject
import java.net.URLEncoder
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.TimeZone
import java.util.concurrent.TimeUnit

/**
 * Direct HTTPS client for Google Sheets API v4.
 * - Uses Authorization: Bearer <short-lived OAuth token> (never embedded API keys).
 * - Strictly validates Spreadsheet IDs against path-traversal/SSRF patterns.
 * - Sanitizes spreadsheet cells against formula injection AND sends valueInputOption=RAW.
 */
class GoogleSheetsRepository(
    private val httpClient: OkHttpClient = OkHttpClient.Builder()
        .connectTimeout(20, TimeUnit.SECONDS)
        .readTimeout(30, TimeUnit.SECONDS)
        .writeTimeout(30, TimeUnit.SECONDS)
        .build()
) : GoogleSheetsGateway {

    companion object {
        private const val SHEETS_API_BASE = "https://sheets.googleapis.com/v4/spreadsheets"
        private const val SHEET_ACCOUNT_TAB = "Account Summary"
        private const val SHEET_QR_TAB = "QR Records"
        private const val MAX_ROWS_PER_SYNC = 1500

        private val JSON_MEDIA_TYPE = "application/json; charset=utf-8".toMediaType()
        private val SPREADSHEET_ID_REGEX = Regex("^[a-zA-Z0-9_-]{20,64}$")
        private val SPREADSHEET_URL_REGEX = Regex(
            "^https://docs\\.google\\.com/spreadsheets/d/([a-zA-Z0-9_-]{20,64})(?:/.*|\\?.*)?$"
        )

        /**
         * Extracts and strictly validates a Google Spreadsheet ID from either a full
         * docs.google.com/spreadsheets/d/<ID> URL or a raw ID string.
         */
        fun extractValidSpreadsheetId(rawInput: String): String? {
            val trimmed = rawInput.trim()
            if (trimmed.isEmpty()) return null
            val urlMatch = SPREADSHEET_URL_REGEX.matchEntire(trimmed)
            if (urlMatch != null) {
                return urlMatch.groupValues[1]
            }
            return trimmed.takeIf { SPREADSHEET_ID_REGEX.matches(it) }
        }

        fun buildAccountSummaryRows(request: SheetsExportRequest): Pair<List<List<String>>, Int> {
            val isoNow = formatIsoUtc(System.currentTimeMillis())
            val rawRows = listOf(
                listOf("Field", "Value", "Synced At (UTC)"),
                listOf("Display Name", request.user.displayName, isoNow),
                listOf("Email", request.user.email.orEmpty().ifBlank { "Not provided" }, isoNow),
                listOf("User ID", request.user.uid, isoNow),
                listOf("Theme Mode", request.themeCustomization.themeMode.name, isoNow),
                listOf("Accent Scheme", request.themeCustomization.accentScheme.displayName, isoNow),
                listOf("Interface Style", request.themeCustomization.interfaceStyle.displayName, isoNow),
                listOf("Saved QR Count", request.qrRecords.size.toString(), isoNow),
                listOf("App Version", "BigBee Picker v${BuildConfig.VERSION_NAME}", isoNow)
            )
            return sanitizeRows(rawRows)
        }

        fun buildQrRecordRows(
            records: List<HistoryEntity>,
            includeHeader: Boolean = true
        ): Pair<List<List<String>>, Int> {
            val rawRows = mutableListOf<List<String>>()
            if (includeHeader) {
                rawRows += listOf(
                    "Title",
                    "Content",
                    "Type",
                    "Source",
                    "Format",
                    "Favorite",
                    "Created At (UTC)"
                )
            }
            records.take(MAX_ROWS_PER_SYNC).forEach { entry ->
                rawRows += listOf(
                    entry.title.ifBlank { entry.content.lineSequence().firstOrNull()?.take(48).orEmpty() },
                    entry.content,
                    entry.contentType,
                    entry.source,
                    entry.barcodeFormat,
                    if (entry.isFavorite) "Yes" else "No",
                    formatIsoUtc(entry.createdAt)
                )
            }
            return sanitizeRows(rawRows)
        }

        private fun sanitizeRows(rows: List<List<String>>): Pair<List<List<String>>, Int> {
            var sanitizedCount = 0
            val cleaned = rows.map { row ->
                row.map { cell ->
                    val (safeCell, wasSanitized) = SecurityMonitorEngine.sanitizeSpreadsheetCell(cell)
                    if (wasSanitized) sanitizedCount++
                    safeCell
                }
            }
            return cleaned to sanitizedCount
        }

        private fun formatIsoUtc(epochMs: Long): String {
            val sdf = SimpleDateFormat("yyyy-MM-dd HH:mm:ss 'UTC'", Locale.US)
            sdf.timeZone = TimeZone.getTimeZone("UTC")
            return sdf.format(Date(epochMs))
        }
    }

    override suspend fun syncUserDataToSheets(
        accessToken: String,
        request: SheetsExportRequest
    ): Result<SheetsSyncResult> = withContext(Dispatchers.IO) {
        runCatching {
            require(accessToken.isNotBlank()) { "Missing Google Sheets OAuth access token." }
            require(request.includeAccountSummary || request.includeQrRecords) {
                "Select at least one data category (Account Summary or QR Records) to send."
            }

            val trimmedTarget = request.existingSpreadsheetIdOrUrl.trim()
            val existingId = if (trimmedTarget.isNotEmpty()) {
                extractValidSpreadsheetId(trimmedTarget)
                    ?: throw IllegalArgumentException(
                        "Invalid Google Sheets URL or Spreadsheet ID. Paste a valid docs.google.com/spreadsheets/d/... link or leave blank to create a new sheet."
                    )
            } else {
                null
            }

            var totalSanitized = 0
            val accountRows = if (request.includeAccountSummary) {
                val (rows, sanitized) = buildAccountSummaryRows(request)
                totalSanitized += sanitized
                rows
            } else {
                emptyList()
            }

            val qrRows = if (request.includeQrRecords) {
                val (rows, sanitized) = buildQrRecordRows(
                    records = request.qrRecords,
                    includeHeader = existingId == null
                )
                totalSanitized += sanitized
                rows
            } else {
                emptyList()
            }

            if (existingId == null) {
                val title = request.newSpreadsheetTitle.trim().take(100).ifBlank {
                    val stamp = SimpleDateFormat("yyyy-MM-dd HH:mm", Locale.US).format(Date())
                    "BigBee Picker Export ($stamp)"
                }
                val (createdId, createdUrl) = createSpreadsheet(
                    accessToken = accessToken,
                    title = title,
                    includeAccountTab = request.includeAccountSummary,
                    includeQrTab = request.includeQrRecords
                )
                val rowsWritten = batchWriteValues(
                    accessToken = accessToken,
                    spreadsheetId = createdId,
                    accountRows = accountRows,
                    qrRows = qrRows
                )
                SheetsSyncResult(
                    spreadsheetId = createdId,
                    spreadsheetUrl = createdUrl,
                    rowsWritten = rowsWritten,
                    createdNewSheet = true,
                    sanitizedFormulaCells = totalSanitized
                )
            } else {
                val rowsWritten = appendToExistingSpreadsheet(
                    accessToken = accessToken,
                    spreadsheetId = existingId,
                    accountRows = accountRows,
                    qrRows = qrRows
                )
                SheetsSyncResult(
                    spreadsheetId = existingId,
                    spreadsheetUrl = "https://docs.google.com/spreadsheets/d/$existingId/edit",
                    rowsWritten = rowsWritten,
                    createdNewSheet = false,
                    sanitizedFormulaCells = totalSanitized
                )
            }
        }
    }

    private fun createSpreadsheet(
        accessToken: String,
        title: String,
        includeAccountTab: Boolean,
        includeQrTab: Boolean
    ): Pair<String, String> {
        val sheetsArray = JSONArray()
        if (includeAccountTab) {
            sheetsArray.put(
                JSONObject().put("properties", JSONObject().put("title", SHEET_ACCOUNT_TAB))
            )
        }
        if (includeQrTab) {
            sheetsArray.put(
                JSONObject().put("properties", JSONObject().put("title", SHEET_QR_TAB))
            )
        }
        val payload = JSONObject()
            .put("properties", JSONObject().put("title", title))
            .put("sheets", sheetsArray)

        val responseJson = executeAuthorizedPost(
            url = SHEETS_API_BASE,
            accessToken = accessToken,
            jsonBody = payload
        )
        val spreadsheetId = extractValidSpreadsheetId(responseJson.getString("spreadsheetId"))
            ?: throw IllegalStateException("Unexpected spreadsheet identifier returned by Google Sheets.")
        val rawUrl = responseJson.optString("spreadsheetUrl", "")
        val spreadsheetUrl = if (rawUrl.startsWith("https://docs.google.com/spreadsheets/d/")) {
            rawUrl
        } else {
            "https://docs.google.com/spreadsheets/d/$spreadsheetId/edit"
        }
        return spreadsheetId to spreadsheetUrl
    }

    private fun batchWriteValues(
        accessToken: String,
        spreadsheetId: String,
        accountRows: List<List<String>>,
        qrRows: List<List<String>>
    ): Int {
        val dataArray = JSONArray()
        var totalRows = 0

        if (accountRows.isNotEmpty()) {
            dataArray.put(
                JSONObject()
                    .put("range", "'$SHEET_ACCOUNT_TAB'!A1")
                    .put("majorDimension", "ROWS")
                    .put("values", toJsonMatrix(accountRows))
            )
            totalRows += accountRows.size
        }

        if (qrRows.isNotEmpty()) {
            dataArray.put(
                JSONObject()
                    .put("range", "'$SHEET_QR_TAB'!A1")
                    .put("majorDimension", "ROWS")
                    .put("values", toJsonMatrix(qrRows))
            )
            totalRows += qrRows.size
        }

        val payload = JSONObject()
            .put("valueInputOption", "RAW")
            .put("data", dataArray)

        executeAuthorizedPost(
            url = "$SHEETS_API_BASE/$spreadsheetId/values:batchUpdate",
            accessToken = accessToken,
            jsonBody = payload
        )
        return totalRows
    }

    private fun appendToExistingSpreadsheet(
        accessToken: String,
        spreadsheetId: String,
        accountRows: List<List<String>>,
        qrRows: List<List<String>>
    ): Int {
        val combinedRows = mutableListOf<List<String>>()
        if (accountRows.isNotEmpty()) {
            combinedRows += accountRows
        }
        if (qrRows.isNotEmpty()) {
            if (combinedRows.isNotEmpty()) {
                combinedRows += listOf("--- QR Records ---")
            }
            combinedRows += listOf(
                "Title", "Content", "Type", "Source", "Format", "Favorite", "Created At (UTC)"
            )
            combinedRows += qrRows
        }
        val encodedRange = URLEncoder.encode("A1", "UTF-8")
        val payload = JSONObject()
            .put("majorDimension", "ROWS")
            .put("values", toJsonMatrix(combinedRows))

        executeAuthorizedPost(
            url = "$SHEETS_API_BASE/$spreadsheetId/values/$encodedRange:append?valueInputOption=RAW&insertDataOption=INSERT_ROWS",
            accessToken = accessToken,
            jsonBody = payload
        )
        return combinedRows.size
    }

    private fun executeAuthorizedPost(
        url: String,
        accessToken: String,
        jsonBody: JSONObject
    ): JSONObject {
        val httpReq = Request.Builder()
            .url(url)
            .header("Authorization", "Bearer $accessToken")
            .header("Accept", "application/json")
            .post(jsonBody.toString().toRequestBody(JSON_MEDIA_TYPE))
            .build()

        httpClient.newCall(httpReq).execute().use { response ->
            val rawBody = response.body?.string().orEmpty()
            if (!response.isSuccessful) {
                val apiMsg = runCatching {
                    JSONObject(rawBody).optJSONObject("error")?.optString("message")
                }.getOrNull()
                val readable = when (response.code) {
                    401 -> "Google Sheets authorization expired. Tap Send to Google Sheets to re-authorize."
                    403 -> apiMsg ?: "Access denied to this Google Sheet. Make sure your Google account has edit access and Sheets API is enabled."
                    404 -> "Google Sheet not found. Check the Spreadsheet URL or ID, or leave blank to create a new sheet."
                    429 -> "Google Sheets rate limit reached. Please wait a moment and try again."
                    else -> apiMsg ?: "Google Sheets request failed (HTTP ${response.code})."
                }
                throw IllegalStateException(readable)
            }
            return if (rawBody.isBlank()) JSONObject() else JSONObject(rawBody)
        }
    }

    private fun toJsonMatrix(rows: List<List<String>>): JSONArray {
        val outer = JSONArray()
        rows.forEach { row ->
            val inner = JSONArray()
            row.forEach { cell -> inner.put(cell) }
            outer.put(inner)
        }
        return outer
    }
}
