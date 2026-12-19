package com.example.gymlog.ui.viewmodel

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.gymlog.data.db.GymDbHelper
import com.example.gymlog.data.model.BodyMeasurement
import com.example.gymlog.data.model.DayTotals
import com.example.gymlog.data.model.DiaryEntry
import com.example.gymlog.data.model.DiaryEntryDraft
import com.example.gymlog.data.model.Food
import com.example.gymlog.data.model.FoodPortion
import com.example.gymlog.data.model.Meal
import com.example.gymlog.data.model.Recipe
import com.example.gymlog.data.model.RecipeDetails
import com.example.gymlog.data.model.UserProfile
import com.example.gymlog.data.remote.OnlineLookupResult
import com.example.gymlog.data.remote.OpenFoodFactsClient
import com.example.gymlog.data.remote.QrLinkResult
import com.example.gymlog.data.repository.FoodRepository
import com.example.gymlog.data.repository.ProfileRepository
import com.example.gymlog.data.repository.StepRepository
import com.example.gymlog.data.repository.WorkoutRepository
import com.example.gymlog.data.sensor.StepSensorReader
import com.example.gymlog.domain.calculations.DailyEnergy
import com.example.gymlog.domain.calculations.DailyEnergyCalculator
import com.example.gymlog.domain.calculations.HealthCalculator
import com.example.gymlog.domain.calculations.NutrientsPer100g
import com.example.gymlog.domain.calculations.PortionCalculator
import com.example.gymlog.domain.calculations.PortionNutrition
import com.example.gymlog.domain.calculations.WorkoutEnergyInput
import com.example.gymlog.domain.code.CodeParser
import com.example.gymlog.domain.code.Gtin
import com.example.gymlog.domain.code.ScannedCode
import com.example.gymlog.ui.util.toEpochMillis
import com.example.gymlog.ui.util.toLocalDate
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.time.LocalDate

data class DiaryUiState(
    val date: LocalDate = LocalDate.now(),
    val entries: List<DiaryEntry> = emptyList(),
    val totals: DayTotals = DayTotals(),
    val profile: UserProfile? = null,
    val latestWeight: BodyMeasurement? = null,
    val steps: Int = 0,
    val stepsSource: String = "",
    val stepPercent: Int = StepSensorReader.DEFAULT_STEP_PERCENT,
    val daily: DailyEnergy? = null,
    val foods: List<Food> = emptyList(),
    val recipes: List<Recipe> = emptyList(),
    val loading: Boolean = true
)

sealed interface CodeResult {
    data class Found(val food: Food, val gtin14: String, val fromInternet: Boolean = false) : CodeResult
    data class NotFound(val gtin14: String) : CodeResult
    data class NetworkError(
        val gtin14: String,
        val message: String,
        val retryRaw: String = gtin14
    ) : CodeResult
    data class Error(val message: String) : CodeResult
}

class DiaryViewModel(app: Application) : AndroidViewModel(app) {
    private val helper = GymDbHelper.get(app)
    private val foodRepo = FoodRepository(helper)
    private val profileRepo = ProfileRepository(helper)
    private val stepRepo = StepRepository(helper)
    private val workoutRepo = WorkoutRepository(helper)

