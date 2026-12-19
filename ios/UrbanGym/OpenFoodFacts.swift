import Foundation

struct OnlineProduct {
    var gtin14: String
    var name: String
    var brand: String
    var kcalPer100g: Double
    var proteinPer100g: Double
    var fatPer100g: Double
    var carbsPer100g: Double
    var fiberPer100g: Double
    var origin: String
    var ingredientsText: String
    var basis: String
}

enum OnlineLookupResult {
    case found(OnlineProduct)
    case notFound
    case error(String)
}

enum QrLinkResult {
    case gtin(String)
    case noGtin
    case error(String)
}

final class OpenFoodFactsClient {
    static let shared = OpenFoodFactsClient()

    private let baseUrl = "https://world.openfoodfacts.org"
    private let userAgent = "UrbanGym/1.0 (iOS; com.urbangym.ios)"
    private let session: URLSession

    private static let countryTagsRu: [String: String] = [
        "france": "Франция", "germany": "Германия", "italy": "Италия", "spain": "Испания",
        "russia": "Россия", "russian-federation": "Россия", "china": "Китай", "poland": "Польша",
        "netherlands": "Нидерланды", "belgium": "Бельгия", "switzerland": "Швейцария",
        "united-states": "США", "usa": "США", "united-kingdom": "Великобритания",
        "turkey": "Турция", "belarus": "Беларусь", "kazakhstan": "Казахстан", "ukraine": "Украина",
        "india": "Индия", "south-korea": "Южная Корея", "japan": "Япония", "canada": "Канада",
        "austria": "Австрия", "czech-republic": "Чехия", "czechia": "Чехия", "finland": "Финляндия",
        "sweden": "Швеция", "denmark": "Дания", "norway": "Норвегия", "hungary": "Венгрия",
        "romania": "Румыния", "serbia": "Сербия", "georgia": "Грузия", "armenia": "Армения",
        "uzbekistan": "Узбекистан", "brazil": "Бразилия", "argentina": "Аргентина", "mexico": "Мексика",
        "vietnam": "Вьетнам", "thailand": "Таиланд", "indonesia": "Индонезия", "egypt": "Египет",
        "morocco": "Марокко", "south-africa": "ЮАР", "australia": "Австралия",
        "new-zealand": "Новая Зеландия", "ireland": "Ирландия", "portugal": "Португалия",
        "greece": "Греция", "bulgaria": "Болгария", "lithuania": "Литва", "latvia": "Латвия",
        "estonia": "Эстония", "moldova": "Молдова", "azerbaijan": "Азербайджан",
        "kyrgyzstan": "Кыргызстан", "tajikistan": "Таджикистан", "turkmenistan": "Туркменистан",
        "mongolia": "Монголия"
    ]

    init() {
        let config = URLSessionConfiguration.default
        config.timeoutIntervalForRequest = 10
        config.timeoutIntervalForResource = 16
        config.requestCachePolicy = .reloadIgnoringLocalCacheData
        session = URLSession(configuration: config)
    }

    func lookup(gtin14: String, rawCode: String? = nil) async -> OnlineLookupResult {
        var candidates = [gtin14]
        let rawDigits = Gtin.digits(rawCode ?? "")
        if !rawDigits.isEmpty, rawDigits != gtin14, (8...14).contains(rawDigits.count) {
            candidates.append(rawDigits)
        }
        for code in candidates {
            switch await request(code: code, fallbackGtin: gtin14) {
            case .found(let product):
                return .found(product)
            case .error(let message):
                return .error(message)
            case .notFound:
                continue
            }
        }
        return .notFound
    }

    private func request(code: String, fallbackGtin: String) async -> OnlineLookupResult {
        let fields = "code,product_name,product_name_ru,generic_name,generic_name_ru,brands,nutriments," +
            "nutrition_data_per,countries,countries_tags,origins,manufacturing_places,ingredients_text,ingredients_text_ru"
        guard let encodedFields = fields.addingPercentEncoding(withAllowedCharacters: .alphanumerics),
              let url = URL(string: "\(baseUrl)/api/v2/product/\(code).json?fields=\(encodedFields)") else {
            return .error("Некорректный код товара")
        }
        var urlRequest = URLRequest(url: url)
        urlRequest.setValue(userAgent, forHTTPHeaderField: "User-Agent")
        urlRequest.setValue("application/json", forHTTPHeaderField: "Accept")
        do {
            let (data, response) = try await session.data(for: urlRequest)
            guard let http = response as? HTTPURLResponse else {
                return .error("Сервис Open Food Facts не ответил. Попробуйте позже или введите КБЖУ с этикетки.")
            }
            if http.statusCode == 404 { return .notFound }
            guard (200...299).contains(http.statusCode) else {
                return .error("Сервис Open Food Facts временно недоступен (код \(http.statusCode)). Попробуйте позже или введите КБЖУ с этикетки.")
            }
            return OpenFoodFactsClient.parseProductResponse(data: data, fallbackCode: fallbackGtin)
        } catch let error as URLError {
            switch error.code {
            case .timedOut:
                return .error("Сервис Open Food Facts не ответил вовремя. Проверьте интернет или введите КБЖУ с этикетки.")
            case .notConnectedToInternet, .cannotFindHost, .cannotConnectToHost, .networkConnectionLost, .dnsLookupFailed:
                return .error("Нет подключения к интернету. Проверьте сеть или введите КБЖУ с этикетки.")
            default:
                return .error("Не удалось подключиться к интернету. Проверьте сеть или введите КБЖУ с этикетки.")
            }
        } catch {
            return .error("Ошибка онлайн-поиска. Введите КБЖУ с этикетки.")
        }
    }

