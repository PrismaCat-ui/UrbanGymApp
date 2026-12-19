package com.example.gymlog.ui.viewmodel

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.gymlog.data.db.GymDbHelper
import com.example.gymlog.data.model.Exercise
import com.example.gymlog.data.model.PersonalRecord
import com.example.gymlog.data.model.WorkoutDetail
import com.example.gymlog.data.model.WorkoutDraft
import com.example.gymlog.data.model.WorkoutExerciseDraft
import com.example.gymlog.data.model.WorkoutSetDraft
import com.example.gymlog.data.model.WorkoutSummary
import com.example.gymlog.data.repository.ProfileRepository
import com.example.gymlog.data.repository.WorkoutRepository
import com.example.gymlog.domain.calculations.DailyEnergyCalculator
import com.example.gymlog.domain.calculations.InputParser
import com.example.gymlog.domain.calculations.WorkoutEnergyInput
import com.example.gymlog.ui.util.toEpochMillis
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import java.time.LocalDate

data class DraftSet(
    val weightText: String = "",
    val repsText: String = "",
    val isWarmup: Boolean = false
)

data class DraftExercise(
    val exerciseId: Long,
    val name: String,
    val muscleGroup: String,
    val sets: List<DraftSet> = listOf(DraftSet())
)

data class WorkoutDraftState(
    val date: Long = System.currentTimeMillis(),
    val title: String = "",
    val type: String = "strength",
    val durationText: String = "",
    val notes: String = "",
    val exercises: List<DraftExercise> = emptyList()
)

data class WorkoutUiState(
    val loaded: Boolean = false,
    val exercises: List<Exercise> = emptyList(),
    val history: List<WorkoutSummary> = emptyList(),
    val records: List<PersonalRecord> = emptyList(),
    val totalWorkouts: Int = 0,
    val totalTonnage: Double = 0.0,
    val latestWeightKg: Double? = null,
    val weekCount: Int = 0,
    val weekMinutes: Int = 0,
    val weekKcal: Double = 0.0,
    val draft: WorkoutDraftState? = null,
    val detail: WorkoutDetail? = null
)

class WorkoutViewModel(app: Application) : AndroidViewModel(app) {
    private val helper = GymDbHelper.get(app)
    private val repo = WorkoutRepository(helper)
    private val profileRepo = ProfileRepository(helper)

