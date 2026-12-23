package com.example.domain.assistant

import android.graphics.Bitmap
import com.google.mlkit.vision.common.InputImage
import com.google.mlkit.vision.label.ImageLabeling
import com.google.mlkit.vision.label.defaults.ImageLabelerOptions
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import kotlin.coroutines.resume

/** On-device object/scene recognition (ML Kit image labeling). */
class PhotoLabeler {
    private val labeler by lazy {
        ImageLabeling.getClient(ImageLabelerOptions.Builder().setConfidenceThreshold(0.6f).build())
    }

    /** Labels such as "Bottle", "Food", "Shoe" with confidence 0..1, best first. */
    suspend fun label(bitmap: Bitmap): List<Pair<String, Float>> = withContext(Dispatchers.Default) {
        try {
            suspendCancellableCoroutine<List<Pair<String, Float>>> { cont ->
                labeler.process(InputImage.fromBitmap(bitmap, 0))
                    .addOnSuccessListener { labels ->
                        if (cont.isActive) cont.resume(labels.map { it.text to it.confidence }.sortedByDescending { it.second })
                    }
                    .addOnFailureListener { if (cont.isActive) cont.resume(emptyList()) }
                    .addOnCanceledListener { if (cont.isActive) cont.cancel() }
            }
        } catch (e: CancellationException) {
            throw e
        } catch (_: Throwable) {
            emptyList()
        }
    }
}
