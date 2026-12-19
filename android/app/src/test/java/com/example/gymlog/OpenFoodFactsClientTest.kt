package com.example.gymlog.data

import com.example.gymlog.data.remote.OnlineLookupResult
import com.example.gymlog.data.remote.OpenFoodFactsClient
import com.example.gymlog.data.remote.QrLinkResult
import com.sun.net.httpserver.HttpExchange
import com.sun.net.httpserver.HttpServer
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.net.InetSocketAddress

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class OpenFoodFactsClientTest {

    private fun withServer(handler: (HttpExchange) -> Unit, block: (String) -> Unit) {
        val server = HttpServer.create(InetSocketAddress("127.0.0.1", 0), 0)
        server.createContext("/") { exchange ->
            try {
                handler(exchange)
            } finally {
                exchange.close()
            }
        }
        server.start()
        try {
            block("http://127.0.0.1:${server.address.port}")
        } finally {
            server.stop(0)
        }
    }

    private fun respond(exchange: HttpExchange, status: Int, body: String) {
        val bytes = body.toByteArray(Charsets.UTF_8)
        exchange.responseHeaders.add("Content-Type", "application/json")
        exchange.sendResponseHeaders(status, bytes.size.toLong())
        exchange.responseBody.use { it.write(bytes) }
    }

    private val nutellaJson = """
        {"code":"3017620422003","status":1,"status_verbose":"product found","product":{
        "product_name":"Nutella","brands":"Ferrero, Nutella","nutrition_data_per":"100g",
        "countries_tags":["en:france"],"countries":"France",
        "ingredients_text_ru":"Сахар, пальмовое масло, лесной орех 13%, какао",
        "nutriments":{"energy-kcal_100g":539,"proteins_100g":6.3,"fat_100g":30.9,
        "carbohydrates_100g":57.5,"fiber_100g":0,"sugars_100g":56.3,"salt_100g":0.107}}}
    """.trimIndent()

    @Test
    fun parsesFullProduct() {
        val result = OpenFoodFactsClient.parseProductResponse(nutellaJson, "03017620422003")
        assertTrue(result is OnlineLookupResult.Found)
        val p = (result as OnlineLookupResult.Found).product
        assertEquals("Nutella", p.name)
        assertEquals("Ferrero, Nutella", p.brand)
        assertEquals("03017620422003", p.gtin14)
        assertEquals(539.0, p.kcalPer100g, 0.001)
        assertEquals(6.3, p.proteinPer100g, 0.001)
        assertEquals(30.9, p.fatPer100g, 0.001)
        assertEquals(57.5, p.carbsPer100g, 0.001)
        assertEquals(0.0, p.fiberPer100g, 0.001)
        assertEquals(56.3, p.sugarPer100g, 0.001)
        assertEquals(0.107, p.saltPer100g, 0.001)
        assertEquals("Франция", p.origin)
        assertEquals("Сахар, пальмовое масло, лесной орех 13%, какао", p.ingredientsText)
        assertEquals("g", p.basis)
    }

    @Test
    fun parsesOriginAndIngredientsFallbacks() {
        val json = """
            {"status":1,"product":{"product_name":"Тест","countries":"Germany","ingredients_text":"Sugar, milk",
            "nutriments":{"energy-kcal_100g":100,"proteins_100g":1}}}
        """.trimIndent()
        val p = (OpenFoodFactsClient.parseProductResponse(json, "04600000000000") as OnlineLookupResult.Found).product
        assertEquals("Germany", p.origin)
        assertEquals("Sugar, milk", p.ingredientsText)
    }

    @Test
    fun extractsGtinFromHtml() {
        assertEquals(
            "03017620422003",
            OpenFoodFactsClient.extractGtinFromHtml("""<script type="application/ld+json">{"@type":"Product","gtin13":"3017620422003"}</script>""")
        )
        assertEquals(
            "03017620422003",
            OpenFoodFactsClient.extractGtinFromHtml("""<meta itemprop="gtin13" content="3017620422003">""")
        )
        assertEquals(
            "03017620422003",
            OpenFoodFactsClient.extractGtinFromHtml("""<div>Штрихкод: 3017620422003</div>""")
        )
        assertNull(OpenFoodFactsClient.extractGtinFromHtml("<html><body>no code here 12345</body></html>"))
    }

    @Test
    fun qrUrlPageResolvesGtinAndProductWithOriginAndIngredients() {
        val page = """<html><head><script type="application/ld+json">{"gtin13":"3017620422003"}</script></head></html>"""
        withServer({ exchange ->
            if (exchange.requestURI.path == "/product/nutella") respond(exchange, 200, page)
            else respond(exchange, 200, nutellaJson)
        }) { baseUrl ->
            val client = OpenFoodFactsClient(baseUrl = baseUrl)
            val link = client.findGtinOnPage("$baseUrl/product/nutella")
            assertTrue(link is QrLinkResult.Gtin)
            assertEquals("03017620422003", (link as QrLinkResult.Gtin).gtin14)
            val found = client.lookup(link.gtin14)
            assertTrue(found is OnlineLookupResult.Found)
            val product = (found as OnlineLookupResult.Found).product
            assertEquals("Nutella", product.name)
            assertEquals("Франция", product.origin)
            assertTrue(product.ingredientsText.startsWith("Сахар"))
        }
        withServer({ exchange -> respond(exchange, 200, "<html><body>no barcode</body></html>") }) { baseUrl ->
            assertTrue(OpenFoodFactsClient(baseUrl = baseUrl).findGtinOnPage("$baseUrl/page") is QrLinkResult.NoGtin)
        }
        withServer({ exchange -> respond(exchange, 404, "not found") }) { baseUrl ->
            assertTrue(OpenFoodFactsClient(baseUrl = baseUrl).findGtinOnPage("$baseUrl/page") is QrLinkResult.NoGtin)
        }
        assertTrue(OpenFoodFactsClient().findGtinOnPage("ftp://example.com/file") is QrLinkResult.NoGtin)
    }

    @Test
    fun prefersRussianNameAndConvertsKjAndCommaStrings() {
        val json = """
            {"status":1,"product":{"product_name":"Milk","product_name_ru":"Молоко 2.5%","brands":"Домик в деревне",
            "nutrition_data_per":"100ml",
            "nutriments":{"energy-kj_100g":218,"proteins_100g":"2,8","fat_100g":"2.5","carbohydrates_100g":"4.7"}}}
        """.trimIndent()
        val p = (OpenFoodFactsClient.parseProductResponse(json, "04600000000000") as OnlineLookupResult.Found).product
        assertEquals("Молоко 2.5%", p.name)
        assertEquals("Домик в деревне", p.brand)
        assertEquals(218.0 / 4.184, p.kcalPer100g, 0.01)
        assertEquals(2.8, p.proteinPer100g, 0.001)
        assertEquals(2.5, p.fatPer100g, 0.001)
        assertEquals(4.7, p.carbsPer100g, 0.001)
        assertEquals("ml", p.basis)
    }

    @Test
    fun calculatesKcalFromMacrosWhenEnergyMissing() {
        val json = """
            {"status":1,"product":{"product_name":"Тест","nutriments":{"proteins_100g":10,"fat_100g":5,"carbohydrates_100g":20}}}
        """.trimIndent()
        val p = (OpenFoodFactsClient.parseProductResponse(json, "04600000000000") as OnlineLookupResult.Found).product
        assertEquals(165.0, p.kcalPer100g, 0.001)
    }

    @Test
    fun notFoundAndInvalidResponses() {
        assertTrue(OpenFoodFactsClient.parseProductResponse("""{"status":0,"status_verbose":"product not found"}""", "0") is OnlineLookupResult.NotFound)
        assertTrue(OpenFoodFactsClient.parseProductResponse("""{"status":1,"product":{"product_name":"X"}}""", "0") is OnlineLookupResult.NotFound)
        assertTrue(OpenFoodFactsClient.parseProductResponse("""{"status":1,"product":{"product_name":"X","nutriments":{}}}""", "0") is OnlineLookupResult.NotFound)
        assertTrue(OpenFoodFactsClient.parseProductResponse("""{"status":1,"product":{"nutriments":{"energy-kcal_100g":100}}}""", "0") is OnlineLookupResult.NotFound)
        assertTrue(OpenFoodFactsClient.parseProductResponse("not json", "0") is OnlineLookupResult.Error)
    }

    @Test
    fun httpLookupSendsUserAgentAndParsesFound() {
        var seenPath = ""
        var seenAgent = ""
        withServer({ exchange ->
            seenPath = exchange.requestURI.toString()
            seenAgent = exchange.requestHeaders.getFirst("User-Agent") ?: ""
            respond(exchange, 200, nutellaJson)
        }) { baseUrl ->
            val client = OpenFoodFactsClient(baseUrl = baseUrl, userAgent = "TestAgent/1.0")
            val result = client.lookup("03017620422003", "3017620422003")
            assertTrue(result is OnlineLookupResult.Found)
            val p = (result as OnlineLookupResult.Found).product
            assertEquals("Nutella", p.name)
            assertEquals(539.0, p.kcalPer100g, 0.001)
            assertTrue(seenPath.startsWith("/api/v2/product/03017620422003.json"))
            assertTrue(seenPath.contains("fields="))
            assertEquals("TestAgent/1.0", seenAgent)
        }
    }

    @Test
    fun http404IsNotFoundAndFallsBackToRawCode() {
        val requested = mutableListOf<String>()
        withServer({ exchange ->
            requested.add(exchange.requestURI.path)
            if (exchange.requestURI.path.contains("/03017620422003.json")) {
                respond(exchange, 404, """{"status":0,"status_verbose":"product not found"}""")
            } else {
                respond(exchange, 200, nutellaJson)
            }
        }) { baseUrl ->
            val client = OpenFoodFactsClient(baseUrl = baseUrl)
            val result = client.lookup("03017620422003", "3017620422003")
            assertTrue(result is OnlineLookupResult.Found)
            assertEquals(2, requested.size)
            assertTrue(requested[0].contains("03017620422003"))
            assertTrue(requested[1].contains("3017620422003"))
        }
        withServer({ exchange ->
            respond(exchange, 404, """{"status":0}""")
        }) { baseUrl ->
            val result = OpenFoodFactsClient(baseUrl = baseUrl).lookup("04601234567961", null)
            assertTrue(result is OnlineLookupResult.NotFound)
        }
    }

    @Test
    fun httpErrorsAndNetworkFailureReturnError() {
        withServer({ exchange -> respond(exchange, 503, "busy") }) { baseUrl ->
            val result = OpenFoodFactsClient(baseUrl = baseUrl).lookup("03017620422003", null)
            assertTrue(result is OnlineLookupResult.Error)
            assertTrue((result as OnlineLookupResult.Error).message.contains("503"))
        }
        val result = OpenFoodFactsClient(
            baseUrl = "http://127.0.0.1:1",
            connectTimeoutMs = 700,
            readTimeoutMs = 700
        ).lookup("03017620422003", null)
        assertTrue(result is OnlineLookupResult.Error)
    }
}
