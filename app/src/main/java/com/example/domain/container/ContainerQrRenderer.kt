package com.example.domain.container

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Typeface
import com.example.domain.qr.QrCodeEngine
import com.example.domain.qr.QrErrorCorrection

enum class ModuleShape(val label: String) {
    SQUARE("Square"), ROUNDED("Rounded"), DOTS("Dots")
}

/** Everything a user can customise about the generated container QR codes. */
data class ContainerQrStyle(
    val foreground: Int = Color.BLACK,
    val background: Int = Color.WHITE,
    val sizePx: Int = 512,
    val errorCorrection: QrErrorCorrection = QrErrorCorrection.QUARTILE,
    val marginModules: Int = 2,
    val shape: ModuleShape = ModuleShape.SQUARE,
    /** Prints the container ID under the QR so it can be read by eye. */
    val showCaption: Boolean = true
) {
    val isScannable: Boolean get() = QrContrast.isScannable(foreground, background)

    companion object {
        const val MIN_SIZE = 256
        const val MAX_SIZE = 1024
    }
}

/** Draws styled QR codes for container IDs. Finder patterns are always square so every style still scans. */
class ContainerQrRenderer(private val engine: QrCodeEngine) {

    fun render(id: String, style: ContainerQrStyle): Result<Bitmap> = runCatching {
        val matrix = engine.encodeBitMatrix(id, style.errorCorrection, style.marginModules).getOrThrow()
        val size = style.sizePx.coerceIn(ContainerQrStyle.MIN_SIZE, ContainerQrStyle.MAX_SIZE)
        val captionHeight = if (style.showCaption) (size * 0.14f).toInt() else 0
        val bitmap = Bitmap.createBitmap(size, size + captionHeight, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bitmap)
        canvas.drawColor(style.background)

        val margin = style.marginModules.coerceIn(0, 6)
        val count = matrix.width - 2 * margin
        val cell = size.toFloat() / matrix.width
        val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = style.foreground }
        val rect = RectF()

        fun inFinder(mx: Int, my: Int): Boolean {
            val x = mx - margin
            val y = my - margin
            return (x in 0..6 && y in 0..6) ||
                (x >= count - 7 && x < count && y in 0..6) ||
                (x in 0..6 && y >= count - 7 && y < count)
        }

        for (my in 0 until matrix.height) {
            for (mx in 0 until matrix.width) {
                if (!matrix[mx, my]) continue
                val left = mx * cell
                val top = my * cell
                // Slight overlap on squares prevents hairline gaps between modules.
                val square = style.shape == ModuleShape.SQUARE || inFinder(mx, my)
                if (square) {
                    canvas.drawRect(left, top, left + cell + 0.5f, top + cell + 0.5f, paint)
                } else {
                    rect.set(left, top, left + cell, top + cell)
                    if (style.shape == ModuleShape.DOTS) {
                        val inset = cell * 0.08f
                        canvas.drawOval(
                            left + inset, top + inset, left + cell - inset, top + cell - inset, paint
                        )
                    } else {
                        val radius = cell * 0.35f
                        canvas.drawRoundRect(rect, radius, radius, paint)
                    }
                }
            }
        }

        if (style.showCaption) drawCaption(canvas, id, size, captionHeight, style.foreground)
        bitmap
    }

    private fun drawCaption(canvas: Canvas, text: String, width: Int, height: Int, color: Int) {
        val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            this.color = color
            typeface = Typeface.create(Typeface.MONOSPACE, Typeface.BOLD)
            textAlign = Paint.Align.CENTER
            textSize = height * 0.55f
        }
        val maxWidth = width * 0.94f
        val measured = paint.measureText(text)
        if (measured > maxWidth) paint.textSize = paint.textSize * (maxWidth / measured)
        val baseline = width + height / 2f - (paint.descent() + paint.ascent()) / 2f
        canvas.drawText(text, width / 2f, baseline, paint)
    }
}
