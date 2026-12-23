@file:OptIn(ExperimentalMaterial3Api::class)

package com.switz.admin.ui.home

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.SystemUpdate
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.switz.admin.data.AppContainer
import com.switz.admin.domain.AdminUser
import com.switz.admin.ui.AdminViewModelFactory
import com.switz.admin.ui.common.AdminBanner
import com.switz.admin.ui.control.ControlScreen
import com.switz.admin.ui.control.ControlViewModel
import com.switz.admin.ui.log.LogScreen
import com.switz.admin.ui.log.LogViewModel
import com.switz.admin.ui.push.PushScreen
import com.switz.admin.ui.push.PushViewModel
import com.switz.admin.ui.updates.UpdatesScreen
import com.switz.admin.ui.updates.UpdatesViewModel

private enum class AdminTab(val label: String, val icon: ImageVector) {
    PUSH("Push", Icons.AutoMirrored.Filled.Send),
    UPDATES("Updates", Icons.Filled.SystemUpdate),
    CONTROL("Control", Icons.Filled.Tune),
    LOG("Log", Icons.Filled.History)
}

@Composable
fun HomeScreen(container: AppContainer, user: AdminUser, onSignOut: () -> Unit) {
    val factory = remember(user.uid) { AdminViewModelFactory(container, user) }
    val pushVm: PushViewModel = viewModel(key = "push-${user.uid}", factory = factory)
    val updatesVm: UpdatesViewModel = viewModel(key = "updates-${user.uid}", factory = factory)
    val controlVm: ControlViewModel = viewModel(key = "control-${user.uid}", factory = factory)
    val logVm: LogViewModel = viewModel(key = "log-${user.uid}", factory = factory)

    var tabIndex by rememberSaveable { mutableIntStateOf(0) }
    var menuOpen by remember { mutableStateOf(false) }
    val snackbarHostState = remember { SnackbarHostState() }

    val pushState by pushVm.state.collectAsStateWithLifecycle()
    val updatesState by updatesVm.state.collectAsStateWithLifecycle()
    val controlState by controlVm.state.collectAsStateWithLifecycle()

    LaunchedEffect(pushState.message) {
        val msg = pushState.message
        if (msg != null) {
            snackbarHostState.showSnackbar(msg)
            pushVm.messageShown()
        }
    }
    LaunchedEffect(updatesState.message) {
        val msg = updatesState.message
        if (msg != null) {
            snackbarHostState.showSnackbar(msg)
            updatesVm.messageShown()
        }
    }
    LaunchedEffect(controlState.message) {
        val msg = controlState.message
        if (msg != null) {
            snackbarHostState.showSnackbar(msg)
            controlVm.messageShown()
        }
    }

    val tabs = AdminTab.entries

    Scaffold(
        topBar = {
            Column {
                TopAppBar(
                    title = { Text("Switz Admin") },
                    actions = {
                        IconButton(onClick = { menuOpen = true }) {
                            Icon(Icons.Filled.MoreVert, contentDescription = "More options")
                        }
                        DropdownMenu(expanded = menuOpen, onDismissRequest = { menuOpen = false }) {
                            DropdownMenuItem(
                                text = { Text(user.email ?: "Signed in") },
                                onClick = {},
                                enabled = false
                            )
                            DropdownMenuItem(
                                text = { Text("Sign out") },
                                onClick = {
                                    menuOpen = false
                                    onSignOut()
                                }
                            )
                        }
                    }
                )
                AdminBanner()
            }
        },
        bottomBar = {
            NavigationBar {
                tabs.forEachIndexed { index, tab ->
                    NavigationBarItem(
                        selected = tabIndex == index,
                        onClick = { tabIndex = index },
                        icon = { Icon(tab.icon, contentDescription = null) },
                        label = { Text(tab.label) }
                    )
                }
            }
        },
        snackbarHost = { SnackbarHost(snackbarHostState) }
    ) { padding ->
        Box(Modifier.padding(padding).imePadding().fillMaxSize()) {
            when (tabs[tabIndex.coerceIn(0, tabs.size - 1)]) {
                AdminTab.PUSH -> PushScreen(pushVm)
                AdminTab.UPDATES -> UpdatesScreen(updatesVm)
                AdminTab.CONTROL -> ControlScreen(controlVm)
                AdminTab.LOG -> LogScreen(logVm)
            }
        }
    }
}