    private val _state = MutableStateFlow(DiaryUiState())
    val state: StateFlow<DiaryUiState> = _state.asStateFlow()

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
        val date = _state.value.date
        val profile = profileRepo.getProfile()
        val latest = profileRepo.latestMeasurement()
        val entries = foodRepo.diaryForDate(date.toString())
        val totals = foodRepo.dayTotals(date.toString())
        val foods = foodRepo.allFoods()
        val recipes = foodRepo.recipes()
        val stepsRow = stepRepo.stepsForDate(date.toString())
        val steps = stepsRow?.steps ?: 0
        val workouts = workoutRepo.workoutsBetween(date.toEpochMillis(), date.plusDays(1).toEpochMillis())
        val effectiveWeight = latest?.weightKg ?: profile?.weightKg
        val daily = if (profile != null && effectiveWeight != null) {
            DailyEnergyCalculator.calculate(
                sex = profile.sex,
                age = HealthCalculator.ageOn(profile.birthDate.toLocalDate(), date),
                heightCm = profile.heightCm,
                weightKg = effectiveWeight,
                goal = profile.goal,
                steps = steps,
                workouts = workouts.map { WorkoutEnergyInput(it.type, it.durationMin) },
                targetWeightKg = profile.targetWeightKg
            )
        } else null
        _state.value = _state.value.copy(
            entries = entries,
            totals = totals,
            profile = profile,
            latestWeight = latest,
            steps = steps,
            stepsSource = stepsRow?.source ?: "",
            stepPercent = StepSensorReader.stepPercent(getApplication()),
            daily = daily,
            foods = foods,
            recipes = recipes,
            loading = false
        )
    }

    @Volatile
    private var pendingSensorTotal: Long? = null
    private var sensorJob: Job? = null

    /** Постоянный слушатель шагомера на время, пока приложение на экране. */
    fun startStepTracking() {
        val app = getApplication<Application>()
        if (!StepSensorReader.hasPermission(app) || !StepSensorReader.isAvailable(app)) return
        if (StepSensorReader.isListening()) return
        StepSensorReader.startListening(app) { total -> onSensorTotal(total) }
    }

    fun stopStepTracking() {
        StepSensorReader.stopListening()
        pendingSensorTotal = null
    }

    private fun onSensorTotal(total: Long) {
        pendingSensorTotal = total
        if (sensorJob?.isActive == true) return
        sensorJob = viewModelScope.launch {
            val app = getApplication<Application>()
            while (true) {
                val next = pendingSensorTotal ?: break
                pendingSensorTotal = null
                runCatching {
                    val steps = StepSensorReader.recordSensorTotal(app, next)
                    stepRepo.syncSensorSteps(LocalDate.now().toString(), steps)
                }
                refreshSuspend()
                delay(STEP_SYNC_INTERVAL_MS)
            }
        }
    }

    fun syncStepsFromSensor(silent: Boolean = false) {
        viewModelScope.launch {
            val app = getApplication<Application>()
            if (!StepSensorReader.isAvailable(app)) {
                if (!silent) postMessage("Датчик шагов недоступен — введите шаги вручную")
                return@launch
            }
            if (!StepSensorReader.hasPermission(app)) {
                if (!silent) postMessage("Нет разрешения «Физическая активность» — шаги можно ввести вручную")
                return@launch
            }
            startStepTracking()
            val steps = runCatching { StepSensorReader.readTodaySteps(app) }.getOrNull()
            if (steps == null) {
                if (!silent) postMessage("Датчик пришлёт шаги при первых шагах — пройдитесь с телефоном, счётчик обновится сам")
                return@launch
            }
            stepRepo.syncSensorSteps(LocalDate.now().toString(), steps)
            refreshSuspend()
            if (!silent) {
                postMessage(
                    if (steps > 0) "Шаги обновлены: $steps"
                    else "Шаги учтены с этого момента — дальше датчик прибавляет шаги сам"
                )
            }
        }
    }

    fun setStepPercent(percent: Int) {
        viewModelScope.launch {
            val app = getApplication<Application>()
            val clamped = percent.coerceIn(StepSensorReader.MIN_STEP_PERCENT, StepSensorReader.MAX_STEP_PERCENT)
            val recalculated = StepSensorReader.applyStepPercent(app, clamped)
            if (recalculated != null) {
                stepRepo.syncSensorSteps(LocalDate.now().toString(), recalculated)
            }
            refreshSuspend()
            postMessage("Поправка шагов датчика: $clamped%")
        }
    }

    suspend fun saveSteps(date: LocalDate, steps: Int) {
        val clamped = steps.coerceIn(0, 100_000)
        if (date == LocalDate.now()) {
            StepSensorReader.applyManualSteps(getApplication(), clamped)
        }
        stepRepo.saveSteps(date.toString(), clamped, "manual")
        refreshSuspend()
        postMessage("Шаги сохранены")
    }

    fun selectDate(date: LocalDate) {
        _state.value = _state.value.copy(date = date)
        refresh()
    }

    fun prevDay() = selectDate(_state.value.date.minusDays(1))
    fun nextDay() = selectDate(_state.value.date.plusDays(1))
    fun goToday() = selectDate(LocalDate.now())

    suspend fun loadFood(id: Long): Food? = foodRepo.getFood(id)

    suspend fun loadPortions(foodId: Long): List<FoodPortion> = foodRepo.portionsForFood(foodId)

    suspend fun loadRecipeDetails(id: Long): RecipeDetails? = foodRepo.recipeDetails(id)

    suspend fun loadRecipeListDetails(): List<RecipeDetails> =
        foodRepo.recipes().mapNotNull { foodRepo.recipeDetails(it.id) }

    suspend fun resolveCode(raw: String): CodeResult {
        val trimmed = raw.trim()
        if (trimmed.isEmpty()) return CodeResult.Error("Пустой код")
        if (Gtin.isWeightOrPriceCode(trimmed)) {
            return CodeResult.Error("Похоже на весовой или ценовой штрихкод. Введите продукт и граммы вручную.")
        }
        var rawDigits = if (trimmed.all { it.isDigit() }) trimmed else null
        val parsedProduct: ScannedCode.Product = when (val parsed = CodeParser.parse(trimmed)) {
            is ScannedCode.Product -> parsed
            is ScannedCode.NotAProductCode -> {
                val isUrl = trimmed.startsWith("http://", ignoreCase = true) ||
                    trimmed.startsWith("https://", ignoreCase = true)
                if (!isUrl) return CodeResult.Error("Это не код товара")
                when (val link = withContext(Dispatchers.IO) { onlineClient.findGtinOnPage(trimmed) }) {
                    is QrLinkResult.Gtin -> ScannedCode.Product(link.gtin14, trimmed)
                    QrLinkResult.NoGtin -> return CodeResult.Error(
                        "В QR-коде ссылка, но код товара на странице не найден. Введите штрихкод вручную или КБЖУ с этикетки."
                    )
                    is QrLinkResult.Error -> return CodeResult.NetworkError(
                        gtin14 = "",
                        message = link.message,
                        retryRaw = trimmed
                    )
                }
            }
        }
        val gtin = parsedProduct.gtin14
        if (rawDigits != null && Gtin.canonical(rawDigits) != gtin) rawDigits = null

        val local = foodRepo.findByBarcode(gtin)
        if (local != null) return CodeResult.Found(local, gtin, fromInternet = false)

        val online = withContext(Dispatchers.IO) { onlineClient.lookup(gtin, rawDigits) }
        return when (online) {
            is OnlineLookupResult.Found -> {
                val p = online.product
                val food = Food(
                    name = p.name,
                    brand = p.brand,
                    barcode = gtin,
                    kcalPer100g = p.kcalPer100g,
                    proteinPer100g = p.proteinPer100g,
                    fatPer100g = p.fatPer100g,
                    carbsPer100g = p.carbsPer100g,
                    fiberPer100g = p.fiberPer100g,
                    sugarPer100g = p.sugarPer100g,
                    saltPer100g = p.saltPer100g,
                    origin = p.origin,
                    ingredientsText = p.ingredientsText,
                    basis = p.basis,
                    densityGPerMl = null,
                    source = "open_food_facts",
                    isVerified = false
                )
                try {
                    val id = foodRepo.insertFood(food)
                    refreshSuspend()
                    val saved = foodRepo.getFood(id) ?: food.copy(id = id)
                    CodeResult.Found(saved, gtin, fromInternet = true)
                } catch (e: Exception) {
                    CodeResult.Error("Не удалось сохранить продукт из интернета")
                }
            }
            is OnlineLookupResult.NotFound -> CodeResult.NotFound(gtin)
            is OnlineLookupResult.Error -> CodeResult.NetworkError(gtin, online.message)
        }
    }

    companion object {
        private const val STEP_SYNC_INTERVAL_MS = 1000L

        @Volatile
        var onlineClient: OpenFoodFactsClient = OpenFoodFactsClient()
    }

    suspend fun logFood(
        food: Food,
        inputAmount: Double,
        meal: Meal,
        date: LocalDate,
        method: String,
        confidence: String = "high"
    ): Boolean {
        if (!inputAmount.isFinite() || inputAmount <= 0.0) {
            postMessage("Введите корректное количество")
            return false
        }
        val isMl = food.basis == "ml"
        var grams = inputAmount
        var conf = confidence
        var note = ""
        if (isMl) {
            val density = food.densityGPerMl
            if (density != null) {
                grams = inputAmount * density
            } else {
                grams = inputAmount
                if (conf == "high") conf = "medium"
                note = "объём пересчитан 1:1"
            }
        }
        val perGram = food.nutrientsPerGram()
        val draft = DiaryEntryDraft(
            date = date.toString(),
            meal = meal,
            foodId = food.id,
            recipeId = null,
            amountG = grams,
            kcalPer100g = perGram.kcal,
            proteinPer100g = perGram.proteinG,
            fatPer100g = perGram.fatG,
            carbsPer100g = perGram.carbsG,
            fiberPer100g = perGram.fiberG,
            entryMethod = method,
            confidence = conf,
            note = note
        )
        return try {
            foodRepo.insertDiaryEntry(draft)
            refreshSuspend()
            postMessage("Записано в дневник")
            true
        } catch (e: Exception) {
            postMessage("Не удалось сохранить запись")
            false
        }
    }

    suspend fun logRecipe(recipeId: Long, grams: Double, meal: Meal, date: LocalDate): Boolean {
        if (!grams.isFinite() || grams <= 0.0) {
            postMessage("Введите корректное количество граммов")
            return false
        }
        val details = foodRepo.recipeDetails(recipeId)
        val per100 = details?.per100
        if (details == null || per100 == null) {
            postMessage("В блюде нет ингредиентов")
            return false
        }
        val draft = DiaryEntryDraft(
            date = date.toString(),
            meal = meal,
            foodId = null,
            recipeId = recipeId,
            amountG = grams,
            kcalPer100g = per100.kcal,
            proteinPer100g = per100.proteinG,
            fatPer100g = per100.fatG,
            carbsPer100g = per100.carbsG,
            fiberPer100g = per100.fiberG,
            entryMethod = "recipe",
            confidence = if (per100.usesCookedWeight) "high" else "medium",
            note = if (per100.usesCookedWeight) "" else "на 100 г сырой смеси"
        )
        return try {
            foodRepo.insertDiaryEntry(draft)
            refreshSuspend()
            postMessage("Блюдо записано в дневник")
            true
        } catch (e: Exception) {
            postMessage("Не удалось сохранить запись")
            false
        }
    }

    suspend fun updateEntryAmount(entry: DiaryEntry, newAmountG: Double) {
        if (!newAmountG.isFinite() || newAmountG <= 0.0) {
            postMessage("Введите корректное количество граммов")
            return
        }
        try {
            foodRepo.updateDiaryAmount(entry.id, newAmountG)
            refreshSuspend()
            postMessage("Порция обновлена")
        } catch (e: Exception) {
            postMessage("Не удалось обновить запись")
        }
    }

    suspend fun deleteEntry(id: Long) {
        try {
            foodRepo.deleteDiaryEntry(id)
            refreshSuspend()
            postMessage("Запись удалена")
        } catch (e: Exception) {
            postMessage("Не удалось удалить запись")
        }
    }

    suspend fun saveFood(food: Food): Food? {
        return try {
            if (food.name.isBlank()) {
                postMessage("Укажите название продукта")
                return null
            }
            if (food.id != 0L) {
                foodRepo.updateFood(food)
                refreshSuspend()
                foodRepo.getFood(food.id)
            } else {
                val id = foodRepo.insertFood(food)
                refreshSuspend()
                foodRepo.getFood(id)
            }
        } catch (e: Exception) {
            postMessage("Не удалось сохранить продукт")
            null
        }
    }

    suspend fun saveRecipe(recipe: Recipe, items: List<Pair<Long, Double>>): Long? {
        return try {
            val id = foodRepo.saveRecipe(recipe, items)
            refreshSuspend()
            postMessage("Блюдо сохранено")
            id
        } catch (e: Exception) {
            postMessage("Не удалось сохранить блюдо: проверьте название и ингредиенты")
            null
        }
    }

    suspend fun deleteRecipe(id: Long) {
        val ok = foodRepo.deleteRecipe(id)
        if (ok) {
            refreshSuspend()
            postMessage("Блюдо удалено")
        } else {
            postMessage("Блюдо используется в дневнике — удалить нельзя")
        }
    }

    fun portionFor(food: Food, grams: Double): PortionNutrition =
        PortionCalculator.forGrams(grams, food.nutrientsPerGram())

    fun nutrientsOf(food: Food): NutrientsPer100g = food.nutrientsPerGram()
}
