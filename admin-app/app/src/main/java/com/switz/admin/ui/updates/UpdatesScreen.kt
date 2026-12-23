@file:OptIn(ExperimentalMaterial3Api::class)

package com.switz.admin.ui.updates

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.switz.admin.domain.ReleaseItem
import com.switz.admin.domain.ReleaseStatus
import com.switz.admin.ui.common.ApiConfigWarning
import com.switz.admin.ui.common.ConfirmDialog

@Composable
fun UpdatesScreen(viewModel: UpdatesViewModel) {
    val state by viewModel.state.collectAsStateWithLifecycle()

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                "Releases",
                style = MaterialTheme.typography.titleLarge,
                modifier = Modifier.weight(1f)
            )
            IconButton(onClick = viewModel::refresh) {
                Icon(Icons.Filled.Refresh, contentDescription = "Refresh releases and settings")
            }
        }
        ApiConfigWarning()
        if (state.releasesLoading || state.publishing) {
            LinearProgressIndicator(Modifier.fillMaxWidth())
        }
        val error = state.releasesError
        if (error != null) {
            Text(error, color = MaterialTheme.colorScheme.error)
        }
        if (!state.releasesLoading && error == null && state.releases.isEmpty()) {
            Text("No releases found.")
        }
        state.releases.forEach { release ->
            ReleaseRow(
                release = release,
                publishEnabled = !state.publishing,
                onPublish = { viewModel.requestPublish(release) }
            )
        }

        AnnounceCard(state = state, viewModel = viewModel)
    }

    val target = state.publishTarget
    if (target != null) {
        ConfirmDialog(
            title = "Publish release?",
            confirmLabel = "Publish",
            onConfirm = viewModel::confirmPublish,
            onDismiss = viewModel::dismissPublish
        ) {
            Text("This makes ${target.tag.ifBlank { "this release" }} public on GitHub and marks it as the latest release.")
            if (target.name.isNotBlank()) Text(target.name)
        }
    }
}

@Composable
private fun ReleaseRow(release: ReleaseItem, publishEnabled: Boolean, onPublish: () -> Unit) {
    Card(modifier = Modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier.padding(12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(
                    release.tag.ifBlank { "(no tag)" },
                    style = MaterialTheme.typography.titleSmall
                )
                if (release.name.isNotBlank()) {
                    Text(release.name, style = MaterialTheme.typography.bodyMedium)
                }
                StatusBadge(release.status)
            }
            if (release.canPublish) {
                Button(onClick = onPublish, enabled = publishEnabled) { Text("Publish") }
            }
        }
    }
}

@Composable
private fun StatusBadge(status: ReleaseStatus) {
    val container = when (status) {
        ReleaseStatus.DRAFT -> MaterialTheme.colorScheme.secondaryContainer
        ReleaseStatus.PRERELEASE -> MaterialTheme.colorScheme.tertiaryContainer
        ReleaseStatus.LIVE -> MaterialTheme.colorScheme.primaryContainer
    }
    Surface(color = container, shape = MaterialTheme.shapes.small) {
        Text(
            status.label,
            style = MaterialTheme.typography.labelSmall,
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp)
        )
    }
}
