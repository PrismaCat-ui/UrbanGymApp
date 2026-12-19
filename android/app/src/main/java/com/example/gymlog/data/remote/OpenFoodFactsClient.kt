package com.example.gymlog.data.remote

import com.example.gymlog.domain.code.Gtin
import org.json.JSONObject
import java.io.ByteArrayOutputStream
import java.io.IOException
import java.io.InputStream
import java.net.HttpURLConnection
import java.net.SocketTimeoutException
import java.net.URL
import java.net.UnknownHostException

data class OnlineProduct(
    val gtin14: String,
    val name: String,
    val brand: String,
    val kcalPer100g: Double,
    val proteinPer100g: Double,
    val fatPer100g: Double,
    val carbsPer100g: Double,
    val fiberPer100g: Double,
    val sugarPer100g: Double,
    val saltPer100g: Double,
    val origin: String,
    val ingredientsText: String,
    val basis: String
)

sealed interface OnlineLookupResult {
    data class Found(val product: OnlineProduct) : OnlineLookupResult
    data object NotFound : OnlineLookupResult
    data class Error(val message: String) : OnlineLookupResult
}

sealed interface QrLinkResult {
    data class Gtin(val gtin14: String) : QrLinkResult
    data object NoGtin : QrLinkResult
    data class Error(val message: String) : QrLinkResult
}

