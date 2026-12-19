import Foundation

enum Sex: String, Codable, CaseIterable, Identifiable {
    case male, female
    var id: String { rawValue }
    var label: String { self == .male ? "Мужской" : "Женский" }
}

enum Goal: String, Codable, CaseIterable, Identifiable {
    case cut, maintain, bulk
    var id: String { rawValue }
    var label: String {
        switch self {
        case .cut: return "Похудение"
        case .maintain: return "Поддержание"
        case .bulk: return "Набор массы"
        }
    }
    var shortLabel: String {
        switch self {
        case .cut: return "Похудение"
        case .maintain: return "Поддержание"
        case .bulk: return "Набор"
        }
    }
}

enum WorkoutType: String, Codable, CaseIterable, Identifiable {
    case strength, cardio, mixed
    var id: String { rawValue }
    var label: String {
        switch self {
        case .strength: return "Силовая"
        case .cardio: return "Кардио"
        case .mixed: return "Смешанная"
        }
    }
    var met: Double {
        switch self {
        case .strength: return 5.0
        case .cardio: return 8.0
        case .mixed: return 6.5
        }
    }
}

enum Meal: String, Codable, CaseIterable, Identifiable {
    case breakfast, lunch, dinner, snack
    var id: String { rawValue }
    var label: String {
        switch self {
        case .breakfast: return "Завтрак"
        case .lunch: return "Обед"
        case .dinner: return "Ужин"
        case .snack: return "Перекус"
        }
    }
    static func forNow(_ date: Date = Date()) -> Meal {
        let hour = Calendar.current.component(.hour, from: date)
        switch hour {
        case 5..<11: return .breakfast
        case 11..<16: return .lunch
        case 16..<21: return .dinner
        default: return .snack
        }
    }
}

struct UserProfile: Codable {
    var sex: Sex = .male
    var birthDate: Date = Calendar.current.date(byAdding: .year, value: -25, to: Date()) ?? Date()
    var heightCm: Double = 175
    var weightKg: Double? = nil
    var targetWeightKg: Double? = nil
    var goal: Goal = .maintain
    var updatedAt: Date = Date()
}

struct Food: Codable, Identifiable, Hashable {
    var id: UUID = UUID()
    var barcode: String? = nil
    var name: String
    var brand: String = ""
    var kcal100: Double
    var protein100: Double
    var fat100: Double
    var carbs100: Double
    var fiber100: Double = 0
    var origin: String = ""
    var ingredients: String = ""
    var isLiquid: Bool = false
    var fromInternet: Bool = false

    var unitLabel: String { isLiquid ? "мл" : "г" }
}

struct DiaryEntry: Codable, Identifiable, Hashable {
    var id: UUID = UUID()
    var date: String
    var meal: Meal
    var name: String
    var amount: Double
    var kcal: Double
    var proteinG: Double
    var fatG: Double
    var carbsG: Double
    var fiberG: Double
    var method: String
    var createdAt: Date = Date()
}

struct BodyMeasurement: Codable, Identifiable, Hashable {
    var id: UUID = UUID()
    var date: Date = Date()
    var weightKg: Double
    var bodyFatPct: Double? = nil
    var waistCm: Double? = nil
}

struct Workout: Codable, Identifiable, Hashable {
    var id: UUID = UUID()
    var date: Date = Date()
    var type: WorkoutType
    var durationMin: Int
    var note: String = ""
}

struct StepsDay: Codable {
    var steps: Int
    var source: String
    var updatedAt: Date = Date()
}

struct DayTotals {
    var kcal: Double = 0
    var proteinG: Double = 0
    var fatG: Double = 0
    var carbsG: Double = 0
    var fiberG: Double = 0
}

struct AppData: Codable {
    var profile: UserProfile? = nil
    var foods: [Food] = []
    var diary: [DiaryEntry] = []
    var measurements: [BodyMeasurement] = []
    var workouts: [Workout] = []
    var steps: [String: StepsDay] = [:]
}

enum DateKey {
    private static let formatter: DateFormatter = {
        let f = DateFormatter()
        f.calendar = Calendar(identifier: .gregorian)
        f.locale = Locale(identifier: "en_US_POSIX")
        f.timeZone = .current
        f.dateFormat = "yyyy-MM-dd"
        return f
    }()

    static func string(from date: Date) -> String {
        formatter.string(from: date)
    }

    static func date(from string: String) -> Date? {
        formatter.date(from: string)
    }

    static func today() -> String {
        formatter.string(from: Date())
    }
}

func pluralRu(_ count: Int, one: String, few: String, many: String) -> String {
    let n = abs(count) % 100
    if (11...14).contains(n) { return many }
    switch n % 10 {
    case 1: return one
    case 2, 3, 4: return few
    default: return many
    }
}

func workoutsLabel(_ count: Int) -> String {
    "\(count) \(pluralRu(count, one: "тренировка", few: "тренировки", many: "тренировок"))"
}

func formatKcal(_ value: Double) -> String {
    "\(Int(value.rounded()))"
}

func formatKcalRange(_ low: Double?, _ high: Double?) -> String {
    guard let low = low, let high = high else { return "—" }
    return "\(Int(low.rounded()))–\(Int(high.rounded()))"
}

func formatGrams(_ value: Double) -> String {
    if abs(value - value.rounded()) < 0.05 {
        return "\(Int(value.rounded()))"
    }
    return String(format: "%.1f", value)
}

func formatAmount(_ value: Double) -> String {
    if abs(value - value.rounded()) < 0.05 {
        return "\(Int(value.rounded()))"
    }
    return String(format: "%.1f", value).replacingOccurrences(of: ".", with: ",")
}

private let ruDateFormatter: DateFormatter = {
    let f = DateFormatter()
    f.locale = Locale(identifier: "ru_RU")
    f.dateFormat = "d MMMM yyyy"
    return f
}()

private let shortDateFormatter: DateFormatter = {
    let f = DateFormatter()
    f.locale = Locale(identifier: "ru_RU")
    f.dateFormat = "d MMM, HH:mm"
    return f
}()

private let weekdayFormatter: DateFormatter = {
    let f = DateFormatter()
    f.locale = Locale(identifier: "ru_RU")
    f.dateFormat = "EEEE"
    return f
}()

func formatDate(_ date: Date) -> String {
    ruDateFormatter.string(from: date)
}

func formatShortDate(_ date: Date) -> String {
    shortDateFormatter.string(from: date)
}

func weekdayLabel(_ date: Date) -> String {
    weekdayFormatter.string(from: date).capitalized
}

func parseNumber(_ text: String) -> Double? {
    let normalized = text.trimmingCharacters(in: .whitespacesAndNewlines).replacingOccurrences(of: ",", with: ".")
    guard !normalized.isEmpty, let value = Double(normalized), value.isFinite else { return nil }
    return value
}
