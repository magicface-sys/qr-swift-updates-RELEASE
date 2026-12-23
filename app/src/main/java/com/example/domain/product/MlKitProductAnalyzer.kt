package com.example.domain.product

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Matrix
import android.graphics.Rect
import android.net.Uri
import android.util.Log
import com.google.android.gms.tasks.Task
import com.google.mlkit.vision.barcode.BarcodeScannerOptions
import com.google.mlkit.vision.barcode.BarcodeScanning
import com.google.mlkit.vision.barcode.common.Barcode
import com.google.mlkit.vision.common.InputImage
import com.google.mlkit.vision.text.TextRecognition
import com.google.mlkit.vision.text.latin.TextRecognizerOptions
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException

private const val TAG = "MlKitProductAnalyzer"

/**
 * Purely on-device visual analyzer powered by Google ML Kit Text Recognition and
 * Google ML Kit Barcode Scanning. Runs locally with zero network upload so users can
 * inspect, verify, and edit detected text and EAN/UPC/GTIN codes before searching online.
 */
class MlKitProductAnalyzer {

    private val textRecognizer by lazy {
        TextRecognition.getClient(TextRecognizerOptions.DEFAULT_OPTIONS)
    }

    private val barcodeScanner by lazy {
        val options = BarcodeScannerOptions.Builder()
            .setBarcodeFormats(
                Barcode.FORMAT_EAN_13,
                Barcode.FORMAT_EAN_8,
                Barcode.FORMAT_UPC_A,
                Barcode.FORMAT_UPC_E,
                Barcode.FORMAT_CODE_128,
                Barcode.FORMAT_CODE_39,
                Barcode.FORMAT_CODE_93,
                Barcode.FORMAT_ITF,
                Barcode.FORMAT_DATA_MATRIX,
                Barcode.FORMAT_QR_CODE
            )
            .build()
        BarcodeScanning.getClient(options)
    }

    suspend fun analyzeBitmap(bitmap: Bitmap): LocalScanExtraction = withContext(Dispatchers.Default) {
        val width = bitmap.width.coerceAtLeast(1).toFloat()
        val height = bitmap.height.coerceAtLeast(1).toFloat()
        val inputImage = InputImage.fromBitmap(bitmap, 0)

        val textBlocks = try {
            val visionText = textRecognizer.process(inputImage).awaitTask()
            visionText.textBlocks.mapNotNull { block ->
                val clean = block.text.trim()
                if (clean.isEmpty()) null
                else DetectedTextBlock(
                    text = clean,
                    bounds = block.boundingBox?.toNormalizedRect(width, height)
                )
            }
        } catch (e: kotlinx.coroutines.CancellationException) {
            throw e
        } catch (e: Throwable) {
            Log.w(TAG, "ML Kit text recognition failed", e)
            emptyList()
        }

        val barcodes = try {
            val rawBarcodes = barcodeScanner.process(inputImage).awaitTask()
            rawBarcodes.mapNotNull { barcode ->
                val value = barcode.rawValue?.trim().orEmpty()
                if (value.isEmpty()) null
                else {
                    val formatInfo = classifyBarcodeFormat(barcode.format)
                    DetectedProductBarcode(
                        rawValue = value,
                        formatLabel = formatInfo.first,
                        isProductCode = formatInfo.second,
                        bounds = barcode.boundingBox?.toNormalizedRect(width, height)
                    )
                }
            }
        } catch (e: kotlinx.coroutines.CancellationException) {
            throw e
        } catch (e: Throwable) {
            Log.w(TAG, "ML Kit barcode scanning failed", e)
            emptyList()
        }

        val primaryBarcode = barcodes.firstOrNull { it.isProductCode } ?: barcodes.firstOrNull()
        val ocrCombined = textBlocks.joinToString("\n") { it.text }
        val extractedCodeHint = primaryBarcode?.rawValue ?: extractGtinOrSkuFromText(ocrCombined)
        val inferredName = inferProductQueryFromBlocks(textBlocks, extractedCodeHint)

        LocalScanExtraction(
            textBlocks = textBlocks,
            barcodes = barcodes,
            primaryBarcode = primaryBarcode,
            extractedCodeHint = extractedCodeHint,
            inferredProductName = inferredName
        )
    }