class OpenFoodFactsClient(
    private val baseUrl: String = DEFAULT_BASE_URL,
    private val userAgent: String = DEFAULT_USER_AGENT,
    private val connectTimeoutMs: Int = 8_000,
    private val readTimeoutMs: Int = 10_000
) {

    fun lookup(gtin14: String, rawCode: String? = null): OnlineLookupResult {
        val candidates = buildList {
            add(gtin14)
            val raw = rawCode?.trim()?.filter { it.isDigit() }
            if (!raw.isNullOrEmpty() && raw != gtin14 && raw.length in 8..14) add(raw)
        }
        for (code in candidates) {
            when (val result = request(code, gtin14)) {
                is OnlineLookupResult.Found -> return result
                is OnlineLookupResult.Error -> return result
                OnlineLookupResult.NotFound -> Unit
            }
        }
        return OnlineLookupResult.NotFound
    }

    private fun request(code: String, fallbackGtin: String): OnlineLookupResult {
        var conn: HttpURLConnection? = null
        return try {
            val url = URL(
                "$baseUrl/api/v2/product/$code.json" +
                    "?fields=code,product_name,product_name_ru,generic_name,generic_name_ru,brands,nutriments," +
                    "nutrition_data_per,countries,countries_tags,origins,manufacturing_places,ingredients_text,ingredients_text_ru"
            )
            conn = (url.openConnection() as HttpURLConnection).apply {
                requestMethod = "GET"
                connectTimeout = connectTimeoutMs
                readTimeout = readTimeoutMs
                instanceFollowRedirects = true
                setRequestProperty("User-Agent", userAgent)
                setRequestProperty("Accept", "application/json")
            }
            val status = conn.responseCode
            if (status == 404) return OnlineLookupResult.NotFound
            if (status !in 200..299) {
                return OnlineLookupResult.Error("Сервис Open Food Facts временно недоступен (код $status). Попробуйте позже или введите КБЖУ с этикетки.")
            }
            val body = conn.inputStream.bufferedReader(Charsets.UTF_8).use { it.readText() }
            parseProductResponse(body, fallbackGtin)
        } catch (e: SocketTimeoutException) {
            OnlineLookupResult.Error("Сервис Open Food Facts не ответил вовремя. Проверьте интернет или введите КБЖУ с этикетки.")
        } catch (e: UnknownHostException) {
            OnlineLookupResult.Error("Нет подключения к интернету. Проверьте сеть или введите КБЖУ с этикетки.")
        } catch (e: IOException) {
            OnlineLookupResult.Error("Не удалось подключиться к интернету. Проверьте сеть или введите КБЖУ с этикетки.")
        } catch (e: Exception) {
            OnlineLookupResult.Error("Ошибка онлайн-поиска. Введите КБЖУ с этикетки.")
        } finally {
            conn?.disconnect()
        }
    }

    /**
     * QR-код может содержать ссылку на страницу товара (сайт производителя, магазина, Open Food Facts).
     * Открываем страницу и ищем на ней GTIN (JSON-LD / microdata / 8–14-значный код с верной контрольной цифрой).
     */
    fun findGtinOnPage(url: String): QrLinkResult {
        val trimmed = url.trim()
        val lower = trimmed.lowercase()
        if (!lower.startsWith("http://") && !lower.startsWith("https://")) return QrLinkResult.NoGtin
        var conn: HttpURLConnection? = null
        return try {
            val parsedUrl = URL(trimmed)
            if (parsedUrl.protocol != "http" && parsedUrl.protocol != "https") return QrLinkResult.NoGtin
            conn = (parsedUrl.openConnection() as HttpURLConnection).apply {
                requestMethod = "GET"
                connectTimeout = connectTimeoutMs
                readTimeout = readTimeoutMs
                instanceFollowRedirects = true
                setRequestProperty("User-Agent", userAgent)
                setRequestProperty("Accept", "text/html,application/xhtml+xml,application/json;q=0.9,*/*;q=0.8")
            }
            val status = conn.responseCode
            if (status == 404) return QrLinkResult.NoGtin
            if (status !in 200..299) {
                return QrLinkResult.Error("Страница из QR-кода недоступна (код $status). Введите код товара вручную или КБЖУ с этикетки.")
            }
            val bytes = conn.inputStream.use { readBounded(it, MAX_PAGE_BYTES) }
            val html = String(bytes, Charsets.UTF_8)
            val gtin = extractGtinFromHtml(html)
            if (gtin != null) QrLinkResult.Gtin(gtin) else QrLinkResult.NoGtin
        } catch (e: SocketTimeoutException) {
            QrLinkResult.Error("Страница из QR-кода не ответила вовремя. Проверьте интернет или введите код товара вручную.")
        } catch (e: UnknownHostException) {
            QrLinkResult.Error("Нет подключения к интернету. Проверьте сеть или введите код товара вручную.")
        } catch (e: IOException) {
            QrLinkResult.Error("Не удалось открыть ссылку из QR-кода. Проверьте интернет или введите код товара вручную.")
        } catch (e: Exception) {
            QrLinkResult.NoGtin
        } finally {
            conn?.disconnect()
        }
    }

    private fun readBounded(input: InputStream, maxBytes: Int): ByteArray {
        val out = ByteArrayOutputStream()
        val buffer = ByteArray(8192)
        var total = 0
        while (total < maxBytes) {
            val read = input.read(buffer, 0, minOf(buffer.size, maxBytes - total))
            if (read < 0) break
            out.write(buffer, 0, read)
            total += read
        }
        return out.toByteArray()
    }

    companion object {
        const val DEFAULT_BASE_URL = "https://world.openfoodfacts.org"
        const val DEFAULT_USER_AGENT = "GymLog/1.0 (Android; com.example.gymlog)"
        private const val MAX_PAGE_BYTES = 300_000

        private val COUNTRY_TAGS_RU = mapOf(
            "france" to "Франция", "germany" to "Германия", "italy" to "Италия", "spain" to "Испания",
            "russia" to "Россия", "russian-federation" to "Россия", "china" to "Китай", "poland" to "Польша",
            "netherlands" to "Нидерланды", "belgium" to "Бельгия", "switzerland" to "Швейцария",
            "united-states" to "США", "usa" to "США", "united-kingdom" to "Великобритания",
            "turkey" to "Турция", "belarus" to "Беларусь", "kazakhstan" to "Казахстан", "ukraine" to "Украина",
            "india" to "Индия", "south-korea" to "Южная Корея", "japan" to "Япония", "canada" to "Канада",
            "austria" to "Австрия", "czech-republic" to "Чехия", "czechia" to "Чехия", "finland" to "Финляндия",
            "sweden" to "Швеция", "denmark" to "Дания", "norway" to "Норвегия", "hungary" to "Венгрия",
            "romania" to "Румыния", "serbia" to "Сербия", "georgia" to "Грузия", "armenia" to "Армения",
            "uzbekistan" to "Узбекистан", "brazil" to "Бразилия", "argentina" to "Аргентина", "mexico" to "Мексика",
            "vietnam" to "Вьетнам", "thailand" to "Таиланд", "indonesia" to "Индонезия", "egypt" to "Египет",
            "morocco" to "Марокко", "south-africa" to "ЮАР", "australia" to "Австралия",
            "new-zealand" to "Новая Зеландия", "ireland" to "Ирландия", "portugal" to "Португалия",
            "greece" to "Греция", "bulgaria" to "Болгария", "lithuania" to "Литва", "latvia" to "Латвия",
            "estonia" to "Эстония", "moldova" to "Молдова", "azerbaijan" to "Азербайджан",
            "kyrgyzstan" to "Кыргызстан", "tajikistan" to "Таджикистан", "turkmenistan" to "Туркменистан",
            "mongolia" to "Монголия"
        )

        fun parseProductResponse(json: String, fallbackCode: String): OnlineLookupResult {
            return try {
                val root = JSONObject(json)
                if (root.optInt("status", 0) != 1) return OnlineLookupResult.NotFound
                val product = root.optJSONObject("product") ?: return OnlineLookupResult.NotFound
                val name = firstNonBlank(
                    product.optString("product_name_ru"),
                    product.optString("product_name"),
                    product.optString("generic_name_ru"),
                    product.optString("generic_name")
                )
                val brand = product.optString("brands").trim().let { if (it.length > 120) it.take(120) else it }
                val nutriments = product.optJSONObject("nutriments") ?: return OnlineLookupResult.NotFound

                val protein = readNumber(nutriments, "proteins_100g")
                val fat = readNumber(nutriments, "fat_100g")
                val carbs = readNumber(nutriments, "carbohydrates_100g")
                val kcal = readNumber(nutriments, "energy-kcal_100g")
                    ?: readNumber(nutriments, "energy-kj_100g")?.div(4.184)
                    ?: readNumber(nutriments, "energy_100g")?.div(4.184)
                    ?: if (protein != null || fat != null || carbs != null) {
                        (protein ?: 0.0) * 4.0 + (fat ?: 0.0) * 9.0 + (carbs ?: 0.0) * 4.0
                    } else null
                if (kcal == null || !kcal.isFinite() || kcal < 0.0 || kcal > 10_000.0) {
                    return OnlineLookupResult.NotFound
                }
                if (name.isEmpty() && brand.isEmpty()) return OnlineLookupResult.NotFound

                val countryFromTags = countryFromTags(product)
                val origin = firstNonBlank(
                    countryFromTags,
                    product.optString("countries"),
                    product.optString("origins"),
                    product.optString("manufacturing_places")
                ).take(200)
                val ingredients = firstNonBlank(
                    product.optString("ingredients_text_ru"),
                    product.optString("ingredients_text")
                ).replace(Regex("\\s+"), " ").take(2000)
                val basis = if (product.optString("nutrition_data_per").trim().equals("100ml", ignoreCase = true)) "ml" else "g"

                OnlineLookupResult.Found(
                    OnlineProduct(
                        gtin14 = fallbackCode,
                        name = name.ifEmpty { brand }.take(200),
                        brand = if (name.isEmpty()) "" else brand,
                        kcalPer100g = kcal,
                        proteinPer100g = (protein ?: 0.0).coerceIn(0.0, 1000.0),
                        fatPer100g = (fat ?: 0.0).coerceIn(0.0, 1000.0),
                        carbsPer100g = (carbs ?: 0.0).coerceIn(0.0, 1000.0),
                        fiberPer100g = (readNumber(nutriments, "fiber_100g") ?: 0.0).coerceIn(0.0, 1000.0),
                        sugarPer100g = (readNumber(nutriments, "sugars_100g") ?: 0.0).coerceIn(0.0, 1000.0),
                        saltPer100g = (readNumber(nutriments, "salt_100g") ?: 0.0).coerceIn(0.0, 1000.0),
                        origin = origin,
                        ingredientsText = ingredients,
                        basis = basis
                    )
                )
            } catch (e: Exception) {
                OnlineLookupResult.Error("Некорректный ответ сервиса Open Food Facts. Введите КБЖУ с этикетки.")
            }
        }

        fun extractGtinFromHtml(html: String): String? {
            if (html.isBlank()) return null
            val keyPatterns = listOf(
                Regex("""["']gtin(?:8|12|13|14)["']\s*:\s*["']?(\d{8,14})""", RegexOption.IGNORE_CASE),
                Regex("""itemprop\s*=\s*["']gtin(?:8|12|13|14)["'][^>]*content\s*=\s*["'](\d{8,14})["']""", RegexOption.IGNORE_CASE),
                Regex("""content\s*=\s*["'](\d{8,14})["'][^>]*itemprop\s*=\s*["']gtin(?:8|12|13|14)["']""", RegexOption.IGNORE_CASE)
            )
            for (pattern in keyPatterns) {
                pattern.find(html)?.groupValues?.get(1)?.let { raw ->
                    Gtin.canonical(raw)?.let { return it }
                }
            }
            val generic = Regex("""(?<!\d)(\d{13}|\d{12}|\d{8})(?!\d)""")
            generic.findAll(html).take(500).forEach { match ->
                Gtin.canonical(match.groupValues[1])?.let { return it }
            }
            return null
        }

        private fun firstNonBlank(vararg values: String): String =
            values.firstOrNull { it.trim().isNotEmpty() }?.trim().orEmpty()

        private fun countryFromTags(product: JSONObject): String {
            val tags = product.optJSONArray("countries_tags") ?: return ""
            for (i in 0 until tags.length()) {
                val raw = tags.optString(i).trim().lowercase()
                val key = raw.removePrefix("en:").removePrefix("ru:")
                COUNTRY_TAGS_RU[key]?.let { return it }
            }
            return ""
        }

        private fun readNumber(obj: JSONObject, key: String): Double? {
            if (!obj.has(key) || obj.isNull(key)) return null
            val value = when (val raw = obj.opt(key)) {
                is Number -> raw.toDouble()
                is String -> raw.trim().replace(',', '.').toDoubleOrNull()
                else -> null
            }
            return value?.takeIf { it.isFinite() && it >= 0.0 }
        }
    }
}
