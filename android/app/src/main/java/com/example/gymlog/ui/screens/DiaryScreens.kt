package com.example.gymlog.ui.screens

import android.Manifest
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.KeyboardArrowLeft
import androidx.compose.material.icons.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.QrCodeScanner
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.gymlog.data.model.DiaryEntry
import com.example.gymlog.data.model.Food
import com.example.gymlog.data.model.FoodPortion
import com.example.gymlog.data.model.Meal
import com.example.gymlog.data.model.Recipe
import com.example.gymlog.data.model.RecipeDetails
import com.example.gymlog.data.sensor.StepSensorReader
import com.example.gymlog.domain.calculations.InputParser
import com.example.gymlog.domain.calculations.PortionCalculator
import com.example.gymlog.domain.calculations.PortionNutrition
import com.example.gymlog.domain.calculations.RecipeCalculator
import com.example.gymlog.domain.calculations.RecipeIngredientInput
import com.example.gymlog.domain.code.Gtin
import com.example.gymlog.ui.components.BackScaffold
import com.example.gymlog.ui.components.ConfirmDialog
import com.example.gymlog.ui.components.EmptyHint
import com.example.gymlog.ui.components.LabeledField
import com.example.gymlog.ui.components.MacroInline
import com.example.gymlog.ui.components.SectionTitle
import com.example.gymlog.ui.util.formatDate
import com.example.gymlog.ui.util.formatGrams
import com.example.gymlog.ui.util.formatGramsRange
import com.example.gymlog.ui.util.formatKcal
import com.example.gymlog.ui.util.formatKcalRange
import com.example.gymlog.ui.util.weekdayLabel
import com.example.gymlog.ui.viewmodel.DiaryViewModel
import com.example.gymlog.ui.viewmodel.Route
import kotlinx.coroutines.launch
import java.time.LocalDate
import java.time.LocalTime
import kotlin.math.roundToInt

private fun defaultMealForNow(): Meal {
    val hour = LocalTime.now().hour
    return when {
        hour < 11 -> Meal.BREAKFAST
        hour < 16 -> Meal.LUNCH
        hour < 21 -> Meal.DINNER
        else -> Meal.SNACK
    }
}

private fun methodLabel(method: String): String = when (method) {
    "barcode" -> "штрихкод"
    "recipe" -> "блюдо"
    "quick" -> "быстрая оценка"
    "ai" -> "AI-черновик"
    else -> "продукт"
}

