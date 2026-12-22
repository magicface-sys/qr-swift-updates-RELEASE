package com.example.ui.transfer

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.OpenInNew
import androidx.compose.material.icons.outlined.CheckCircle
import androidx.compose.material.icons.outlined.Clear
import androidx.compose.material.icons.outlined.CloudUpload
import androidx.compose.material.icons.outlined.History
import androidx.compose.material.icons.outlined.Person
import androidx.compose.material.icons.outlined.QrCode2
import androidx.compose.material.icons.outlined.Shield
import androidx.compose.material.icons.outlined.TableChart
import androidx.compose.material3.AssistChip
import androidx.compose.material3.AssistChipDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.data.auth.AuthUser
import com.example.ui.components.Premium3DButton
import com.example.ui.components.Premium3DButtonStyle
import com.example.ui.components.Premium3DCard
import com.example.ui.components.StatusPillBadge
import com.example.ui.components.swiftTextFieldColors
import com.example.ui.theme.QrSwiftTokens

@Composable
fun GoogleSheetsTransferSection(
    uiState: ImportExportUiState,
    authUser: AuthUser?,
    onToggleAccountSummary: (Boolean) -> Unit,
    onToggleQrRecords: (Boolean) -> Unit,
    onTargetSpreadsheetChanged: (String) -> Unit,
    onNewSpreadsheetTitleChanged: (String) -> Unit,
    onUseSavedSpreadsheet: () -> Unit,
    onClearTargetSpreadsheet: () -> Unit,
    onSendToGoogleSheets: () -> Unit,
    onOpenSpreadsheetUrl: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    val colors = QrSwiftTokens.colors
    val hasTargetSheet = uiState.targetSpreadsheetInput.isNotBlank()
    val canSend = authUser != null &&
        !uiState.isSyncingSheets &&
        (uiState.includeAccountSummary || uiState.includeQrRecords)

    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        Premium3DCard(
            cornerRadius = 20.dp,
            elevation = 6.dp,
            contentPadding = PaddingValues(18.dp),
            testTag = "transfer_google_sheets_card"
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.weight(1f)
                ) {
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = colors.successSoft,
                        modifier = Modifier.size(40.dp)
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(
                                imageVector = Icons.Outlined.TableChart,
                                contentDescription = null,
                                tint = colors.success,
                                modifier = Modifier.size(22.dp)
                            )
                        }
                    }
                    Spacer(modifier = Modifier.width(12.dp))
                    Column {
                        Text(
                            text = stringResource(R.string.sheets_sync_title),
                            style = MaterialTheme.typography.titleMedium,
                            color = colors.textPrimary
                        )
                        Text(
                            text = authUser?.email ?: authUser?.displayName.orEmpty(),
                            style = MaterialTheme.typography.bodySmall,
                            color = colors.textSecondary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
                StatusPillBadge(
                    text = stringResource(R.string.sheets_opt_in_badge),
                    containerColor = colors.accentSoft,
                    contentColor = colors.accentOnSoft
                )
            }

            Spacer(modifier = Modifier.height(10.dp))
            Text(
                text = stringResource(R.string.sheets_sync_subtitle),
                style = MaterialTheme.typography.bodySmall,
                color = colors.textSecondary
            )

            Spacer(modifier = Modifier.height(16.dp))
            Text(
                text = stringResource(R.string.sheets_select_data_heading),
                style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.SemiBold),
                color = colors.textPrimary
            )
            Spacer(modifier = Modifier.height(8.dp))

            SheetsDataCategoryToggleRow(
                icon = Icons.Outlined.Person,
                title = stringResource(R.string.sheets_category_account_title),
                subtitle = stringResource(R.string.sheets_category_account_subtitle),
                checked = uiState.includeAccountSummary,
                onCheckedChange = onToggleAccountSummary,
                testTag = "sheets_toggle_account_summary"
            )

            HorizontalDivider(
                color = colors.border,
                modifier = Modifier.padding(vertical = 8.dp)
            )

            SheetsDataCategoryToggleRow(
                icon = Icons.Outlined.QrCode2,
                title = stringResource(
                    R.string.sheets_category_qr_title,
                    maxOf(uiState.totalHistoryCount, uiState.savedHistory.size)
                ),
                subtitle = stringResource(R.string.sheets_category_qr_subtitle),
                checked = uiState.includeQrRecords,
                onCheckedChange = onToggleQrRecords,
                testTag = "sheets_toggle_qr_records"
            )

            Spacer(modifier = Modifier.height(16.dp))
            Text(
                text = stringResource(R.string.sheets_destination_heading),
                style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.SemiBold),
                color = colors.textPrimary
            )
            Spacer(modifier = Modifier.height(6.dp))

            OutlinedTextField(
                value = uiState.targetSpreadsheetInput,
                onValueChange = onTargetSpreadsheetChanged,
                label = { Text(stringResource(R.string.sheets_target_label)) },
                placeholder = { Text(stringResource(R.string.sheets_target_placeholder)) },
                singleLine = true,
                colors = swiftTextFieldColors(),
                shape = RoundedCornerShape(14.dp),
                trailingIcon = if (hasTargetSheet) {
                    {
                        IconButton(onClick = onClearTargetSpreadsheet) {
                            Icon(
                                imageVector = Icons.Outlined.Clear,
                                contentDescription = stringResource(R.string.action_clear),
                                tint = colors.textSecondary
                            )
                        }
                    }
                } else {
                    null
                },
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("sheets_target_id_input")
            )

            if (!uiState.savedSpreadsheetId.isNullOrBlank()) {
                Spacer(modifier = Modifier.height(8.dp))
                AssistChip(
                    onClick = onUseSavedSpreadsheet,
                    label = {
                        Text(
                            text = stringResource(
                                R.string.sheets_use_last_chip,
                                uiState.savedSpreadsheetId.take(12)
                            ),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    },
                    leadingIcon = {
                        Icon(
                            imageVector = Icons.Outlined.History,
                            contentDescription = null,
                            modifier = Modifier.size(16.dp)
                        )
                    },
                    colors = AssistChipDefaults.assistChipColors(
                        containerColor = colors.secondarySurface,
                        labelColor = colors.textPrimary,
                        leadingIconContentColor = colors.accent
                    ),
                    border = BorderStroke(1.dp, colors.border),
                    modifier = Modifier.testTag("sheets_use_saved_chip")
                )
            }

            if (!hasTargetSheet) {
                Spacer(modifier = Modifier.height(10.dp))
                OutlinedTextField(
                    value = uiState.newSpreadsheetTitle,
                    onValueChange = onNewSpreadsheetTitleChanged,
                    label = { Text(stringResource(R.string.sheets_new_title_label)) },
                    placeholder = { Text(stringResource(R.string.sheets_new_title_placeholder)) },
                    singleLine = true,
                    colors = swiftTextFieldColors(),
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("sheets_new_title_input")
                )
            }

            Spacer(modifier = Modifier.height(16.dp))

            Premium3DButton(
                text = if (uiState.isSyncingSheets) {
                    stringResource(R.string.sheets_sending_action)
                } else {
                    stringResource(R.string.sheets_send_action)
                },
                onClick = onSendToGoogleSheets,
                style = Premium3DButtonStyle.PRIMARY,
                icon = Icons.Outlined.CloudUpload,
                enabled = canSend,
                modifier = Modifier.fillMaxWidth(),
                testTag = "sheets_send_button"
            )
        }

        val syncResult = uiState.lastSheetsSyncResult
        if (syncResult != null) {
            Premium3DCard(
                cornerRadius = 20.dp,
                elevation = 5.dp,
                contentPadding = PaddingValues(16.dp),
                testTag = "sheets_sync_result_card"
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(
                            imageVector = Icons.Outlined.CheckCircle,
                            contentDescription = null,
                            tint = colors.success,
                            modifier = Modifier.size(22.dp)
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = if (syncResult.createdNewSheet) {
                                stringResource(R.string.sheets_result_created)
                            } else {
                                stringResource(R.string.sheets_result_updated)
                            },
                            style = MaterialTheme.typography.titleSmall,
                            color = colors.textPrimary
                        )
                    }
                    StatusPillBadge(
                        text = "${syncResult.rowsWritten} row(s)",
                        containerColor = colors.successSoft,
                        contentColor = colors.successOnSoft
                    )
                }

                Spacer(modifier = Modifier.height(6.dp))
                Text(
                    text = "Spreadsheet ID: ${syncResult.spreadsheetId}",
                    style = MaterialTheme.typography.bodySmall,
                    color = colors.textSecondary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )

                if (syncResult.sanitizedFormulaCells > 0) {
                    Spacer(modifier = Modifier.height(6.dp))
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(
                            imageVector = Icons.Outlined.Shield,
                            contentDescription = null,
                            tint = colors.accent,
                            modifier = Modifier.size(16.dp)
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            text = stringResource(
                                R.string.sheets_sanitized_note,
                                syncResult.sanitizedFormulaCells
                            ),
                            style = MaterialTheme.typography.labelSmall,
                            color = colors.textSecondary
                        )
                    }
                }

                Spacer(modifier = Modifier.height(12.dp))
                Premium3DButton(
                    text = stringResource(R.string.sheets_open_action),
                    onClick = { onOpenSpreadsheetUrl(syncResult.spreadsheetUrl) },
                    style = Premium3DButtonStyle.SECONDARY,
                    icon = Icons.AutoMirrored.Outlined.OpenInNew,
                    modifier = Modifier.fillMaxWidth(),
                    testTag = "sheets_open_url_button"
                )
            }
        }
    }
}

@Composable
private fun SheetsDataCategoryToggleRow(
    icon: ImageVector,
    title: String,
    subtitle: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    testTag: String
) {
    val colors = QrSwiftTokens.colors
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Surface(
            shape = RoundedCornerShape(10.dp),
            color = colors.accentSoft,
            modifier = Modifier.size(36.dp)
        ) {
            Box(contentAlignment = Alignment.Center) {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    tint = colors.accent,
                    modifier = Modifier.size(19.dp)
                )
            }
        }
        Spacer(modifier = Modifier.width(12.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                style = MaterialTheme.typography.titleSmall,
                color = colors.textPrimary
            )
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = colors.textSecondary
            )
        }
        Spacer(modifier = Modifier.width(8.dp))
        Switch(
            checked = checked,
            onCheckedChange = onCheckedChange,
            colors = SwitchDefaults.colors(
                checkedThumbColor = colors.primaryButtonText,
                checkedTrackColor = colors.accent
            ),
            modifier = Modifier.testTag(testTag)
        )
    }
}
