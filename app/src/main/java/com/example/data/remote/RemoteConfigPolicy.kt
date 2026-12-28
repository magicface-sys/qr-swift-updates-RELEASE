package com.example.data.remote

sealed interface GateState {
    data object Open : GateState
    data class Maintenance(val message: String) : GateState
    data class ForceUpdate(val message: String, val url: String) : GateState
}

/** Pure decision logic (no Android dependencies). */
object RemoteConfigPolicy {

    const val DEFAULT_MAINTENANCE_MESSAGE =
        "BigBee Picker is undergoing maintenance. Please try again shortly."
    const val DEFAULT_FORCE_UPDATE_MESSAGE =
        "A required update is available. Please update BigBee Picker to continue."

    /** Maintenance wins over force update. minVersionCode 0 (or less) disables the update gate. */
    fun evaluate(config: RemoteAppConfig, installedVersionCode: Int): GateState {
        if (config.maintenanceEnabled) {
            return GateState.Maintenance(
                config.maintenanceMessage.ifBlank { DEFAULT_MAINTENANCE_MESSAGE }
            )
        }
        if (config.minVersionCode > 0 && installedVersionCode < config.minVersionCode) {
            return GateState.ForceUpdate(
                message = config.forceUpdateMessage.ifBlank { DEFAULT_FORCE_UPDATE_MESSAGE },
                url = config.updateUrl
            )
        }
        return GateState.Open
    }

    fun isFeatureEnabled(config: RemoteAppConfig, feature: RemoteFeature): Boolean =
        config.features[feature.key] ?: true
}
