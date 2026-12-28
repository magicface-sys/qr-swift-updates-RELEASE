package com.example.domain.product

import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.util.Log
import androidx.core.content.FileProvider
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream

private const val TAG = "GoogleLensLauncher"

/**
 * Honest Google Lens Android intent helper.
 *
 * Google does not expose a public third-party SDK that returns structured Google Lens search
 * results back into another app. This helper accurately detects whether the official Google Lens
 * app (`com.google.ar.lens`) or Google App (`com.google.android.googlequicksearchbox`) is installed
 * on the device and supports sharing a temporary image via standard Android `ACTION_SEND` handoff.
 *
 * When Google Lens is unavailable—or when the user wants structured in-app product matches—
 * BigBee Picker's built-in Visual Product Search (Google ML Kit + Firebase AI Logic) handles everything
 * natively inside Product Finder.
 */
object GoogleLensLauncher {

    private const val PACKAGE_GOOGLE_LENS = "com.google.ar.lens"
    private const val PACKAGE_GOOGLE_APP = "com.google.android.googlequicksearchbox"
    private const val TEMP_DIR_NAME = "lens_temp"
    private const val TEMP_FILE_NAME = "lens_handoff.jpg"

    fun checkAvailability(context: Context): GoogleLensAvailability {
        val pm = context.packageManager
        if (isPackageInstalled(pm, PACKAGE_GOOGLE_LENS)) {
            return GoogleLensAvailability.STANDALONE_LENS
        }
        if (isPackageInstalled(pm, PACKAGE_GOOGLE_APP) && canHandleImageSend(pm, PACKAGE_GOOGLE_APP)) {
            return GoogleLensAvailability.GOOGLE_APP_LENS
        }
        return GoogleLensAvailability.UNAVAILABLE
    }

    /**
     * Hands off a single ephemeral compressed image to the installed Google Lens / Google App
     * via Android's standard ACTION_SEND intent. Call only after explicit user consent.
     */
    suspend fun launchWithImage(context: Context, bitmap: Bitmap): Boolean {
        val availability = checkAvailability(context)
        if (!availability.isAvailable) return false

        val targetPackage = when (availability) {
            GoogleLensAvailability.STANDALONE_LENS -> PACKAGE_GOOGLE_LENS
            GoogleLensAvailability.GOOGLE_APP_LENS -> PACKAGE_GOOGLE_APP
            GoogleLensAvailability.UNAVAILABLE -> return false
        }

        val uri = withContext(Dispatchers.IO) {
            runCatching {
                val dir = File(context.cacheDir, TEMP_DIR_NAME).apply { mkdirs() }
                val file = File(dir, TEMP_FILE_NAME)
                FileOutputStream(file).use { out ->
                    bitmap.compress(Bitmap.CompressFormat.JPEG, 88, out)
                }
                FileProvider.getUriForFile(
                    context,
                    "${context.packageName}.fileprovider",
                    file
                )
            }.onFailure { e ->
                Log.e(TAG, "Failed to prepare ephemeral image for Google Lens handoff", e)
            }.getOrNull()
        } ?: return false

        val sendIntent = Intent(Intent.ACTION_SEND).apply {
            type = "image/jpeg"
            putExtra(Intent.EXTRA_STREAM, uri)
            setPackage(targetPackage)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }

        return runCatching {
            context.startActivity(sendIntent)
            true
        }.onFailure { e ->
            Log.w(TAG, "Direct Google Lens handoff failed for $targetPackage", e)
        }.getOrDefault(false)
    }

    /**
     * Removes ephemeral Google Lens handoff cache files so captured images are never stored unnecessarily.
     */
    fun cleanupTempFiles(context: Context) {
        runCatching {
            val dir = File(context.cacheDir, TEMP_DIR_NAME)
            if (dir.exists()) {
                dir.listFiles()?.forEach { it.delete() }
            }
        }
    }

    private fun isPackageInstalled(pm: PackageManager, packageName: String): Boolean {
        return runCatching {
            pm.getPackageInfo(packageName, 0)
            true
        }.getOrDefault(false)
    }

    private fun canHandleImageSend(pm: PackageManager, packageName: String): Boolean {
        val probe = Intent(Intent.ACTION_SEND).apply {
            type = "image/jpeg"
            setPackage(packageName)
        }
        return runCatching {
            probe.resolveActivity(pm) != null
        }.getOrDefault(false)
    }
}
