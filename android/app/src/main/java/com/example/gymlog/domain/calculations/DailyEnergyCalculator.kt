package com.example.gymlog.domain.calculations

import com.example.gymlog.data.model.Goal
import com.example.gymlog.data.model.Sex

data class WorkoutEnergyInput(
    val type: String,
    val durationMin: Int?
)

data class MacroRange(
    val proteinMinG: Double,
    val proteinMaxG: Double,
    val fatMinG: Double,
    val fatMaxG: Double,
    val carbsMinG: Double,
    val carbsMaxG: Double,
    val fiberMinG: Double,
    val fiberMaxG: Double
)

data class DailyEnergy(
    val bmrKcal: Double?,
    val steps: Int,
    val stepsKcal: Double,
    val workoutsKcal: Double,
    val workoutsCount: Int,
    val workoutsMinutes: Int,
    val totalBurnKcal: Double?,
    val burnMinKcal: Double?,
    val burnMaxKcal: Double?,
    val targetKcal: Double?,
    val targetMinKcal: Double?,
    val targetMaxKcal: Double?,
    val macroRange: MacroRange?,
    val proteinTargetG: Double?,
    val fatTargetG: Double?,
    val carbsTargetG: Double?,
    val fiberTargetG: Double?
)

data class WeeklyWorkoutStats(
    val count: Int,
    val minutes: Int,
    val kcal: Double
)

/**
 * Суточный расход: организм без тренировок (BMR) + дополнительные калории за шаги и тренировки.
 * - Шаги: ~0.45 ккал на 1 кг веса за 1000 шагов (net, сверх покоя).
 * - Тренировка (ACSM): (MET - 1) * 3.5 * вес / 200 * минуты.
 *   MET: силовая 5.0, кардио/бег 8.0, смешанная 6.5.
 * - Цель: cut = max(BMR, расход * 0.85), maintain = расход, bulk = расход * 1.10.
 */
object DailyEnergyCalculator {
    const val KCAL_PER_STEP_PER_KG = 0.00045
    const val MAX_DAILY_STEPS = 100_000
    const val MAX_WORKOUT_MINUTES = 720
    const val MET_STRENGTH = 5.0
    const val MET_CARDIO = 8.0
    const val MET_MIXED = 6.5
    const val CUT_FACTOR = 0.85
    const val BULK_FACTOR = 1.10

    // Погрешности оценки для диапазона: BMR ±10% (Frankenfield 2005),
    // шаги ±15% (темп/длина шага), тренировки ±20% (MET без пульса/мощности).
    const val BMR_ERROR_FRACTION = 0.10
    const val STEPS_ERROR_FRACTION = 0.15
    const val WORKOUT_ERROR_FRACTION = 0.20

    // БЖУ считаются на опорный вес (целевой/здоровый при избытке массы).
    // Белок по ISSN (1.4–2.0 г/кг; при дефиците 1.6–2.0), жиры 0.8–1.0 г/кг и 20–30% калорий.
    private const val PROTEIN_CENTRAL_CUT = 1.8
    private const val PROTEIN_CENTRAL_MAINTAIN = 1.6
    private const val PROTEIN_CENTRAL_BULK = 1.8
    private const val PROTEIN_MIN_MAINTAIN = 1.4
    private const val PROTEIN_MAX_MAINTAIN = 1.8
    private const val PROTEIN_MIN_CUT = 1.6
    private const val PROTEIN_MAX_CUT = 2.0
    private const val PROTEIN_MIN_BULK = 1.6
    private const val PROTEIN_MAX_BULK = 2.0
    private const val FAT_CENTRAL_PER_KG = 0.8
    private const val FAT_MIN_PER_KG = 0.8
    private const val FAT_MAX_PER_KG = 1.0
    private const val FAT_MIN_ENERGY_FRACTION = 0.20
    private const val FAT_MAX_ENERGY_FRACTION = 0.30

    fun workoutMet(type: String): Double = when (type) {
        "strength" -> MET_STRENGTH
        "cardio" -> MET_CARDIO
        "mixed" -> MET_MIXED
        else -> MET_STRENGTH
    }

    fun stepsKcal(steps: Int, weightKg: Double): Double {
        if (steps <= 0 || weightKg !in 20.0..350.0) return 0.0
        return steps.coerceAtMost(MAX_DAILY_STEPS) * weightKg * KCAL_PER_STEP_PER_KG
    }

    fun workoutKcal(type: String, durationMin: Int?, weightKg: Double): Double {
        val minutes = (durationMin ?: 0).coerceIn(0, MAX_WORKOUT_MINUTES)
        if (minutes <= 0 || weightKg !in 20.0..350.0) return 0.0
        return (workoutMet(type) - 1.0) * 3.5 * weightKg / 200.0 * minutes
    }

    fun weeklyStats(workouts: List<WorkoutEnergyInput>, weightKg: Double?): WeeklyWorkoutStats {
        val minutes = workouts.sumOf { (it.durationMin ?: 0).coerceIn(0, MAX_WORKOUT_MINUTES) }
        val kcal = if (weightKg != null && weightKg in 20.0..350.0) {
            workouts.sumOf { workoutKcal(it.type, it.durationMin, weightKg) }
        } else 0.0
        return WeeklyWorkoutStats(count = workouts.size, minutes = minutes, kcal = kcal)
    }

