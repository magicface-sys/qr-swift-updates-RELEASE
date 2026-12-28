package com.example

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import androidx.test.core.app.ApplicationProvider
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class ExampleRobolectricTest {

    @Test
    fun `app name matches BigBee Picker branding`() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val appName = context.getString(R.string.app_name)
        assertEquals("BigBee Picker", appName)
    }

    @Test
    fun `manifest enforces minimal permissions for qr studio and product finder`() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val pkgInfo = context.packageManager.getPackageInfo(
            context.packageName,
            PackageManager.GET_PERMISSIONS
        )
        val perms = pkgInfo.requestedPermissions?.toSet().orEmpty()

        assertTrue("CAMERA permission should be declared", Manifest.permission.CAMERA in perms)
        assertTrue("INTERNET permission should be declared for Product Finder", Manifest.permission.INTERNET in perms)
        assertFalse("READ_EXTERNAL_STORAGE must not be requested", Manifest.permission.READ_EXTERNAL_STORAGE in perms)
        assertFalse("WRITE_EXTERNAL_STORAGE must not be requested", Manifest.permission.WRITE_EXTERNAL_STORAGE in perms)
        assertFalse("READ_MEDIA_IMAGES must not be requested", "android.permission.READ_MEDIA_IMAGES" in perms)
        assertFalse("QUERY_ALL_PACKAGES must not be requested", "android.permission.QUERY_ALL_PACKAGES" in perms)
    }
}
