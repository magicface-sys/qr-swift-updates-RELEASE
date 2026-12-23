package com.switz.admin.ui

import android.app.Activity
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.switz.admin.data.AppContainer
import com.switz.admin.ui.common.AdminBanner
import com.switz.admin.ui.home.HomeScreen
import com.switz.admin.ui.session.CheckingScreen
import com.switz.admin.ui.session.NotAdminScreen
import com.switz.admin.ui.session.SessionState
import com.switz.admin.ui.session.SessionViewModel
import com.switz.admin.ui.session.SignInScreen

@Composable
fun AdminApp(container: AppContainer, activity: Activity) {
    val factory = remember { AdminViewModelFactory(container, null) }
    val sessionVm: SessionViewModel = viewModel(factory = factory)
    val state by sessionVm.state.collectAsStateWithLifecycle()

    when (val s = state) {
        is SessionState.Admin -> HomeScreen(container, s.user, onSignOut = sessionVm::signOut)
        is SessionState.Checking -> CenteredScreen { CheckingScreen() }
        is SessionState.SignedOut -> CenteredScreen {
            SignInScreen(s, onSignIn = { sessionVm.signIn(activity) })
        }
        is SessionState.NotAdmin -> CenteredScreen {
            NotAdminScreen(s, onRetry = sessionVm::recheck, onSignOut = sessionVm::signOut)
        }
    }
}

@Composable
private fun CenteredScreen(content: @Composable ColumnScope.() -> Unit) {
    Surface(modifier = Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
        Column(Modifier.fillMaxSize().systemBarsPadding()) {
            AdminBanner()
            Column(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
                    .padding(24.dp),
                verticalArrangement = Arrangement.Center,
                horizontalAlignment = Alignment.CenterHorizontally,
                content = content
            )
        }
    }
}
