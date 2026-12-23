@file:OptIn(ExperimentalMaterial3Api::class)

package com.switz.admin.ui.push

import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.switz.admin.domain.PushKind
import com.switz.admin.domain.PushValidator
import com.switz.admin.ui.common.ApiConfigWarning
import com.switz.admin.ui.common.ConfirmDialog
import com.switz.admin.ui.common.FieldSupport

@Composable
fun PushScreen(viewModel: PushViewModel) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val validation = PushValidator.validate(state.title, state.body, state.kind.name, state.url)
    val titleError = validation.titleError
        ?.takeIf { state.showErrors || state.title.trim().length > PushValidator.MAX_TITLE }
    val bodyError = validation.bodyError
        ?.takeIf { state.showErrors || state.body.trim().length > PushValidator.MAX_BODY }
    val urlError = validation.urlError

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Text("Send a push notification", style = MaterialTheme.typography.titleLarge)
        ApiConfigWarning()

        OutlinedTextField(
            value = state.title,
            onValueChange = viewModel::onTitleChange,
            label = { Text("Title") },
            singleLine = true,
            isError = titleError != null,
            enabled = !state.sending,
            supportingText = { FieldSupport(titleError, state.title.length, PushValidator.MAX_TITLE) },
            modifier = Modifier.fillMaxWidth()
        )
        OutlinedTextField(
            value = state.body,
            onValueChange = viewModel::onBodyChange,
            label = { Text("Message") },
            minLines = 3,
            isError = bodyError != null,
            enabled = !state.sending,
            supportingText = { FieldSupport(bodyError, state.body.length, PushValidator.MAX_BODY) },
            modifier = Modifier.fillMaxWidth()
        )

        Text("Kind", style = MaterialTheme.typography.labelLarge)
        Row(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            modifier = Modifier.horizontalScroll(rememberScrollState())
        ) {
            PushKind.entries.forEach { kind ->
                FilterChip(
                    selected = state.kind == kind,
                    onClick = { viewModel.onKindChange(kind) },
                    enabled = !state.sending,
                    label = { Text(kind.name) }
                )
            }
        }

        OutlinedTextField(
            value = state.url,
            onValueChange = viewModel::onUrlChange,
            label = { Text("Link (optional)") },
            placeholder = { Text("https://github.com/magicface-sys/...") },
            singleLine = true,
            isError = urlError != null,
            enabled = !state.sending,
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Uri),
            supportingText = { if (urlError != null) Text(urlError) },
            modifier = Modifier.fillMaxWidth()
        )

        Button(
            onClick = viewModel::requestSend,
            enabled = !state.sending,
            modifier = Modifier.fillMaxWidth()
        ) {
            if (state.sending) {
                CircularProgressIndicator(Modifier.size(18.dp), strokeWidth = 2.dp)
                Spacer(Modifier.width(8.dp))
                Text("Sending…")
            } else {
                Text("Send to all users")
            }
        }
    }

    val push = validation.push
    if (state.showConfirm && push != null) {
        ConfirmDialog(
            title = "Send to every user?",
            confirmLabel = "Send now",
            onConfirm = viewModel::confirmSend,
            onDismiss = viewModel::dismissConfirm,
            destructive = true
        ) {
            Text("This notification goes to EVERY Switz user immediately and cannot be recalled.")
            Text("Title: ${push.title}", style = MaterialTheme.typography.titleSmall)
            Text("Message: ${push.body}")
            Text("Kind: ${push.kind.name}")
            if (push.url != null) Text("Link: ${push.url}")
        }
    }
}
