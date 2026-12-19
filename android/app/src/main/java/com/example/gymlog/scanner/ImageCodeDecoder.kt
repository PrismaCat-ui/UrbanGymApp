package com.example.gymlog.scanner

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Matrix
import android.net.Uri
import com.google.zxing.BarcodeFormat
import com.google.zxing.BinaryBitmap
import com.google.zxing.DecodeHintType
import com.google.zxing.MultiFormatReader
import com.google.zxing.RGBLuminanceSource
import com.google.zxing.common.HybridBinarizer
import java.util.EnumMap

/** Декодирование QR/штрихкода из выбранного изображения (без камеры). */
object ImageCodeDecoder {
    private val FORMATS = listOf(
        BarcodeFormat.EAN_13,
        BarcodeFormat.EAN_8,
        BarcodeFormat.UPC_A,
        BarcodeFormat.UPC_E,
        BarcodeFormat.CODE_128,
        BarcodeFormat.ITF,
        BarcodeFormat.QR_CODE,
        BarcodeFormat.DATA_MATRIX
    )

    fun decode(context: Context, uri: Uri): String? {
        val original = context.contentResolver.openInputStream(uri)?.use {
            BitmapFactory.decodeStream(it)
        } ?: return null
        try {
            for (degrees in listOf(0, 90, 180, 270)) {
                val bitmap = if (degrees == 0) {
                    original
                } else {
                    Bitmap.createBitmap(
                        original, 0, 0, original.width, original.height,
                        Matrix().apply { postRotate(degrees.toFloat()) }, true
                    )
                }
                val text = try {
                    decodeBitmap(bitmap)
                } catch (e: Exception) {
                    null
                }
                if (degrees != 0) bitmap.recycle()
                if (!text.isNullOrBlank()) return text
            }
        } finally {
            original.recycle()
        }
        return null
    }

    private fun decodeBitmap(bitmap: Bitmap): String? {
        val width = bitmap.width
        val height = bitmap.height
        if (width <= 0 || height <= 0) return null
        val pixels = IntArray(width * height)
        bitmap.getPixels(pixels, 0, width, 0, 0, width, height)
        val source = RGBLuminanceSource(width, height, pixels)
        val binary = BinaryBitmap(HybridBinarizer(source))
        val reader = MultiFormatReader().apply {
            val hints = EnumMap<DecodeHintType, Any>(DecodeHintType::class.java)
            hints[DecodeHintType.POSSIBLE_FORMATS] = FORMATS
            hints[DecodeHintType.TRY_HARDER] = true
            setHints(hints)
        }
        return try {
            reader.decodeWithState(binary).text
        } catch (e: Exception) {
            null
        } finally {
            reader.reset()
        }
    }
}
