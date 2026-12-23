package com.example.data.appearance

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.ImageDecoder
import android.net.Uri
import android.os.Build
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File

/**
 * Stores the user's custom wallpaper privately inside the app (filesDir), downsampled so it
 * stays light on memory. The picked image is copied, so it keeps working if the original
 * is deleted, and nothing is uploaded anywhere.
 */
class BackgroundImageStore(private val context: Context) {

    private val dir get() = File(context.filesDir, "appearance")
    private val file get() = File(dir, FILE_NAME)

    /** Imports [uri]; returns a non-zero version stamp on success or null on failure. */
    suspend fun import(uri: Uri): Long? = withContext(Dispatchers.IO) {
        val tmp = File(dir, "$FILE_NAME.tmp")
        runCatching {
            val bitmap = decodeDownsampled(uri) ?: return@runCatching null
            dir.mkdirs()
            try {
                tmp.outputStream().use { out ->
                    check(bitmap.compress(Bitmap.CompressFormat.JPEG, 85, out)) {
                        "Failed to compress wallpaper image."
                    }
                }
            } finally {
                if (!bitmap.isRecycled) bitmap.recycle()
            }
            if (!tmp.renameTo(file)) {
                tmp.copyTo(file, overwrite = true)
                tmp.delete()
            }
            System.currentTimeMillis().coerceAtLeast(1L)
        }.onFailure {
            runCatching { tmp.delete() }
        }.getOrNull()
    }

    suspend fun load(): Bitmap? = withContext(Dispatchers.IO) {
        runCatching {
            if (file.exists()) BitmapFactory.decodeFile(file.absolutePath) else null
        }.getOrNull()
    }

    suspend fun clear() = withContext(Dispatchers.IO) {
        runCatching { file.delete() }
        Unit
    }

    private fun decodeDownsampled(uri: Uri): Bitmap? {
        if (Build.VERSION.SDK_INT >= 28) {
            val source = ImageDecoder.createSource(context.contentResolver, uri)
            return ImageDecoder.decodeBitmap(source) { decoder, info, _ ->
                decoder.allocator = ImageDecoder.ALLOCATOR_SOFTWARE
                val scale = scaleFor(info.size.width, info.size.height)
                if (scale < 1f) {
                    decoder.setTargetSize(
                        (info.size.width * scale).toInt().coerceAtLeast(1),
                        (info.size.height * scale).toInt().coerceAtLeast(1)
                    )
                }
            }
        }
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        context.contentResolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, bounds) }
        val opts = BitmapFactory.Options().apply {
            inSampleSize = sampleSizeFor(bounds.outWidth, bounds.outHeight)
        }
        return context.contentResolver.openInputStream(uri)?.use {
            BitmapFactory.decodeStream(it, null, opts)
        }
    }

    companion object {
        const val FILE_NAME = "background.jpg"
        const val MAX_EDGE_PX = 1600

        fun scaleFor(width: Int, height: Int): Float {
            val longest = maxOf(width, height)
            return if (longest <= MAX_EDGE_PX) 1f else MAX_EDGE_PX.toFloat() / longest
        }

        fun sampleSizeFor(width: Int, height: Int): Int {
            var sample = 1
            var longest = maxOf(width, height)
            while (longest / 2 >= MAX_EDGE_PX) {
                sample *= 2
                longest /= 2
            }
            return sample
        }
    }
}
