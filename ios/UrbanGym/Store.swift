import Foundation
import Combine

final class AppStore: ObservableObject {
    @Published private(set) var data: AppData
    @Published var toast: String?

    private let fileURL: URL
    private var pendingSave: DispatchWorkItem?

    init() {
        let fm = FileManager.default
        let base = fm.urls(for: .applicationSupportDirectory, in: .userDomainMask).first ?? fm.temporaryDirectory
        let dir = base.appendingPathComponent("UrbanGym", isDirectory: true)
        try? fm.createDirectory(at: dir, withIntermediateDirectories: true)
        let url = dir.appendingPathComponent("data.json")
        fileURL = url

        let decoder = JSONDecoder()
        decoder.dateDecodingStrategy = .iso8601
        if let raw = try? Data(contentsOf: url),
           let decoded = try? decoder.decode(AppData.self, from: raw) {
            data = decoded
        } else {
            var initial = AppData()
            initial.foods = AppStore.seedFoods()
            data = initial
            persistNow()
        }
    }

    // MARK: - Profile

    var profile: UserProfile? { data.profile }
    var latestMeasurement: BodyMeasurement? { data.measurements.first }
    var effectiveWeightKg: Double? { data.measurements.first?.weightKg ?? data.profile?.weightKg }

    func saveProfile(_ newProfile: UserProfile) {
        var updated = newProfile
        updated.updatedAt = Date()
        if let weight = updated.weightKg {
            let calendar = Calendar.current
            if let index = data.measurements.firstIndex(where: { calendar.isDate($0.date, inSameDayAs: Date()) }) {
                data.measurements[index].weightKg = weight
            } else {
                data.measurements.append(BodyMeasurement(date: Date(), weightKg: weight))
            }
            data.measurements.sort { $0.date > $1.date }
            updated.weightKg = data.measurements.first?.weightKg ?? weight
        }
        data.profile = updated
        scheduleSave()
    }

    // MARK: - Measurements

    func addMeasurement(date: Date, weightKg: Double, bodyFatPct: Double?, waistCm: Double?) {
        guard (20.0...350.0).contains(weightKg) else {
            toastMessage("Вес должен быть от 20 до 350 кг")
            return
        }
        let entry = BodyMeasurement(date: date, weightKg: weightKg, bodyFatPct: bodyFatPct, waistCm: waistCm)
        data.measurements.append(entry)
        data.measurements.sort { $0.date > $1.date }
        if data.profile != nil {
            data.profile?.weightKg = data.measurements.first?.weightKg
        }
        scheduleSave()
    }

    func deleteMeasurement(_ id: UUID) {
        data.measurements.removeAll { $0.id == id }
        if data.profile != nil {
            data.profile?.weightKg = data.measurements.first?.weightKg
        }
        scheduleSave()
    }

    // MARK: - Steps

    func steps(for dateKey: String) -> StepsDay? {
        data.steps[dateKey]
    }

    func saveManualSteps(dateKey: String, steps: Int) {
        let clamped = min(max(steps, 0), 100_000)
        data.steps[dateKey] = StepsDay(steps: clamped, source: "manual", updatedAt: Date())
        scheduleSave()
    }

    /// Шаги из Apple Health. Автоматическая синхронизация не затирает ручной ввод,
    /// явная кнопка «Обновить из Health» — затирает.
    func applyHealthSteps(_ steps: Int, dateKey: String, explicit: Bool) {
        if !explicit, data.steps[dateKey]?.source == "manual" { return }
        let clamped = min(max(steps, 0), 100_000)
        let existing = data.steps[dateKey]
        if !explicit, existing?.steps == clamped, existing?.source == "health" { return }
        data.steps[dateKey] = StepsDay(steps: clamped, source: "health", updatedAt: Date())
        scheduleSave()
    }

    // MARK: - Foods

    func findFood(byBarcode gtin14: String) -> Food? {
        data.foods.first { $0.barcode == gtin14 }
    }

    /// Добавляет продукт или обновляет уже сохранённый с тем же штрихкодом.
    @discardableResult
    func addFood(_ food: Food) -> Food {
        if let barcode = food.barcode, let index = data.foods.firstIndex(where: { $0.barcode == barcode }) {
            var merged = food
            merged.id = data.foods[index].id
            data.foods[index] = merged
            scheduleSave()
            return merged
        }
        data.foods.append(food)
        scheduleSave()
        return food
    }

    func deleteFood(_ id: UUID) {
        data.foods.removeAll { $0.id == id }
        scheduleSave()
    }

    // MARK: - Diary

    func entries(for dateKey: String, meal: Meal? = nil) -> [DiaryEntry] {
        data.diary
            .filter { $0.date == dateKey && (meal == nil || $0.meal == meal) }
            .sorted { $0.createdAt < $1.createdAt }
    }

    func dayTotals(for dateKey: String) -> DayTotals {
        var totals = DayTotals()
        for entry in data.diary where entry.date == dateKey {
            totals.kcal += entry.kcal
            totals.proteinG += entry.proteinG
            totals.fatG += entry.fatG
            totals.carbsG += entry.carbsG
            totals.fiberG += entry.fiberG
        }
        return totals
    }

