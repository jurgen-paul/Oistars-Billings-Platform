package com.example.util

import android.graphics.Bitmap
import android.graphics.Color
import com.google.zxing.BarcodeFormat
import com.google.zxing.EncodeHintType
import com.google.zxing.qrcode.QRCodeWriter
import com.google.zxing.qrcode.decoder.ErrorCorrectionLevel

/**
 * Generates crisp, scannable QR code bitmaps for invoice payment links using ZXing.
 */
object QrCodeGenerator {

    /**
     * Generates a square ARGB_8888 QR code [Bitmap] for [content].
     * Throws [IllegalArgumentException] if [content] is blank or [sizePx] is too small.
     */
    fun generateQrBitmap(
        content: String,
        sizePx: Int = 640,
        foregroundColor: Int = Color.BLACK,
        backgroundColor: Int = Color.WHITE
    ): Bitmap {
        val trimmed = content.trim()
        require(trimmed.isNotEmpty()) { "QR content must not be empty." }
        require(sizePx >= 64) { "QR sizePx must be at least 64." }

        val hints = mapOf(
            EncodeHintType.ERROR_CORRECTION to ErrorCorrectionLevel.M,
            EncodeHintType.MARGIN to 2,
            EncodeHintType.CHARACTER_SET to "UTF-8"
        )
        val matrix = QRCodeWriter().encode(trimmed, BarcodeFormat.QR_CODE, sizePx, sizePx, hints)
        val width = matrix.width
        val height = matrix.height
        val pixels = IntArray(width * height)
        for (y in 0 until height) {
            val offset = y * width
            for (x in 0 until width) {
                pixels[offset + x] = if (matrix.get(x, y)) foregroundColor else backgroundColor
            }
        }
        return Bitmap.createBitmap(pixels, width, height, Bitmap.Config.ARGB_8888)
    }
}
