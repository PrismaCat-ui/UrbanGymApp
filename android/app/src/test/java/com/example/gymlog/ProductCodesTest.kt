package com.example.gymlog.domain

import com.example.gymlog.domain.code.CodeParser
import com.example.gymlog.domain.code.Gtin
import com.example.gymlog.domain.code.ScannedCode
import com.example.gymlog.scanner.YuvRotator
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ProductCodesTest {

    @Test
    fun validatesCheckDigit() {
        assertTrue(Gtin.isValid("4601234567893"))
        assertFalse(Gtin.isValid("4601234567890"))
        assertTrue(Gtin.isValid("036000291452"))
        assertTrue(Gtin.isValid("46012340"))
        assertFalse(Gtin.isValid("123"))
        assertFalse(Gtin.isValid("46012345678a3"))
    }

    @Test
    fun canonicalGtin14() {
        assertEquals("04601234567893", Gtin.canonical("4601234567893"))
        assertEquals("00036000291452", Gtin.canonical("036000291452"))
        assertEquals("00000046012340", Gtin.canonical("46012340"))
        assertNull(Gtin.canonical("4601234567890"))
    }

    @Test
    fun parsesPlainDigitsAndInternalScheme() {
        val ean = CodeParser.parse("4601234567893") as ScannedCode.Product
        assertEquals("04601234567893", ean.gtin14)

        val scheme = CodeParser.parse("gymlog:food:4601234567893") as ScannedCode.Product
        assertEquals("04601234567893", scheme.gtin14)

        assertTrue(CodeParser.parse("gymlog:food:123") is ScannedCode.NotAProductCode)
    }

    @Test
    fun parsesGs1DigitalLink() {
        val path = CodeParser.parse("https://example.com/01/04601234567893") as ScannedCode.Product
        assertEquals("04601234567893", path.gtin14)

        val query = CodeParser.parse("https://example.com/product?01=04601234567893") as ScannedCode.Product
        assertEquals("04601234567893", query.gtin14)

        assertTrue(CodeParser.parse("https://example.com/about") is ScannedCode.NotAProductCode)
    }

    @Test
    fun countryByGs1Prefix() {
        assertEquals("Россия", Gtin.registrationCountry("04601234567893"))
        assertEquals("Франция", Gtin.registrationCountry("03017620422003"))
        assertEquals("США / Канада", Gtin.registrationCountry("00036000291452"))
        assertEquals("Германия", Gtin.registrationCountry("04001234567891"))
        assertNull(Gtin.registrationCountry("bad"))
    }

    @Test
    fun parsesProductUrlsInQr() {
        val off = CodeParser.parse("https://world.openfoodfacts.org/product/3017620422003/nutella") as ScannedCode.Product
        assertEquals("03017620422003", off.gtin14)

        val shop = CodeParser.parse("https://shop.example/catalog?barcode=4601234567893") as ScannedCode.Product
        assertEquals("04601234567893", shop.gtin14)

        val oyatsu = CodeParser.parse("https://example.com/item/4601234567893.html") as ScannedCode.Product
        assertEquals("04601234567893", oyatsu.gtin14)

        assertTrue(CodeParser.parse("https://example.com/product/123") is ScannedCode.NotAProductCode)
    }

    @Test
    fun detectsWeightOrPriceCode() {
        assertTrue(Gtin.isWeightOrPriceCode("2000000000015"))
        assertFalse(Gtin.isWeightOrPriceCode("4601234567893"))
        assertFalse(Gtin.isWeightOrPriceCode("2000000000010"))
    }

    @Test
    fun rotatesYuvFrame() {
        // 2x3: [1 2; 3 4; 5 6] -> 90° clockwise: [5 3 1; 6 4 2]
        val src = byteArrayOf(1, 2, 3, 4, 5, 6)
        val (r90, w90, h90) = YuvRotator.rotate(src, 2, 3, 90)
        assertEquals(3, w90)
        assertEquals(2, h90)
        assertArrayEquals(byteArrayOf(5, 3, 1, 6, 4, 2), r90)

        val (r180, w180, h180) = YuvRotator.rotate(src, 2, 3, 180)
        assertEquals(2, w180)
        assertEquals(3, h180)
        assertArrayEquals(byteArrayOf(6, 5, 4, 3, 2, 1), r180)

        val (r270, w270, h270) = YuvRotator.rotate(src, 2, 3, 270)
        assertEquals(3, w270)
        assertEquals(2, h270)
        assertArrayEquals(byteArrayOf(2, 4, 6, 1, 3, 5), r270)
    }
}