    @discardableResult
    func logFood(food: Food, amount: Double, meal: Meal, dateKey: String, method: String) -> DiaryEntry {
        let k = amount / 100.0
        let entry = DiaryEntry(
            date: dateKey, meal: meal, name: food.name, amount: amount,
            kcal: food.kcal100 * k, proteinG: food.protein100 * k, fatG: food.fat100 * k,
            carbsG: food.carbs100 * k, fiberG: food.fiber100 * k, method: method
        )
        data.diary.append(entry)
        scheduleSave()
        return entry
    }

    func deleteEntry(_ id: UUID) {
        data.diary.removeAll { $0.id == id }
        scheduleSave()
    }

    // MARK: - Workouts

    func workouts(on dateKey: String) -> [Workout] {
        data.workouts
            .filter { DateKey.string(from: $0.date) == dateKey }
            .sorted { $0.date > $1.date }
    }

    func addWorkout(type: WorkoutType, durationMin: Int, date: Date, note: String) {
        guard durationMin > 0, durationMin <= DailyEnergyCalculator.maxWorkoutMinutes else {
            toastMessage("Длительность тренировки: 1–720 мин")
            return
        }
        data.workouts.append(Workout(date: date, type: type, durationMin: durationMin, note: note.trimmingCharacters(in: .whitespacesAndNewlines)))
        scheduleSave()
    }

    func deleteWorkout(_ id: UUID) {
        data.workouts.removeAll { $0.id == id }
        scheduleSave()
    }

    func weeklyStats(reference: Date = Date()) -> WeeklyWorkoutStats {
        DailyEnergyCalculator.weeklyStats(workouts: data.workouts, weightKg: effectiveWeightKg, referenceDate: reference)
    }

    // MARK: - Daily energy

    func dailyEnergy(for dateKey: String) -> DailyEnergy? {
        guard let profile = data.profile, let weight = effectiveWeightKg else { return nil }
        let date = DateKey.date(from: dateKey) ?? Date()
        let age = HealthCalc.age(birthDate: profile.birthDate, on: date)
        let steps = data.steps[dateKey]?.steps ?? 0
        let inputs = workouts(on: dateKey).map { WorkoutInput(type: $0.type, durationMin: $0.durationMin) }
        return DailyEnergyCalculator.calculate(
            sex: profile.sex, age: age, heightCm: profile.heightCm, weightKg: weight,
            goal: profile.goal, steps: steps, workouts: inputs, targetWeightKg: profile.targetWeightKg
        )
    }

    // MARK: - Toast

    func toastMessage(_ text: String) {
        toast = text
        DispatchQueue.main.asyncAfter(deadline: .now() + 3.0) { [weak self] in
            if self?.toast == text {
                self?.toast = nil
            }
        }
    }

    // MARK: - Persistence

    private func scheduleSave() {
        pendingSave?.cancel()
        let snapshot = data
        let url = fileURL
        let work = DispatchWorkItem {
            AppStore.write(snapshot, to: url)
        }
        pendingSave = work
        DispatchQueue.global(qos: .utility).asyncAfter(deadline: .now() + 0.15, execute: work)
    }

    private func persistNow() {
        AppStore.write(data, to: fileURL)
    }

    private static func write(_ snapshot: AppData, to url: URL) {
        let encoder = JSONEncoder()
        encoder.dateEncodingStrategy = .iso8601
        encoder.outputFormatting = [.prettyPrinted, .sortedKeys]
        if let raw = try? encoder.encode(snapshot) {
            try? raw.write(to: url, options: .atomic)
        }
    }

    private static func seedFoods() -> [Food] {
        [
            Food(barcode: "04601234567893", name: "Творог 5% «Демо»", brand: "Демо", kcal100: 121, protein100: 17.0, fat100: 5.0, carbs100: 3.0, fiber100: 0),
            Food(barcode: "04601234567909", name: "Молоко 2.5% «Демо»", brand: "Демо", kcal100: 52, protein100: 2.8, fat100: 2.5, carbs100: 4.7, fiber100: 0, isLiquid: true),
            Food(name: "Куриная грудка", kcal100: 165, protein100: 31.0, fat100: 3.6, carbs100: 0, fiber100: 0),
            Food(name: "Банан", kcal100: 89, protein100: 1.1, fat100: 0.3, carbs100: 22.8, fiber100: 2.6),
            Food(name: "Овсянка на воде", kcal100: 68, protein100: 2.4, fat100: 1.4, carbs100: 12.0, fiber100: 1.7),
            Food(name: "Яйцо куриное", kcal100: 157, protein100: 12.7, fat100: 10.9, carbs100: 0.7, fiber100: 0),
            Food(name: "Греческий йогурт 2%", kcal100: 73, protein100: 10.0, fat100: 2.0, carbs100: 3.6, fiber100: 0),
            Food(name: "Рис отварной", kcal100: 116, protein100: 2.2, fat100: 0.5, carbs100: 25.0, fiber100: 0.4)
        ]
    }
}
