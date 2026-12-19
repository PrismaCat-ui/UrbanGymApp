package com.example.gymlog.domain

import com.example.gymlog.data.model.ActivityLevel
import com.example.gymlog.data.model.Goal
import com.example.gymlog.data.model.Sex
import com.example.gymlog.domain.calculations.HealthCalculator
import com.example.gymlog.domain.calculations.HealthInput
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Test
import java.time.LocalDate

class HealthCalculatorTest {

    private fun male(
        weight: Double = 85.0,
        height: Double = 180.0,
        age: Int = 30,
        bodyFat: Double? = 20.0,
        activity: ActivityLevel = ActivityLevel.MODERATE,
        goal: Goal = Goal.CUT
    ) = HealthInput(Sex.MALE, age, height, weight, bodyFat, activity, goal)

    @Test
    fun ageOnRespectsBirthday() {
        val birth = LocalDate.of(1996, 4, 12)
        assertEquals(29, HealthCalculator.ageOn(birth, LocalDate.of(2026, 4, 11)))
        assertEquals(30, HealthCalculator.ageOn(birth, LocalDate.of(2026, 4, 12)))
    }

    @Test
    fun bmiAndCategory() {
        val m = HealthCalculator.calculate(male(weight = 85.0, height = 180.0))
        assertEquals(26.2, m.bmi, 0.1)
        assertEquals("Избыточный вес", m.bmiCategory)

        val normal = HealthCalculator.calculate(male(weight = 60.0, height = 180.0, age = 30, bodyFat = null))
        assertEquals(18.5, normal.bmi, 0.1)
        assertEquals("Норма", normal.bmiCategory)

        val overweight = HealthCalculator.calculate(male(weight = 81.0, height = 180.0, bodyFat = null))
        assertEquals(25.0, overweight.bmi, 0.1)
        assertEquals("Избыточный вес", overweight.bmiCategory)
    }

    @Test
    fun bodyComposition() {
        val m = HealthCalculator.calculate(male())
        assertEquals(17.0, m.fatMassKg!!, 0.01)
        assertEquals(68.0, m.leanMassKg!!, 0.01)
        assertEquals(21.0, m.ffmi!!, 0.1)
    }

    @Test
    fun noBodyFatHidesComposition() {
        val m = HealthCalculator.calculate(male(bodyFat = null))
        assertNull(m.fatMassKg)
        assertNull(m.leanMassKg)
        assertNull(m.ffmi)
        assertNotNull(m.bmrKcal)
    }

    @Test
    fun bmrTdeeTargetMale() {
        val m = HealthCalculator.calculate(male())
        assertEquals(1830.0, m.bmrKcal!!, 0.01)
        assertEquals(2836.5, m.tdeeKcal!!, 0.01)
        assertEquals(2411.025, m.targetKcal!!, 0.01)
        assertEquals(2411.0, m.targetKcal!!, 1.0)
    }

    @Test
    fun bmrFemale() {
        val m = HealthCalculator.calculate(
            HealthInput(Sex.FEMALE, 30, 165.0, 60.0, null, ActivityLevel.MODERATE, Goal.MAINTAIN)
        )
        assertEquals(1320.25, m.bmrKcal!!, 0.01)
    }

    @Test
    fun macrosMatchTarget() {
        val m = HealthCalculator.calculate(male())
        val kcalFromMacros = m.proteinTargetG!! * 4 + m.fatTargetG!! * 9 + m.carbsTargetG!! * 4
        assertEquals(m.targetKcal!!, kcalFromMacros, 0.05)
        assertEquals(170.0, m.proteinTargetG!!, 0.01)
        assertEquals(76.5, m.fatTargetG!!, 0.01)
        assertEquals(260.63, m.carbsTargetG!!, 0.05)
    }

    @Test
    fun goalAdjustments() {
        val maintain = HealthCalculator.calculate(male(goal = Goal.MAINTAIN))
        assertEquals(maintain.tdeeKcal!!, maintain.targetKcal!!, 0.01)
        val bulk = HealthCalculator.calculate(male(goal = Goal.BULK))
        assertEquals(bulk.tdeeKcal!! * 1.10, bulk.targetKcal!!, 0.01)
    }

    @Test
    fun minorsHaveNoCalorieTargets() {
        val m = HealthCalculator.calculate(male(age = 16))
        assertNull(m.bmrKcal)
        assertNull(m.tdeeKcal)
        assertNull(m.targetKcal)
        assertNotNull(m.bmi)
    }

    @Test
    fun healthyWeightRange() {
        val m = HealthCalculator.calculate(male(bodyFat = null))
        assertEquals(59.9, m.healthyMinKg, 0.1)
        assertEquals(80.7, m.healthyMaxKg, 0.1)
    }

    @Test
    fun whtr() {
        val m = HealthCalculator.calculate(male(bodyFat = null).copy(waistCm = 90.0))
        assertEquals(0.5, m.whtr!!, 0.001)
    }

    @Test
    fun referenceWeightForMacros() {
        assertEquals(90.0, HealthCalculator.referenceWeightKg(111.0, 178.0, 90.0), 0.001)
        assertEquals(78.89316, HealthCalculator.referenceWeightKg(111.0, 178.0, null), 0.001)
        assertEquals(60.0, HealthCalculator.referenceWeightKg(60.0, 180.0, 70.0), 0.001)
        assertEquals(85.0, HealthCalculator.referenceWeightKg(85.0, 180.0, 85.0), 0.001)
    }

    @Test
    fun invalidInputsThrow() {
        assertThrows(IllegalArgumentException::class.java) {
            HealthCalculator.calculate(male(height = 0.0))
        }
        assertThrows(IllegalArgumentException::class.java) {
            HealthCalculator.calculate(male(bodyFat = 90.0))
        }
        assertThrows(IllegalArgumentException::class.java) {
            HealthCalculator.calculate(male(weight = 10.0))
        }
    }
}
