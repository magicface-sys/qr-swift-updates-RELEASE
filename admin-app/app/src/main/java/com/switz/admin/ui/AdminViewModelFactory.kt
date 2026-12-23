package com.switz.admin.ui

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import com.switz.admin.data.AppContainer
import com.switz.admin.domain.AdminUser
import com.switz.admin.ui.control.ControlViewModel
import com.switz.admin.ui.log.LogViewModel
import com.switz.admin.ui.push.PushViewModel
import com.switz.admin.ui.session.SessionViewModel
import com.switz.admin.ui.updates.UpdatesViewModel

/** [user] is null for the session ViewModel and non-null for the admin tabs. */
class AdminViewModelFactory(
    private val container: AppContainer,
    private val user: AdminUser?
) : ViewModelProvider.Factory {

    @Suppress("UNCHECKED_CAST")
    override fun <T : ViewModel> create(modelClass: Class<T>): T {
        if (modelClass.isAssignableFrom(SessionViewModel::class.java)) {
            return SessionViewModel(container.appContext, container.auth, container.firestore) as T
        }
        val u = user ?: throw IllegalStateException("Admin user required for ${modelClass.simpleName}")
        if (modelClass.isAssignableFrom(PushViewModel::class.java)) {
            return PushViewModel(u, container.api, container.firestore) as T
        }
        if (modelClass.isAssignableFrom(UpdatesViewModel::class.java)) {
            return UpdatesViewModel(u, container.api, container.firestore) as T
        }
        if (modelClass.isAssignableFrom(ControlViewModel::class.java)) {
            return ControlViewModel(u, container.firestore) as T
        }
        if (modelClass.isAssignableFrom(LogViewModel::class.java)) {
            return LogViewModel(container.firestore) as T
        }
        throw IllegalArgumentException("Unknown ViewModel class: ${modelClass.name}")
    }
}