@Composable
fun DiaryTab(
    vm: DiaryViewModel,
    onAdd: (LocalDate, Meal) -> Unit,
    onScan: (LocalDate, Meal) -> Unit,
    onRecipes: (LocalDate, Meal) -> Unit,
    onGoProfile: () -> Unit
) {
    val state by vm.state.collectAsStateWithLifecycle()
    val scope = rememberCoroutineScope()
    val context = LocalContext.current
    var editing by remember { mutableStateOf<DiaryEntry?>(null) }
    var deleting by remember { mutableStateOf<DiaryEntry?>(null) }
    var stepsEditing by remember { mutableStateOf(false) }
    var stepsText by rememberSaveable { mutableStateOf("") }
    var showStepPercentDialog by remember { mutableStateOf(false) }
    val today = LocalDate.now()
    val stepPermissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { granted ->
        if (granted) {
            scope.launch { vm.syncStepsFromSensor() }
        } else {
            vm.postMessage("Доступ к шагомеру не разрешён — шаги можно ввести вручную")
        }
    }

    LaunchedEffect(state.date) {
        if (state.date == LocalDate.now() &&
            StepSensorReader.hasPermission(context) &&
            StepSensorReader.isAvailable(context)
        ) {
            vm.syncStepsFromSensor(silent = true)
        }
    }

    LazyColumn(
        modifier = Modifier.fillMaxSize().statusBarsPadding(),
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 12.dp, bottom = 24.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            Column(Modifier.fillMaxWidth()) {
                Text("Дневник питания", style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold)
                Text("Граммы, калории, БЖУ и поиск по коду", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }

        item {
            Card(Modifier.fillMaxWidth()) {
                Row(
                    Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    IconButton(onClick = { vm.prevDay() }) {
                        Icon(Icons.Default.KeyboardArrowLeft, contentDescription = "Предыдущий день")
                    }
                    Column(Modifier.weight(1f), horizontalAlignment = Alignment.CenterHorizontally) {
                        Text(formatDate(state.date), style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
                        Text(
                            if (state.date == today) "Сегодня" else weekdayLabel(state.date),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    if (state.date != today) {
                        TextButton(onClick = { vm.goToday() }) { Text("Сегодня") }
                    }
                    IconButton(onClick = { vm.nextDay() }) {
                        Icon(Icons.Default.KeyboardArrowRight, contentDescription = "Следующий день")
                    }
                }
            }
        }

        if (state.profile == null) {
            item {
                Card(
                    Modifier.fillMaxWidth(),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.secondaryContainer)
                ) {
                    Column(Modifier.padding(14.dp)) {
                        Text("Профиль не заполнен", fontWeight = FontWeight.SemiBold)
                        Text(
                            "Заполните пол, дату рождения, рост, текущий вес, активность и цель — тогда приложение посчитает расход калорий и БЖУ.",
                            style = MaterialTheme.typography.bodySmall
                        )
                        Spacer(Modifier.height(8.dp))
                        Button(onClick = onGoProfile) { Text("Заполнить профиль") }
                    }
                }
            }
        }

        item {
            Card(
                Modifier.fillMaxWidth(),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant)
            ) {
                Column(Modifier.padding(14.dp)) {
                    Text("Итого за день", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    val daily = state.daily
                    val target = daily?.targetKcal
                    if (daily != null && target != null) {
                        Spacer(Modifier.height(4.dp))
                        Text(
                            "${formatKcal(state.totals.kcal)} / ${formatKcalRange(daily.targetMinKcal, daily.targetMaxKcal)} ккал",
                            style = MaterialTheme.typography.headlineSmall,
                            fontWeight = FontWeight.Bold
                        )
                        Text(
                            "Цель — диапазон; прогресс и «осталось» считаются по середине",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Spacer(Modifier.height(6.dp))
                        LinearProgressIndicator(
                            progress = { (state.totals.kcal / target).toFloat().coerceIn(0f, 1f) },
                            modifier = Modifier.fillMaxWidth().height(8.dp)
                        )
                        val left = target - state.totals.kcal
                        Text(
                            if (left >= 0) "Осталось: ${formatKcal(left)} ккал" else "Превышение: ${formatKcal(-left)} ккал",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Spacer(Modifier.height(8.dp))
                        val macro = daily.macroRange
                        MacroProgressRow(
                            "Белки", state.totals.proteinG,
                            macro?.proteinMinG ?: daily.proteinTargetG ?: 0.0,
                            macro?.proteinMaxG ?: daily.proteinTargetG ?: 0.0,
                            daily.proteinTargetG ?: 0.0, "г"
                        )
                        MacroProgressRow(
                            "Жиры", state.totals.fatG,
                            macro?.fatMinG ?: daily.fatTargetG ?: 0.0,
                            macro?.fatMaxG ?: daily.fatTargetG ?: 0.0,
                            daily.fatTargetG ?: 0.0, "г"
                        )
                        MacroProgressRow(
                            "Углеводы", state.totals.carbsG,
                            macro?.carbsMinG ?: daily.carbsTargetG ?: 0.0,
                            macro?.carbsMaxG ?: daily.carbsTargetG ?: 0.0,
                            daily.carbsTargetG ?: 0.0, "г"
                        )
                        MacroProgressRow(
                            "Клетчатка", state.totals.fiberG,
                            macro?.fiberMinG ?: daily.fiberTargetG ?: 0.0,
                            macro?.fiberMaxG ?: daily.fiberTargetG ?: 0.0,
                            daily.fiberTargetG ?: 0.0, "г"
                        )
                        if (daily.burnMinKcal != null && daily.bmrKcal != null) {
                            Spacer(Modifier.height(8.dp))
                            Text(
                                "Расход: ${formatKcalRange(daily.burnMinKcal, daily.burnMaxKcal)} ккал = BMR ${formatKcal(daily.bmrKcal)} " +
                                    "+ шаги ${formatKcal(daily.stepsKcal)} + тренировки ${formatKcal(daily.workoutsKcal)} " +
                                    "(БЖУ — ориентир, граммы показаны диапазоном)",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                        }
                    } else {
                        Spacer(Modifier.height(4.dp))
                        Text(
                            "${formatKcal(state.totals.kcal)} ккал",
                            style = MaterialTheme.typography.headlineSmall,
                            fontWeight = FontWeight.Bold
                        )
                        MacroInline(
                            kcal = formatKcal(state.totals.kcal),
                            protein = formatGrams(state.totals.proteinG),
                            fat = formatGrams(state.totals.fatG),
                            carbs = formatGrams(state.totals.carbsG)
                        )
                        if (state.profile != null) {
                            Spacer(Modifier.height(4.dp))
                            val hint = when {
                                state.profile?.weightKg == null && state.latestWeight == null ->
                                    "Укажите текущий вес в профиле, чтобы рассчитать расход и цель по калориям."
                                daily?.bmrKcal == null ->
                                    "BMR и цель по калориям считаются для возраста 18–100 лет."
                                else -> "Добавьте замер веса в разделе «Прогресс» или укажите вес в профиле."
                            }
                            Text(
                                hint,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
            }
        }

        item {
            val daily = state.daily
            Card(Modifier.fillMaxWidth()) {
                Column(Modifier.padding(14.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f)) {
                            Text(
                                if (state.date == today) "Шаги за сегодня" else "Шаги за ${formatDate(state.date)}",
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.SemiBold
                            )
                            Text(
                                "${state.steps} шагов" + if (daily != null) " · +${formatKcal(daily.stepsKcal)} ккал" else "",
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold
                            )
                            val sourceLabel = when (state.stepsSource) {
                                "sensor" -> "датчик телефона"
                                "manual" -> "введено вручную"
                                else -> "нет данных"
                            }
                            Text(sourceLabel, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                        if (!stepsEditing) {
                            TextButton(onClick = {
                                stepsText = state.steps.toString()
                                stepsEditing = true
                            }) { Text(if (state.stepsSource.isBlank()) "Ввести шаги" else "Изменить") }
                        }
                    }
                    if (stepsEditing) {
                        val parsedSteps = stepsText.trim().toIntOrNull()
                        val validSteps = parsedSteps != null && parsedSteps in 0..100_000
                        Spacer(Modifier.height(4.dp))
                        LabeledField(
                            value = stepsText,
                            onValueChange = { stepsText = it.filter { ch -> ch.isDigit() }.take(6) },
                            label = "Шаги за день (0–100 000)",
                            keyboardType = KeyboardType.Number,
                            supportingText = "≈0,45 ккал на 1 кг веса за 1000 шагов сверх BMR",
                            modifier = Modifier.fillMaxWidth()
                        )
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Button(
                                onClick = {
                                    parsedSteps?.let { steps ->
                                        stepsEditing = false
                                        scope.launch { vm.saveSteps(state.date, steps) }
                                    }
                                },
                                enabled = validSteps
                            ) { Text("Сохранить шаги") }
                            TextButton(onClick = { stepsEditing = false }) { Text("Отмена") }
                        }
                    }
                    if (state.date == today && !stepsEditing) {
                        if (StepSensorReader.isAvailable(context)) {
                            TextButton(onClick = {
                                if (StepSensorReader.hasPermission(context)) {
                                    scope.launch { vm.syncStepsFromSensor() }
                                } else if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                                    stepPermissionLauncher.launch(Manifest.permission.ACTIVITY_RECOGNITION)
                                } else {
                                    scope.launch { vm.syncStepsFromSensor() }
                                }
                            }) { Text("Обновить с датчика шагов") }
                            Text(
                                "Пока приложение открыто, шаги с датчика добавляются сами при ходьбе. " +
                                    "Счётчик телефона считает шаги с момента включения: если телефон включён не сегодня, " +
                                    "отсчёт начнётся с первого показания датчика. " +
                                    "Шаги датчика умножаются на поправку ${state.stepPercent}%.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            TextButton(onClick = { showStepPercentDialog = true }) {
                                Text("Поправка шагов датчика: ${state.stepPercent}%")
                            }
                        } else {
                            Text(
                                "Датчик шагов на устройстве недоступен — введите шаги вручную.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                    if (showStepPercentDialog) {
                        StepPercentDialog(
                            current = state.stepPercent,
                            onDismiss = { showStepPercentDialog = false },
                            onSave = { percent ->
                                showStepPercentDialog = false
                                vm.setStepPercent(percent)
                            }
                        )
                    }
                }
            }
        }

        item {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Button(
                    onClick = { onScan(state.date, defaultMealForNow()) },
                    modifier = Modifier.weight(1f)
                ) {
                    Icon(Icons.Default.QrCodeScanner, contentDescription = null, modifier = Modifier.height(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("Сканировать")
                }
                OutlinedButton(
                    onClick = { onRecipes(state.date, defaultMealForNow()) },
                    modifier = Modifier.weight(1f)
                ) {
                    Text("Блюда")
                }
            }
        }

        Meal.entries.forEach { meal ->
            item(key = "meal_${meal.key}") {
                MealCard(
                    meal = meal,
                    entries = state.entries.filter { it.meal == meal },
                    onAdd = { onAdd(state.date, meal) },
                    onEdit = { editing = it }
                )
            }
        }

        item {
            Text(
                "Данные хранятся на этом устройстве. Интернет используется только для поиска товара по штрихкоду в Open Food Facts.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }

    editing?.let { entry ->
        EditEntryDialog(
            entry = entry,
            onDismiss = { editing = null },
            onSave = { grams ->
                val target = entry
                editing = null
                scope.launch { vm.updateEntryAmount(target, grams) }
            },
            onDelete = {
                editing = null
                deleting = entry
            }
        )
    }

    deleting?.let { entry ->
        ConfirmDialog(
            title = "Удалить запись?",
            text = "«${entry.name}» будет удалена из дневника за ${formatDate(LocalDate.parse(entry.date))}.",
            onConfirm = {
                deleting = null
                scope.launch { vm.deleteEntry(entry.id) }
            },
            onDismiss = { deleting = null }
        )
    }
}

@Composable
private fun MacroProgressRow(
    label: String,
    value: Double,
    targetMin: Double,
    targetMax: Double,
    targetCenter: Double,
    unit: String
) {
    Column(Modifier.padding(vertical = 3.dp)) {
        Row(Modifier.fillMaxWidth()) {
            Text(label, style = MaterialTheme.typography.bodySmall, modifier = Modifier.weight(1f))
            Text(
                "${formatGrams(value)} / ${formatGramsRange(targetMin, targetMax)} $unit",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        LinearProgressIndicator(
            progress = { if (targetCenter > 0.0) (value / targetCenter).toFloat().coerceIn(0f, 1f) else 0f },
            modifier = Modifier.fillMaxWidth().height(4.dp)
        )
    }
}

@Composable
private fun MealCard(
    meal: Meal,
    entries: List<DiaryEntry>,
    onAdd: () -> Unit,
    onEdit: (DiaryEntry) -> Unit
) {
    Card(Modifier.fillMaxWidth()) {
        Column(Modifier.padding(12.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(meal.label, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold, modifier = Modifier.weight(1f))
                Text(
                    "${formatKcal(entries.sumOf { it.portion().kcal })} ккал",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            if (entries.isEmpty()) {
                Text("Нет записей", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(vertical = 6.dp))
            } else {
                entries.forEach { entry ->
                    val portion = entry.portion()
                    Row(
                        Modifier.fillMaxWidth().clickable { onEdit(entry) }.padding(vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(Modifier.weight(1f)) {
                            Text(entry.name, style = MaterialTheme.typography.bodyLarge, fontWeight = FontWeight.Medium)
                            val extra = buildString {
                                append("${formatGrams(entry.amountG)} г")
                                append(" · ${methodLabel(entry.entryMethod)}")
                                if (entry.confidence != "high") append(" · точность ${if (entry.confidence == "medium") "средняя" else "низкая"}")
                                if (entry.note.isNotBlank()) append(" · ${entry.note}")
                            }
                            Text(extra, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            Text(
                                "Б ${formatGrams(portion.proteinG)} · Ж ${formatGrams(portion.fatG)} · У ${formatGrams(portion.carbsG)}",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Text("≈ ${formatKcal(portion.kcal)} ккал", style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.SemiBold)
                    }
                }
            }
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                TextButton(onClick = onAdd) {
                    Icon(Icons.Default.Add, contentDescription = null, modifier = Modifier.height(18.dp))
                    Spacer(Modifier.width(4.dp))
                    Text("Добавить")
                }
            }
        }
    }
}

@Composable
private fun EditEntryDialog(
    entry: DiaryEntry,
    onDismiss: () -> Unit,
    onSave: (Double) -> Unit,
    onDelete: () -> Unit
) {
    var amountText by rememberSaveable(entry.id) { mutableStateOf(formatGrams(entry.amountG)) }
    val parsed = InputParser.parseDecimal(amountText)
    val preview: PortionNutrition? = if (parsed != null && parsed > 0.0) {
        runCatching { PortionCalculator.forGrams(parsed, entry.per100()) }.getOrNull()
    } else null
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(entry.name) },
        text = {
            Column {
                Text(
                    "На 100 г: ≈ ${formatKcal(entry.kcalPer100g)} ккал · Б ${formatGrams(entry.proteinPer100g)} · Ж ${formatGrams(entry.fatPer100g)} · У ${formatGrams(entry.carbsPer100g)}",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Spacer(Modifier.height(8.dp))
                LabeledField(
                    value = amountText,
                    onValueChange = { amountText = it },
                    label = "Съедено, г",
                    keyboardType = KeyboardType.Decimal,
                    modifier = Modifier.fillMaxWidth()
                )
                if (preview != null) {
                    Spacer(Modifier.height(6.dp))
                    Text("≈ ${formatKcal(preview.kcal)} ккал", fontWeight = FontWeight.SemiBold)
                    Text(
                        "Б ${formatGrams(preview.proteinG)} г · Ж ${formatGrams(preview.fatG)} г · У ${formatGrams(preview.carbsG)} г",
                        style = MaterialTheme.typography.bodySmall
                    )
                } else {
                    Text("Введите корректное количество", color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall)
                }
            }
        },
        confirmButton = {
            TextButton(onClick = { parsed?.let(onSave) }, enabled = preview != null) { Text("Сохранить") }
        },
        dismissButton = {
            Row {
                TextButton(onClick = onDelete) { Text("Удалить", color = MaterialTheme.colorScheme.error) }
                TextButton(onClick = onDismiss) { Text("Отмена") }
            }
        }
    )
}

@Composable
fun AddFoodScreen(
    vm: DiaryViewModel,
    date: String,
    meal: Meal,
    onBack: () -> Unit,
    onScan: () -> Unit,
    onPickFood: (Food) -> Unit,
    onPickRecipe: (Recipe) -> Unit,
    onCreateFood: () -> Unit,
    onRecipes: () -> Unit
) {
    val state by vm.state.collectAsStateWithLifecycle()
    var query by rememberSaveable { mutableStateOf("") }
    var tab by rememberSaveable { mutableIntStateOf(0) }
    var recipes by remember { mutableStateOf<List<RecipeDetails>>(emptyList()) }

    LaunchedEffect(tab, state.recipes.size) {
        if (tab == 1) recipes = vm.loadRecipeListDetails()
    }

    fun matches(name: String, brand: String): Boolean =
        query.isBlank() || name.contains(query.trim(), ignoreCase = true) || brand.contains(query.trim(), ignoreCase = true)

    BackScaffold(title = "Добавить: ${meal.label}", onBack = onBack) { padding ->
        Column(Modifier.padding(padding).fillMaxSize()) {
            Column(Modifier.padding(horizontal = 16.dp)) {
                OutlinedTextField(
                    value = query,
                    onValueChange = { query = it },
                    modifier = Modifier.fillMaxWidth(),
                    label = { Text("Поиск") },
                    leadingIcon = { Icon(Icons.Default.Search, contentDescription = null) },
                    singleLine = true
                )
                Spacer(Modifier.height(8.dp))
                Button(onClick = onScan, modifier = Modifier.fillMaxWidth()) {
                    Icon(Icons.Default.QrCodeScanner, contentDescription = null, modifier = Modifier.height(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("Сканировать штрихкод или QR-код")
                }
                Spacer(Modifier.height(8.dp))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    FilterChip(selected = tab == 0, onClick = { tab = 0 }, label = { Text("Продукты") })
                    Spacer(Modifier.width(8.dp))
                    FilterChip(selected = tab == 1, onClick = { tab = 1 }, label = { Text("Блюда") })
                    Spacer(Modifier.weight(1f))
                    TextButton(onClick = { if (tab == 0) onCreateFood() else onRecipes() }) {
                        Text(if (tab == 0) "Свой продукт" else "Новое блюдо")
                    }
                }
            }
            if (tab == 0) {
                val foods = state.foods.filter { matches(it.name, it.brand) }
                LazyColumn(
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(16.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    if (foods.isEmpty()) {
                        item { EmptyHint("Ничего не найдено. Нажмите «Свой продукт», чтобы добавить продукт с этикетки.") }
                    }
                    items(foods, key = { it.id }) { food ->
                        Card(Modifier.fillMaxWidth().clickable { onPickFood(food) }) {
                            Column(Modifier.padding(12.dp)) {
                                Text(food.name, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
                                val subtitle = buildString {
                                    if (food.brand.isNotBlank()) append(food.brand)
                                    if (food.barcode != null) {
                                        if (isNotEmpty()) append(" · ")
                                        append("штрихкод ${food.barcode}")
                                    }
                                    if (isNotEmpty()) append(" · ")
                                    append("на 100 ${if (food.basis == "ml") "мл" else "г"}")
                                }
                                Text(subtitle, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                MacroInline(
                                    kcal = formatKcal(food.kcalPer100g),
                                    protein = formatGrams(food.proteinPer100g),
                                    fat = formatGrams(food.fatPer100g),
                                    carbs = formatGrams(food.carbsPer100g)
                                )
                            }
                        }
                    }
                }
            } else {
                LazyColumn(
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(16.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    if (recipes.isEmpty()) {
                        item { EmptyHint("Блюд пока нет. Создайте блюдо из ингредиентов с весом готовой порции.") }
                    }
                    items(recipes, key = { it.recipe.id }) { details ->
                        val per100 = details.per100
                        Card(Modifier.fillMaxWidth().clickable { onPickRecipe(details.recipe) }) {
                            Column(Modifier.padding(12.dp)) {
                                Text(details.recipe.name, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
                                val basisLabel = if (per100?.usesCookedWeight == true) "на 100 г готового блюда" else "на 100 г сырой смеси"
                                Text(basisLabel, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                if (per100 != null) {
                                    MacroInline(
                                        kcal = formatKcal(per100.kcal),
                                        protein = formatGrams(per100.proteinG),
                                        fat = formatGrams(per100.fatG),
                                        carbs = formatGrams(per100.carbsG)
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun AmountScreen(
    vm: DiaryViewModel,
    route: Route.Amount,
    onBack: () -> Unit,
    onSaved: () -> Unit
) {
    val scope = rememberCoroutineScope()
    var food by remember { mutableStateOf<Food?>(null) }
    var recipe by remember { mutableStateOf<RecipeDetails?>(null) }
    var portions by remember { mutableStateOf<List<FoodPortion>>(emptyList()) }
    var loaded by remember { mutableStateOf(false) }
    var amountText by rememberSaveable { mutableStateOf("100") }
    var mealKey by rememberSaveable { mutableStateOf(route.meal.key) }
    var saving by remember { mutableStateOf(false) }
    val date = LocalDate.parse(route.date)
    val meal = Meal.fromKey(mealKey)

    LaunchedEffect(route.foodId, route.recipeId) {
        if (route.foodId != null) {
            food = vm.loadFood(route.foodId)
            portions = vm.loadPortions(route.foodId)
        }
        if (route.recipeId != null) {
            recipe = vm.loadRecipeDetails(route.recipeId)
        }
        loaded = true
    }

    BackScaffold(
        title = if (route.recipeId != null) "Порция блюда" else "Порция продукта",
        onBack = onBack
    ) { padding ->
        Column(
            Modifier.padding(padding).fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            if (!loaded) {
                Box(Modifier.fillMaxWidth().padding(24.dp), contentAlignment = Alignment.Center) { CircularProgressIndicator() }
            } else if (food == null && recipe == null) {
                EmptyHint("Не удалось загрузить продукт")
                Button(onClick = onBack) { Text("Назад") }
            } else {
                val f = food
                val rec = recipe
                val port = rec?.per100
                if (f != null) {
                    Card(Modifier.fillMaxWidth()) {
                        Column(Modifier.padding(14.dp)) {
                            Text(f.name, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
                            if (f.brand.isNotBlank()) Text(f.brand, style = MaterialTheme.typography.bodySmall)
                            if (f.barcode != null) Text("Штрихкод: ${f.barcode}", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            Spacer(Modifier.height(6.dp))
                            Text(
                                "На 100 ${if (f.basis == "ml") "мл" else "г"}: ≈ ${formatKcal(f.kcalPer100g)} ккал",
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.SemiBold
                            )
                            MacroInline(
                                kcal = formatKcal(f.kcalPer100g),
                                protein = formatGrams(f.proteinPer100g),
                                fat = formatGrams(f.fatPer100g),
                                carbs = formatGrams(f.carbsPer100g)
                            )
                            Gtin.registrationCountry(f.barcode ?: "")?.let { country ->
                                Text(
                                    "Штрихкод зарегистрирован (GS1): $country",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            if (f.origin.isNotBlank()) {
                                Text("Происхождение: ${f.origin}", style = MaterialTheme.typography.bodySmall)
                            }
                            if (f.ingredientsText.isNotBlank()) {
                                Spacer(Modifier.height(4.dp))
                                Text("Состав: ${f.ingredientsText}", style = MaterialTheme.typography.bodySmall)
                            }
                            Text(
                                "Источник: ${f.sourceLabel()}" + if (f.isVerified) " · проверено" else "",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
                if (rec != null && port != null) {
                    Card(Modifier.fillMaxWidth()) {
                        Column(Modifier.padding(14.dp)) {
                            Text(rec.recipe.name, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
                            Text(
                                if (port.usesCookedWeight) "На 100 г готового блюда" else "На 100 г сырой смеси",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            Spacer(Modifier.height(6.dp))
                            Text("≈ ${formatKcal(port.kcal)} ккал", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
                            MacroInline(
                                kcal = formatKcal(port.kcal),
                                protein = formatGrams(port.proteinG),
                                fat = formatGrams(port.fatG),
                                carbs = formatGrams(port.carbsG)
                            )
                            if (!port.usesCookedWeight) {
                                Text(
                                    "Готовый вес не указан — расчёт по сырому весу ингредиентов.",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.secondary
                                )
                            }
                        }
                    }
                }

                val unit = if (f?.basis == "ml") "мл" else "г"
                LabeledField(
                    value = amountText,
                    onValueChange = { amountText = it.filter { ch -> ch.isDigit() || ch == ',' || ch == '.' } },
                    label = "Съедено, $unit",
                    keyboardType = KeyboardType.Decimal,
                    modifier = Modifier.fillMaxWidth()
                )
                if (f != null && portions.isNotEmpty()) {
                    Row(
                        Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        portions.forEach { portion ->
                            FilterChip(
                                selected = false,
                                onClick = { amountText = formatGrams(portion.grams) },
                                label = { Text("${portion.label} (${formatGrams(portion.grams)} $unit)") }
                            )
                        }
                    }
                }

                SectionTitle("Приём пищи")
                Row(
                    Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Meal.entries.forEach { item ->
                        FilterChip(
                            selected = item == meal,
                            onClick = { mealKey = item.key },
                            label = { Text(item.label) }
                        )
                    }
                }
                Text("Дата: ${formatDate(date)}", style = MaterialTheme.typography.bodyMedium)

                val parsed = InputParser.parseDecimal(amountText)
                val factor = if (f != null && f.basis == "ml") (f.densityGPerMl ?: 1.0) else 1.0
                val grams = parsed?.times(factor)
                val preview: PortionNutrition? = when {
                    grams != null && grams > 0.0 && f != null ->
                        runCatching { PortionCalculator.forGrams(grams, f.nutrientsPerGram()) }.getOrNull()
                    grams != null && grams > 0.0 && port != null ->
                        runCatching { PortionCalculator.forGrams(grams, port.nutrients()) }.getOrNull()
                    else -> null
                }

                Card(
                    Modifier.fillMaxWidth(),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.primaryContainer)
                ) {
                    Column(Modifier.padding(14.dp)) {
                        Text("Итого за порцию", style = MaterialTheme.typography.labelMedium)
                        if (preview != null) {
                            Text("≈ ${formatKcal(preview.kcal)} ккал", style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold)
                            Text(
                                "Белки ${formatGrams(preview.proteinG)} г · Жиры ${formatGrams(preview.fatG)} г · Углеводы ${formatGrams(preview.carbsG)} г · Клетчатка ${formatGrams(preview.fiberG)} г",
                                style = MaterialTheme.typography.bodyMedium
                            )
                        } else {
                            Text("Введите количество больше 0", color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodyMedium)
                        }
                    }
                }
                if (f != null && f.basis == "ml") {
                    val density = f.densityGPerMl
                    Text(
                        if (density != null) "Объём пересчитан в граммы по плотности ${formatGrams(density)} г/мл."
                        else "Плотность не указана: 1 мл ≈ 1 г, точность средняя.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                Button(
                    onClick = {
                        val amount = InputParser.parseDecimal(amountText) ?: return@Button
                        saving = true
                        scope.launch {
                            val ok = if (f != null) {
                                vm.logFood(f, amount, meal, date, route.method, route.confidence)
                            } else if (route.recipeId != null) {
                                vm.logRecipe(route.recipeId, amount, meal, date)
                            } else false
                            saving = false
                            if (ok) onSaved()
                        }
                    },
                    enabled = preview != null && !saving,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(if (saving) "Сохранение..." else "Записать в дневник")
                }
            }
        }
    }
}

@Composable
fun FoodEditScreen(
    vm: DiaryViewModel,
    foodId: Long?,
    initialBarcode: String?,
    onBack: () -> Unit,
    onSaved: (Food) -> Unit
) {
    val scope = rememberCoroutineScope()
    var name by rememberSaveable { mutableStateOf("") }
    var brand by rememberSaveable { mutableStateOf("") }
    var barcodeText by rememberSaveable { mutableStateOf(initialBarcode ?: "") }
    var kcalText by rememberSaveable { mutableStateOf("") }
    var proteinText by rememberSaveable { mutableStateOf("") }
    var fatText by rememberSaveable { mutableStateOf("") }
    var carbsText by rememberSaveable { mutableStateOf("") }
    var fiberText by rememberSaveable { mutableStateOf("") }
    var basis by rememberSaveable { mutableStateOf("g") }
    var densityText by rememberSaveable { mutableStateOf("") }
    var initialLoaded by rememberSaveable { mutableStateOf(foodId == null) }
    var saving by remember { mutableStateOf(false) }

    LaunchedEffect(foodId) {
        if (foodId != null && !initialLoaded) {
            val f = vm.loadFood(foodId)
            if (f != null) {
                name = f.name
                brand = f.brand
                barcodeText = f.barcode ?: ""
                kcalText = formatGrams(f.kcalPer100g)
                proteinText = formatGrams(f.proteinPer100g)
                fatText = formatGrams(f.fatPer100g)
                carbsText = formatGrams(f.carbsPer100g)
                fiberText = formatGrams(f.fiberPer100g)
                basis = f.basis
                densityText = f.densityGPerMl?.let { formatGrams(it) } ?: ""
            }
            initialLoaded = true
        }
    }

    BackScaffold(
        title = if (foodId == null) "Продукт с этикетки" else "Редактировать продукт",
        onBack = onBack
    ) { padding ->
        Column(
            Modifier.padding(padding).fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            LabeledField(name, { name = it }, "Название *", Modifier.fillMaxWidth())
            LabeledField(brand, { brand = it }, "Бренд", Modifier.fillMaxWidth())
            LabeledField(
                barcodeText,
                { barcodeText = it },
                "Штрихкод (8–14 цифр)",
                Modifier.fillMaxWidth(),
                supportingText = "Можно оставить пустым. Код хранится в виде GTIN-14."
            )
            SectionTitle("Пищевая ценность на 100 г / 100 мл")
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                FilterChip(selected = basis == "g", onClick = { basis = "g" }, label = { Text("На 100 г") })
                FilterChip(selected = basis == "ml", onClick = { basis = "ml" }, label = { Text("На 100 мл") })
            }
            LabeledField(kcalText, { kcalText = it.filter { ch -> ch.isDigit() || ch == ',' || ch == '.' } }, "Калорийность, ккал *", Modifier.fillMaxWidth(), KeyboardType.Decimal)
            LabeledField(proteinText, { proteinText = it.filter { ch -> ch.isDigit() || ch == ',' || ch == '.' } }, "Белки, г", Modifier.fillMaxWidth(), KeyboardType.Decimal)
            LabeledField(fatText, { fatText = it.filter { ch -> ch.isDigit() || ch == ',' || ch == '.' } }, "Жиры, г", Modifier.fillMaxWidth(), KeyboardType.Decimal)
            LabeledField(carbsText, { carbsText = it.filter { ch -> ch.isDigit() || ch == ',' || ch == '.' } }, "Углеводы, г", Modifier.fillMaxWidth(), KeyboardType.Decimal)
            LabeledField(fiberText, { fiberText = it.filter { ch -> ch.isDigit() || ch == ',' || ch == '.' } }, "Клетчатка, г (необязательно)", Modifier.fillMaxWidth(), KeyboardType.Decimal)
            if (basis == "ml") {
                LabeledField(densityText, { densityText = it.filter { ch -> ch.isDigit() || ch == ',' || ch == '.' } }, "Плотность, г/мл (необязательно)", Modifier.fillMaxWidth(), KeyboardType.Decimal, supportingText = "Если не указана: 1 мл ≈ 1 г")
            }
            Text(
                "Значения указывайте на 100 г (или 100 мл), а не на порцию. Если на этикетке только кДж: ккал = кДж / 4,184.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Button(
                onClick = {
                    fun parseOptionalZero(text: String): Double? = if (text.isBlank()) 0.0 else InputParser.parseDecimal(text)
                    val nameV = name.trim()
                    if (nameV.isEmpty()) {
                        vm.postMessage("Укажите название продукта")
                        return@Button
                    }
                    val kcal = InputParser.parseDecimal(kcalText)
                    if (kcal == null || kcal < 0.0) {
                        vm.postMessage("Укажите корректную калорийность")
                        return@Button
                    }
                    val p = parseOptionalZero(proteinText)
                    val f = parseOptionalZero(fatText)
                    val c = parseOptionalZero(carbsText)
                    val fib = parseOptionalZero(fiberText)
                    if (p == null || f == null || c == null || fib == null || p < 0 || f < 0 || c < 0 || fib < 0) {
                        vm.postMessage("Проверьте значения БЖУ и клетчатки")
                        return@Button
                    }
                    val rawBarcode = barcodeText.trim()
                    val canonical = if (rawBarcode.isEmpty()) null else Gtin.canonical(rawBarcode)
                    if (rawBarcode.isNotEmpty() && canonical == null) {
                        vm.postMessage("Неверный штрихкод: нужно 8–14 цифр с верной контрольной цифрой")
                        return@Button
                    }
                    val density = if (basis == "ml" && densityText.isNotBlank()) InputParser.parseDecimal(densityText) else null
                    if (basis == "ml" && densityText.isNotBlank() && (density == null || density <= 0.0)) {
                        vm.postMessage("Плотность должна быть положительным числом")
                        return@Button
                    }
                    saving = true
                    scope.launch {
                        val saved = vm.saveFood(
                            Food(
                                id = foodId ?: 0L,
                                name = nameV,
                                brand = brand.trim(),
                                barcode = canonical,
                                kcalPer100g = kcal,
                                proteinPer100g = p,
                                fatPer100g = f,
                                carbsPer100g = c,
                                fiberPer100g = fib,
                                basis = basis,
                                densityGPerMl = density,
                                source = "label",
                                isVerified = false
                            )
                        )
                        saving = false
                        if (saved != null) onSaved(saved)
                    }
                },
                enabled = !saving,
                modifier = Modifier.fillMaxWidth()
            ) {
                Text(if (saving) "Сохранение..." else "Сохранить продукт")
            }
        }
    }
}

@Composable
fun RecipesScreen(
    vm: DiaryViewModel,
    date: String,
    meal: Meal,
    onBack: () -> Unit,
    onEdit: (Long?) -> Unit,
    onPick: (Long) -> Unit
) {
    val scope = rememberCoroutineScope()
    var recipes by remember { mutableStateOf<List<RecipeDetails>>(emptyList()) }
    var reload by remember { mutableIntStateOf(0) }
    var deleting by remember { mutableStateOf<Recipe?>(null) }

    LaunchedEffect(reload) {
        recipes = vm.loadRecipeListDetails()
    }

    BackScaffold(
        title = "Блюда и рецепты",
        onBack = onBack,
        actions = {
            TextButton(onClick = { onEdit(null) }) { Text("Новое") }
        }
    ) { padding ->
        Column(Modifier.padding(padding).fillMaxSize()) {
            Text(
                "Приём: ${meal.label}, ${formatDate(LocalDate.parse(date))}. Выберите блюдо, чтобы записать порцию в граммах.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp)
            )
            LazyColumn(
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(16.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                if (recipes.isEmpty()) {
                    item { EmptyHint("Блюд пока нет. Нажмите «Новое», добавьте ингредиенты с весом и укажите вес готового блюда.") }
                }
                items(recipes, key = { it.recipe.id }) { details ->
                    val per100 = details.per100
                    Card(Modifier.fillMaxWidth()) {
                        Column(Modifier.padding(12.dp)) {
                            Text(details.recipe.name, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
                            val rawWeight = details.ingredients.sumOf { it.weightG }
                            Text(
                                "${if (per100?.usesCookedWeight == true) "на 100 г готового" else "на 100 г сырой смеси"} · " +
                                    "сырой вес ${formatGrams(rawWeight)} г" +
                                    (details.recipe.cookedWeightG?.let { " · готовый вес ${formatGrams(it)} г" } ?: ""),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            if (per100 != null) {
                                MacroInline(
                                    kcal = formatKcal(per100.kcal),
                                    protein = formatGrams(per100.proteinG),
                                    fat = formatGrams(per100.fatG),
                                    carbs = formatGrams(per100.carbsG)
                                )
                            }
                            if (!details.recipe.notes.isBlank()) {
                                Text(details.recipe.notes, style = MaterialTheme.typography.bodySmall)
                            }
                            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                                TextButton(onClick = { onEdit(details.recipe.id) }) { Text("Изменить") }
                                TextButton(onClick = { deleting = details.recipe }) { Text("Удалить", color = MaterialTheme.colorScheme.error) }
                                Button(onClick = { onPick(details.recipe.id) }, enabled = per100 != null) { Text("В дневник") }
                            }
                        }
                    }
                }
            }
        }
    }

    deleting?.let { recipe ->
        ConfirmDialog(
            title = "Удалить блюдо?",
            text = "«${recipe.name}» будет удалено. Если оно уже записано в дневник, удалить его нельзя.",
            onConfirm = {
                deleting = null
                scope.launch {
                    vm.deleteRecipe(recipe.id)
                    reload++
                }
            },
            onDismiss = { deleting = null }
        )
    }
}

private data class IngredientDraft(val foodId: Long, val name: String, val weightText: String)

@Composable
fun RecipeEditScreen(
    vm: DiaryViewModel,
    recipeId: Long?,
    onBack: () -> Unit,
    onSaved: () -> Unit
) {
    val scope = rememberCoroutineScope()
    val state by vm.state.collectAsStateWithLifecycle()
    var name by rememberSaveable { mutableStateOf("") }
    var notes by rememberSaveable { mutableStateOf("") }
    var cookedText by rememberSaveable { mutableStateOf("") }
    var servingsText by rememberSaveable { mutableStateOf("") }
    var ingredients by remember { mutableStateOf<List<IngredientDraft>>(emptyList()) }
    var loaded by rememberSaveable { mutableStateOf(recipeId == null) }
    var pickerOpen by remember { mutableStateOf(false) }
    var saving by remember { mutableStateOf(false) }

    LaunchedEffect(recipeId) {
        if (recipeId != null && !loaded) {
            val details = vm.loadRecipeDetails(recipeId)
            if (details != null) {
                name = details.recipe.name
                notes = details.recipe.notes
                cookedText = details.recipe.cookedWeightG?.let { formatGrams(it) } ?: ""
                servingsText = details.recipe.servings?.toString() ?: ""
                ingredients = details.ingredients.map { IngredientDraft(it.foodId, it.foodName, formatGrams(it.weightG)) }
            }
            loaded = true
        }
    }

    val foodsById = state.foods.associateBy { it.id }
    val inputs = ingredients.mapNotNull { ing ->
        val food = foodsById[ing.foodId] ?: return@mapNotNull null
        val weight = InputParser.parseDecimal(ing.weightText) ?: return@mapNotNull null
        if (weight <= 0.0) return@mapNotNull null
        RecipeIngredientInput(weight, food.nutrientsPerGram())
    }
    val cooked = InputParser.parseDecimal(cookedText)?.takeIf { it > 0.0 }
    val per100 = RecipeCalculator.calculate(inputs, cooked)

    BackScaffold(title = if (recipeId == null) "Новое блюдо" else "Изменить блюдо", onBack = onBack) { padding ->
        Column(
            Modifier.padding(padding).fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            LabeledField(name, { name = it }, "Название блюда *", Modifier.fillMaxWidth())
            LabeledField(notes, { notes = it }, "Заметка", Modifier.fillMaxWidth())
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                LabeledField(
                    cookedText,
                    { cookedText = it.filter { ch -> ch.isDigit() || ch == ',' || ch == '.' } },
                    "Готовый вес, г",
                    Modifier.weight(1f),
                    KeyboardType.Decimal
                )
                LabeledField(
                    servingsText,
                    { servingsText = it.filter { ch -> ch.isDigit() } },
                    "Порций",
                    Modifier.weight(1f),
                    KeyboardType.Number
                )
            }
            Text(
                "Если готовый вес не указан, калорийность считается на 100 г сырой смеси ингредиентов и помечается средней точностью.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            SectionTitle("Ингредиенты")
            ingredients.forEachIndexed { index, ing ->
                Card(Modifier.fillMaxWidth()) {
                    Column(Modifier.padding(10.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text(ing.name, modifier = Modifier.weight(1f), style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Medium)
                            TextButton(onClick = { ingredients = ingredients.filterIndexed { i, _ -> i != index } }) {
                                Text("Убрать", color = MaterialTheme.colorScheme.error)
                            }
                        }
                        LabeledField(
                            value = ing.weightText,
                            onValueChange = { newValue ->
                                ingredients = ingredients.mapIndexed { i, item ->
                                    if (i == index) item.copy(weightText = newValue.filter { ch -> ch.isDigit() || ch == ',' || ch == '.' }) else item
                                }
                            },
                            label = "Вес, г",
                            keyboardType = KeyboardType.Decimal,
                            modifier = Modifier.fillMaxWidth()
                        )
                    }
                }
            }
            OutlinedButton(onClick = { pickerOpen = true }, modifier = Modifier.fillMaxWidth()) {
                Icon(Icons.Default.Add, contentDescription = null, modifier = Modifier.height(18.dp))
                Spacer(Modifier.width(6.dp))
                Text("Добавить ингредиент")
            }
            Card(
                Modifier.fillMaxWidth(),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.primaryContainer)
            ) {
                Column(Modifier.padding(14.dp)) {
                    Text(
                        if (cooked != null) "На 100 г готового блюда" else "На 100 г сырой смеси",
                        style = MaterialTheme.typography.labelMedium
                    )
                    if (per100 != null) {
                        Text("≈ ${formatKcal(per100.kcal)} ккал", style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold)
                        Text(
                            "Б ${formatGrams(per100.proteinG)} г · Ж ${formatGrams(per100.fatG)} г · У ${formatGrams(per100.carbsG)} г",
                            style = MaterialTheme.typography.bodyMedium
                        )
                        Text(
                            "Сырой вес: ${formatGrams(per100.totalRawG)} г; расчётный вес: ${formatGrams(per100.basisWeightG)} г",
                            style = MaterialTheme.typography.bodySmall
                        )
                    } else {
                        Text("Добавьте ингредиенты с весом больше 0", style = MaterialTheme.typography.bodyMedium)
                    }
                }
            }
            Button(
                onClick = {
                    val items = mutableListOf<Pair<Long, Double>>()
                    for (ing in ingredients) {
                        val w = InputParser.parseDecimal(ing.weightText)
                        if (w == null || w <= 0.0) {
                            vm.postMessage("Проверьте вес ингредиентов")
                            return@Button
                        }
                        items.add(ing.foodId to w)
                    }
                    val cookedValue = if (cookedText.isBlank()) null else InputParser.parseDecimal(cookedText)
                    if (cookedText.isNotBlank() && (cookedValue == null || cookedValue <= 0.0)) {
                        vm.postMessage("Готовый вес должен быть больше 0")
                        return@Button
                    }
                    val servingsValue = if (servingsText.isBlank()) null else servingsText.trim().toIntOrNull()
                    if (servingsText.isNotBlank() && (servingsValue == null || servingsValue <= 0)) {
                        vm.postMessage("Число порций должно быть целым и больше 0")
                        return@Button
                    }
                    saving = true
                    scope.launch {
                        val id = vm.saveRecipe(
                            Recipe(
                                id = recipeId ?: 0L,
                                name = name,
                                notes = notes,
                                cookedWeightG = cookedValue,
                                servings = servingsValue
                            ),
                            items
                        )
                        saving = false
                        if (id != null) onSaved()
                    }
                },
                enabled = per100 != null && !saving,
                modifier = Modifier.fillMaxWidth()
            ) {
                Text(if (saving) "Сохранение..." else "Сохранить блюдо")
            }
        }
    }

    if (pickerOpen) {
        var query by remember { mutableStateOf("") }
        val filtered = state.foods.filter {
            query.isBlank() || it.name.contains(query.trim(), ignoreCase = true) || it.brand.contains(query.trim(), ignoreCase = true)
        }
        AlertDialog(
            onDismissRequest = { pickerOpen = false },
            title = { Text("Ингредиент") },
            text = {
                Column {
                    OutlinedTextField(
                        value = query,
                        onValueChange = { query = it },
                        modifier = Modifier.fillMaxWidth(),
                        label = { Text("Поиск продукта") },
                        singleLine = true
                    )
                    Spacer(Modifier.height(8.dp))
                    LazyColumn(Modifier.heightIn(max = 320.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        items(filtered, key = { it.id }) { food ->
                            Text(
                                "${food.name} — ${formatKcal(food.kcalPer100g)} ккал/100 г",
                                modifier = Modifier.fillMaxWidth().clickable {
                                    ingredients = ingredients + IngredientDraft(food.id, food.name, "100")
                                    pickerOpen = false
                                }.padding(vertical = 10.dp),
                                style = MaterialTheme.typography.bodyMedium
                            )
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { pickerOpen = false }) { Text("Закрыть") }
            }
        )
    }
}

@Composable
private fun StepPercentDialog(current: Int, onDismiss: () -> Unit, onSave: (Int) -> Unit) {
    var value by remember { mutableStateOf(current.toFloat()) }
    val percent = value.roundToInt()
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Поправка шагов датчика") },
        text = {
            Column {
                Text(
                    "Шаги, которые прибавляет датчик, умножаются на $percent%. " +
                        "Уменьшите, если датчик считает лишние шаги. Ручной ввод не меняется."
                )
                Spacer(Modifier.height(8.dp))
                Text(
                    "$percent%",
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.Bold
                )
                Slider(
                    value = value,
                    onValueChange = { value = it },
                    valueRange = StepSensorReader.MIN_STEP_PERCENT.toFloat()..StepSensorReader.MAX_STEP_PERCENT.toFloat(),
                    steps = 9
                )
                Text(
                    "50% — половина шагов датчика, 100% — считать как даёт датчик.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        },
        confirmButton = {
            TextButton(onClick = { onSave(percent) }) { Text("Сохранить") }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Отмена") }
        }
    )
}