    /**
     * Decodes a user-selected gallery photo strictly in-memory, scaled to <= maxDimension px.
     * Never writes or duplicates the user's photo to disk.
     */
    suspend fun decodeGalleryBitmap(
        context: Context,
        uri: Uri,
        maxDimension: Int = 1280
    ): Bitmap? = withContext(Dispatchers.IO) {
        runCatching {
            val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            context.contentResolver.openInputStream(uri)?.use { stream ->
                BitmapFactory.decodeStream(stream, null, bounds)
            }
            if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return@runCatching null

            var sampleSize = 1
            while (bounds.outWidth / sampleSize > maxDimension * 2 ||
                bounds.outHeight / sampleSize > maxDimension * 2
            ) {
                sampleSize *= 2
            }

            val decodeOpts = BitmapFactory.Options().apply {
                inSampleSize = sampleSize
                inPreferredConfig = Bitmap.Config.ARGB_8888
            }
            val decoded = context.contentResolver.openInputStream(uri)?.use { stream ->
                BitmapFactory.decodeStream(stream, null, decodeOpts)
            } ?: return@runCatching null

            scaleBitmapIfNeeded(decoded, maxDimension)
        }.onFailure { e ->
            Log.e(TAG, "Failed to decode gallery photo", e)
        }.getOrNull()
    }

    companion object {
        private val GTIN_REGEX = Regex("""\b(\d{8}|\d{12}|\d{13}|\d{14})\b""")
        private val MODEL_SKU_REGEX = Regex(
            """(?i)\b(?:model|sku|item|part|ref|p/n)[\s:#-]*([A-Z0-9][A-Z0-9._-]{2,20})\b"""
        )

        fun scaleBitmapIfNeeded(bitmap: Bitmap, maxDimension: Int): Bitmap {
            val maxSide = maxOf(bitmap.width, bitmap.height)
            if (maxSide <= maxDimension) return bitmap
            val scale = maxDimension.toFloat() / maxSide.toFloat()
            val matrix = Matrix().apply { postScale(scale, scale) }
            val scaled = Bitmap.createBitmap(bitmap, 0, 0, bitmap.width, bitmap.height, matrix, true)
            if (scaled !== bitmap) {
                bitmap.recycle()
            }
            return scaled
        }

        fun extractGtinOrSkuFromText(text: String): String? {
            if (text.isBlank()) return null
            val gtin = GTIN_REGEX.find(text)?.groupValues?.getOrNull(1)
            if (!gtin.isNullOrBlank()) return gtin
            return MODEL_SKU_REGEX.find(text)?.groupValues?.getOrNull(1)?.trim()
        }

        fun inferProductQueryFromBlocks(
            blocks: List<DetectedTextBlock>,
            excludedCode: String? = null
        ): String {
            if (blocks.isEmpty()) return ""
            // Prioritize larger / higher-area text blocks (brand & product title on packaging)
            val rankedLines = blocks
                .sortedByDescending { block ->
                    val b = block.bounds
                    val area = if (b != null) (b.right - b.left) * (b.bottom - b.top) else 0.01f
                    area
                }
                .flatMap { it.text.lines() }
                .map { it.trim() }
                .filter { line ->
                    line.length in 2..60 &&
                        line != excludedCode &&
                        !line.all { ch -> ch.isDigit() || ch == ' ' || ch == '-' } &&
                        !line.lowercase().startsWith("ingredients") &&
                        !line.lowercase().startsWith("nutrition")
                }
                .distinct()
                .take(3)

            return rankedLines.joinToString(" ").take(90).trim()
        }

        private fun classifyBarcodeFormat(format: Int): Pair<String, Boolean> = when (format) {
            Barcode.FORMAT_EAN_13 -> "EAN-13" to true
            Barcode.FORMAT_EAN_8 -> "EAN-8" to true
            Barcode.FORMAT_UPC_A -> "UPC-A" to true
            Barcode.FORMAT_UPC_E -> "UPC-E" to true
            Barcode.FORMAT_ITF -> "GTIN / ITF" to true
            Barcode.FORMAT_CODE_128 -> "CODE-128 / SKU" to true
            Barcode.FORMAT_CODE_39 -> "CODE-39 / SKU" to true
            Barcode.FORMAT_CODE_93 -> "CODE-93 / SKU" to true
            Barcode.FORMAT_DATA_MATRIX -> "GS1 DataMatrix" to true
            Barcode.FORMAT_QR_CODE -> "QR Code" to false
            else -> "Barcode" to true
        }

        private fun Rect.toNormalizedRect(width: Float, height: Float): NormalizedRect {
            return NormalizedRect(
                left = (left / width).coerceIn(0f, 1f),
                top = (top / height).coerceIn(0f, 1f),
                right = (right / width).coerceIn(0f, 1f),
                bottom = (bottom / height).coerceIn(0f, 1f)
            )
        }
    }
}

private suspend fun <T> Task<T>.awaitTask(): T = suspendCancellableCoroutine { cont ->
    addOnSuccessListener { result ->
        if (cont.isActive) cont.resume(result)
    }
    addOnFailureListener { exception ->
        if (cont.isActive) cont.resumeWithException(exception)
    }
    addOnCanceledListener {
        cont.cancel()
    }
}
