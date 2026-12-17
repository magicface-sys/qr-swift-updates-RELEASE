package com.example

import com.example.data.updates.GithubReleaseParser
import com.example.data.updates.VersionComparator
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class UpdateCheckerTest {

    @Test
    fun newerVersion_isDetected() {
        assertTrue(VersionComparator.isNewer("v2.2.0", "2.1.0"))
        assertTrue(VersionComparator.isNewer("2.10.0", "2.9.9"))
        assertTrue(VersionComparator.isNewer("3", "2.9.9"))
        assertTrue(VersionComparator.isNewer("2.1.0.1", "2.1.0"))
    }

    @Test
    fun sameOrOlderVersion_isIgnored() {
        assertFalse(VersionComparator.isNewer("v2.1.0", "2.1.0"))
        assertFalse(VersionComparator.isNewer("2.1", "2.1.0"))
        assertFalse(VersionComparator.isNewer("2.0.9", "2.1.0"))
    }

    @Test
    fun suffixesAndGarbage_doNotCrashOrFalseAlarm() {
        assertFalse(VersionComparator.isNewer("2.1.0-beta", "2.1.0"))
        assertTrue(VersionComparator.isNewer("2.2.0-rc1", "2.1.0-debug"))
        assertFalse(VersionComparator.isNewer("latest", "2.1.0"))
        assertFalse(VersionComparator.isNewer("2.2.0", ""))
    }

    @Test
    fun parser_readsOfficialRelease() {
        val json = """
            {"tag_name":"v2.2.0","name":"QR Swift 2.2","draft":false,"prerelease":false,
             "html_url":"https://github.com/magicface-sys/qr-swift-updates-release/releases/tag/v2.2.0",
             "body":"## What's new\n- Notification center"}
        """.trimIndent()
        val release = GithubReleaseParser.parse(json)
        assertNotNull(release)
        assertEquals("2.2.0", release!!.version)
        assertEquals("QR Swift 2.2", release.title)
    }

    @Test
    fun parser_rejectsDraftsPrereleasesAndForeignLinks() {
        assertNull(GithubReleaseParser.parse("""{"draft":true,"tag_name":"v9.0.0","html_url":"https://github.com/magicface-sys/x"}"""))
        assertNull(GithubReleaseParser.parse("""{"prerelease":true,"tag_name":"v9.0.0","html_url":"https://github.com/magicface-sys/x"}"""))
        assertNull(GithubReleaseParser.parse("""{"tag_name":"v9.0.0","html_url":"https://evil.example/download"}"""))
        assertNull(GithubReleaseParser.parse("not json"))
    }
}
