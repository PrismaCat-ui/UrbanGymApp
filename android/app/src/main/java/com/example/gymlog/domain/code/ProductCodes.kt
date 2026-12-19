package com.example.gymlog.domain.code

object Gtin {
    private val LENGTHS = setOf(8, 12, 13, 14)

    private val GS1_COUNTRIES = listOf(
        0..139 to "США / Канада",
        300..379 to "Франция",
        380..380 to "Болгария",
        400..440 to "Германия",
        450..459 to "Япония",
        460..469 to "Россия",
        470..470 to "Кыргызстан",
        471..471 to "Тайвань",
        474..474 to "Эстония",
        475..475 to "Латвия",
        476..476 to "Азербайджан",
        477..477 to "Литва",
        481..481 to "Беларусь",
        482..482 to "Украина",
        484..484 to "Молдова",
        485..485 to "Армения",
        486..486 to "Грузия",
        487..487 to "Казахстан",
        490..499 to "Япония",
        500..509 to "Великобритания",
        520..520 to "Греция",
        540..549 to "Бельгия / Люксембург",
        560..560 to "Португалия",
        570..579 to "Дания",
        590..590 to "Польша",
        594..594 to "Румыния",
        599..599 to "Венгрия",
        600..601 to "ЮАР",
        640..649 to "Финляндия",
        690..699 to "Китай",
        700..709 to "Норвегия",
        730..739 to "Швеция",
        760..769 to "Швейцария",
        800..839 to "Италия",
        840..849 to "Испания",
        858..858 to "Словакия",
        859..859 to "Чехия",
        869..869 to "Турция",
        870..879 to "Нидерланды",
        880..880 to "Южная Корея",
        885..885 to "Таиланд",
        890..890 to "Индия",
        893..893 to "Вьетнам",
        899..899 to "Индонезия",
        900..919 to "Австрия",
        930..939 to "Австралия",
        940..949 to "Новая Зеландия",
        955..955 to "Малайзия"
    )

    fun isValid(raw: String): Boolean {
        val d = raw.filter { it.isDigit() }
        if (raw.length != d.length || d.length !in LENGTHS) return false
        var sum = 0
        var weight = 3
        for (i in d.lastIndex - 1 downTo 0) {
            sum += (d[i] - '0') * weight
            weight = if (weight == 3) 1 else 3
        }
        val check = (10 - sum % 10) % 10
        return check == d.last().digitToInt()
    }

    fun canonical(raw: String): String? {
        val d = raw.filter { it.isDigit() }
        if (!isValid(d)) return null
        return d.padStart(14, '0')
    }

    fun isWeightOrPriceCode(raw: String): Boolean {
        val d = raw.filter { it.isDigit() }
        return raw.length == d.length && d.length == 13 && d[0] == '2' && isValid(d)
    }

    /** Страна/регион регистрации GS1 по первым цифрам GTIN (справочно, не обязательно страна производства). */
    fun registrationCountry(gtin14: String): String? {
        if (gtin14.length != 14 || !isValid(gtin14)) return null
        val prefix = gtin14.substring(1, 4).toIntOrNull() ?: return null
        return GS1_COUNTRIES.firstOrNull { prefix in it.first }?.second
    }
}

sealed interface ScannedCode {
    data class Product(val gtin14: String, val raw: String) : ScannedCode
    data class NotAProductCode(val raw: String) : ScannedCode
}

object CodeParser {
    private val internalScheme = Regex("""^gymlog:food:(\d{8,14})$""", RegexOption.IGNORE_CASE)

    fun parse(raw: String): ScannedCode {
        val s = raw.trim()
        if (s.isNotEmpty() && s.all { it.isDigit() } && s.length in 8..14) {
            Gtin.canonical(s)?.let { return ScannedCode.Product(it, raw) }
        }
        internalScheme.matchEntire(s)?.groupValues?.get(1)?.let { g ->
            Gtin.canonical(g)?.let { return ScannedCode.Product(it, raw) }
        }
        if (s.startsWith("http://", ignoreCase = true) || s.startsWith("https://", ignoreCase = true)) {
            parseUrl(s)?.let { return it }
        }
        return ScannedCode.NotAProductCode(raw)
    }

    private fun parseUrl(url: String): ScannedCode.Product? {
        val uri = try {
            java.net.URI(url)
        } catch (e: Exception) {
            return null
        }
        val segments = (uri.rawPath ?: "").split('/').filter { it.isNotBlank() }

        val ai01Index = segments.indexOfFirst { it == "01" }
        if (ai01Index >= 0 && ai01Index + 1 < segments.size) {
            val next = segments[ai01Index + 1]
            if (next.length == 14 && next.all { it.isDigit() }) {
                Gtin.canonical(next)?.let { return ScannedCode.Product(it, url) }
            }
        }

        val params = (uri.rawQuery ?: "").split('&').mapNotNull { pair ->
            val eq = pair.indexOf('=')
            if (eq > 0) pair.substring(0, eq).lowercase() to pair.substring(eq + 1) else null
        }.toMap()
        params["01"]?.let { value ->
            val digits = value.filter { it.isDigit() }
            if (digits.length == 14) Gtin.canonical(digits)?.let { return ScannedCode.Product(it, url) }
        }
        for (key in listOf("gtin", "gtin13", "gtin14", "gtin12", "gtin8", "ean", "ean13", "barcode", "code")) {
            val value = params[key] ?: continue
            val digits = value.filter { it.isDigit() }
            Gtin.canonical(digits)?.let { return ScannedCode.Product(it, url) }
        }

        for (segment in segments) {
            val candidate = segment.substringBefore('.').substringBefore('-').trim()
            if (candidate.length in setOf(8, 12, 13, 14) && candidate.all { it.isDigit() }) {
                Gtin.canonical(candidate)?.let { return ScannedCode.Product(it, url) }
            }
        }
        return null
    }
}
