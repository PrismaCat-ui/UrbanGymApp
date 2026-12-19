package com.example.gymlog.domain

import com.example.gymlog.data.model.Goal
import com.example.gymlog.data.model.Sex
import com.example.gymlog.domain.calculations.DailyEnergyCalculator
import com.example.gymlog.domain.calculations.WorkoutEnergyInput
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class DailyEnergyCalculatorTest {

    private fun man(goal: Goal = Goal.MAINTAIN, steps: Int = 7000, workouts: List<WorkoutEnergyInput> = listOf(WorkoutEnergyInput("cardio", 30))) =
        DailyEnergyCalculator.calculate(
            sex = Sex.MALE, age = 30, heightCm = 180.0, weightKg = 85.0,
            goal = goal, steps = steps, workouts = workouts, targetWeightKg = 85.0
        )

    @Test
    fun referenceMaleWith7000StepsAndRunning30Min() {
        val d = man()
        assertEquals(1830.0, d.bmrKcal!!, 0.001)
        assertEquals(267.75, d.stepsKcal, 0.001)
        assertEquals(312.375, d.workoutsKcal, 0.001)
        assertEquals(2410.125, d.totalBurnKcal!!, 0.001)
        assertEquals(2124.4875, d.burnMinKcal!!, 0.001)
        assertEquals(2695.7625, d.burnMaxKcal!!, 0.001)
        assertEquals(1, d.workoutsCount)
        assertEquals(30, d.workoutsMinutes)
        assertEquals(7000, d.steps)
    }

    @Test
    fun goalTargetsAndMacros() {
        val maintain = man(Goal.MAINTAIN)
        assertEquals(2410.125, maintain.targetKcal!!, 0.001)
        assertEquals(2124.4875, maintain.targetMinKcal!!, 0.001)
        assertEquals(2695.7625, maintain.targetMaxKcal!!, 0.001)
        assertEquals(136.0, maintain.proteinTargetG!!, 0.001)
        assertEquals(68.0, maintain.fatTargetG!!, 0.001)
        assertEquals(313.53125, maintain.carbsTargetG!!, 0.001)
        assertEquals(33.74175, maintain.fiberTargetG!!, 0.001)
        maintain.macroRange!!.let { m ->
            assertEquals(119.0, m.proteinMinG, 0.001)
            assertEquals(153.0, m.proteinMaxG, 0.001)
            assertEquals(68.0, m.fatMinG, 0.001)
            assertEquals(89.85875, m.fatMaxG, 0.001)
            assertEquals(242.121875, m.carbsMinG, 0.001)
            assertEquals(335.7584375, m.carbsMaxG, 0.001)
            assertEquals(29.742825, m.fiberMinG, 0.001)
            assertEquals(37.740675, m.fiberMaxG, 0.001)
        }

        val cut = man(Goal.CUT)
        assertEquals(2048.60625, cut.targetKcal!!, 0.001)
        assertEquals(1830.0, cut.targetMinKcal!!, 0.001)
        assertEquals(2291.398125, cut.targetMaxKcal!!, 0.001)
        assertEquals(153.0, cut.proteinTargetG!!, 0.001)
        assertEquals(68.0, cut.fatTargetG!!, 0.001)
        assertEquals(206.1515625, cut.carbsTargetG!!, 0.001)
        assertEquals(28.6804875, cut.fiberTargetG!!, 0.001)
        cut.macroRange!!.let { m ->
            assertEquals(136.0, m.proteinMinG, 0.001)
            assertEquals(170.0, m.proteinMaxG, 0.001)
            assertEquals(68.0, m.fatMinG, 0.001)
            assertEquals(85.0, m.fatMaxG, 0.001)
            assertEquals(151.5, m.carbsMinG, 0.001)
            assertEquals(228.59953125, m.carbsMaxG, 0.001)
            assertEquals(25.62, m.fiberMinG, 0.001)
            assertEquals(32.07957375, m.fiberMaxG, 0.001)
        }

        val bulk = man(Goal.BULK)
        assertEquals(2651.1375, bulk.targetKcal!!, 0.001)
        assertEquals(2336.93625, bulk.targetMinKcal!!, 0.001)
        assertEquals(2965.33875, bulk.targetMaxKcal!!, 0.001)
        assertEquals(153.0, bulk.proteinTargetG!!, 0.001)
        assertEquals(68.0, bulk.fatTargetG!!, 0.001)
        assertEquals(356.784375, bulk.carbsTargetG!!, 0.001)
        assertEquals(37.115925, bulk.fiberTargetG!!, 0.001)
        bulk.macroRange!!.let { m ->
            assertEquals(136.0, m.proteinMinG, 0.001)
            assertEquals(170.0, m.proteinMaxG, 0.001)
            assertEquals(68.0, m.fatMinG, 0.001)
            assertEquals(98.844625, m.fatMaxG, 0.001)
            assertEquals(278.2340625, m.carbsMinG, 0.001)
            assertEquals(365.93428125, m.carbsMaxG, 0.001)
        }
    }

    @Test
    fun cutNeverDropsBelowBmr() {
        val d = man(Goal.CUT, steps = 0, workouts = emptyList())
        assertEquals(1830.0, d.totalBurnKcal!!, 0.001)
        assertEquals(1830.0, d.targetKcal!!, 0.001)
        assertEquals(0.0, d.stepsKcal, 0.001)
        assertEquals(0.0, d.workoutsKcal, 0.001)
        assertEquals(0, d.workoutsCount)
    }

    @Test
    fun severalWorkoutsAndWeeklyStats() {
        val d = man(steps = 0, workouts = listOf(
            WorkoutEnergyInput("strength", 60),
            WorkoutEnergyInput("mixed", 20)
        ))
        assertEquals(357.0, DailyEnergyCalculator.workoutKcal("strength", 60, 85.0), 0.001)
        assertEquals(163.625, DailyEnergyCalculator.workoutKcal("mixed", 20, 85.0), 0.001)
        assertEquals(520.625, d.workoutsKcal, 0.001)
        assertEquals(2, d.workoutsCount)
        assertEquals(80, d.workoutsMinutes)
        assertEquals(1830.0 + 520.625, d.totalBurnKcal!!, 0.001)

        val week = DailyEnergyCalculator.weeklyStats(
            listOf(WorkoutEnergyInput("strength", 60), WorkoutEnergyInput("mixed", 20)),
            85.0
        )
        assertEquals(2, week.count)
        assertEquals(80, week.minutes)
        assertEquals(520.625, week.kcal, 0.001)

        val noWeight = DailyEnergyCalculator.weeklyStats(listOf(WorkoutEnergyInput("cardio", 30)), null)
        assertEquals(1, noWeight.count)
        assertEquals(30, noWeight.minutes)
        assertEquals(0.0, noWeight.kcal, 0.001)
    }

    @Test
    fun overweightMacrosUseTargetWeightAndLeaveMoreCarbs() {
        val d = DailyEnergyCalculator.calculate(
            Sex.MALE, 20, 178.0, 111.0, Goal.CUT, 7000, emptyList(), targetWeightKg = 90.0
        )
        assertEquals(2127.5, d.bmrKcal!!, 0.001)
        assertEquals(349.65, d.stepsKcal, 0.001)
        assertEquals(2127.5, d.targetKcal!!, 0.001)
        assertEquals(162.0, d.proteinTargetG!!, 0.001)
        assertEquals(72.0, d.fatTargetG!!, 0.001)
        assertEquals(207.875, d.carbsTargetG!!, 0.001)
        assertEquals(29.785, d.fiberTargetG!!, 0.001)
        assertEquals(144.0, d.macroRange!!.proteinMinG, 0.001)
        assertEquals(180.0, d.macroRange!!.proteinMaxG, 0.001)
        assertEquals(72.0, d.macroRange!!.fatMinG, 0.001)
        assertEquals(90.0, d.macroRange!!.fatMaxG, 0.001)
    }

    @Test
    fun minorHasNoBmrButExtraBurnStillCalculated() {
        val d = DailyEnergyCalculator.calculate(
            Sex.FEMALE, 16, 165.0, 60.0, Goal.MAINTAIN, 7000, listOf(WorkoutEnergyInput("cardio", 30))
        )
        assertNull(d.bmrKcal)
        assertNull(d.totalBurnKcal)
        assertNull(d.targetKcal)
        assertNull(d.burnMinKcal)
        assertNull(d.targetMinKcal)
        assertNull(d.macroRange)
        assertEquals(7000 * 60.0 * 0.00045, d.stepsKcal, 0.001)
        assertEquals(7.0 * 3.5 * 60.0 / 200.0 * 30.0, d.workoutsKcal, 0.001)
    }

    @Test
    fun missingDurationAndBounds() {
        assertEquals(0.0, DailyEnergyCalculator.workoutKcal("cardio", null, 85.0), 0.001)
        assertEquals(0.0, DailyEnergyCalculator.workoutKcal("cardio", 0, 85.0), 0.001)
        val d = man(steps = 0, workouts = listOf(WorkoutEnergyInput("cardio", null)))
        assertEquals(0.0, d.workoutsKcal, 0.001)
        assertEquals(1, d.workoutsCount)
        assertEquals(0, d.workoutsMinutes)

        assertEquals(0.0, DailyEnergyCalculator.stepsKcal(-100, 85.0), 0.001)
        assertEquals(0.0, DailyEnergyCalculator.stepsKcal(1000, 10.0), 0.001)
        assertEquals(0.0, DailyEnergyCalculator.workoutKcal("cardio", 30, 500.0), 0.001)

        // Слишком длинная тренировка ограничивается 720 минутами, шаги — 100 000.
        assertEquals(
            DailyEnergyCalculator.workoutKcal("cardio", 720, 85.0),
            DailyEnergyCalculator.workoutKcal("cardio", 5000, 85.0),
            0.001
        )
        val huge = man(steps = 500_000, workouts = emptyList())
        assertEquals(100_000, huge.steps)
        assertEquals(100_000 * 85.0 * 0.00045, huge.stepsKcal, 0.001)

        val badWeight = DailyEnergyCalculator.calculate(Sex.MALE, 30, 180.0, 5.0, Goal.CUT, 7000, listOf(WorkoutEnergyInput("cardio", 30)))
        assertNull(badWeight.bmrKcal)
        assertNull(badWeight.targetKcal)
        assertNull(badWeight.macroRange)
        assertEquals(0.0, badWeight.stepsKcal, 0.001)
        assertEquals(0.0, badWeight.workoutsKcal, 0.001)
        val badHeight = DailyEnergyCalculator.calculate(Sex.MALE, 30, 50.0, 85.0, Goal.BULK, 7000, emptyList())
        assertNull(badHeight.targetKcal)
        assertNull(badHeight.macroRange)
        assertEquals(0.0, badHeight.stepsKcal, 0.001)
    }
}
