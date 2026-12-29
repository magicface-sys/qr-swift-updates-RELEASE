package com.example.domain.qr

import android.graphics.Bitmap
import android.graphics.Color
import com.google.zxing.BarcodeFormat
import com.google.zxing.BinaryBitmap
import com.google.zxing.DecodeHintType
import com.google.zxing.EncodeHintType
import com.google.zxing.MultiFormatReader
import com.google.zxing.PlanarYUVLuminanceSource
import com.google.zxing.RGBLuminanceSource
import com.google.zxing.common.GlobalHistogramBinarizer
import com.google.zxing.common.HybridBinarizer
import com.google.zxing.qrcode.QRCodeWriter
import com.google.zxing.qrcode.decoder.ErrorCorrectionLevel

enum class QrErrorCorrection(
    val label: String,
    val description: String,
    val zxingLevel: ErrorCorrectionLevel,
    val maxUtf8Bytes: Int
) {
    LOW("L", "7% recovery", ErrorCorrectionLevel.L, 2953),
    MEDIUM("M", "15% recovery", ErrorCorrectionLevel.M, 2331),
    QUARTILE("Q", "25% recovery", ErrorCorrectionLevel.Q, 1663),
    HIGH("H", "30% recovery", ErrorCorrectionLevel.H, 1273)
}

class QrCodeEngine {

    /** What the Scan screen reads right now. The app sets it from the saved Scan setting (default Barcodes); a bare engine reads everything. */
    @Volatile
    var scanMode: ScanMode = ScanMode.ALL

    private fun hints(tryHarder: Boolean): Map<DecodeHintType, Any> = buildMap {
        put(DecodeHintType.POSSIBLE_FORMATS, scanMode.formats)
        put(DecodeHintType.CHARACTER_SET, "UTF-8")
        if (tryHarder) put(DecodeHintType.TRY_HARDER, true)
    }

    /**
     * Encodes a raw ZXing BitMatrix (1 module per pixel) for zero-bitmap-RAM vector rendering (PDF).
     */
    fun encodeBitMatrix(
        content: String,
        errorCorrection: QrErrorCorrection = QrErrorCorrection.MEDIUM,
        marginModules: Int = 1
    ): Result<com.google.zxing.common.BitMatrix> {
        if (content.isEmpty()) {
            return Result.failure(IllegalArgumentException("QR content cannot be empty."))
        }
        val byteCount = QrContentClassifier.utf8ByteLength(content)
        if (byteCount > QrContentClassifier.MAX_QR_UTF8_BYTES) {
            return Result.failure(
                IllegalArgumentException(
                    "Content is $byteCount UTF-8 bytes, exceeding the ${QrContentClassifier.MAX_QR_UTF8_BYTES}-byte QR standard limit."
                )
            )
        }
        val effectiveEc = selectFittingErrorCorrection(byteCount, errorCorrection)
        return runCatching {
            val hints = mapOf(
                EncodeHintType.CHARACTER_SET to "UTF-8",
                EncodeHintType.ERROR_CORRECTION to effectiveEc.zxingLevel,
                EncodeHintType.MARGIN to marginModules.coerceIn(0, 6)
            )
            QRCodeWriter().encode(content, BarcodeFormat.QR_CODE, 0, 0, hints)
        }
    }

