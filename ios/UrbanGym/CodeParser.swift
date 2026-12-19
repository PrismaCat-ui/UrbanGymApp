import Foundation

enum Gtin {
    private static let lengths: Set<Int> = [8, 12, 13, 14]

    private static let gs1Countries: [(ClosedRange<Int>, String)] = [
        (0...139, "США / Канада"),
        (300...379, "Франция"),
        (380...380, "Болгария"),
        (400...440, "Германия"),
        (450...459, "Япония"),
        (460...469, "Россия"),
        (470...470, "Кыргызстан"),
        (471...471, "Тайвань"),
        (474...474, "Эстония"),
        (475...475, "Латвия"),
        (476...476, "Азербайджан"),
        (477...477, "Литва"),
        (481...481, "Беларусь"),
        (482...482, "Украина"),
        (484...484, "Молдова"),
        (485...485, "Армения"),
        (486...486, "Грузия"),
        (487...487, "Казахстан"),
        (490...499, "Япония"),
        (500...509, "Великобритания"),
        (520...520, "Греция"),
        (540...549, "Бельгия / Люксембург"),
        (560...560, "Португалия"),
        (570...579, "Дания"),
        (590...590, "Польша"),
        (594...594, "Румыния"),
        (599...599, "Венгрия"),
        (600...601, "ЮАР"),
        (640...649, "Финляндия"),
        (690...699, "Китай"),
        (700...709, "Норвегия"),
        (730...739, "Швеция"),
        (760...769, "Швейцария"),
        (800...839, "Италия"),
        (840...849, "Испания"),
        (858...858, "Словакия"),
        (859...859, "Чехия"),
        (869...869, "Турция"),
        (870...879, "Нидерланды"),
        (880...880, "Южная Корея"),
        (885...885, "Таиланд"),
        (890...890, "Индия"),
        (893...893, "Вьетнам"),
        (899...899, "Индонезия"),
        (900...919, "Австрия"),
        (930...939, "Австралия"),
        (940...949, "Новая Зеландия"),
        (955...955, "Малайзия")
    ]

    static func digits(_ raw: String) -> String {
        String(raw.filter { $0 >= "0" && $0 <= "9" })
    }

    static func isAllDigits(_ raw: String) -> Bool {
        !raw.isEmpty && raw.allSatisfy { $0 >= "0" && $0 <= "9" }
    }

    static func isValid(_ raw: String) -> Bool {
        let d = digits(raw)
        guard raw.count == d.count, lengths.contains(d.count) else { return false }
        let chars = Array(d)
        var sum = 0
        var weight = 3
        var i = chars.count - 2
        while i >= 0 {
            let value = Int(String(chars[i])) ?? 0
            sum += value * weight
            weight = weight == 3 ? 1 : 3
            i -= 1
        }
        let check = (10 - sum % 10) % 10
        return check == (Int(String(chars[chars.count - 1])) ?? -1)
    }

    static func canonical(_ raw: String) -> String? {
        let d = digits(raw)
        guard isValid(d) else { return nil }
        let pad = max(0, 14 - d.count)
        return String(repeating: "0", count: pad) + d
    }

    /// Страна/регион регистрации GS1 по первым цифрам GTIN (справочно, не обязательно страна производства).
    static func registrationCountry(gtin14: String) -> String? {
        guard gtin14.count == 14, isValid(gtin14) else { return nil }
        let chars = Array(gtin14)
        let prefixString = String(chars[1...3])
        guard let prefix = Int(prefixString) else { return nil }
        return gs1Countries.first { $0.0.contains(prefix) }?.1
    }
}

enum ScannedCode: Equatable {
    case product(gtin14: String, raw: String)
    case notAProductCode(raw: String)
}

enum CodeParser {
    private static let schemePrefix = "gymlog:food:"

    static func parse(raw: String) -> ScannedCode {
        let s = raw.trimmingCharacters(in: .whitespacesAndNewlines)
        if (8...14).contains(s.count), Gtin.isAllDigits(s), let gtin = Gtin.canonical(s) {
            return .product(gtin14: gtin, raw: raw)
        }
        if s.lowercased().hasPrefix(schemePrefix) {
            let g = String(s.dropFirst(schemePrefix.count))
            if (8...14).contains(g.count), Gtin.isAllDigits(g), let gtin = Gtin.canonical(g) {
                return .product(gtin14: gtin, raw: raw)
            }
        }
        let lower = s.lowercased()
        if lower.hasPrefix("http://") || lower.hasPrefix("https://") {
            if let product = parseUrl(s) {
                return product
            }
        }
        return .notAProductCode(raw: raw)
    }

    private static func parseUrl(_ urlString: String) -> ScannedCode? {
        guard let components = URLComponents(string: urlString) else { return nil }
        let segments = components.path.split(separator: "/").map(String.init).filter { !$0.isEmpty }

        if let index = segments.firstIndex(of: "01"), index + 1 < segments.count {
            let next = segments[index + 1]
            if next.count == 14, Gtin.isAllDigits(next), let gtin = Gtin.canonical(next) {
                return .product(gtin14: gtin, raw: urlString)
            }
        }

        var params: [String: String] = [:]
        for item in components.queryItems ?? [] {
            let name = item.name.lowercased()
            if params[name] == nil, let value = item.value {
                params[name] = value
            }
        }
        if let value = params["01"] {
            let digits = Gtin.digits(value)
            if digits.count == 14, let gtin = Gtin.canonical(digits) {
                return .product(gtin14: gtin, raw: urlString)
            }
        }
        let keys = ["gtin", "gtin13", "gtin14", "gtin12", "gtin8", "ean", "ean13", "barcode", "code"]
        for key in keys {
            if let value = params[key] {
                let digits = Gtin.digits(value)
                if let gtin = Gtin.canonical(digits) {
                    return .product(gtin14: gtin, raw: urlString)
                }
            }
        }

        for segment in segments {
            var candidate = segment
            if let dot = candidate.firstIndex(of: ".") {
                candidate = String(candidate[..<dot])
            }
            if let dash = candidate.firstIndex(of: "-") {
                candidate = String(candidate[..<dash])
            }
            candidate = candidate.trimmingCharacters(in: .whitespacesAndNewlines)
            if [8, 12, 13, 14].contains(candidate.count), Gtin.isAllDigits(candidate),
               let gtin = Gtin.canonical(candidate) {
                return .product(gtin14: gtin, raw: urlString)
            }
        }
        return nil
    }
}
