package com.example.gymlog.data.model

import com.example.gymlog.domain.calculations.NutrientsPer100g
import com.example.gymlog.domain.calculations.PortionCalculator
import com.example.gymlog.domain.calculations.PortionNutrition

enum class Sex(val key: String, val label: String) {
    MALE("male", "Мужской"),
    FEMALE("female", "Женский");

    companion object {
        fun fromKey(key: String): Sex = entries.firstOrNull { it.key == key } ?: MALE
    }
}

enum class ActivityLevel(val key: String, val factor: Double, val label: String) {
    SEDENTARY("sedentary", 1.2, "Сидячая"),
    LIGHT("light", 1.375, "Лёгкая (1–3 тренировки/нед)"),
    MODERATE("moderate", 1.55, "Средняя (3–5 тренировок/нед)"),
    HIGH("high", 1.725, "Высокая (6–7 тренировок/нед)"),
    VERY_HIGH("very_high", 1.9, "Очень высокая (работа + тренировки)");

    companion object {
        fun fromKey(key: String): ActivityLevel = entries.firstOrNull { it.key == key } ?: MODERATE
    }
}

enum class Goal(val key: String, val label: String) {
    CUT("cut", "Похудение"),
    MAINTAIN("maintain", "Поддержание"),
    BULK("bulk", "Набор массы");

    companion object {
        fun fromKey(key: String): Goal = entries.firstOrNull { it.key == key } ?: MAINTAIN
    }
}

enum class Meal(val key: String, val label: String) {
    BREAKFAST("breakfast", "Завтрак"),
    LUNCH("lunch", "Обед"),
    DINNER("dinner", "Ужин"),
    SNACK("snack", "Перекус");

    companion object {
        fun fromKey(key: String): Meal = entries.firstOrNull { it.key == key } ?: SNACK
    }
}

enum class FoodSource(val key: String, val label: String) {
    LABEL("label", "этикетка"),
    USDA("usda", "USDA"),
    OPEN_FOOD_FACTS("open_food_facts", "Open Food Facts"),
    RESTAURANT("restaurant", "ресторан"),
    CUSTOM("custom", "своя база");

    companion object {
        fun labelOf(key: String): String = entries.firstOrNull { it.key == key }?.label ?: key
    }
}

data class UserProfile(
    val sex: Sex,
    val birthDate: Long,
    val heightCm: Double,
    val activity: ActivityLevel,
    val goal: Goal,
    val targetWeightKg: Double?,
    val updatedAt: Long,
    val weightKg: Double? = null
)

data class DailySteps(
    val date: String,
    val steps: Int,
    val source: String,
    val updatedAt: Long
)

data class BodyMeasurement(
    val id: Long = 0,
    val measuredAt: Long,
    val weightKg: Double,
    val bodyFatPct: Double? = null,
    val muscleMassKg: Double? = null,
    val waterPct: Double? = null,
    val visceralFat: Double? = null,
    val boneMassKg: Double? = null,
    val deviceBmrKcal: Int? = null,
    val waistCm: Double? = null,
    val neckCm: Double? = null,
    val hipCm: Double? = null,
    val chestCm: Double? = null,
    val armCm: Double? = null,
    val thighCm: Double? = null,
    val source: String = "manual",
    val note: String = "",
    val createdAt: Long = measuredAt
)

data class Food(
    val id: Long = 0,
    val name: String,
    val brand: String = "",
    val barcode: String? = null,
    val kcalPer100g: Double,
    val proteinPer100g: Double = 0.0,
    val fatPer100g: Double = 0.0,
    val carbsPer100g: Double = 0.0,
    val fiberPer100g: Double = 0.0,
    val sugarPer100g: Double = 0.0,
    val saltPer100g: Double = 0.0,
    val origin: String = "",
    val ingredientsText: String = "",
    val basis: String = "g",
    val densityGPerMl: Double? = null,
    val source: String = "custom",
    val isVerified: Boolean = false,
    val isArchived: Boolean = false,
    val createdAt: Long = 0
) {
    fun nutrients(): NutrientsPer100g = NutrientsPer100g(
        kcal = kcalPer100g,
        proteinG = proteinPer100g,
        fatG = fatPer100g,
        carbsG = carbsPer100g,
        fiberG = fiberPer100g
    )

    fun sourceLabel(): String = FoodSource.labelOf(source)

    fun nutrientsPerGram(): NutrientsPer100g {
        val k = if (basis == "ml") 1.0 / (densityGPerMl ?: 1.0) else 1.0
        return NutrientsPer100g(
            kcal = kcalPer100g * k,
            proteinG = proteinPer100g * k,
            fatG = fatPer100g * k,
            carbsG = carbsPer100g * k,
            fiberG = fiberPer100g * k
        )
    }
}

