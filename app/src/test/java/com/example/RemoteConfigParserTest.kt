package com.example

import com.example.data.remote.RemoteAppConfig
import com.example.data.remote.RemoteConfigParser
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class RemoteConfigParserTest {
    private val trusted = "https://github.com/magicface-sys/qr-swift-updates-release/releases/latest"

    @Test fun nullAndEmptyAreUnrestricted() {
        assertEquals(RemoteAppConfig(), RemoteConfigParser.parse(null))
        assertEquals(RemoteAppConfig(), RemoteConfigParser.parse(emptyMap()))
    }

    @Test fun validDocumentParses() {
        val c = RemoteConfigParser.parse(
            mapOf(
                "maintenanceEnabled" to true,
                "maintenanceMessage" to "Back soon",
                "minVersionCode" to 12L,
                "forceUpdateMessage" to "Update",
                "updateUrl" to trusted,
                "latestVersionName" to "2.5.0",
                "features" to mapOf("bulkStudio" to false, "productFinder" to true)
            )
        )
        assertTrue(c.maintenanceEnabled)
        assertEquals("Back soon", c.maintenanceMessage)
        assertEquals(12, c.minVersionCode)
        assertEquals(trusted, c.updateUrl)
        assertEquals("2.5.0", c.latestVersionName)
        assertEquals(false, c.features["bulkStudio"])
        assertEquals(true, c.features["productFinder"])
    }

    @Test fun wrongTypesFallBackToDefaults() {
        val c = RemoteConfigParser.parse(
            mapOf(
                "maintenanceEnabled" to "true",
                "maintenanceMessage" to 5,
                "minVersionCode" to "9",
                "features" to "nope"
            )
        )
        assertEquals(RemoteAppConfig(), c)
    }

    @Test fun negativeAndHugeVersionCodesAreClamped() {
        assertEquals(0, RemoteConfigParser.parse(mapOf("minVersionCode" to -4L)).minVersionCode)
        assertEquals(Int.MAX_VALUE, RemoteConfigParser.parse(mapOf("minVersionCode" to Long.MAX_VALUE)).minVersionCode)
    }

    @Test fun stringsAreTruncatedAndControlCharsStripped() {
        val c = RemoteConfigParser.parse(
            mapOf(
                "maintenanceMessage" to "a\u0000b" + "x".repeat(400),
                "latestVersionName" to "v".repeat(100)
            )
        )
        assertEquals(300, c.maintenanceMessage.length)
        assertTrue(c.maintenanceMessage.startsWith("ab"))
        assertEquals(32, c.latestVersionName.length)
    }

    @Test fun untrustedUpdateUrlIsDropped() {
        assertEquals("", RemoteConfigParser.parse(mapOf("updateUrl" to "https://evil.example/x")).updateUrl)
        assertEquals("", RemoteConfigParser.parse(mapOf("updateUrl" to "http://github.com/magicface-sys/x")).updateUrl)
        assertEquals("", RemoteConfigParser.parse(mapOf("updateUrl" to "")).updateUrl)
    }

    @Test fun unknownAndNonBooleanFeatureKeysIgnored() {
        val c = RemoteConfigParser.parse(
            mapOf("features" to mapOf("hackMode" to false, "bulkStudio" to "no", "googleSheets" to false))
        )
        assertFalse(c.features.containsKey("hackMode"))
        assertFalse(c.features.containsKey("bulkStudio"))
        assertEquals(false, c.features["googleSheets"])
    }
}
