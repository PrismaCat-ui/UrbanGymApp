package com.example.gymlog.ui.viewmodel

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.gymlog.data.db.GymDbHelper
import com.example.gymlog.data.model.BodyMeasurement
import com.example.gymlog.data.model.UserProfile
import com.example.gymlog.data.repository.ProfileRepository
import com.example.gymlog.data.repository.StepRepository
import com.example.gymlog.data.repository.WorkoutRepository
import com.example.gymlog.data.sensor.StepSensorReader
import com.example.gymlog.domain.calculations.DailyEnergy
import com.example.gymlog.domain.calculations.DailyEnergyCalculator
import com.example.gymlog.domain.calculations.HealthCalculator
import com.example.gymlog.domain.calculations.HealthInput
import com.example.gymlog.domain.calculations.HealthMetrics
import com.example.gymlog.domain.calculations.WorkoutEnergyInput
import com.example.gymlog.ui.util.toEpochMillis
import com.example.gymlog.ui.util.toLocalDate
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import java.time.LocalDate
import kotlin.math.abs

data class ProfileUiState(
    val loaded: Boolean = false,
    val profile: UserProfile? = null,
    val measurements: List<BodyMeasurement> = emptyList(),
    val metrics: HealthMetrics? = null,
    val dailyEnergy: DailyEnergy? = null,
    val todaySteps: Int = 0,
    val stepsSource: String = ""
)

class ProfileViewModel(app: Application) : AndroidViewModel(app) {
    private val helper = GymDbHelper.get(app)
    private val repo = ProfileRepository(helper)
    private val stepRepo = StepRepository(helper)
    private val workoutRepo = WorkoutRepository(helper)

    private val _state = MutableStateFlow(ProfileUiState())
    val state: StateFlow<ProfileUiState> = _state.asStateFlow()

    private val _message = MutableStateFlow<String?>(null)
    val message: StateFlow<String?> = _message.asStateFlow()

    init {
        refresh()
    }

    fun postMessage(text: String) {
        _message.value = text
    }

    fun clearMessage() {
        _message.value = null
    }

    fun refresh() {
        viewModelScope.launch { refreshSuspend() }
    }

    private suspend fun refreshSuspend() {
        val app = getApplication<Application>()
        if (StepSensorReader.hasPermission(app) && StepSensorReader.isAvailable(app) && StepSensorReader.hasReading) {
            runCatching { StepSensorReader.readTodaySteps(app) }.getOrNull()?.let { steps ->
                stepRepo.syncSensorSteps(LocalDate.now().toString(), steps)
            }
        }
        val profile = repo.getProfile()
        val measurements = repo.measurements()
        val latest = measurements.firstOrNull()
        val effectiveWeight = latest?.weightKg ?: profile?.weightKg
        val today = LocalDate.now()
        val stepsRow = stepRepo.stepsForDate(today.toString())
        val steps = stepsRow?.steps ?: 0
        val workoutsToday = workoutRepo.workoutsBetween(today.toEpochMillis(), today.plusDays(1).toEpochMillis())
        val daily = if (profile != null && effectiveWeight != null) {
            DailyEnergyCalculator.calculate(
                sex = profile.sex,
                age = HealthCalculator.ageOn(profile.birthDate.toLocalDate(), today),
                heightCm = profile.heightCm,
                weightKg = effectiveWeight,
                goal = profile.goal,
                steps = steps,
                workouts = workoutsToday.map { WorkoutEnergyInput(it.type, it.durationMin) },
                targetWeightKg = profile.targetWeightKg
            )
        } else null
        _state.value = ProfileUiState(
            loaded = true,
            profile = profile,
            measurements = measurements,
            metrics = computeMetrics(profile, latest),
            dailyEnergy = daily,
            todaySteps = steps,
            stepsSource = stepsRow?.source ?: ""
        )
    }

    private fun computeMetrics(profile: UserProfile?, latest: BodyMeasurement?): HealthMetrics? {
        if (profile == null || latest == null) return null
        return try {
            HealthCalculator.calculate(
                HealthInput(
                    sex = profile.sex,
                    age = HealthCalculator.ageOn(profile.birthDate.toLocalDate(), LocalDate.now()),
                    heightCm = profile.heightCm,
                    weightKg = latest.weightKg,
                    bodyFatPct = latest.bodyFatPct,
                    activity = profile.activity,
                    goal = profile.goal,
                    waistCm = latest.waistCm
                )
            )
        } catch (e: IllegalArgumentException) {
            null
        }
    }

    suspend fun saveProfile(profile: UserProfile, weightKg: Double? = null): Boolean {
        return try {
            repo.saveProfile(profile.copy(weightKg = weightKg ?: profile.weightKg))
            if (weightKg != null) {
                val latest = repo.latestMeasurement()
                if (latest == null || abs(latest.weightKg - weightKg) >= 0.05) {
                    repo.insertMeasurement(
                        BodyMeasurement(
                            measuredAt = System.currentTimeMillis(),
                            weightKg = weightKg,
                            source = "manual",
                            note = "Из профиля"
                        )
                    )
                }
            }
            refreshSuspend()
            postMessage("Профиль сохранён")
            true
        } catch (e: Exception) {
            postMessage("Проверьте диапазоны полей профиля")
            false
        }
    }

    suspend fun addMeasurement(m: BodyMeasurement): Boolean {
        return try {
            repo.insertMeasurement(m)
            refreshSuspend()
            postMessage("Замер сохранён")
            true
        } catch (e: Exception) {
            postMessage("Проверьте диапазоны полей замера")
            false
        }
    }

    suspend fun deleteMeasurement(id: Long) {
        try {
            repo.deleteMeasurement(id)
            refreshSuspend()
            postMessage("Замер удалён")
        } catch (e: Exception) {
            postMessage("Не удалось удалить замер")
        }
    }
}
