package com.example.gymlog

import android.content.Context
import android.graphics.Bitmap
import android.net.Uri
import androidx.test.core.app.ApplicationProvider
import com.example.gymlog.scanner.ImageCodeDecoder
import com.google.zxing.BarcodeFormat
import com.google.zxing.common.BitMatrix
import com.google.zxing.oned.EAN13Writer
import com.google.zxing.qrcode.QRCodeWriter
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.File
import java.io.FileOutputStream

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class ImageCodeDecoderTest {

    private val context: Context = ApplicationProvider.getApplicationContext()

    private fun fileFromMatrix(matrix: BitMatrix, name: String): File {
        val bitmap = Bitmap.createBitmap(matrix.width, matrix.height, Bitmap.Config.ARGB_8888)
        val pixels = IntArray(matrix.width * matrix.height)
        for (y in 0 until matrix.height) {
            for (x in 0 until matrix.width) {
                pixels[y * matrix.width + x] = if (matrix[x, y]) 0xFF000000.toInt() else 0xFFFFFFFF.toInt()
            }
        }
        bitmap.setPixels(pixels, 0, matrix.width, 0, 0, matrix.width, matrix.height)
        val file = File(context.cacheDir, name)
        FileOutputStream(file).use { out -> bitmap.compress(Bitmap.CompressFormat.PNG, 100, out) }
        bitmap.recycle()
        return file
    }

    @Test
    fun decodesQrImage() {
        val content = "https://world.openfoodfacts.org/product/3017620422003/nutella"
        val matrix = QRCodeWriter().encode(content, BarcodeFormat.QR_CODE, 600, 600)
        val file = fileFromMatrix(matrix, "test_qr.png")
        assertEquals(content, ImageCodeDecoder.decode(context, Uri.fromFile(file)))
    }

    @Test
    fun decodesEan13Image() {
        val matrix = EAN13Writer().encode("3017620422003", BarcodeFormat.EAN_13, 900, 300)
        val file = fileFromMatrix(matrix, "test_ean.png")
        assertEquals("3017620422003", ImageCodeDecoder.decode(context, Uri.fromFile(file)))
    }

    @Test
    fun returnsNullForBlankImage() {
        val matrix = BitMatrix(300, 300).apply { clear() }
        val file = fileFromMatrix(matrix, "blank.png")
        assertNull(ImageCodeDecoder.decode(context, Uri.fromFile(file)))
    }
}
