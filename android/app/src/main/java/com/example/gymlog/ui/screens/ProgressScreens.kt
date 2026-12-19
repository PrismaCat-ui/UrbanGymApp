package com.example.gymlog.ui.screens

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.gymlog.data.model.BodyMeasurement
import com.example.gymlog.data.model.Sex
import com.example.gymlog.domain.calculations.HealthCalculator
import com.example.gymlog.domain.calculations.HealthInput
import com.example.gymlog.domain.calculations.InputParser
import com.example.gymlog.ui.components.BackScaffold
import com.example.gymlog.ui.components.ConfirmDialog
import com.example.gymlog.ui.components.EmptyHint
import com.example.gymlog.ui.components.LabeledField
import com.example.gymlog.ui.components.MacroInline
import com.example.gymlog.ui.components.MetricCard
import com.example.gymlog.ui.components.SectionTitle
import com.example.gymlog.ui.util.formatDate
import com.example.gymlog.ui.util.formatDateTime
import com.example.gymlog.ui.util.formatGrams
import com.example.gymlog.ui.util.formatGramsRange
import com.example.gymlog.ui.util.formatKcal
import com.example.gymlog.ui.util.formatKcalRange
import com.example.gymlog.ui.util.formatKg
import com.example.gymlog.ui.util.toLocalDate
import com.example.gymlog.ui.util.workoutsLabel
import com.example.gymlog.ui.viewmodel.ProfileViewModel
import com.example.gymlog.ui.viewmodel.WorkoutViewModel
import kotlinx.coroutines.launch
import java.time.LocalDate

