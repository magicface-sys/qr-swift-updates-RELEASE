package com.example.ui.auth

import android.app.Activity
import android.content.Context
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.example.data.auth.AuthCancelledException
import com.example.data.auth.AuthRepository
import com.example.data.auth.AuthUser
import com.example.data.auth.PendingFeatureIntent
import com.example.data.auth.ProtectedFeature
import com.example.data.auth.RecentLoginRequiredException
import com.example.data.auth.UserAccountProfile
import com.example.data.local.UserPreferencesRepository
import com.example.data.notifications.NotificationEventHandler
import com.example.ui.theme.ThemeCustomization
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class AuthUiState(
    val user: AuthUser? = null,
    val profile: UserAccountProfile? = null,
    val isLoading: Boolean = false,
    val isSyncingTheme: Boolean = false,
    val isDeletingAccount: Boolean = false,
    val showAuthGate: Boolean = false,
    val showProfileScreen: Boolean = false,
    val pendingIntent: PendingFeatureIntent? = null,
    val grantedIntent: PendingFeatureIntent? = null,
    val errorMessage: String? = null,
    val statusMessage: String? = null
) {
    val isSignedIn: Boolean get() = user != null
}

class AuthViewModel(
    private val authRepository: AuthRepository,
    private val preferencesRepository: UserPreferencesRepository,
    private val notificationEventHandler: NotificationEventHandler? = null
) : ViewModel() {

    private val _uiState = MutableStateFlow(AuthUiState(user = authRepository.currentUser))
    val uiState: StateFlow<AuthUiState> = _uiState.asStateFlow()

    private var hasAttemptedSilentSignIn = false
    private var syncedUid: String? = null

    init {
        viewModelScope.launch {
            authRepository.observeAuthUser().collect { authUser ->
                if (authUser != null) {
                    val pending = _uiState.value.pendingIntent
                    _uiState.update { state ->
                        state.copy(
                            user = authUser,
                            isLoading = false,
                            showAuthGate = false,
                            errorMessage = null,
                            pendingIntent = null,
                            grantedIntent = pending ?: state.grantedIntent
                        )
                    }
                    if (syncedUid != authUser.uid) {
                        syncedUid = authUser.uid
                        syncAccountProfileOnSignIn(authUser)
                    }
                } else {
                    syncedUid = null
                    _uiState.update { state ->
                        state.copy(
                            user = null,
                            profile = null,
                            isLoading = false,
                            isSyncingTheme = false,
                            isDeletingAccount = false,
                            showProfileScreen = false,
                            grantedIntent = null
                        )
                    }
                }
            }
        }
    }

    /**
     * Non-blocking silent startup sign-in for returning Google accounts.
     * Never interrupts or forces login for Guest users.
     */
    fun attemptSilentSignInOnce(context: Context) {
        if (hasAttemptedSilentSignIn || _uiState.value.isSignedIn) return
        hasAttemptedSilentSignIn = true
        viewModelScope.launch {
            authRepository.attemptSilentSignIn(context)
        }
    }

    /**
     * Central Access-Control Guard for all Login-Required Features.
     * Returns true ONLY when authenticated; otherwise routes to AuthGateScreen and preserves
     * the exact intended action (including deep sub-actions like Scan to Select camera launch).
     */
    fun requestFeatureAccess(intent: PendingFeatureIntent): Boolean {
        if (_uiState.value.isSignedIn) {
            return true
        }
        _uiState.update {
            it.copy(
                pendingIntent = intent,
                showAuthGate = true,
                showProfileScreen = false,
                errorMessage = null,
                statusMessage = null
            )
        }
        return false
    }

    fun isFeatureUnlocked(@Suppress("UNUSED_PARAMETER") feature: ProtectedFeature): Boolean =
        _uiState.value.isSignedIn

    fun openSignInGate(requestedIntent: PendingFeatureIntent? = null) {
        _uiState.update {
            it.copy(
                pendingIntent = requestedIntent ?: it.pendingIntent,
                showAuthGate = true,
                showProfileScreen = false,
                errorMessage = null,
                statusMessage = null
            )
        }
    }

    fun dismissAuthGate() {
        _uiState.update {
            it.copy(
                showAuthGate = false,
                pendingIntent = null,
                isLoading = false,
                errorMessage = null
            )
        }
    }

    fun openProfileOrSignIn() {
        if (_uiState.value.isSignedIn) {
            _uiState.update {
                it.copy(
                    showProfileScreen = true,
                    showAuthGate = false,
                    errorMessage = null,
                    statusMessage = null
                )
            }
        } else {
            openSignInGate(null)
        }
    }

    fun closeProfileScreen() {
        _uiState.update { it.copy(showProfileScreen = false) }
    }

    fun consumeGrantedIntent() {
        _uiState.update { it.copy(grantedIntent = null) }
    }

    fun clearFeedbackMessages() {
        _uiState.update { it.copy(errorMessage = null, statusMessage = null) }
    }

    fun signInWithGoogle(activity: Activity) {
        if (_uiState.value.isLoading) return
        _uiState.update { it.copy(isLoading = true, errorMessage = null, statusMessage = null) }
        viewModelScope.launch {
            val result = authRepository.signInWithGoogle(activity)
            result.onSuccess { signedInUser ->
                val pending = _uiState.value.pendingIntent
                _uiState.update {
                    it.copy(
                        user = signedInUser,
                        isLoading = false,
                        showAuthGate = false,
                        pendingIntent = null,
                        grantedIntent = pending,
                        errorMessage = null,
                        statusMessage = "Signed in as ${signedInUser.displayName}"
                    )
                }
                notificationEventHandler?.onInteractiveSignInCompleted()
                if (syncedUid != signedInUser.uid) {
                    syncedUid = signedInUser.uid
                    syncAccountProfileOnSignIn(signedInUser)
                }
            }.onFailure { err ->
                when (err) {
                    is AuthCancelledException -> {
                        _uiState.update {
                            it.copy(
                                isLoading = false,
                                errorMessage = null,
                                statusMessage = "Sign-in cancelled. You can continue as a guest or try again."
                            )
                        }
                    }
                    else -> {
                        _uiState.update {
                            it.copy(
                                isLoading = false,
                                errorMessage = err.localizedMessage
                                    ?: "Unable to complete Google Sign-In. Please try again."
                            )
                        }
                    }
                }
            }
        }
    }

    fun saveThemeCustomization(
        customization: ThemeCustomization,
        syncToCloud: Boolean = true
    ) {
        viewModelScope.launch {
            preferencesRepository.saveThemeCustomization(customization)
            val currentUser = _uiState.value.user
            if (syncToCloud && currentUser != null) {
                _uiState.update { it.copy(isSyncingTheme = true) }
                val res = authRepository.saveThemePreferences(currentUser.uid, customization)
                res.onSuccess {
                    _uiState.update { state ->
                        state.copy(
                            isSyncingTheme = false,
                            profile = state.profile?.copy(
                                themeMode = customization.themeMode.name,
                                accentScheme = customization.accentScheme.name,
                                interfaceStyle = customization.interfaceStyle.name
                            ),
                            statusMessage = "Theme preferences saved to your account."
                        )
                    }
                }.onFailure { err ->
                    _uiState.update {
                        it.copy(
                            isSyncingTheme = false,
                            errorMessage = err.localizedMessage
                                ?: "Saved locally. Cloud theme sync will retry when online."
                        )
                    }
                }
            }
        }
    }

    fun updateDisplayName(newName: String) {
        val trimmed = newName.trim()
        val currentUser = _uiState.value.user ?: return
        if (trimmed.isEmpty() || trimmed.length > 80) {
            _uiState.update {
                it.copy(errorMessage = "Display name must be between 1 and 80 characters.")
            }
            return
        }
        viewModelScope.launch {
            _uiState.update { it.copy(isLoading = true, errorMessage = null) }
            val result = authRepository.updateDisplayName(currentUser.uid, trimmed)
            result.onSuccess {
                _uiState.update { state ->
                    state.copy(
                        isLoading = false,
                        user = state.user?.copy(displayName = trimmed),
                        profile = state.profile?.copy(displayName = trimmed),
                        statusMessage = "Profile name updated."
                    )
                }
            }.onFailure { err ->
                _uiState.update {
                    it.copy(
                        isLoading = false,
                        errorMessage = err.localizedMessage ?: "Failed to update display name."
                    )
                }
            }
        }
    }

    fun signOut(context: Context, onComplete: () -> Unit = {}) {
        viewModelScope.launch {
            _uiState.update { it.copy(isLoading = true, errorMessage = null) }
            val result = authRepository.signOut(context)
            result.onSuccess {
                preferencesRepository.resetCustomThemeToDefaults()
                notificationEventHandler?.onSignedOut()
                _uiState.update { state ->
                    state.copy(
                        user = null,
                        profile = null,
                        isLoading = false,
                        isSyncingTheme = false,
                        isDeletingAccount = false,
                        showProfileScreen = false,
                        grantedIntent = null,
                        errorMessage = null,
                        statusMessage = "Signed out. Guest mode is active."
                    )
                }
                onComplete()
            }.onFailure { err ->
                _uiState.update {
                    it.copy(
                        isLoading = false,
                        errorMessage = err.localizedMessage ?: "Failed to sign out."
                    )
                }
            }
        }
    }

    fun deleteAccount(context: Context, onDeleted: () -> Unit = {}) {
        if (_uiState.value.isDeletingAccount) return
        viewModelScope.launch {
            _uiState.update { it.copy(isDeletingAccount = true, errorMessage = null) }
            val result = authRepository.deleteAccount(context)
            result.onSuccess {
                preferencesRepository.resetCustomThemeToDefaults()
                notificationEventHandler?.onAccountDeleted()
                _uiState.update { state ->
                    state.copy(
                        user = null,
                        profile = null,
                        isLoading = false,
                        isSyncingTheme = false,
                        isDeletingAccount = false,
                        showProfileScreen = false,
                        grantedIntent = null,
                        errorMessage = null,
                        statusMessage = "Account and cloud preferences deleted."
                    )
                }
                onDeleted()
            }.onFailure { err ->
                val message = when (err) {
                    is RecentLoginRequiredException -> err.message
                        ?: "For security, please sign out and sign in again before deleting your account."
                    else -> err.localizedMessage ?: "Unable to delete account right now."
                }
                _uiState.update {
                    it.copy(
                        isDeletingAccount = false,
                        errorMessage = message
                    )
                }
            }
        }
    }

    private suspend fun syncAccountProfileOnSignIn(user: AuthUser) {
        val localTheme = runCatching { preferencesRepository.themeCustomization.first() }
            .getOrDefault(ThemeCustomization())
        val result = authRepository.loadOrCreateUserProfile(user, localTheme)
        result.onSuccess { profile ->
            // Font, text size and wallpaper are device-local; keep them across the cloud overwrite.
            val cloudTheme = profile.toThemeCustomization().copy(
                fontStyle = localTheme.fontStyle,
                textScalePercent = localTheme.textScalePercent,
                backgroundImageVersion = localTheme.backgroundImageVersion,
                backgroundDimPercent = localTheme.backgroundDimPercent
            )
            preferencesRepository.saveThemeCustomization(cloudTheme)
            _uiState.update { state ->
                state.copy(
                    profile = profile,
                    user = state.user?.copy(
                        displayName = profile.displayName.ifBlank { user.displayName }
                    ) ?: user
                )
            }
        }
    }

    class Factory(
        private val authRepository: AuthRepository,
        private val preferencesRepository: UserPreferencesRepository,
        private val notificationEventHandler: NotificationEventHandler? = null
    ) : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>): T {
            return AuthViewModel(authRepository, preferencesRepository, notificationEventHandler) as T
        }
    }
}
