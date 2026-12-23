@file:OptIn(ExperimentalMaterial3Api::class)

package com.switz.admin.ui.control

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.switz.admin.domain.ConfigValidator
import com.switz.admin.domain.FeatureFlags
import com.switz.admin.ui.common.ConfirmDialog
import com.switz.admin.ui.common.FieldSupport
import com.switz.admin.ui.common.LabeledSwitchRow
import com.switz.admin.ui.common.SectionCard
import com.switz.admin.ui.common.WarningCard

@Composable
fun ControlScreen(viewModel: ControlViewModel) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val check = ConfigValidator.validateMaintenanceMessage(state.messageDraft)
    val controlsEnabled = !state.busy && !state.loading && state.error == null

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Text("Live app control", style = MaterialTheme.typography.titleLarge)
        if (state.loading || state.busy) {
            LinearProgressIndicator(Modifier.fillMaxWidth())
        }
        val error = state.error
        if (error != null) {
            Text(error, color = MaterialTheme.colorScheme.error)
        }

        SectionCard("Maintenance mode") {
            WarningCard("Turning maintenance ON blocks the whole Switz app for EVERY user until you turn it off.")
            LabeledSwitchRow(
                label = "Maintenance mode",
                description = if (state.config.maintenanceEnabled) "ON: app is blocked" else "OFF",
                checked = state.config.maintenanceEnabled,
                enabled = controlsEnabled,
                onChange = viewModel::onMaintenanceToggle
            )
            OutlinedTextField(
                value = state.messageDraft,
                onValueChange = viewModel::onMessageDraftChange,
                label = { Text("Message shown to users") },
                minLines = 2,
                isError = check.error != null,
                enabled = controlsEnabled,
                supportingText = {
                    FieldSupport(check.error, state.messageDraft.length, ConfigValidator.MAX_MESSAGE)
                },
                modifier = Modifier.fillMaxWidth()
            )
            Button(
                onClick = viewModel::saveMaintenanceMessage,
                enabled = controlsEnabled && check.error == null,
                modifier = Modifier.fillMaxWidth()
            ) { Text("Save message") }
        }

        SectionCard("Feature switches") {
            FeatureFlags.KEYS.forEach { key ->
                val on = state.config.features[key] ?: true
                LabeledSwitchRow(
                    label = FeatureFlags.label(key),
                    description = if (on) "Enabled" else "Disabled for all users",
                    checked = on,
                    enabled = controlsEnabled,
                    onChange = { enabled -> viewModel.onFeatureToggle(key, enabled) }
                )
            }
        }
    }

    if (state.confirmMaintenanceOn) {
        ConfirmDialog(
            title = "Turn maintenance ON?",
            confirmLabel = "Turn ON",
            onConfirm = viewModel::confirmMaintenanceOn,
            onDismiss = viewModel::dismissMaintenanceConfirm,
            destructive = true
        ) {
            Text("The whole Switz app will be blocked for EVERYONE until you turn maintenance off.")
            val msg = check.value
            Text(if (msg.isEmpty()) "Message: (none)" else "Message: $msg")
        }
    }
}
