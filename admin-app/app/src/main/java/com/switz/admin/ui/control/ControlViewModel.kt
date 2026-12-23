package com.switz.admin.ui.control

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.switz.admin.data.AdminFirestoreRepository
import com.switz.admin.data.ErrorMessages
import com.switz.admin.domain.AdminUser
import com.switz.admin.domain.AppConfig
import com.switz.admin.domain.ConfigValidator
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class ControlUiState(
    val loading: Boolean = true,
    val config: AppConfig = AppConfig(),
    val error: String? = null,
    val messageDraft: String = "",
    val draftDirty: Boolean = false,
    val confirmMaintenanceOn: Boolean = false,
    val busy: Boolean = false,
    val message: String? = null
)

class ControlViewModel(
    private val user: AdminUser,
    private val repo: AdminFirestoreRepository
) : ViewModel() {

    private val _state = MutableStateFlow(ControlUiState())
    val state: StateFlow<ControlUiState> = _state.asStateFlow()

    init {
        viewModelScope.launch {
            repo.observeConfig()
                .catch { e -> emit(Result.failure(e)) }
                .collect { result ->
                    val cfg = result.getOrNull()
                    if (cfg != null) {
                        _state.update { s ->
                            s.copy(
                                loading = false,
                                error = null,
                                config = cfg,
                                messageDraft = if (s.draftDirty) s.messageDraft else cfg.maintenanceMessage
                            )
                        }
                    } else {
                        val err = ErrorMessages.firestore(result.exceptionOrNull())
                        _state.update { it.copy(loading = false, error = err) }
                    }
                }
        }
    }

    fun messageShown() {
        _state.update { it.copy(message = null) }
    }

    fun onMessageDraftChange(value: String) {
        _state.update { it.copy(messageDraft = value, draftDirty = true) }
    }

    fun onMaintenanceToggle(on: Boolean) {
        val s = _state.value
        if (s.busy) return
        if (on) {
            val check = ConfigValidator.validateMaintenanceMessage(s.messageDraft)
            if (check.error != null) {
                _state.update { it.copy(message = check.error) }
            } else {
                _state.update { it.copy(confirmMaintenanceOn = true) }
            }
        } else {
            write(
                mapOf<String, Any>("maintenanceEnabled" to false),
                "MAINTENANCE",
                "Maintenance OFF",
                "Maintenance mode turned off"
            )
        }
    }

    fun dismissMaintenanceConfirm() {
        _state.update { it.copy(confirmMaintenanceOn = false) }
    }

    fun confirmMaintenanceOn() {
        val check = ConfigValidator.validateMaintenanceMessage(_state.value.messageDraft)
        _state.update { it.copy(confirmMaintenanceOn = false) }
        if (check.error != null) {
            _state.update { it.copy(message = check.error) }
            return
        }
        _state.update { it.copy(draftDirty = false) }
        write(
            mapOf<String, Any>("maintenanceEnabled" to true, "maintenanceMessage" to check.value),
            "MAINTENANCE",
            "Maintenance ON: ${check.value}",
            "Maintenance mode is ON for everyone"
        )
    }

    fun saveMaintenanceMessage() {
        val check = ConfigValidator.validateMaintenanceMessage(_state.value.messageDraft)
        if (check.error != null) {
            _state.update { it.copy(message = check.error) }
            return
        }
        _state.update { it.copy(draftDirty = false) }
        write(
            mapOf<String, Any>("maintenanceMessage" to check.value),
            "MAINTENANCE_MESSAGE",
            "Message: ${check.value}",
            "Maintenance message saved"
        )
    }

    fun onFeatureToggle(key: String, enabled: Boolean) {
        if (!ConfigValidator.isAllowedFeature(key)) return
        val word = if (enabled) "ON" else "OFF"
        write(
            mapOf<String, Any>("features" to mapOf(key to enabled)),
            "FEATURE",
            "$key=$word",
            "$key turned $word"
        )
    }

    private fun write(fields: Map<String, Any>, action: String, summary: String, okMessage: String) {
        if (_state.value.busy) return
        _state.update { it.copy(busy = true) }
        viewModelScope.launch {
            val result = repo.mergeConfig(user.uid, fields)
            if (result.isSuccess) {
                val audit = repo.writeAudit(user.uid, action, summary)
                val msg = if (audit.isSuccess) okMessage else "$okMessage (audit entry failed)"
                _state.update { it.copy(busy = false, message = msg) }
            } else {
                val err = ErrorMessages.firestore(result.exceptionOrNull())
                _state.update { it.copy(busy = false, message = "Change failed: $err") }
            }
        }
    }
}