data class FoodPortion(
    val id: Long,
    val foodId: Long,
    val label: String,
    val grams: Double,
    val isDefault: Boolean
)

data class DiaryEntry(
    val id: Long,
    val date: String,
    val meal: Meal,
    val foodId: Long?,
    val recipeId: Long?,
    val name: String,
    val amountG: Double,
    val kcalPer100g: Double,
    val proteinPer100g: Double,
    val fatPer100g: Double,
    val carbsPer100g: Double,
    val fiberPer100g: Double,
    val entryMethod: String,
    val confidence: String,
    val note: String,
    val createdAt: Long
) {
    fun per100(): NutrientsPer100g = NutrientsPer100g(
        kcal = kcalPer100g,
        proteinG = proteinPer100g,
        fatG = fatPer100g,
        carbsG = carbsPer100g,
        fiberG = fiberPer100g
    )

    fun portion(): PortionNutrition = PortionCalculator.forGrams(amountG, per100())
}

data class DiaryEntryDraft(
    val date: String,
    val meal: Meal,
    val foodId: Long? = null,
    val recipeId: Long? = null,
    val amountG: Double,
    val kcalPer100g: Double,
    val proteinPer100g: Double,
    val fatPer100g: Double,
    val carbsPer100g: Double,
    val fiberPer100g: Double,
    val entryMethod: String = "food",
    val confidence: String = "high",
    val note: String = ""
)

data class DayTotals(
    val kcal: Double = 0.0,
    val proteinG: Double = 0.0,
    val fatG: Double = 0.0,
    val carbsG: Double = 0.0,
    val fiberG: Double = 0.0
)

data class Recipe(
    val id: Long = 0,
    val name: String,
    val notes: String = "",
    val cookedWeightG: Double? = null,
    val servings: Int? = null,
    val createdAt: Long = 0,
    val updatedAt: Long = 0
)

data class RecipeIngredient(
    val id: Long = 0,
    val recipeId: Long = 0,
    val foodId: Long,
    val foodName: String = "",
    val weightG: Double,
    val note: String = ""
)

data class RecipeDetails(
    val recipe: Recipe,
    val ingredients: List<RecipeIngredient>,
    val per100: com.example.gymlog.domain.calculations.RecipePer100?
)

data class Exercise(
    val id: Long = 0,
    val name: String,
    val muscleGroup: String,
    val equipment: String = "",
    val isDefault: Boolean = false
)

data class Workout(
    val id: Long = 0,
    val date: Long,
    val title: String,
    val type: String,
    val durationMin: Int?,
    val notes: String,
    val createdAt: Long = 0,
    val updatedAt: Long = 0
)

data class WorkoutExercise(
    val id: Long,
    val workoutId: Long,
    val exerciseId: Long,
    val name: String,
    val muscleGroup: String,
    val position: Int
)

data class WorkoutSet(
    val id: Long,
    val workoutExerciseId: Long,
    val setNumber: Int,
    val weightKg: Double,
    val reps: Int,
    val isWarmup: Boolean,
    val completed: Boolean
)

data class WorkoutExerciseWithSets(
    val exercise: WorkoutExercise,
    val sets: List<WorkoutSet>
)

data class WorkoutDetail(
    val workout: Workout,
    val exercises: List<WorkoutExerciseWithSets>
)

data class WorkoutSummary(
    val id: Long,
    val date: Long,
    val title: String,
    val type: String,
    val durationMin: Int?,
    val exerciseCount: Int,
    val volumeKg: Double
)

data class PersonalRecord(
    val exerciseName: String,
    val bestWeightKg: Double,
    val best1Rm: Double
)

data class WorkoutSetDraft(
    val weightKg: Double,
    val reps: Int,
    val isWarmup: Boolean = false
)

data class WorkoutExerciseDraft(
    val exerciseId: Long,
    val sets: List<WorkoutSetDraft>
)

data class WorkoutDraft(
    val date: Long,
    val title: String,
    val type: String,
    val durationMin: Int?,
    val notes: String,
    val exercises: List<WorkoutExerciseDraft>
)
