package com.example.gymlog.data

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import com.example.gymlog.data.sensor.StepSensorReader
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.time.LocalDate
import java.time.ZoneOffset

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class StepSensorReaderTest {

    private lateinit var context: Context
    private val day1: LocalDate = LocalDate.of(2026, 12, 15)
    private val day2: LocalDate = LocalDate.of(2026, 12, 16)

    @Before
    fun setUp() {
        context = ApplicationProvider.getApplicationContext()
        context.getSharedPreferences("step_counter_prefs", Context.MODE_PRIVATE).edit().clear().commit()
    }

    @Test
    fun firstReadSetsBaselineThenCountsDelta() {
        assertEquals(0, StepSensorReader.recordSensorTotal(context, 5000, day1))
        // Поправка по умолчанию 75%: 1500 шагов датчика -> 1125.
        assertEquals(1125, StepSensorReader.recordSensorTotal(context, 6500, day1))
        assertEquals(1500, StepSensorReader.recordSensorTotal(context, 7000, day1))
        // Новый день: база — последнее показание, шаги нового дня считаются заново.
        assertEquals(225, StepSensorReader.recordSensorTotal(context, 7300, day2))
        assertEquals(263, StepSensorReader.recordSensorTotal(context, 7350, day2))
    }

    @Test
    fun rebootCounterResetKeepsAccumulatedAndDoesNotDoubleCount() {
        assertEquals(0, StepSensorReader.recordSensorTotal(context, 1000, day1))
        assertEquals(375, StepSensorReader.recordSensorTotal(context, 1500, day1))
        // Перезагрузка/сбой: счётчик снова с нуля (300 шагов после загрузки) — ранее накопленное не задваивается.
        assertEquals(375, StepSensorReader.recordSensorTotal(context, 300, day1))
        // Дальнейшие шаги (150) прибавляются к накопленному: (500 + 150) * 0.75 = 487.5 -> 488.
        assertEquals(488, StepSensorReader.recordSensorTotal(context, 450, day1))
    }

    @Test
    fun manualStepsAreNotOverwrittenBySensor() {
        StepSensorReader.applyManualSteps(context, 7000, day1)
        // Первое чтение датчика после ручного ввода берёт счётчик за базу и сохраняет 7000.
        assertEquals(7000, StepSensorReader.recordSensorTotal(context, 10_000, day1))
        // Ручные шаги не масштабируются, прибавляются только шаги датчика с поправкой: 7000 + 120 * 0.75 = 7090.
        assertEquals(7090, StepSensorReader.recordSensorTotal(context, 10_120, day1))

        StepSensorReader.applyManualSteps(context, 5000, day1)
        assertEquals(5075, StepSensorReader.recordSensorTotal(context, 10_220, day1))
    }

    @Test
    fun manualStepsClampedToDailyMaximum() {
        StepSensorReader.applyManualSteps(context, 200_000, day1)
        assertEquals(100_000, StepSensorReader.recordSensorTotal(context, 500, day1))
        StepSensorReader.applyManualSteps(context, -50, day1)
        assertEquals(0, StepSensorReader.recordSensorTotal(context, 500, day1))
        // 10 шагов датчика * 0.75 = 7.5 -> 8.
        assertEquals(8, StepSensorReader.recordSensorTotal(context, 510, day1))
    }

    @Test
    fun firstReadWhenBootedTodayCountsStepsSinceBoot() {
        assertEquals(3750, StepSensorReader.recordSensorTotal(context, 5000, day1, countFromBoot = true))
        assertEquals(4875, StepSensorReader.recordSensorTotal(context, 6500, day1, countFromBoot = true))
        assertEquals(225, StepSensorReader.recordSensorTotal(context, 6800, day2))
        assertEquals(263, StepSensorReader.recordSensorTotal(context, 6850, day2))
    }

    @Test
    fun bootedTodayComparesCalendarDays() {
        val zone = ZoneOffset.UTC
        val now = java.time.Instant.parse("2026-12-15T12:00:00Z").toEpochMilli()
        // Загрузка в 10:00 того же дня.
        assertEquals(true, StepSensorReader.bootedToday(now, 2 * 3600_000L, zone))
        // Загрузка вчера в 22:00.
        assertEquals(false, StepSensorReader.bootedToday(now, 14 * 3600_000L, zone))
    }

    @Test
    fun stepPercentScalesSensorStepsAndRecalculates() {
        assertEquals(75, StepSensorReader.stepPercent(context))
        assertEquals(0, StepSensorReader.recordSensorTotal(context, 5000, day1))
        assertEquals(750, StepSensorReader.recordSensorTotal(context, 6000, day1))

        // Меняем поправку — сегодняшние шаги пересчитываются сразу из накопленного счётчика.
        assertEquals(500, StepSensorReader.applyStepPercent(context, 50, day1))
        assertEquals(50, StepSensorReader.stepPercent(context))
        assertEquals(1000, StepSensorReader.applyStepPercent(context, 100, day1))
        assertEquals(1050, StepSensorReader.recordSensorTotal(context, 6050, day1))

        // Ограничение диапазона 50–100%.
        assertEquals(1050, StepSensorReader.applyStepPercent(context, 150, day1))
        StepSensorReader.setStepPercent(context, 10)
        assertEquals(50, StepSensorReader.stepPercent(context))
        assertEquals(525, StepSensorReader.applyStepPercent(context, 50, day1))
    }

    @Test
    fun newDayResetsManualAccumulation() {
        StepSensorReader.applyManualSteps(context, 9000, day1)
        assertEquals(9000, StepSensorReader.recordSensorTotal(context, 100, day1))
        // На следующий день ручные шаги вчерашнего дня не переносятся; счётчик меньше вчерашнего — считаем с нуля.
        assertEquals(38, StepSensorReader.recordSensorTotal(context, 50, day2))
        assertEquals(53, StepSensorReader.recordSensorTotal(context, 70, day2))
    }
}