    private val _state = MutableStateFlow(WorkoutUiState())
    val state: StateFlow<WorkoutUiState> = _state.asStateFlow()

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
        val history = repo.history()
        val weight = profileRepo.latestMeasurement()?.weightKg ?: profileRepo.getProfile()?.weightKg
        val today = LocalDate.now()
        val weekStart = today.minusDays(6).toEpochMillis()
        val weekEnd = today.plusDays(1).toEpochMillis()
        val weekWorkouts = history.filter { it.date in weekStart until weekEnd }
        val stats = DailyEnergyCalculator.weeklyStats(
            weekWorkouts.map { WorkoutEnergyInput(it.type, it.durationMin) },
            weight
        )
        _state.value = _state.value.copy(
            loaded = true,
            exercises = repo.exercises(),
            history = history,
            records = repo.personalRecords(),
            totalWorkouts = repo.totalWorkouts(),
            totalTonnage = repo.totalTonnage(),
            latestWeightKg = weight,
            weekCount = stats.count,
            weekMinutes = stats.minutes,
            weekKcal = stats.kcal
        )
    }

    fun startDraft() {
        _state.value = _state.value.copy(draft = WorkoutDraftState(), detail = null)
    }

    fun cancelDraft() {
        _state.value = _state.value.copy(draft = null)
    }

    fun updateDraft(transform: (WorkoutDraftState) -> WorkoutDraftState) {
        val d = _state.value.draft ?: return
        _state.value = _state.value.copy(draft = transform(d))
    }

    fun addExercise(exercise: Exercise) {
        updateDraft { d ->
            d.copy(exercises = d.exercises + DraftExercise(exercise.id, exercise.name, exercise.muscleGroup))
        }
    }

    fun removeExercise(index: Int) {
        updateDraft { d -> d.copy(exercises = d.exercises.filterIndexed { i, _ -> i != index }) }
    }

    fun addSet(exerciseIndex: Int) {
        updateDraft { d ->
            val ex = d.exercises.getOrNull(exerciseIndex) ?: return@updateDraft d
            val last = ex.sets.lastOrNull()
            val newSet = DraftSet(weightText = last?.weightText.orEmpty(), repsText = last?.repsText.orEmpty())
            d.copy(exercises = d.exercises.mapIndexed { i, item -> if (i == exerciseIndex) item.copy(sets = item.sets + newSet) else item })
        }
    }

    fun removeSet(exerciseIndex: Int, setIndex: Int) {
        updateDraft { d ->
            d.copy(exercises = d.exercises.mapIndexed { i, item ->
                if (i == exerciseIndex) item.copy(sets = item.sets.filterIndexed { si, _ -> si != setIndex }) else item
            })
        }
    }

    fun updateSet(exerciseIndex: Int, setIndex: Int, transform: (DraftSet) -> DraftSet) {
        updateDraft { d ->
            d.copy(exercises = d.exercises.mapIndexed { i, item ->
                if (i == exerciseIndex) item.copy(sets = item.sets.mapIndexed { si, s -> if (si == setIndex) transform(s) else s }) else item
            })
        }
    }

    suspend fun createExercise(name: String, muscleGroup: String, equipment: String): Exercise? {
        if (name.isBlank() || muscleGroup.isBlank()) {
            postMessage("Укажите название и группу мышц")
            return null
        }
        return try {
            val id = repo.insertExercise(name, muscleGroup, equipment)
            refreshSuspend()
            postMessage("Упражнение добавлено")
            _state.value.exercises.firstOrNull { it.id == id }
        } catch (e: Exception) {
            postMessage("Не удалось добавить упражнение")
            null
        }
    }

    suspend fun deleteExercise(id: Long) {
        val ok = repo.deleteExerciseIfUnused(id)
        refreshSuspend()
        if (!ok) postMessage("Упражнение используется в истории — удалить нельзя")
        else postMessage("Упражнение удалено")
    }

    suspend fun saveDraft() {
        val d = _state.value.draft ?: return
        if (d.exercises.isEmpty()) {
            postMessage("Добавьте хотя бы одно упражнение")
            return
        }
        val duration = if (d.durationText.isBlank()) null else d.durationText.trim().toIntOrNull()
        if (d.durationText.isNotBlank() && (duration == null || duration < 0)) {
            postMessage("Длительность должна быть целым числом минут")
            return
        }
        val exercises = mutableListOf<WorkoutExerciseDraft>()
        for (ex in d.exercises) {
            if (ex.sets.isEmpty()) {
                postMessage("Добавьте подходы для «${ex.name}»")
                return
            }
            val sets = mutableListOf<WorkoutSetDraft>()
            for ((index, s) in ex.sets.withIndex()) {
                val weight = if (s.weightText.isBlank()) 0.0 else InputParser.parseDecimal(s.weightText)
                val reps = s.repsText.trim().toIntOrNull()
                if (weight == null || weight < 0.0) {
                    postMessage("${ex.name}: неверный вес в подходе ${index + 1}")
                    return
                }
                if (reps == null || reps <= 0) {
                    postMessage("${ex.name}: укажите повторения в подходе ${index + 1}")
                    return
                }
                sets.add(WorkoutSetDraft(weight, reps, s.isWarmup))
            }
            exercises.add(WorkoutExerciseDraft(ex.exerciseId, sets))
        }
        val draft = WorkoutDraft(
            date = d.date,
            title = d.title.trim().ifBlank { "Тренировка" },
            type = d.type,
            durationMin = duration,
            notes = d.notes.trim(),
            exercises = exercises
        )
        try {
            repo.saveWorkout(draft)
            _state.value = _state.value.copy(draft = null)
            refreshSuspend()
            postMessage("Тренировка сохранена")
        } catch (e: Exception) {
            postMessage("Не удалось сохранить тренировку")
        }
    }

    fun openDetail(id: Long) {
        viewModelScope.launch {
            val detail = repo.detail(id)
            _state.value = _state.value.copy(detail = detail)
        }
    }

    fun closeDetail() {
        _state.value = _state.value.copy(detail = null)
    }

    suspend fun deleteWorkout(id: Long) {
        try {
            repo.deleteWorkout(id)
            _state.value = _state.value.copy(detail = null)
            refreshSuspend()
            postMessage("Тренировка удалена")
        } catch (e: Exception) {
            postMessage("Не удалось удалить тренировку")
        }
    }
}
