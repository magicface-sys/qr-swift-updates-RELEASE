package com.switz.admin.ui.log

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.switz.admin.data.AdminFirestoreRepository
import com.switz.admin.data.ErrorMessages
import com.switz.admin.domain.AuditEntry
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class LogUiState(
    val loading: Boolean = true,
    val entries: List<AuditEntry> = emptyList(),
    val error: String? = null
)

class LogViewModel(private val repo: AdminFirestoreRepository) : ViewModel() {

    private val _state = MutableStateFlow(LogUiState())
    val state: StateFlow<LogUiState> = _state.asStateFlow()

    init {
        refresh()
    }

    fun refresh() {
        _state.update { it.copy(loading = true, error = null) }
        viewModelScope.launch {
            val result = repo.loadAudit(50L)
            val list = result.getOrNull()
            if (list != null) {
                _state.update { LogUiState(loading = false, entries = list) }
            } else {
                val err = ErrorMessages.firestore(result.exceptionOrNull())
                _state.update { it.copy(loading = false, error = err) }
            }
        }
    }
}