    fun calculate(
        sex: Sex,
        age: Int,
        heightCm: Double,
        weightKg: Double,
        goal: Goal,
        steps: Int,
        workouts: List<WorkoutEnergyInput>,
        targetWeightKg: Double? = null
    ): DailyEnergy {
        val safeSteps = steps.coerceIn(0, MAX_DAILY_STEPS)
        val safeMinutes = workouts.sumOf { (it.durationMin ?: 0).coerceIn(0, MAX_WORKOUT_MINUTES) }
        if (heightCm !in 100.0..250.0 || weightKg !in 20.0..350.0) {
            return DailyEnergy(
                bmrKcal = null, steps = safeSteps, stepsKcal = 0.0, workoutsKcal = 0.0,
                workoutsCount = workouts.size, workoutsMinutes = safeMinutes,
                totalBurnKcal = null, burnMinKcal = null, burnMaxKcal = null,
                targetKcal = null, targetMinKcal = null, targetMaxKcal = null, macroRange = null,
                proteinTargetG = null, fatTargetG = null, carbsTargetG = null, fiberTargetG = null
            )
        }
        val bmr = HealthCalculator.bmrKcal(sex, age, heightCm, weightKg)
        val fromSteps = stepsKcal(safeSteps, weightKg)
        val fromWorkouts = workouts.sumOf { workoutKcal(it.type, it.durationMin, weightKg) }
        val total = bmr?.let { it + fromSteps + fromWorkouts }
        val target = if (bmr != null && total != null) {
            when (goal) {
                Goal.CUT -> maxOf(bmr, total * CUT_FACTOR)
                Goal.MAINTAIN -> total
                Goal.BULK -> total * BULK_FACTOR
            }
        } else null
        val referenceWeightKg = HealthCalculator.referenceWeightKg(weightKg, heightCm, targetWeightKg)
        val proteinCentralFactor = when (goal) {
            Goal.CUT -> PROTEIN_CENTRAL_CUT
            Goal.MAINTAIN -> PROTEIN_CENTRAL_MAINTAIN
            Goal.BULK -> PROTEIN_CENTRAL_BULK
        }
        val macros = if (target != null) {
            val protein = referenceWeightKg * proteinCentralFactor
            val fat = maxOf(referenceWeightKg * FAT_CENTRAL_PER_KG, target * FAT_MIN_ENERGY_FRACTION / 9.0)
            val carbs = maxOf(0.0, (target - protein * 4.0 - fat * 9.0) / 4.0)
            MacroTargets(protein, fat, carbs, 14.0 * target / 1000.0)
        } else null

        val burnMin = bmr?.let {
            it * (1.0 - BMR_ERROR_FRACTION) +
                fromSteps * (1.0 - STEPS_ERROR_FRACTION) +
                fromWorkouts * (1.0 - WORKOUT_ERROR_FRACTION)
        }
        val burnMax = bmr?.let {
            it * (1.0 + BMR_ERROR_FRACTION) +
                fromSteps * (1.0 + STEPS_ERROR_FRACTION) +
                fromWorkouts * (1.0 + WORKOUT_ERROR_FRACTION)
        }
        val targetMin = if (bmr != null && burnMin != null) {
            when (goal) {
                Goal.CUT -> maxOf(bmr, burnMin * CUT_FACTOR)
                Goal.MAINTAIN -> burnMin
                Goal.BULK -> burnMin * BULK_FACTOR
            }
        } else null
        val targetMax = if (bmr != null && burnMax != null) {
            when (goal) {
                Goal.CUT -> maxOf(bmr, burnMax * CUT_FACTOR)
                Goal.MAINTAIN -> burnMax
                Goal.BULK -> burnMax * BULK_FACTOR
            }
        } else null

        val macroRange = if (targetMin != null && targetMax != null && macros != null) {
            val (proteinMinFactor, proteinMaxFactor) = when (goal) {
                Goal.CUT -> PROTEIN_MIN_CUT to PROTEIN_MAX_CUT
                Goal.MAINTAIN -> PROTEIN_MIN_MAINTAIN to PROTEIN_MAX_MAINTAIN
                Goal.BULK -> PROTEIN_MIN_BULK to PROTEIN_MAX_BULK
            }
            val proteinMin = referenceWeightKg * proteinMinFactor
            val proteinMax = referenceWeightKg * proteinMaxFactor
            val fatMin = maxOf(referenceWeightKg * FAT_MIN_PER_KG, targetMin * FAT_MIN_ENERGY_FRACTION / 9.0)
            val fatMax = maxOf(referenceWeightKg * FAT_MAX_PER_KG, targetMax * FAT_MAX_ENERGY_FRACTION / 9.0)
            val carbsMin = maxOf(0.0, (targetMin - macros.proteinG * 4.0 - fatMin * 9.0) / 4.0)
            val carbsMax = maxOf(0.0, (targetMax - macros.proteinG * 4.0 - fatMax * 9.0) / 4.0)
            MacroRange(
                proteinMinG = proteinMin,
                proteinMaxG = proteinMax,
                fatMinG = fatMin,
                fatMaxG = fatMax,
                carbsMinG = carbsMin,
                carbsMaxG = carbsMax,
                fiberMinG = 14.0 * targetMin / 1000.0,
                fiberMaxG = 14.0 * targetMax / 1000.0
            )
        } else null

        return DailyEnergy(
            bmrKcal = bmr,
            steps = safeSteps,
            stepsKcal = fromSteps,
            workoutsKcal = fromWorkouts,
            workoutsCount = workouts.size,
            workoutsMinutes = safeMinutes,
            totalBurnKcal = total,
            burnMinKcal = burnMin,
            burnMaxKcal = burnMax,
            targetKcal = target,
            targetMinKcal = targetMin,
            targetMaxKcal = targetMax,
            macroRange = macroRange,
            proteinTargetG = macros?.proteinG,
            fatTargetG = macros?.fatG,
            carbsTargetG = macros?.carbsG,
            fiberTargetG = macros?.fiberG
        )
    }
}
