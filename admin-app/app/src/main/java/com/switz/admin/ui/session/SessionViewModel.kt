package com.switz.admin.ui.session

import android.app.Activity
import android.content.Context
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.switz.admin.data.AdminAuthRepository
import com.switz.admin.data.AdminFirestoreRepository
import com.switz.admin.data.ErrorMessages
import com.switz.admin.domain.AdminUser
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

sealed interface SessionState {
    data object Checking : SessionState
    data class SignedOut(val error: String? = null, val busy: Boolean = false) : SessionState
    /** [detail] is non-null when admin status could not be verified (e.g. offline). */
    data class NotAdmin(val user: AdminUser, val detail: String?) : SessionState
    data class Admin(val user: AdminUser) : SessionState
}

class SessionViewModel(
    private val appContext: Context,
    private val auth: AdminAuthRepository,
    private val repo: AdminFirestoreRepository
) : ViewModel() {

    private val _state = MutableStateFlow<SessionState>(SessionState.Checking)
    val state: StateFlow<SessionState> = _state.asStateFlow()

    init {
        val existing = auth.currentUser()
        if (existing == null) {
            _state.value = SessionState.SignedOut()
        } else {
            viewModelScope.launch { verify(existing) }
        }
    }

    fun signIn(activity: Activity) {
        val current = _state.value
        if (current is SessionState.SignedOut && current.busy) return
        _state.value = SessionState.SignedOut(busy = true)
        viewModelScope.launch {
            val result = auth.signIn(activity)
            val user = result.getOrNull()
            if (user != null) {
                verify(user)
            } else {
                _state.value = SessionState.SignedOut(error = ErrorMessages.signIn(result.exceptionOrNull()))
            }
        }
    }

    fun recheck() {
        val user = auth.currentUser()
        if (user == null) {
            _state.value = SessionState.SignedOut()
        } else {
            viewModelScope.launch { verify(user) }
        }
    }

    fun signOut() {
        viewModelScope.launch {
            auth.signOut(appContext)
            _state.value = SessionState.SignedOut()
        }
    }

    private suspend fun verify(user: AdminUser) {
        _state.value = SessionState.Checking
        val result = repo.isAdmin(user.uid)
        _state.value = if (result.isSuccess) {
            if (result.getOrDefault(false)) SessionState.Admin(user) else SessionState.NotAdmin(user, null)
        } else {
            SessionState.NotAdmin(user, ErrorMessages.firestore(result.exceptionOrNull()))
        }
    }
}
