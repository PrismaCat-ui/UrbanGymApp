package com.example.gymlog.domain.calculations

data class NutrientsPer100g(
    val kcal: Double,
    val proteinG: Double,
    val fatG: Double,
    val carbsG: Double,
    val fiberG: Double = 0.0
)

data class PortionNutrition(
    val kcal: Double,
    val proteinG: Double,
    val fatG: Double,
    val carbsG: Double,
    val fiberG: Double
)

object PortionCalculator {
    fun forGrams(amountG: Double, per100: NutrientsPer100g): PortionNutrition {
        require(amountG.isFinite() && amountG > 0) { "amount_g" }
        val k = amountG / 100.0
        val result = PortionNutrition(
            kcal = per100.kcal * k,
            proteinG = per100.proteinG * k,
            fatG = per100.fatG * k,
            carbsG = per100.carbsG * k,
            fiberG = per100.fiberG * k
        )
        check(result.kcal.isFinite() && result.kcal >= 0) { "kcal_not_finite" }
        return result
    }
}

data class RecipeIngredientInput(
    val weightG: Double,
    val per100: NutrientsPer100g
)

data class RecipePer100(
    val kcal: Double,
    val proteinG: Double,
    val fatG: Double,
    val carbsG: Double,
    val fiberG: Double,
    val totalRawG: Double,
    val basisWeightG: Double,
    val usesCookedWeight: Boolean
) {
    fun nutrients(): NutrientsPer100g = NutrientsPer100g(kcal, proteinG, fatG, carbsG, fiberG)
}

object RecipeCalculator {
    fun calculate(ingredients: List<RecipeIngredientInput>, cookedWeightG: Double?): RecipePer100? {
        if (ingredients.isEmpty()) return null
        if (ingredients.any { !it.weightG.isFinite() || it.weightG <= 0.0 }) return null
        val cooked = cookedWeightG?.takeIf { it.isFinite() && it > 0.0 }
        var kcal = 0.0
        var protein = 0.0
        var fat = 0.0
        var carbs = 0.0
        var fiber = 0.0
        var raw = 0.0
        for (item in ingredients) {
            val k = item.weightG / 100.0
            kcal += item.per100.kcal * k
            protein += item.per100.proteinG * k
            fat += item.per100.fatG * k
            carbs += item.per100.carbsG * k
            fiber += item.per100.fiberG * k
            raw += item.weightG
        }
        val basis = cooked ?: raw
        if (basis <= 0.0) return null
        val per100 = 100.0 / basis
        val result = RecipePer100(
            kcal = kcal * per100,
            proteinG = protein * per100,
            fatG = fat * per100,
            carbsG = carbs * per100,
            fiberG = fiber * per100,
            totalRawG = raw,
            basisWeightG = basis,
            usesCookedWeight = cooked != null
        )
        check(result.kcal.isFinite() && result.kcal >= 0.0) { "recipe_not_finite" }
        return result
    }
}

object InputParser {
    fun parseDecimal(raw: String): Double? {
        val normalized = raw.trim().replace(',', '.')
        if (normalized.isEmpty()) return null
        val value = normalized.toDoubleOrNull() ?: return null
        return if (value.isFinite()) value else null
    }

    fun formatDecimal(value: Double, decimals: Int = 1): String {
        val rounded = Math.round(value * Math.pow(10.0, decimals.toDouble())) / Math.pow(10.0, decimals.toDouble())
        return if (decimals <= 0) rounded.toLong().toString() else {
            val s = String.format(java.util.Locale.US, "%.${decimals}f", rounded)
            if (s.contains('.')) s.trimEnd('0').trimEnd('.') else s
        }
    }
}
