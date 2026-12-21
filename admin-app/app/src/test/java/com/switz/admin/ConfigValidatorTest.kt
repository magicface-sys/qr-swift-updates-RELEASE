package com.switz.admin

import com.switz.admin.domain.ConfigValidator
import com.switz.admin.domain.FeatureFlags
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ConfigValidatorTest {
    private val prefix = "https://github.com/magicface-sys/"

    @Test
    fun allEmptyIsValidWithZeroMin() {
        val v = ConfigValidator.validateAnnounce("", "", "", "")
        assertTrue(v.isValid)
        assertEquals(0, v.config!!.minVersionCode)
    }

    @Test
    fun minVersionRules() {
        assertEquals(12, ConfigValidator.validateAnnounce("", "", " 12 ", "").config!!.minVersionCode)
        assertEquals(0, ConfigValidator.validateAnnounce("", "", "0", "").config!!.minVersionCode)
        assertNotNull(ConfigValidator.validateAnnounce("", "", "-1", "").minVersionError)
        assertNotNull(ConfigValidator.validateAnnounce("", "", "abc", "").minVersionError)
        assertNotNull(ConfigValidator.validateAnnounce("", "", "99999999999", "").minVersionError)
    }

    @Test
    fun versionNameBoundary() {
        assertTrue(ConfigValidator.validateAnnounce("v".repeat(32), "", "0", "").isValid)
        assertNotNull(ConfigValidator.validateAnnounce("v".repeat(33), "", "0", "").versionNameError)
    }

    @Test
    fun messageBoundary() {
        assertTrue(ConfigValidator.validateAnnounce("", "", "0", "m".repeat(300)).isValid)
        assertNotNull(ConfigValidator.validateAnnounce("", "", "0", "m".repeat(301)).messageError)
        assertNull(ConfigValidator.validateMaintenanceMessage("m".repeat(300)).error)
        assertNotNull(ConfigValidator.validateMaintenanceMessage("m".repeat(301)).error)
    }

    @Test
    fun urlRules() {
        assertTrue(ConfigValidator.validateAnnounce("", prefix + "app/releases", "0", "").isValid)
        assertNotNull(ConfigValidator.validateAnnounce("", "https://example.com/", "0", "").urlError)
        assertNotNull(ConfigValidator.validateAnnounce("", "http://github.com/magicface-sys/x", "0", "").urlError)
    }

    @Test
    fun maintenanceMessageIsCleaned() {
        assertEquals("Back soon", ConfigValidator.validateMaintenanceMessage("  Back\u0000 soon \n").value)
    }

    @Test
    fun featureKeys() {
        for (k in FeatureFlags.KEYS) assertTrue(ConfigValidator.isAllowedFeature(k))
        assertEquals(5, FeatureFlags.KEYS.size)
        assertFalse(ConfigValidator.isAllowedFeature("somethingElse"))
    }
}
