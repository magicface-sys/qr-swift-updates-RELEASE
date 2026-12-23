@file:OptIn(ExperimentalMaterial3Api::class)

package com.switz.admin.ui.updates

import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.switz.admin.domain.ConfigValidator
import com.switz.admin.domain.LinkRules
import com.switz.admin.ui.common.ConfirmDialog
import com.switz.admin.ui.common.FieldSupport
import com.switz.admin.ui.common.SectionCard
import com.switz.admin.ui.common.WarningCard

@Composable
fun AnnounceCard(state: UpdatesUiState, viewModel: UpdatesViewModel) {
    val validation = ConfigValidator.validateAnnounce(
        state.latestVersionName, state.updateUrl, state.minVersionCode, state.forceUpdateMessage
    )
    val minCode = validation.config?.minVersionCode ?: 0
    val enabled = state.configLoaded && !state.saving

    SectionCard("Announce update") {
        WarningCard(
            "Raising minVersionCode BLOCKS every installed version older than that code " +
                "until the user updates. Leave it at 0 unless you really need a forced update."
        )
        OutlinedTextField(
            value = state.latestVersionName,
            onValueChange = viewModel::onVersionNameChange,
            label = { Text("Latest version name (e.g. 2.5.0)") },
            singleLine = true,
            enabled = enabled,
            isError = validation.versionNameError != null,
            supportingText = {
                FieldSupport(validation.versionNameError, state.latestVersionName.length, ConfigValidator.MAX_VERSION_NAME)
            },
            modifier = Modifier.fillMaxWidth()
        )
        OutlinedTextField(
            value = state.updateUrl,
            onValueChange = viewModel::onUpdateUrlChange,
            label = { Text("Update URL (GitHub)") },
            placeholder = { Text(LinkRules.PREFIX) },
            singleLine = true,
            enabled = enabled,
            isError = validation.urlError != null,
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Uri),
            supportingText = {
                FieldSupport(validation.urlError, state.updateUrl.length, LinkRules.MAX_LENGTH)
            },
            modifier = Modifier.fillMaxWidth()
        )
        OutlinedTextField(
            value = state.minVersionCode,
            onValueChange = viewModel::onMinVersionChange,
            label = { Text("Minimum version code (force update, 0 = off)") },
            singleLine = true,
            enabled = enabled,
            isError = validation.minVersionError != null,
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
            supportingText = { if (validation.minVersionError != null) Text(validation.minVersionError) },
            modifier = Modifier.fillMaxWidth()
        )
        OutlinedTextField(
            value = state.forceUpdateMessage,
            onValueChange = viewModel::onForceMessageChange,
            label = { Text("Force update message") },
            minLines = 2,
            enabled = enabled,
            isError = validation.messageError != null,
            supportingText = {
                FieldSupport(validation.messageError, state.forceUpdateMessage.length, ConfigValidator.MAX_MESSAGE)
            },
            modifier = Modifier.fillMaxWidth()
        )
        Button(
            onClick = viewModel::requestSave,
            enabled = enabled && validation.isValid,
            modifier = Modifier.fillMaxWidth()
        ) {
            if (state.saving) {
                CircularProgressIndicator(Modifier.size(18.dp), strokeWidth = 2.dp)
                Spacer(Modifier.width(8.dp))
                Text("Saving…")
            } else {
                Text("Save update announcement")
            }
        }
    }

    val config = validation.config
    if (state.showAnnounceConfirm && config != null) {
        ConfirmDialog(
            title = "Save for all users?",
            confirmLabel = "Save",
            onConfirm = viewModel::confirmSave,
            onDismiss = viewModel::dismissSave,
            destructive = minCode > 0
        ) {
            Text("Latest version: ${config.latestVersionName.ifEmpty { "(none)" }}")
            Text("Update URL: ${config.updateUrl.ifEmpty { "(none)" }}")
            if (minCode > 0) {
                Text("FORCE UPDATE: every installed version with versionCode below $minCode will be blocked until the user updates.")
            } else {
                Text("Force update: off")
            }
            if (config.forceUpdateMessage.isNotEmpty()) Text("Message: ${config.forceUpdateMessage}")
        }
    }
}
