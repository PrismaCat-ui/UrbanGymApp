package com.example.gymlog.scanner

import androidx.camera.core.ImageAnalysis
import androidx.camera.core.ImageProxy
import com.google.zxing.BarcodeFormat
import com.google.zxing.BinaryBitmap
import com.google.zxing.DecodeHintType
import com.google.zxing.MultiFormatReader
import com.google.zxing.PlanarYUVLuminanceSource
import com.google.zxing.common.HybridBinarizer
import java.util.EnumMap

object YuvRotator {
    fun rotate(data: ByteArray, width: Int, height: Int, degrees: Int): Triple<ByteArray, Int, Int> {
        if (degrees == 0) return Triple(data, width, height)
        val rotated = ByteArray(data.size)
        when (degrees) {
            90 -> {
                val newWidth = height
                val newHeight = width
                for (y in 0 until height) {
                    for (x in 0 until width) {
                        val nx = height - 1 - y
                        val ny = x
                        rotated[ny * newWidth + nx] = data[y * width + x]
                    }
                }
                return Triple(rotated, newWidth, newHeight)
            }
            180 -> {
                for (y in 0 until height) {
                    for (x in 0 until width) {
                        rotated[y * width + x] = data[(height - 1 - y) * width + (width - 1 - x)]
                    }
                }
                return Triple(rotated, width, height)
            }
            270 -> {
                val newWidth = height
                val newHeight = width
                for (y in 0 until height) {
                    for (x in 0 until width) {
                        val nx = y
                        val ny = width - 1 - x
                        rotated[ny * newWidth + nx] = data[y * width + x]
                    }
                }
                return Triple(rotated, newWidth, newHeight)
            }
            else -> return Triple(data, width, height)
        }
    }
}

class BarcodeAnalyzer(private val onResult: (String) -> Unit) : ImageAnalysis.Analyzer {
    private val reader = MultiFormatReader().apply {
        val hints = EnumMap<DecodeHintType, Any>(DecodeHintType::class.java)
        hints[DecodeHintType.POSSIBLE_FORMATS] = listOf(
            BarcodeFormat.EAN_13,
            BarcodeFormat.EAN_8,
            BarcodeFormat.UPC_A,
            BarcodeFormat.UPC_E,
            BarcodeFormat.CODE_128,
            BarcodeFormat.ITF,
            BarcodeFormat.QR_CODE
        )
        hints[DecodeHintType.TRY_HARDER] = true
        setHints(hints)
    }

    override fun analyze(image: ImageProxy) {
        try {
            val width = image.width
            val height = image.height
            val plane = image.planes[0]
            val buffer = plane.buffer
            val rowStride = plane.rowStride
            val yBytes = ByteArray(width * height)
            val row = ByteArray(rowStride)
            buffer.rewind()
            for (y in 0 until height) {
                val remaining = buffer.remaining()
                if (remaining <= 0) break
                val toRead = minOf(rowStride, remaining)
                buffer.get(row, 0, toRead)
                System.arraycopy(row, 0, yBytes, y * width, width)
            }
            val (rotated, rw, rh) = YuvRotator.rotate(yBytes, width, height, image.imageInfo.rotationDegrees)
            val source = PlanarYUVLuminanceSource(rotated, rw, rh, 0, 0, rw, rh, false)
            val bitmap = BinaryBitmap(HybridBinarizer(source))
            val result = try {
                reader.decodeWithState(bitmap)
            } catch (e: Exception) {
                null
            } finally {
                reader.reset()
            }
            if (result != null && result.text.isNotBlank()) {
                onResult(result.text)
            }
        } catch (e: Exception) {
            // Кадр не распознан — продолжаем сканирование.
        } finally {
            image.close()
        }
    }
}
