package com.example

import com.example.data.remote.GateState
import com.example.data.remote.RemoteAppConfig
import com.example.data.remote.RemoteConfigPolicy
import com.example.data.remote.RemoteFeature
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class RemoteConfigPolicyTest {
    @Test fun defaultConfigIsOpen() {
        assertEquals(GateState.Open, RemoteConfigPolicy.evaluate(RemoteAppConfig(), 10))
    }

    @Test fun maintenanceWinsOverForceUpdate() {
        val c = RemoteAppConfig(maintenanceEnabled = true, maintenanceMessage = "Down", minVersionCode = 99)
        assertEquals(GateState.Maintenance("Down"), RemoteConfigPolicy.evaluate(c, 10))
    }

    @Test fun blankMessagesUseDefaults() {
        val m = RemoteConfigPolicy.evaluate(RemoteAppConfig(maintenanceEnabled = true), 10) as GateState.Maintenance
        assertEquals(RemoteConfigPolicy.DEFAULT_MAINTENANCE_MESSAGE, m.message)
        val f = RemoteConfigPolicy.evaluate(RemoteAppConfig(minVersionCode = 11), 10) as GateState.ForceUpdate
        assertEquals(RemoteConfigPolicy.DEFAULT_FORCE_UPDATE_MESSAGE, f.message)
    }

    @Test fun forceUpdateBoundaries() {
        val c = RemoteAppConfig(minVersionCode = 10, forceUpdateMessage = "Go", updateUrl = "https://github.com/magicface-sys/a")
        assertEquals(GateState.Open, RemoteConfigPolicy.evaluate(c, 10))
        assertEquals(GateState.Open, RemoteConfigPolicy.evaluate(c, 11))
        assertEquals(
            GateState.ForceUpdate("Go", "https://github.com/magicface-sys/a"),
            RemoteConfigPolicy.evaluate(c, 9)
        )
    }

    @Test fun minVersionZeroIsOff() {
        assertEquals(GateState.Open, RemoteConfigPolicy.evaluate(RemoteAppConfig(minVersionCode = 0), 0))
    }

    @Test fun featuresDefaultEnabled() {
        val c = RemoteAppConfig()
        RemoteFeature.entries.forEach { assertTrue(RemoteConfigPolicy.isFeatureEnabled(c, it)) }
    }

    @Test fun disabledFeatureOnlyAffectsItself() {
        val c = RemoteAppConfig(features = mapOf(RemoteFeature.BULK_STUDIO.key to false))
        assertFalse(RemoteConfigPolicy.isFeatureEnabled(c, RemoteFeature.BULK_STUDIO))
        assertTrue(RemoteConfigPolicy.isFeatureEnabled(c, RemoteFeature.PRODUCT_FINDER))
    }

    @Test fun featureKeysMatchContract() {
        assertEquals(
            listOf("productFinder", "websiteStudio", "googleSheets", "bulkStudio", "containerGenerator"),
            RemoteFeature.entries.map { it.key }
        )
    }
}
