package com.example.gymlog.domain.calculations

import com.example.gymlog.data.model.ActivityLevel
import com.example.gymlog.data.model.Goal
import com.example.gymlog.data.model.Sex
import java.time.LocalDate
import java.time.Period

data class HealthInput(
    val sex: Sex,
    val age: Int,
    val heightCm: Double,
    val weightKg: Double,
    val bodyFatPct: Double? = null,
    val activity: ActivityLevel,
    val goal: Goal,
    val waistCm: Double? = null
)

data class HealthMetrics(
    val bmi: Double,
    val bmiCategory: String,
    val fatMassKg: Double?,
    val leanMassKg: Double?,
    val ffmi: Double?,
    val bmrKcal: Double?,
    val tdeeKcal: Double?,
    val targetKcal: Double?,
    val proteinTargetG: Double?,
    val fatTargetG: Double?,
    val carbsTargetG: Double?,
    val fiberTargetG: Double?,
    val healthyMinKg: Double,
    val healthyMaxKg: Double,
    val whtr: Double?
)

data class MacroTargets(
    val proteinG: Double,
    val fatG: Double,
    val carbsG: Double,
    val fiberG: Double
)

object HealthCalculator {

    fun ageOn(birthDate: LocalDate, date: LocalDate): Int {
        if (date.isBefore(birthDate)) return 0
        return Period.between(birthDate, date).years
    }

    fun bmiCategory(bmi: Double): String = when {
        bmi < 18.5 -> "Недостаточный вес"
        bmi < 25.0 -> "Норма"
        bmi < 30.0 -> "Избыточный вес"
        bmi < 35.0 -> "Ожирение I"
        bmi < 40.0 -> "Ожирение II"
        else -> "Ожирение III"
    }

    /** BMR по Миффлину — Сан Жеору; null для возраста вне 18–100. */
    fun bmrKcal(sex: Sex, age: Int, heightCm: Double, weightKg: Double): Double? {
        if (age !in 18..100) return null
        return if (sex == Sex.MALE) {
            10.0 * weightKg + 6.25 * heightCm - 5.0 * age + 5.0
        } else {
            10.0 * weightKg + 6.25 * heightCm - 5.0 * age - 161.0
        }
    }

    fun macros(weightKg: Double, goal: Goal, targetKcal: Double): MacroTargets {
        val protein = weightKg * proteinPerKg(goal)
        val fat = maxOf(weightKg * 0.9, targetKcal * 0.20 / 9.0)
        val carbs = maxOf(0.0, (targetKcal - protein * 4.0 - fat * 9.0) / 4.0)
        val fiber = 14.0 * targetKcal / 1000.0
        return MacroTargets(protein, fat, carbs, fiber)
    }

    /**
     * Опорный вес для БЖУ: при избыточном весе белок и жиры считаются не на всю массу,
     * а на целевой/здоровый вес — иначе белок и жиры «съедают» углеводы.
     */
    fun referenceWeightKg(weightKg: Double, heightCm: Double, targetWeightKg: Double?): Double {
        if (heightCm !in 100.0..250.0) return weightKg
        val heightM = heightCm / 100.0
        val healthyMax = 24.9 * heightM * heightM
        val anchor = if (targetWeightKg != null && targetWeightKg in 20.0..350.0) {
            maxOf(healthyMax, targetWeightKg)
        } else {
            healthyMax
        }
        return minOf(weightKg, anchor)
    }

    fun calculate(input: HealthInput): HealthMetrics {
        require(input.heightCm in 100.0..250.0) { "height_cm" }
        require(input.weightKg in 20.0..350.0) { "weight_kg" }
        require(input.age in 1..120) { "age" }

        val heightM = input.heightCm / 100.0
        val bmi = input.weightKg / (heightM * heightM)
        require(bmi.isFinite()) { "bmi_not_finite" }

        val fatMass = input.bodyFatPct?.let {
            require(it in 2.0..70.0) { "body_fat_pct" }
            input.weightKg * it / 100.0
        }
        val leanMass = fatMass?.let { input.weightKg - it }
        val ffmi = leanMass?.let { it / (heightM * heightM) }

        val bmr = bmrKcal(input.sex, input.age, input.heightCm, input.weightKg)
        val tdee = bmr?.let { it * input.activity.factor }
        val target = tdee?.let {
            when (input.goal) {
                Goal.CUT -> maxOf(bmr ?: it, it * 0.85)
                Goal.MAINTAIN -> it
                Goal.BULK -> it * 1.10
            }
        }
        val macro = target?.let { macros(input.weightKg, input.goal, it) }

        return HealthMetrics(
            bmi = bmi,
            bmiCategory = bmiCategory(bmi),
            fatMassKg = fatMass,
            leanMassKg = leanMass,
            ffmi = ffmi,
            bmrKcal = bmr,
            tdeeKcal = tdee,
            targetKcal = target,
            proteinTargetG = macro?.proteinG,
            fatTargetG = macro?.fatG,
            carbsTargetG = macro?.carbsG,
            fiberTargetG = macro?.fiberG,
            healthyMinKg = 18.5 * heightM * heightM,
            healthyMaxKg = 24.9 * heightM * heightM,
            whtr = input.waistCm?.let { it / input.heightCm }
        )
    }

    private fun proteinPerKg(goal: Goal): Double = when (goal) {
        Goal.CUT -> 2.0
        Goal.MAINTAIN -> 1.8
        Goal.BULK -> 1.8
    }
}
