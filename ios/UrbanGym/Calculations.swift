import Foundation

struct MacroRange {
    var proteinMinG: Double
    var proteinMaxG: Double
    var fatMinG: Double
    var fatMaxG: Double
    var carbsMinG: Double
    var carbsMaxG: Double
    var fiberMinG: Double
    var fiberMaxG: Double
}

struct DailyEnergy {
    var bmrKcal: Double?
    var steps: Int
    var stepsKcal: Double
    var workoutsKcal: Double
    var workoutsCount: Int
    var workoutsMinutes: Int
    var totalBurnKcal: Double?
    var burnMinKcal: Double?
    var burnMaxKcal: Double?
    var targetKcal: Double?
    var targetMinKcal: Double?
    var targetMaxKcal: Double?
    var macroRange: MacroRange?
    var proteinTargetG: Double?
    var fatTargetG: Double?
    var carbsTargetG: Double?
    var fiberTargetG: Double?
}

struct WeeklyWorkoutStats {
    var count: Int
    var minutes: Int
    var kcal: Double
}

struct WorkoutInput {
    var type: WorkoutType
    var durationMin: Int
}

enum HealthCalc {
    static func age(birthDate: Date, on date: Date = Date()) -> Int {
        let calendar = Calendar(identifier: .gregorian)
        let years = calendar.dateComponents([.year], from: birthDate, to: date).year ?? 0
        return max(0, years)
    }

    static func bmiCategory(_ bmi: Double) -> String {
        if bmi < 18.5 { return "Недостаточный вес" }
        if bmi < 25.0 { return "Норма" }
        if bmi < 30.0 { return "Избыточный вес" }
        if bmi < 35.0 { return "Ожирение I" }
        if bmi < 40.0 { return "Ожирение II" }
        return "Ожирение III"
    }

    /// BMR по Миффлину — Сан Жеору; nil для возраста вне 18–100.
    static func bmrKcal(sex: Sex, age: Int, heightCm: Double, weightKg: Double) -> Double? {
        guard (18...100).contains(age) else { return nil }
        let base = 10.0 * weightKg + 6.25 * heightCm - 5.0 * Double(age)
        return sex == .male ? base + 5.0 : base - 161.0
    }

    /// Опорный вес для БЖУ: при избытке массы белок и жиры считаются на целевой/здоровый вес.
    static func referenceWeightKg(weightKg: Double, heightCm: Double, targetWeightKg: Double?) -> Double {
        guard (100.0...250.0).contains(heightCm) else { return weightKg }
        let heightM = heightCm / 100.0
        let healthyMax = 24.9 * heightM * heightM
        let anchor: Double
        if let target = targetWeightKg, (20.0...350.0).contains(target) {
            anchor = max(healthyMax, target)
        } else {
            anchor = healthyMax
        }
        return min(weightKg, anchor)
    }

    static func healthyRange(heightCm: Double) -> (min: Double, max: Double) {
        let heightM = max(0.5, heightCm / 100.0)
        return (18.5 * heightM * heightM, 24.9 * heightM * heightM)
    }
}

enum DailyEnergyCalculator {
    static let kcalPerStepPerKg = 0.00045
    static let maxDailySteps = 100_000
    static let maxWorkoutMinutes = 720
    static let cutFactor = 0.85
    static let bulkFactor = 1.10

    static let bmrErrorFraction = 0.10
    static let stepsErrorFraction = 0.15
    static let workoutErrorFraction = 0.20

    private static let proteinCentralCut = 1.8
    private static let proteinCentralMaintain = 1.6
    private static let proteinCentralBulk = 1.8
    private static let proteinMinMaintain = 1.4
    private static let proteinMaxMaintain = 1.8
    private static let proteinMinCut = 1.6
    private static let proteinMaxCut = 2.0
    private static let proteinMinBulk = 1.6
    private static let proteinMaxBulk = 2.0
    private static let fatCentralPerKg = 0.8
    private static let fatMinPerKg = 0.8
    private static let fatMaxPerKg = 1.0
    private static let fatMinEnergyFraction = 0.20
    private static let fatMaxEnergyFraction = 0.30