    /// QR-код может содержать ссылку на страницу товара. Открываем страницу и ищем GTIN.
    func findGtinOnPage(urlString: String) async -> QrLinkResult {
        let trimmed = urlString.trimmingCharacters(in: .whitespacesAndNewlines)
        guard let url = URL(string: trimmed),
              let scheme = url.scheme?.lowercased(),
              scheme == "http" || scheme == "https" else { return .noGtin }
        var urlRequest = URLRequest(url: url)
        urlRequest.setValue(userAgent, forHTTPHeaderField: "User-Agent")
        urlRequest.setValue("text/html,application/xhtml+xml,application/json;q=0.9,*/*;q=0.8", forHTTPHeaderField: "Accept")
        do {
            let (data, response) = try await session.data(for: urlRequest)
            guard let http = response as? HTTPURLResponse else { return .noGtin }
            if http.statusCode == 404 { return .noGtin }
            guard (200...299).contains(http.statusCode) else {
                return .error("Страница из QR-кода недоступна (код \(http.statusCode)). Введите код товара вручную или КБЖУ с этикетки.")
            }
            let limited = data.prefix(300_000)
            let html = String(data: limited, encoding: .utf8) ?? String(decoding: limited, as: UTF8.self)
            if let gtin = OpenFoodFactsClient.extractGtinFromHtml(html) {
                return .gtin(gtin)
            }
            return .noGtin
        } catch let error as URLError {
            switch error.code {
            case .timedOut:
                return .error("Страница из QR-кода не ответила вовремя. Проверьте интернет или введите код товара вручную.")
            case .notConnectedToInternet, .cannotFindHost, .cannotConnectToHost, .networkConnectionLost, .dnsLookupFailed:
                return .error("Нет подключения к интернету. Проверьте сеть или введите код товара вручную.")
            default:
                return .error("Не удалось открыть ссылку из QR-кода. Проверьте интернет или введите код товара вручную.")
            }
        } catch {
            return .noGtin
        }
    }

    static func parseProductResponse(data: Data, fallbackCode: String) -> OnlineLookupResult {
        guard let root = try? JSONSerialization.jsonObject(with: data) as? [String: Any] else {
            return .error("Некорректный ответ сервиса Open Food Facts. Введите КБЖУ с этикетки.")
        }
        let status = intValue(root["status"]) ?? 0
        guard status == 1, let product = root["product"] as? [String: Any] else {
            return .notFound
        }
        let name = firstNonBlank(
            product["product_name_ru"], product["product_name"],
            product["generic_name_ru"], product["generic_name"]
        )
        let brandRaw = str(product["brands"]).trimmingCharacters(in: .whitespacesAndNewlines)
        let brand = brandRaw.count > 120 ? String(brandRaw.prefix(120)) : brandRaw
        guard let nutriments = product["nutriments"] as? [String: Any] else {
            return .notFound
        }
        let protein = readNumber(nutriments["proteins_100g"])
        let fat = readNumber(nutriments["fat_100g"])
        let carbs = readNumber(nutriments["carbohydrates_100g"])
        var kcal = readNumber(nutriments["energy-kcal_100g"])
        if kcal == nil, let kj = readNumber(nutriments["energy-kj_100g"]) {
            kcal = kj / 4.184
        }
        if kcal == nil, let kj = readNumber(nutriments["energy_100g"]) {
            kcal = kj / 4.184
        }
        if kcal == nil, protein != nil || fat != nil || carbs != nil {
            kcal = (protein ?? 0) * 4.0 + (fat ?? 0) * 9.0 + (carbs ?? 0) * 4.0
        }
        guard let kcalValue = kcal, kcalValue.isFinite, kcalValue >= 0, kcalValue <= 10_000 else {
            return .notFound
        }
        guard !name.isEmpty || !brand.isEmpty else { return .notFound }

        let countryFromTags = countryFromTags(product)
        let originRaw = firstNonBlank(
            countryFromTags,
            product["countries"], product["origins"], product["manufacturing_places"]
        )
        let origin = String(originRaw.prefix(200))
        let ingredientsRaw = firstNonBlank(product["ingredients_text_ru"], product["ingredients_text"])
        let ingredients = ingredientsRaw
            .replacingOccurrences(of: "\\s+", with: " ", options: .regularExpression)
            .trimmingCharacters(in: .whitespacesAndNewlines)
        let basis = str(product["nutrition_data_per"]).trimmingCharacters(in: .whitespaces).lowercased() == "100ml" ? "ml" : "g"

        return .found(OnlineProduct(
            gtin14: fallbackCode,
            name: String((name.isEmpty ? brand : name).prefix(200)),
            brand: name.isEmpty ? "" : brand,
            kcalPer100g: kcalValue,
            proteinPer100g: min(max(protein ?? 0, 0), 1000),
            fatPer100g: min(max(fat ?? 0, 0), 1000),
            carbsPer100g: min(max(carbs ?? 0, 0), 1000),
            fiberPer100g: min(max(readNumber(nutriments["fiber_100g"]) ?? 0, 0), 1000),
            origin: origin,
            ingredientsText: String(ingredients.prefix(2000)),
            basis: basis
        ))
    }