@Composable
fun ProgressTab(
    vm: ProfileViewModel,
    workoutVm: WorkoutViewModel,
    onAddMeasurement: () -> Unit,
    onGoProfile: () -> Unit
) {
    val state by vm.state.collectAsStateWithLifecycle()
    val workoutState by workoutVm.state.collectAsStateWithLifecycle()
    val scope = rememberCoroutineScope()
    var deleting by remember { mutableStateOf<BodyMeasurement?>(null) }
    val profile = state.profile
    val latest = state.measurements.firstOrNull()
    val metrics = state.metrics

    LaunchedEffect(Unit) {
        vm.refresh()
    }

    LazyColumn(
        modifier = Modifier.fillMaxSize().statusBarsPadding(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            Column {
                Text("Прогресс", style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold)
                Text("Состав тела, энергия и тренировки", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }

        if (profile == null) {
            item {
                EmptyHint("Профиль не заполнен. Без пола, даты рождения и роста формулы не считаются.")
            }
            item {
                Button(onClick = onGoProfile, modifier = Modifier.fillMaxWidth()) { Text("Заполнить профиль") }
            }
        } else if (latest == null) {
            item { EmptyHint("Замеров тела пока нет. Добавьте вес и процент жира с аппарата — появятся ИМТ, состав тела, BMR, TDEE и цели по БЖУ.") }
            item {
                Button(onClick = onAddMeasurement, modifier = Modifier.fillMaxWidth()) { Text("+ Добавить замер") }
            }
        } else if (metrics != null) {
            item {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    MetricCard(
                        "Вес",
                        "${formatKg(latest.weightKg)} кг",
                        subtitle = formatDate(latest.measuredAt),
                        modifier = Modifier.weight(1f)
                    )
                    MetricCard(
                        "ИМТ",
                        formatKg(metrics.bmi),
                        subtitle = metrics.bmiCategory,
                        modifier = Modifier.weight(1f)
                    )
                }
            }
            item {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    MetricCard(
                        "Процент жира",
                        latest.bodyFatPct?.let { "${formatGrams(it)} %" } ?: "—",
                        subtitle = metrics.fatMassKg?.let { "масса жира ${formatKg(it)} кг" } ?: "введите % жира с аппарата",
                        modifier = Modifier.weight(1f)
                    )
                    MetricCard(
                        "Сухая масса",
                        metrics.leanMassKg?.let { "${formatKg(it)} кг" } ?: "—",
                        subtitle = metrics.ffmi?.let { "FFMI ${formatKg(it)}" } ?: "нужен % жира",
                        modifier = Modifier.weight(1f)
                    )
                }
            }
            item {
                Card(
                    Modifier.fillMaxWidth(),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant)
                ) {
                    Column(Modifier.padding(14.dp)) {
                        Text("Здоровый диапазон веса", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        Text(
                            "${formatKg(metrics.healthyMinKg)}–${formatKg(metrics.healthyMaxKg)} кг",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.SemiBold
                        )
                        Text("по ИМТ 18,5–24,9 при росте ${formatGrams(profile.heightCm)} см", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        profile.targetWeightKg?.let { target ->
                            val zone = when {
                                target < metrics.healthyMinKg -> "ниже здорового диапазона"
                                target > metrics.healthyMaxKg -> "выше здорового диапазона"
                                else -> "в пределах здорового диапазона"
                            }
                            Spacer(Modifier.height(4.dp))
                            Text("Цель по весу: ${formatKg(target)} кг — $zone", style = MaterialTheme.typography.bodySmall)
                        }
                        metrics.whtr?.let { whtr ->
                            Spacer(Modifier.height(4.dp))
                            Text(
                                "WHtR (талия / рост): ${String.format(java.util.Locale.US, "%.2f", whtr)} · ориентир < 0,5",
                                style = MaterialTheme.typography.bodySmall
                            )
                        }
                    }
                }
            }
            item {
                Card(
                    Modifier.fillMaxWidth(),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.primaryContainer)
                ) {
                    Column(Modifier.padding(14.dp)) {
                        Text("Расход энергии за сегодня", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
                        Spacer(Modifier.height(6.dp))
                        val daily = state.dailyEnergy
                        if (daily == null) {
                            Text("Укажите текущий вес в профиле, чтобы рассчитать расход калорий.", style = MaterialTheme.typography.bodyMedium)
                        } else {
                            val bmr = daily.bmrKcal
                            if (bmr != null) {
                                MetricLine("Организм без тренировок (BMR)", "${formatKcal(bmr)} ккал")
                                MetricLine("Шаги за сегодня (${daily.steps})", "+${formatKcal(daily.stepsKcal)} ккал")
                                MetricLine("Тренировки за сегодня (${daily.workoutsCount})", "+${formatKcal(daily.workoutsKcal)} ккал")
                                HorizontalDivider(Modifier.padding(vertical = 6.dp))
                                MetricLine("Расход за день", "${formatKcalRange(daily.burnMinKcal, daily.burnMaxKcal)} ккал")
                            } else {
                                MetricLine("Шаги за сегодня (${daily.steps})", "+${formatKcal(daily.stepsKcal)} ккал")
                                MetricLine("Тренировки за сегодня (${daily.workoutsCount})", "+${formatKcal(daily.workoutsKcal)} ккал")
                            }
                            val target = daily.targetKcal
                            if (bmr != null && target != null) {
                                MetricLine(
                                    "Цель: ${profile.goal.label.lowercase()}",
                                    "${formatKcalRange(daily.targetMinKcal, daily.targetMaxKcal)} ккал"
                                )
                                Spacer(Modifier.height(4.dp))
                                val macro = daily.macroRange
                                if (macro != null) {
                                    Text("Белки: ${formatGramsRange(macro.proteinMinG, macro.proteinMaxG)} г", style = MaterialTheme.typography.bodySmall)
                                    Text("Жиры: ${formatGramsRange(macro.fatMinG, macro.fatMaxG)} г", style = MaterialTheme.typography.bodySmall)
                                    Text("Углеводы: ${formatGramsRange(macro.carbsMinG, macro.carbsMaxG)} г", style = MaterialTheme.typography.bodySmall)
                                    Text("Клетчатка: ${formatGramsRange(macro.fiberMinG, macro.fiberMaxG)} г", style = MaterialTheme.typography.bodySmall)
                                } else {
                                    MacroInline(
                                        kcal = formatKcal(target),
                                        protein = formatGrams(daily.proteinTargetG ?: 0.0),
                                        fat = formatGrams(daily.fatTargetG ?: 0.0),
                                        carbs = formatGrams(daily.carbsTargetG ?: 0.0)
                                    )
                                    daily.fiberTargetG?.let {
                                        Text("Клетчатка: ${formatGrams(it)} г", style = MaterialTheme.typography.bodySmall)
                                    }
                                }
                            } else if (bmr == null) {
                                Text("BMR и цель по калориям считаются для возраста 18–100 лет.", style = MaterialTheme.typography.bodySmall)
                            }
                            Spacer(Modifier.height(6.dp))
                            Text(
                                "BMR по Миффлину — Сан Жеору — наиболее точная из простых формул (±10%). " +
                                    "Шаги: ≈0,45 ккал на 1 кг веса за 1000 шагов. " +
                                    "Тренировки: (MET−1) × 3,5 × вес / 200 × минуты (силовая 5 MET, кардио/бег 8 MET, смешанная 6.5 MET). " +
                                    "Шаги меняются в «Дневнике» или читаются с датчика телефона. " +
                                    "Показаны диапазоны: BMR ±10%, шаги ±15%, тренировки ±20%; БЖУ — в рекомендованных диапазонах. " +
                                    "Смотрите на тренд веса за 2–4 недели.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            metrics.tdeeKcal?.let {
                                Spacer(Modifier.height(2.dp))
                                Text(
                                    "Справочно TDEE по профилю (BMR × активность): ${formatKcal(it)} ккал",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }
                }
            }
            if (state.measurements.size >= 2) {
                item {
                    Card(Modifier.fillMaxWidth()) {
                        WeightChart(state.measurements, Modifier.padding(14.dp))
                    }
                }
            }
            item {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    SectionTitle("Замеры тела", Modifier.weight(1f))
                    TextButton(onClick = onAddMeasurement) { Text("+ Замер") }
                }
            }
            items(state.measurements, key = { it.id }) { m ->
                Card(Modifier.fillMaxWidth()) {
                    Row(Modifier.padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f)) {
                            Text("${formatDateTime(m.measuredAt)} · ${formatKg(m.weightKg)} кг", style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Medium)
                            val parts = buildList {
                                m.bodyFatPct?.let { add("жир ${formatGrams(it)}%") }
                                m.muscleMassKg?.let { add("мышцы ${formatKg(it)} кг") }
                                m.waterPct?.let { add("вода ${formatGrams(it)}%") }
                                m.waistCm?.let { add("талия ${formatGrams(it)} см") }
                                add(if (m.source == "scale") "аппарат" else "ручной ввод")
                                if (m.note.isNotBlank()) add(m.note)
                            }
                            Text(parts.joinToString(" · "), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                        IconButton(onClick = { deleting = m }) {
                            Text("✕", color = MaterialTheme.colorScheme.error)
                        }
                    }
                }
            }
        }

        item {
            Card(Modifier.fillMaxWidth()) {
                Column(Modifier.padding(14.dp)) {
                    Text("Тренировки", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
                    Text(
                        "За 7 дней: ${workoutsLabel(workoutState.weekCount)} · ${workoutState.weekMinutes} мин" +
                            if (workoutState.latestWeightKg != null) " · ≈ ${formatKcal(workoutState.weekKcal)} ккал" else "",
                        style = MaterialTheme.typography.bodyMedium,
                        fontWeight = FontWeight.Medium
                    )
                    Text(
                        "Всего: ${workoutState.totalWorkouts} · тоннаж ${formatKcal(workoutState.totalTonnage)} кг",
                        style = MaterialTheme.typography.bodyMedium
                    )
                    if (workoutState.records.isNotEmpty()) {
                        val top = workoutState.records.first()
                        Text(
                            "Лучший 1ПМ: ${top.exerciseName} ≈ ${formatKg(top.best1Rm)} кг",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }
        }

        if (profile != null && latest != null) {
            item {
                Button(onClick = onAddMeasurement, modifier = Modifier.fillMaxWidth()) { Text("+ Добавить замер") }
            }
        }

        item {
            Text(
                "Приложение не ставит диагнозы и не заменяет врача. Биоимпеданс зависит от условий измерения — смотрите на тренд.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }

    deleting?.let { m ->
        ConfirmDialog(
            title = "Удалить замер?",
            text = "Замер от ${formatDateTime(m.measuredAt)} будет удалён. Метрики пересчитаются по предыдущему замеру.",
            onConfirm = {
                deleting = null
                scope.launch { vm.deleteMeasurement(m.id) }
            },
            onDismiss = { deleting = null }
        )
    }
}

@Composable
private fun MetricLine(label: String, value: String) {
    Row(Modifier.fillMaxWidth().padding(vertical = 2.dp)) {
        Text(label, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.weight(1f))
        Text(value, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.SemiBold)
    }
}

@Composable
private fun WeightChart(measurements: List<BodyMeasurement>, modifier: Modifier = Modifier) {
    val points = measurements.sortedBy { it.measuredAt }.takeLast(30)
    if (points.size < 2) return
    val minW = points.minOf { it.weightKg }
    val maxW = points.maxOf { it.weightKg }
    val span = (maxW - minW).takeIf { it > 0.01 } ?: 1.0
    val color = MaterialTheme.colorScheme.primary
    Column(modifier) {
        Text("Динамика веса", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
        Canvas(Modifier.fillMaxWidth().height(150.dp).padding(top = 8.dp)) {
            val pad = 10.dp.toPx()
            val usableW = size.width - pad * 2
            val usableH = size.height - pad * 2
            val path = Path()
            points.forEachIndexed { i, m ->
                val x = pad + if (points.size > 1) usableW * i / (points.size - 1) else usableW / 2f
                val y = pad + usableH * (1f - ((m.weightKg - minW) / span).toFloat())
                if (i == 0) path.moveTo(x, y) else path.lineTo(x, y)
            }
            drawPath(path, color, style = Stroke(width = 3.dp.toPx()))
            points.forEachIndexed { i, m ->
                val x = pad + if (points.size > 1) usableW * i / (points.size - 1) else usableW / 2f
                val y = pad + usableH * (1f - ((m.weightKg - minW) / span).toFloat())
                drawCircle(color, radius = 4.dp.toPx(), center = Offset(x, y))
            }
        }
        Row(Modifier.fillMaxWidth()) {
            Text("мин ${formatKg(minW)} кг", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.weight(1f))
            Text("макс ${formatKg(maxW)} кг", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        Text("Последние ${points.size} замеров. Смотрите на тренд, а не на одно значение.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

@Composable
fun MeasurementScreen(
    vm: ProfileViewModel,
    onBack: () -> Unit,
    onSaved: () -> Unit
) {
    val state by vm.state.collectAsStateWithLifecycle()
    val scope = rememberCoroutineScope()
    var weightText by rememberSaveable { mutableStateOf("") }
    var bodyFatText by rememberSaveable { mutableStateOf("") }
    var source by rememberSaveable { mutableStateOf("scale") }
    var expanded by rememberSaveable { mutableStateOf(false) }
    var muscleText by rememberSaveable { mutableStateOf("") }
    var waterText by rememberSaveable { mutableStateOf("") }
    var visceralText by rememberSaveable { mutableStateOf("") }
    var boneText by rememberSaveable { mutableStateOf("") }
    var bmrText by rememberSaveable { mutableStateOf("") }
    var waistText by rememberSaveable { mutableStateOf("") }
    var neckText by rememberSaveable { mutableStateOf("") }
    var hipText by rememberSaveable { mutableStateOf("") }
    var chestText by rememberSaveable { mutableStateOf("") }
    var armText by rememberSaveable { mutableStateOf("") }
    var thighText by rememberSaveable { mutableStateOf("") }
    var note by rememberSaveable { mutableStateOf("") }
    var saving by remember { mutableStateOf(false) }

    val weight = InputParser.parseDecimal(weightText)
    val bodyFat = InputParser.parseDecimal(bodyFatText)
    val waist = InputParser.parseDecimal(waistText)
    val profile = state.profile
    val preview = if (profile != null && weight != null && weight in 20.0..350.0 && (bodyFatText.isBlank() || (bodyFat != null && bodyFat in 2.0..70.0))) {
        runCatching {
            HealthCalculator.calculate(
                HealthInput(
                    sex = profile.sex,
                    age = HealthCalculator.ageOn(profile.birthDate.toLocalDate(), LocalDate.now()),
                    heightCm = profile.heightCm,
                    weightKg = weight,
                    bodyFatPct = bodyFat,
                    activity = profile.activity,
                    goal = profile.goal,
                    waistCm = waist
                )
            )
        }.getOrNull()
    } else null

    BackScaffold(title = "Новый замер", onBack = onBack) { padding ->
        Column(
            Modifier.padding(padding).fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Text(
                "Измеряйтесь в одинаковых условиях (например, утром натощак). Процент жира вводится с экрана биоимпедансных весов.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            LabeledField(
                weightText,
                { weightText = it.filter { ch -> ch.isDigit() || ch == ',' || ch == '.' } },
                "Вес, кг *",
                Modifier.fillMaxWidth(),
                KeyboardType.Decimal
            )
            LabeledField(
                bodyFatText,
                { bodyFatText = it.filter { ch -> ch.isDigit() || ch == ',' || ch == '.' } },
                "Процент жира с аппарата, %",
                Modifier.fillMaxWidth(),
                KeyboardType.Decimal,
                supportingText = "Необязательно. Без него состав тела не считается."
            )
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                FilterChip(selected = source == "scale", onClick = { source = "scale" }, label = { Text("Аппарат") })
                FilterChip(selected = source == "manual", onClick = { source = "manual" }, label = { Text("Ручной ввод") })
            }
            if (preview != null) {
                Card(
                    Modifier.fillMaxWidth(),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.primaryContainer)
                ) {
                    Column(Modifier.padding(14.dp)) {
                        Text("Предпросмотр", style = MaterialTheme.typography.labelMedium)
                        Text(
                            "ИМТ ${formatKg(preview.bmi)} · ${preview.bmiCategory}",
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.SemiBold
                        )
                        preview.let {
                            Text(
                                buildString {
                                    append("Жир: ")
                                    append(it.fatMassKg?.let { f -> "${formatKg(f)} кг" } ?: "—")
                                    append(" · Сухая масса: ")
                                    append(it.leanMassKg?.let { l -> "${formatKg(l)} кг" } ?: "—")
                                    append(" · FFMI: ")
                                    append(it.ffmi?.let { f -> formatKg(f) } ?: "—")
                                },
                                style = MaterialTheme.typography.bodySmall
                            )
                        }
                    }
                }
            } else if (profile == null) {
                Text(
                    "Профиль не заполнен: замер сохранится, но ИМТ и состав тела появятся после заполнения профиля.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.secondary
                )
            }

            OutlinedButton(onClick = { expanded = !expanded }, modifier = Modifier.fillMaxWidth()) {
                Text(if (expanded) "Скрыть дополнительные поля" else "Дополнительно: данные аппарата и обхваты")
            }
            if (expanded) {
                LabeledField(muscleText, { muscleText = it.filter { ch -> ch.isDigit() || ch == ',' || ch == '.' } }, "Мышечная масса, кг", Modifier.fillMaxWidth(), KeyboardType.Decimal)
                LabeledField(waterText, { waterText = it.filter { ch -> ch.isDigit() || ch == ',' || ch == '.' } }, "Вода, %", Modifier.fillMaxWidth(), KeyboardType.Decimal)
                LabeledField(visceralText, { visceralText = it.filter { ch -> ch.isDigit() || ch == ',' || ch == '.' } }, "Висцеральный жир (ед. аппарата)", Modifier.fillMaxWidth(), KeyboardType.Decimal)
                LabeledField(boneText, { boneText = it.filter { ch -> ch.isDigit() || ch == ',' || ch == '.' } }, "Костная масса, кг", Modifier.fillMaxWidth(), KeyboardType.Decimal)
                LabeledField(bmrText, { bmrText = it.filter { ch -> ch.isDigit() } }, "BMR аппарата, ккал", Modifier.fillMaxWidth(), KeyboardType.Number)
                LabeledField(waistText, { waistText = it.filter { ch -> ch.isDigit() || ch == ',' || ch == '.' } }, "Талия, см", Modifier.fillMaxWidth(), KeyboardType.Decimal)
                LabeledField(neckText, { neckText = it.filter { ch -> ch.isDigit() || ch == ',' || ch == '.' } }, "Шея, см", Modifier.fillMaxWidth(), KeyboardType.Decimal)
                LabeledField(hipText, { hipText = it.filter { ch -> ch.isDigit() || ch == ',' || ch == '.' } }, "Бёдра, см", Modifier.fillMaxWidth(), KeyboardType.Decimal)
                LabeledField(chestText, { chestText = it.filter { ch -> ch.isDigit() || ch == ',' || ch == '.' } }, "Грудь, см", Modifier.fillMaxWidth(), KeyboardType.Decimal)
                LabeledField(armText, { armText = it.filter { ch -> ch.isDigit() || ch == ',' || ch == '.' } }, "Рука, см", Modifier.fillMaxWidth(), KeyboardType.Decimal)
                LabeledField(thighText, { thighText = it.filter { ch -> ch.isDigit() || ch == ',' || ch == '.' } }, "Бедро, см", Modifier.fillMaxWidth(), KeyboardType.Decimal)
                LabeledField(note, { note = it }, "Заметка (например, «утро, натощак»)", Modifier.fillMaxWidth())
            }

            Button(
                onClick = {
                    val errors = mutableListOf<String>()
                    fun optional(text: String, label: String, range: ClosedFloatingPointRange<Double>?): Double? {
                        if (text.isBlank()) return null
                        val v = InputParser.parseDecimal(text)
                        if (v == null) {
                            errors.add("$label: не число")
                            return null
                        }
                        if (range != null && v !in range) {
                            errors.add("$label: допустимо ${formatGrams(range.start)}–${formatGrams(range.endInclusive)}")
                            return null
                        }
                        return v
                    }
                    val w = InputParser.parseDecimal(weightText)
                    if (w == null || w !in 20.0..350.0) errors.add("Вес: допустимо 20–350 кг")
                    val bf = optional(bodyFatText, "Процент жира", 2.0..70.0)
                    val muscle = optional(muscleText, "Мышечная масса", 0.1..300.0)
                    val water = optional(waterText, "Вода", 20.0..75.0)
                    val visceral = optional(visceralText, "Висцеральный жир", 1.0..60.0)
                    val bone = optional(boneText, "Костная масса", 0.1..20.0)
                    val bmrInt = if (bmrText.isBlank()) null else bmrText.trim().toIntOrNull()?.takeIf { it > 0 }
                    if (bmrText.isNotBlank() && bmrInt == null) errors.add("BMR аппарата: целое число больше 0")
                    val waistV = optional(waistText, "Талия", 30.0..200.0)
                    val neckV = optional(neckText, "Шея", 20.0..80.0)
                    val hipV = optional(hipText, "Бёдра", 50.0..200.0)
                    val chestV = optional(chestText, "Грудь", 50.0..200.0)
                    val armV = optional(armText, "Рука", 15.0..80.0)
                    val thighV = optional(thighText, "Бедро", 25.0..100.0)
                    if (errors.isNotEmpty()) {
                        vm.postMessage(errors.first())
                        return@Button
                    }
                    saving = true
                    scope.launch {
                        val ok = vm.addMeasurement(
                            BodyMeasurement(
                                measuredAt = System.currentTimeMillis(),
                                weightKg = w!!,
                                bodyFatPct = bf,
                                muscleMassKg = muscle,
                                waterPct = water,
                                visceralFat = visceral,
                                boneMassKg = bone,
                                deviceBmrKcal = bmrInt,
                                waistCm = waistV,
                                neckCm = neckV,
                                hipCm = hipV,
                                chestCm = chestV,
                                armCm = armV,
                                thighCm = thighV,
                                source = source,
                                note = note.trim()
                            )
                        )
                        saving = false
                        if (ok) onSaved()
                    }
                },
                enabled = !saving,
                modifier = Modifier.fillMaxWidth()
            ) {
                Text(if (saving) "Сохранение..." else "Сохранить замер")
            }
        }
    }
}