    /**
     * Generates a high-contrast QR code Bitmap using explicit UTF-8 encoding
     * (supporting English, Hindi, Urdu, Unicode, emojis, and multiline text).
     * Automatically steps down error correction if content exceeds the chosen level's byte capacity
     * while remaining within Version 40-L capacity (2,953 UTF-8 bytes).
     */
    fun generateQrBitmap(
        content: String,
        sizePx: Int = 768,
        errorCorrection: QrErrorCorrection = QrErrorCorrection.MEDIUM,
        marginModules: Int = 2
    ): Result<Bitmap> {
        if (content.isEmpty()) {
            return Result.failure(IllegalArgumentException("QR content cannot be empty."))
        }
        val byteCount = QrContentClassifier.utf8ByteLength(content)
        if (byteCount > QrContentClassifier.MAX_QR_UTF8_BYTES) {
            return Result.failure(
                IllegalArgumentException(
                    "Content is $byteCount UTF-8 bytes, exceeding the ${QrContentClassifier.MAX_QR_UTF8_BYTES}-byte QR standard limit."
                )
            )
        }

        val effectiveEc = selectFittingErrorCorrection(byteCount, errorCorrection)
        val safeSize = sizePx.coerceIn(128, 2048)

        return runCatching {
            val hints = mapOf(
                EncodeHintType.CHARACTER_SET to "UTF-8",
                EncodeHintType.ERROR_CORRECTION to effectiveEc.zxingLevel,
                EncodeHintType.MARGIN to marginModules.coerceIn(0, 6)
            )

            val bitMatrix = QRCodeWriter().encode(
                content,
                BarcodeFormat.QR_CODE,
                safeSize,
                safeSize,
                hints
            )

            val width = bitMatrix.width
            val height = bitMatrix.height
            val pixels = IntArray(width * height)
            for (y in 0 until height) {
                val offset = y * width
                for (x in 0 until width) {
                    pixels[offset + x] = if (bitMatrix[x, y]) Color.BLACK else Color.WHITE
                }
            }

            Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888).apply {
                setPixels(pixels, 0, width, 0, 0, width, height)
            }
        }
    }

    /**
     * Fast real-time decoder for CameraX YUV_420_888 luminance plane bytes.
     * Avoids allocating full ARGB bitmaps per camera frame.
     */
    fun decodeFromYuv(
        yPlaneBytes: ByteArray,
        width: Int,
        height: Int
    ): String? {
        if (width <= 0 || height <= 0 || yPlaneBytes.size < width * height) return null

        val source = PlanarYUVLuminanceSource(
            yPlaneBytes,
            width,
            height,
            0,
            0,
            width,
            height,
            false
        )

        val reader = MultiFormatReader().apply { setHints(hints(false)) }
        return try {
            reader.decodeWithState(BinaryBitmap(HybridBinarizer(source))).text
        } catch (_: Exception) {
            try {
                reader.reset()
                reader.decodeWithState(BinaryBitmap(GlobalHistogramBinarizer(source))).text
            } catch (_: Exception) {
                null
            }
        } finally {
            reader.reset()
        }
    }

    /**
     * Decodes a QR code from a gallery Bitmap with automatic OOM-safe downscaling
     * and multi-pass binarizer fallback (Hybrid, GlobalHistogram, and Inverted).
     */
    fun decodeFromBitmap(bitmap: Bitmap): Result<String> {
        val workingBitmap = downscaleIfNeeded(bitmap, maxDimension = 1600)
        val shouldRecycleWorking = workingBitmap !== bitmap

        return try {
            val width = workingBitmap.width
            val height = workingBitmap.height
            val pixels = IntArray(width * height)
            workingBitmap.getPixels(pixels, 0, width, 0, 0, width, height)

            val source = RGBLuminanceSource(width, height, pixels)
            val reader = MultiFormatReader().apply { setHints(hints(true)) }

            val decodedText = tryDecodeWithBinarizers(reader, source)
                ?: tryDecodeWithBinarizers(reader, source.invert())

            if (decodedText != null) {
                Result.success(decodedText)
            } else {
                Result.failure(IllegalStateException("No code found in the image."))
            }
        } catch (t: Throwable) {
            Result.failure(t)
        } finally {
            if (shouldRecycleWorking && !workingBitmap.isRecycled) {
                workingBitmap.recycle()
            }
        }
    }

    private fun tryDecodeWithBinarizers(
        reader: MultiFormatReader,
        source: com.google.zxing.LuminanceSource
    ): String? {
        return try {
            reader.decodeWithState(BinaryBitmap(HybridBinarizer(source))).text
        } catch (_: Exception) {
            try {
                reader.reset()
                reader.decodeWithState(BinaryBitmap(GlobalHistogramBinarizer(source))).text
            } catch (_: Exception) {
                null
            }
        } finally {
            reader.reset()
        }
    }

    private fun selectFittingErrorCorrection(
        byteCount: Int,
        requested: QrErrorCorrection
    ): QrErrorCorrection {
        if (byteCount <= requested.maxUtf8Bytes) return requested
        return when {
            byteCount <= QrErrorCorrection.QUARTILE.maxUtf8Bytes -> QrErrorCorrection.QUARTILE
            byteCount <= QrErrorCorrection.MEDIUM.maxUtf8Bytes -> QrErrorCorrection.MEDIUM
            else -> QrErrorCorrection.LOW
        }
    }

    private fun downscaleIfNeeded(bitmap: Bitmap, maxDimension: Int): Bitmap {
        val maxSide = maxOf(bitmap.width, bitmap.height)
        if (maxSide <= maxDimension) return bitmap
        val scale = maxDimension.toFloat() / maxSide.toFloat()
        val targetWidth = (bitmap.width * scale).toInt().coerceAtLeast(1)
        val targetHeight = (bitmap.height * scale).toInt().coerceAtLeast(1)
        return Bitmap.createScaledBitmap(bitmap, targetWidth, targetHeight, true)
    }
}
