package com.example.domain.container

import android.content.Context
import android.net.Uri
import android.util.Log
import com.example.domain.product.MlKitProductAnalyzer
import com.google.mlkit.vision.common.InputImage
import com.google.mlkit.vision.text.TextRecognition
import com.google.mlkit.vision.text.latin.TextRecognizerOptions
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException

/** On-device OCR (ML Kit). Photos never leave the phone. Returns text with one recognised line per row. */
class ContainerTextRecognizer {

    private val recognizer by lazy { TextRecognition.getClient(TextRecognizerOptions.DEFAULT_OPTIONS) }
    private val decoder = MlKitProductAnalyzer()

    suspend fun recognize(context: Context, uri: Uri): Result<String> = withContext(Dispatchers.Default) {
        try {
            // Container plates are small print: decode larger than the product finder does.
            val bitmap = decoder.decodeGalleryBitmap(context, uri, maxDimension = 3000)
                ?: error("Could not read this image.")
            try {
                val image = InputImage.fromBitmap(bitmap, 0)
                val text = suspendCancellableCoroutine<com.google.mlkit.vision.text.Text> { cont ->
                    recognizer.process(image)
                        .addOnSuccessListener { if (cont.isActive) cont.resume(it) }
                        .addOnFailureListener { if (cont.isActive) cont.resumeWithException(it) }
                        .addOnCanceledListener { if (cont.isActive) cont.cancel() }
                }
                Result.success(
                    text.textBlocks
                        .flatMap { block -> block.lines.map { it.text.trim() } }
                        .filter { it.isNotEmpty() }
                        .joinToString("\n")
                )
            } finally {
                if (!bitmap.isRecycled) bitmap.recycle()
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Throwable) {
            Log.w("ContainerOcr", "OCR failed", e)
            Result.failure(e)
        }
    }
}
