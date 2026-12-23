package com.switz.admin.ui.push

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.switz.admin.data.AdminApiClient
import com.switz.admin.data.AdminFirestoreRepository
import com.switz.admin.domain.AdminUser
import com.switz.admin.domain.PushKind
import com.switz.admin.domain.PushValidator
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class PushUiState(
    val title: String = "",
    val body: String = "",
    val kind: PushKind = PushKind.ANNOUNCEMENT,
    val url: String = "",
    val showErrors: Boolean = false,
    val showConfirm: Boolean = false,
    val sending: Boolean = false,
    val message: String? = null
)

class PushViewModel(
    private val user: AdminUser,
    private val api: AdminApiClient,
    private val repo: AdminFirestoreRepository
) : ViewModel() {

    private val _state = MutableStateFlow(PushUiState())
    val state: StateFlow<PushUiState> = _state.asStateFlow()

    fun onTitleChange(value: String) {
        _state.update { it.copy(title = value) }
    }

    fun onBodyChange(value: String) {
        _state.update { it.copy(body = value) }
    }

    fun onKindChange(value: PushKind) {
        _state.update { it.copy(kind = value) }
    }

    fun onUrlChange(value: String) {
        _state.update { it.copy(url = value) }
    }

    fun messageShown() {
        _state.update { it.copy(message = null) }
    }

    fun dismissConfirm() {
        _state.update { it.copy(showConfirm = false) }
    }

    fun requestSend() {
        val s = _state.value
        if (s.sending) return
        val v = PushValidator.validate(s.title, s.body, s.kind.name, s.url)
        if (v.isValid) {
            _state.update { it.copy(showConfirm = true, showErrors = false) }
        } else {
            _state.update { it.copy(showErrors = true) }
        }
    }

    fun confirmSend() {
        val s = _state.value
        if (s.sending) return
        val push = PushValidator.validate(s.title, s.body, s.kind.name, s.url).push
        if (push == null) {
            _state.update { it.copy(showConfirm = false, showErrors = true) }
            return
        }
        _state.update { it.copy(sending = true, showConfirm = false) }
        viewModelScope.launch {
            val result = api.sendPush(push)
            if (result.isSuccess) {
                val audit = repo.writeAudit(user.uid, "PUSH", push.title)
                val msg = if (audit.isSuccess) {
                    "Push sent to all users"
                } else {
                    "Push sent, but the audit entry could not be written"
                }
                _state.value = PushUiState(message = msg)
            } else {
                val err = result.exceptionOrNull()?.message ?: "Push failed"
                _state.update { it.copy(sending = false, message = "Push failed: $err") }
            }
        }
    }
}