    static func stepsKcal(steps: Int, weightKg: Double) -> Double {
        guard steps > 0, (20.0...350.0).contains(weightKg) else { return 0 }
        let clamped = min(steps, maxDailySteps)
        return Double(clamped) * weightKg * kcalPerStepPerKg
    }

    static func workoutKcal(type: WorkoutType, durationMin: Int, weightKg: Double) -> Double {
        let minutes = min(max(durationMin, 0), maxWorkoutMinutes)
        guard minutes > 0, (20.0...350.0).contains(weightKg) else { return 0 }
        return (type.met - 1.0) * 3.5 * weightKg / 200.0 * Double(minutes)
    }

    static func calculate(
        sex: Sex,
        age: Int,
        heightCm: Double,
        weightKg: Double,
        goal: Goal,
        steps: Int,
        workouts: [WorkoutInput],
        targetWeightKg: Double? = nil
    ) -> DailyEnergy {
        let safeSteps = min(max(steps, 0), maxDailySteps)
        let safeMinutes = workouts.reduce(0) { $0 + min(max($1.durationMin, 0), maxWorkoutMinutes) }
        guard (100.0...250.0).contains(heightCm), (20.0...350.0).contains(weightKg) else {
            return DailyEnergy(
                bmrKcal: nil, steps: safeSteps, stepsKcal: 0, workoutsKcal: 0,
                workoutsCount: workouts.count, workoutsMinutes: safeMinutes,
                totalBurnKcal: nil, burnMinKcal: nil, burnMaxKcal: nil,
                targetKcal: nil, targetMinKcal: nil, targetMaxKcal: nil, macroRange: nil,
                proteinTargetG: nil, fatTargetG: nil, carbsTargetG: nil, fiberTargetG: nil
            )
        }
        let bmr = HealthCalc.bmrKcal(sex: sex, age: age, heightCm: heightCm, weightKg: weightKg)
        let fromSteps = stepsKcal(steps: safeSteps, weightKg: weightKg)
        let fromWorkouts = workouts.reduce(0.0) { $0 + workoutKcal(type: $1.type, durationMin: $1.durationMin, weightKg: weightKg) }
        let total = bmr.map { $0 + fromSteps + fromWorkouts }
        let target: Double? = {
            guard let bmr = bmr, let total = total else { return nil }
            switch goal {
            case .cut: return max(bmr, total * cutFactor)
            case .maintain: return total
            case .bulk: return total * bulkFactor
            }
        }()

        let referenceWeightKg = HealthCalc.referenceWeightKg(weightKg: weightKg, heightCm: heightCm, targetWeightKg: targetWeightKg)
        let proteinCentralFactor: Double
        switch goal {
        case .cut: proteinCentralFactor = proteinCentralCut
        case .maintain: proteinCentralFactor = proteinCentralMaintain
        case .bulk: proteinCentralFactor = proteinCentralBulk
        }

        var proteinTarget: Double? = nil
        var fatTarget: Double? = nil
        var carbsTarget: Double? = nil
        var fiberTarget: Double? = nil
        if let target = target {
            let protein = referenceWeightKg * proteinCentralFactor
            let fat = max(referenceWeightKg * fatCentralPerKg, target * fatMinEnergyFraction / 9.0)
            let carbs = max(0.0, (target - protein * 4.0 - fat * 9.0) / 4.0)
            proteinTarget = protein
            fatTarget = fat
            carbsTarget = carbs
            fiberTarget = 14.0 * target / 1000.0
        }

        let burnMin = bmr.map {
            $0 * (1.0 - bmrErrorFraction) +
                fromSteps * (1.0 - stepsErrorFraction) +
                fromWorkouts * (1.0 - workoutErrorFraction)
        }
        let burnMax = bmr.map {
            $0 * (1.0 + bmrErrorFraction) +
                fromSteps * (1.0 + stepsErrorFraction) +
                fromWorkouts * (1.0 + workoutErrorFraction)
        }
        let targetMin: Double? = {
            guard let bmr = bmr, let burnMin = burnMin else { return nil }
            switch goal {
            case .cut: return max(bmr, burnMin * cutFactor)
            case .maintain: return burnMin
            case .bulk: return burnMin * bulkFactor
            }
        }()
        let targetMax: Double? = {
            guard let bmr = bmr, let burnMax = burnMax else { return nil }
            switch goal {
            case .cut: return max(bmr, burnMax * cutFactor)
            case .maintain: return burnMax
            case .bulk: return burnMax * bulkFactor
            }
        }()

        let macroRange: MacroRange? = {
            guard let targetMin = targetMin, let targetMax = targetMax,
                  let protein = proteinTarget else { return nil }
            let proteinMinFactor: Double
            let proteinMaxFactor: Double
            switch goal {
            case .cut: proteinMinFactor = proteinMinCut; proteinMaxFactor = proteinMaxCut
            case .maintain: proteinMinFactor = proteinMinMaintain; proteinMaxFactor = proteinMaxMaintain
            case .bulk: proteinMinFactor = proteinMinBulk; proteinMaxFactor = proteinMaxBulk
            }
            let proteinMin = referenceWeightKg * proteinMinFactor
            let proteinMax = referenceWeightKg * proteinMaxFactor
            let fatMin = max(referenceWeightKg * fatMinPerKg, targetMin * fatMinEnergyFraction / 9.0)
            let fatMax = max(referenceWeightKg * fatMaxPerKg, targetMax * fatMaxEnergyFraction / 9.0)
            let carbsMin = max(0.0, (targetMin - protein * 4.0 - fatMin * 9.0) / 4.0)
            let carbsMax = max(0.0, (targetMax - protein * 4.0 - fatMax * 9.0) / 4.0)
            return MacroRange(
                proteinMinG: proteinMin, proteinMaxG: proteinMax,
                fatMinG: fatMin, fatMaxG: fatMax,
                carbsMinG: carbsMin, carbsMaxG: carbsMax,
                fiberMinG: 14.0 * targetMin / 1000.0,
                fiberMaxG: 14.0 * targetMax / 1000.0
            )
        }()

        return DailyEnergy(
            bmrKcal: bmr, steps: safeSteps, stepsKcal: fromSteps, workoutsKcal: fromWorkouts,
            workoutsCount: workouts.count, workoutsMinutes: safeMinutes,
            totalBurnKcal: total, burnMinKcal: burnMin, burnMaxKcal: burnMax,
            targetKcal: target, targetMinKcal: targetMin, targetMaxKcal: targetMax,
            macroRange: macroRange, proteinTargetG: proteinTarget, fatTargetG: fatTarget,
            carbsTargetG: carbsTarget, fiberTargetG: fiberTarget
        )
    }

    /// Тренировки за скользящее окно 7 календарных дней, включая referenceDate.
    static func weeklyStats(workouts: [Workout], weightKg: Double?, referenceDate: Date = Date()) -> WeeklyWorkoutStats {
        let calendar = Calendar.current
        let end = calendar.startOfDay(for: referenceDate)
        guard let start = calendar.date(byAdding: .day, value: -6, to: end),
              let endExclusive = calendar.date(byAdding: .day, value: 1, to: end) else {
            return WeeklyWorkoutStats(count: 0, minutes: 0, kcal: 0)
        }
        let inWindow = workouts.filter { $0.date >= start && $0.date < endExclusive }
        let minutes = inWindow.reduce(0) { $0 + min(max($1.durationMin, 0), maxWorkoutMinutes) }
        let kcal: Double
        if let weight = weightKg, (20.0...350.0).contains(weight) {
            kcal = inWindow.reduce(0.0) { $0 + workoutKcal(type: $1.type, durationMin: $1.durationMin, weightKg: weight) }
        } else {
            kcal = 0
        }
        return WeeklyWorkoutStats(count: inWindow.count, minutes: minutes, kcal: kcal)
    }
}
