package io.github.drtron1c.cloudphotos.ai

import android.graphics.Bitmap
import com.google.zxing.BarcodeFormat
import com.google.zxing.BinaryBitmap
import com.google.zxing.DecodeHintType
import com.google.zxing.RGBLuminanceSource
import com.google.zxing.ReaderException
import com.google.zxing.common.HybridBinarizer
import com.google.zxing.qrcode.QRCodeReader

/** Finds a QR code in a photo and reads it, on the device (as iPhone's Photos does). */
object QrReader {
    fun read(bitmap: Bitmap): String? {
        val k = minOf(1f, 1600f / maxOf(bitmap.width, bitmap.height))
        val b = if (k < 1f) Bitmap.createScaledBitmap(bitmap, (bitmap.width * k).toInt().coerceAtLeast(1), (bitmap.height * k).toInt().coerceAtLeast(1), true) else bitmap
        try {
            val px = IntArray(b.width * b.height)
            b.getPixels(px, 0, b.width, 0, 0, b.width, b.height)
            val hints = mapOf(
                DecodeHintType.POSSIBLE_FORMATS to listOf(BarcodeFormat.QR_CODE),
                DecodeHintType.TRY_HARDER to true,
            )
            return try {
                QRCodeReader().decode(BinaryBitmap(HybridBinarizer(RGBLuminanceSource(b.width, b.height, px))), hints).text?.takeIf { it.isNotBlank() }
            } catch (e: ReaderException) {
                null
            }
        } finally {
            if (b !== bitmap) b.recycle()
        }
    }
}
