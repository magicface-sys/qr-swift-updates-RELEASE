package com.example.data.sheets

import android.app.PendingIntent
import com.example.data.auth.AuthUser
import com.example.data.local.HistoryEntity
import com.example.ui.theme.ThemeCustomization

data class SheetsExportRequest(
    val user: AuthUser,
    val themeCustomization: ThemeCustomization,
    val qrRecords: List<HistoryEntity>,
    val includeAccountSummary: Boolean = true,
    val includeQrRecords: Boolean = true,
    val existingSpreadsheetIdOrUrl: String = "",
    val newSpreadsheetTitle: String = ""
)

data class SheetsSyncResult(
    val spreadsheetId: String,
    val spreadsheetUrl: String,
    val rowsWritten: Int,
    val createdNewSheet: Boolean,
    val sanitizedFormulaCells: Int = 0
)

sealed interface SheetsAuthOutcome {
    data class Authorized(val accessToken: String) : SheetsAuthOutcome
    data class NeedsResolution(val pendingIntent: PendingIntent) : SheetsAuthOutcome
    data class Error(val message: String) : SheetsAuthOutcome
}

interface GoogleSheetsGateway {
    suspend fun syncUserDataToSheets(
        accessToken: String,
        request: SheetsExportRequest
    ): Result<SheetsSyncResult>
}
