package com.switz.admin.ui.session

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.Row
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp

@Composable
fun CheckingScreen() {
    CircularProgressIndicator()
    Spacer(Modifier.height(16.dp))
    Text("Checking admin access…")
}

@Composable
fun SignInScreen(state: SessionState.SignedOut, onSignIn: () -> Unit) {
    Icon(Icons.Filled.Lock, contentDescription = null, modifier = Modifier.size(48.dp), tint = MaterialTheme.colorScheme.primary)
    Spacer(Modifier.height(12.dp))
    Text("Switz Admin", style = MaterialTheme.typography.headlineMedium)
    Spacer(Modifier.height(8.dp))
    Text(
        "Restricted to approved administrators. Sign in with your Google account.",
        textAlign = TextAlign.Center,
        style = MaterialTheme.typography.bodyMedium
    )
    Spacer(Modifier.height(24.dp))
    Button(onClick = onSignIn, enabled = !state.busy, modifier = Modifier.fillMaxWidth()) {
        if (state.busy) {
            CircularProgressIndicator(Modifier.size(18.dp), strokeWidth = 2.dp)
            Spacer(Modifier.width(8.dp))
            Text("Signing in…")
        } else {
            Text("Sign in with Google")
        }
    }
    val error = state.error
    if (error != null) {
        Spacer(Modifier.height(16.dp))
        Text(error, color = MaterialTheme.colorScheme.error, textAlign = TextAlign.Center)
    }
}

@Composable
fun NotAdminScreen(
    state: SessionState.NotAdmin,
    onRetry: () -> Unit,
    onSignOut: () -> Unit
) {
    Text("This account is not an admin", style = MaterialTheme.typography.headlineSmall, textAlign = TextAlign.Center)
    Spacer(Modifier.height(8.dp))
    val email = state.user.email
    if (email != null) {
        Text("Signed in as $email", style = MaterialTheme.typography.bodyMedium)
    }
    val detail = state.detail
    if (detail != null) {
        Spacer(Modifier.height(8.dp))
        Text(
            "Could not verify admin status: $detail",
            color = MaterialTheme.colorScheme.error,
            textAlign = TextAlign.Center
        )
    }
    Spacer(Modifier.height(24.dp))
    Row(horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
        if (detail != null) {
            OutlinedButton(onClick = onRetry) { Text("Retry") }
        }
        Button(onClick = onSignOut) { Text("Sign out") }
    }
}
