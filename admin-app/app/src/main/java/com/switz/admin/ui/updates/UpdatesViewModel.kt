package com.switz.admin.ui.updates

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.switz.admin.data.AdminApiClient
import com.switz.admin.data.AdminFirestoreRepository
import com.switz.admin.data.ErrorMessages
import com.switz.admin.domain.AdminUser
import com.switz.admin.domain.ConfigValidator
import com.switz.admin.domain.ReleaseItem
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class UpdatesUiState(
    val releasesLoading: Boolean = true,
    val releases: List<ReleaseItem> = emptyList(),
    val releasesError: String? = null,
    val publishTarget: ReleaseItem? = null,
    val publishing: Boolean = false,
    val latestVersionName: String = "",
    val updateUrl: String = "",
    val minVersionCode: String = "0",
    val forceUpdateMessage: String = "",
    val configLoaded: Boolean = false,
    val showAnnounceConfirm: Boolean = false,
    val saving: Boolean = false,
    val message: String? = null
)

class UpdatesViewModel(
    private val user: AdminUser,
    private val api: AdminApiClient,
    private val repo: AdminFirestoreRepository
) : ViewModel() {

    private val _state = MutableStateFlow(UpdatesUiState())
    val state: StateFlow<UpdatesUiState> = _state.asStateFlow()

    init {
        refresh()
    }

    fun refresh() {
        loadReleases()
        loadConfig()
    }

    private fun loadReleases() {
        _state.update { it.copy(releasesLoading = true, releasesError = null) }
        viewModelScope.launch {
            val result = api.listReleases()
            val list = result.getOrNull()
            if (list != null) {
                _state.update { it.copy(releasesLoading = false, releases = list) }
            } else {
                val err = result.exceptionOrNull()?.message ?: "Could not load releases"
                _state.update { it.copy(releasesLoading = false, releasesError = err) }
            }
        }
    }

    private fun loadConfig() {
        viewModelScope.launch {
            val result = repo.getConfig()
            val cfg = result.getOrNull()
            if (cfg != null) {
                _state.update {
                    it.copy(
                        configLoaded = true,
                        latestVersionName = cfg.latestVersionName,
                        updateUrl = cfg.updateUrl,
                        minVersionCode = cfg.minVersionCode.toString(),
                        forceUpdateMessage = cfg.forceUpdateMessage
                    )
                }
            } else {
                val err = ErrorMessages.firestore(result.exceptionOrNull())
                _state.update { it.copy(message = "Could not load current update settings: $err") }
            }
        }
    }

    fun messageShown() {
        _state.update { it.copy(message = null) }
    }

    // ----- Publish a draft release -----

    fun requestPublish(item: ReleaseItem) {
        if (item.canPublish && !_state.value.publishing) {
            _state.update { it.copy(publishTarget = item) }
        }
    }

    fun dismissPublish() {
        _state.update { it.copy(publishTarget = null) }
    }

    fun confirmPublish() {
        val s = _state.value
        val target = s.publishTarget ?: return
        if (s.publishing) return
        _state.update { it.copy(publishing = true, publishTarget = null) }
        viewModelScope.launch {
            val result = api.publishRelease(target.id)
            if (result.isSuccess) {
                val label = target.tag.ifBlank { target.id.toString() }
                val audit = repo.writeAudit(user.uid, "PUBLISH_RELEASE", "Published $label")
                val msg = if (audit.isSuccess) "Published $label" else "Published $label (audit entry failed)"
                _state.update { it.copy(publishing = false, message = msg) }
                loadReleases()
            } else {
                val err = result.exceptionOrNull()?.message ?: "Publish failed"
                _state.update { it.copy(publishing = false, message = "Publish failed: $err") }
            }
        }
    }

    // ----- Announce update (appConfig fields) -----

    fun onVersionNameChange(v: String) {
        _state.update { it.copy(latestVersionName = v) }
    }

    fun onUpdateUrlChange(v: String) {
        _state.update { it.copy(updateUrl = v) }
    }

    fun onMinVersionChange(v: String) {
        _state.update { it.copy(minVersionCode = v.filter { c -> c.isDigit() || c == '-' }) }
    }

    fun onForceMessageChange(v: String) {
        _state.update { it.copy(forceUpdateMessage = v) }
    }

    fun requestSave() {
        val s = _state.value
        if (s.saving || !s.configLoaded) return
        val v = ConfigValidator.validateAnnounce(
            s.latestVersionName, s.updateUrl, s.minVersionCode, s.forceUpdateMessage
        )
        if (v.isValid) {
            _state.update { it.copy(showAnnounceConfirm = true) }
        }
    }

    fun dismissSave() {
        _state.update { it.copy(showAnnounceConfirm = false) }
    }

    fun confirmSave() {
        val s = _state.value
        if (s.saving || !s.configLoaded) return
        val c = ConfigValidator.validateAnnounce(
            s.latestVersionName, s.updateUrl, s.minVersionCode, s.forceUpdateMessage
        ).config
        if (c == null) {
            _state.update { it.copy(showAnnounceConfirm = false) }
            return
        }
        _state.update { it.copy(saving = true, showAnnounceConfirm = false) }
        viewModelScope.launch {
            val fields = mapOf<String, Any>(
                "latestVersionName" to c.latestVersionName,
                "updateUrl" to c.updateUrl,
                "minVersionCode" to c.minVersionCode,
                "forceUpdateMessage" to c.forceUpdateMessage
            )
            val result = repo.mergeConfig(user.uid, fields)
            if (result.isSuccess) {
                val name = c.latestVersionName.ifEmpty { "-" }
                val audit = repo.writeAudit(
                    user.uid,
                    "ANNOUNCE_UPDATE",
                    "latest=$name minVersionCode=${c.minVersionCode}"
                )
                val msg = if (audit.isSuccess) "Update announcement saved" else "Saved (audit entry failed)"
                _state.update { it.copy(saving = false, message = msg) }
            } else {
                val err = ErrorMessages.firestore(result.exceptionOrNull())
                _state.update { it.copy(saving = false, message = "Save failed: $err") }
            }
        }
    }
}
