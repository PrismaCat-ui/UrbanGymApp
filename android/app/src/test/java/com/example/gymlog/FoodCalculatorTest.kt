package com.example.gymlog.domain

import com.example.gymlog.domain.calculations.InputParser
import com.example.gymlog.domain.calculations.NutrientsPer100g
import com.example.gymlog.domain.calculations.PortionCalculator
import com.example.gymlog.domain.calculations.RecipeCalculator
import com.example.gymlog.domain.calculations.RecipeIngredientInput
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test

class FoodCalculatorTest {

    private val cottage = NutrientsPer100g(kcal = 121.0, proteinG = 16.0, fatG = 5.0, carbsG = 3.0)

    @Test
    fun portion100g() {
        val n = PortionCalculator.forGrams(100.0, NutrientsPer100g(250.0, 10.0, 5.0, 30.0))
        assertEquals(250.0, n.kcal, 0.001)
    }

    @Test
    fun portion150g() {
        val n = PortionCalculator.forGrams(150.0, NutrientsPer100g(250.0, 0.0, 0.0, 0.0))
        assertEquals(375.0, n.kcal, 0.001)
    }

    @Test
    fun portionBarcodeExample() {
        val n = PortionCalculator.forGrams(150.0, cottage)
        assertEquals(181.5, n.kcal, 0.001)
        assertEquals(24.0, n.proteinG, 0.001)
        assertEquals(7.5, n.fatG, 0.001)
        assertEquals(4.5, n.carbsG, 0.001)
    }

    @Test
    fun portionInvalidAmount() {
        assertThrows(IllegalArgumentException::class.java) { PortionCalculator.forGrams(0.0, cottage) }
        assertThrows(IllegalArgumentException::class.java) { PortionCalculator.forGrams(-5.0, cottage) }
    }

    @Test
    fun recipeRawAndCooked() {
        val chicken = NutrientsPer100g(165.0, 31.0, 3.6, 0.0)
        val rice = NutrientsPer100g(350.0, 7.0, 1.0, 78.0)
        val oil = NutrientsPer100g(900.0, 0.0, 100.0, 0.0)
        val water = NutrientsPer100g(0.0, 0.0, 0.0, 0.0)
        val items = listOf(
            RecipeIngredientInput(200.0, chicken),
            RecipeIngredientInput(80.0, rice),
            RecipeIngredientInput(10.0, oil),
            RecipeIngredientInput(250.0, water)
        )
        val raw = RecipeCalculator.calculate(items, null)!!
        assertEquals(700.0, raw.kcal * raw.basisWeightG / 100.0, 0.01)
        assertEquals(540.0, raw.totalRawG, 0.001)
        assertEquals(129.63, raw.kcal, 0.01)
        assertTrue(!raw.usesCookedWeight)

        val cooked = RecipeCalculator.calculate(items, 450.0)!!
        assertEquals(450.0, cooked.basisWeightG, 0.001)
        assertEquals(155.56, cooked.kcal, 0.01)
        assertTrue(cooked.usesCookedWeight)
        val portion = PortionCalculator.forGrams(250.0, cooked.nutrients())
        assertEquals(388.89, portion.kcal, 0.05)
    }

    @Test
    fun waterAddsWeightNotCalories() {
        val water = NutrientsPer100g(0.0, 0.0, 0.0, 0.0)
        val result = RecipeCalculator.calculate(listOf(RecipeIngredientInput(500.0, water)), null)!!
        assertEquals(0.0, result.kcal, 0.001)
        assertEquals(500.0, result.basisWeightG, 0.001)
    }

    @Test
    fun oilTenGrams() {
        val oil = NutrientsPer100g(900.0, 0.0, 100.0, 0.0)
        assertEquals(90.0, PortionCalculator.forGrams(10.0, oil).kcal, 0.001)
    }

    @Test
    fun recipeEmptyOrBadWeights() {
        assertNull(RecipeCalculator.calculate(emptyList(), null))
        assertNull(RecipeCalculator.calculate(listOf(RecipeIngredientInput(-1.0, cottage)), null))
    }

    @Test
    fun parseInput() {
        assertEquals(62.5, InputParser.parseDecimal("62,5")!!, 0.0001)
        assertEquals(62.5, InputParser.parseDecimal(" 62.5 ")!!, 0.0001)
        assertNull(InputParser.parseDecimal("abc"))
        assertNull(InputParser.parseDecimal(""))
        assertNull(InputParser.parseDecimal("NaN"))
    }
}