    static func extractGtinFromHtml(_ html: String) -> String? {
        if html.trimmingCharacters(in: .whitespacesAndNewlines).isEmpty { return nil }
        let keyPatterns = [
            "[\"']gtin(?:8|12|13|14)[\"']\\s*:\\s*[\"']?(\\d{8,14})",
            "itemprop\\s*=\\s*[\"']gtin(?:8|12|13|14)[\"'][^>]*content\\s*=\\s*[\"'](\\d{8,14})[\"']",
            "content\\s*=\\s*[\"'](\\d{8,14})[\"'][^>]*itemprop\\s*=\\s*[\"']gtin(?:8|12|13|14)[\"']"
        ]
        for pattern in keyPatterns {
            if let gtin = firstGtin(html: html, pattern: pattern, options: [.caseInsensitive]) {
                return gtin
            }
        }
        guard let regex = try? NSRegularExpression(pattern: "(?<!\\d)(\\d{13}|\\d{12}|\\d{8})(?!\\d)") else {
            return nil
        }
        let ns = html as NSString
        let matches = regex.matches(in: html, options: [], range: NSRange(location: 0, length: ns.length)).prefix(500)
        for match in matches {
            let raw = ns.substring(with: match.range(at: 1))
            if let gtin = Gtin.canonical(raw) {
                return gtin
            }
        }
        return nil
    }

    private static func firstGtin(html: String, pattern: String, options: NSRegularExpression.Options = []) -> String? {
        guard let regex = try? NSRegularExpression(pattern: pattern, options: options) else { return nil }
        let ns = html as NSString
        guard let match = regex.firstMatch(in: html, options: [], range: NSRange(location: 0, length: ns.length)),
              match.numberOfRanges > 1 else { return nil }
        let raw = ns.substring(with: match.range(at: 1))
        return Gtin.canonical(raw)
    }

    private static func firstNonBlank(_ values: Any?...) -> String {
        for value in values {
            let text = str(value).trimmingCharacters(in: .whitespacesAndNewlines)
            if !text.isEmpty { return text }
        }
        return ""
    }

    private static func str(_ value: Any?) -> String {
        if let s = value as? String { return s }
        if let n = value as? NSNumber { return n.stringValue }
        return ""
    }

    private static func intValue(_ value: Any?) -> Int? {
        if let n = value as? NSNumber { return n.intValue }
        if let s = value as? String { return Int(s) }
        return nil
    }

    private static func readNumber(_ value: Any?) -> Double? {
        guard let value = value, !(value is NSNull) else { return nil }
        let parsed: Double?
        if let n = value as? NSNumber {
            parsed = n.doubleValue
        } else if let s = value as? String {
            parsed = Double(s.trimmingCharacters(in: .whitespaces).replacingOccurrences(of: ",", with: "."))
        } else {
            parsed = nil
        }
        guard let result = parsed, result.isFinite, result >= 0 else { return nil }
        return result
    }

    private static func countryFromTags(_ product: [String: Any]) -> String {
        guard let tags = product["countries_tags"] as? [Any] else { return "" }
        for raw in tags {
            var key = str(raw).trimmingCharacters(in: .whitespacesAndNewlines).lowercased()
            if key.hasPrefix("en:") { key.removeFirst(3) }
            if key.hasPrefix("ru:") { key.removeFirst(3) }
            if let name = countryTagsRu[key] { return name }
        }
        return ""
    }
}
