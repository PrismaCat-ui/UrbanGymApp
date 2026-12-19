package com.example.gymlog.ui.screens

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.gymlog.data.model.Exercise
import com.example.gymlog.data.model.WorkoutDetail
import com.example.gymlog.domain.calculations.DailyEnergyCalculator
import com.example.gymlog.ui.components.BackScaffold
import com.example.gymlog.ui.components.ConfirmDialog
import com.example.gymlog.ui.components.DropdownField
import com.example.gymlog.ui.components.EmptyHint
import com.example.gymlog.ui.components.LabeledField
import com.example.gymlog.ui.components.MetricCard
import com.example.gymlog.ui.components.SectionTitle
import com.example.gymlog.ui.util.formatDate
import com.example.gymlog.ui.util.formatDateTime
import com.example.gymlog.ui.util.formatGrams
import com.example.gymlog.ui.util.formatKcal
import com.example.gymlog.ui.util.formatKg
import com.example.gymlog.ui.util.workoutsLabel
import com.example.gymlog.ui.viewmodel.DraftExercise
import com.example.gymlog.ui.viewmodel.DraftSet
import com.example.gymlog.ui.viewmodel.WorkoutDraftState
import com.example.gymlog.ui.viewmodel.WorkoutViewModel
import kotlinx.coroutines.launch

private val workoutTypes = listOf("strength", "cardio", "mixed")

private fun workoutTypeLabel(type: String): String = when (type) {
    "strength" -> "Силовая"
    "cardio" -> "Кардио / бег"
    "mixed" -> "Смешанная"
    else -> type
}

@Composable
fun WorkoutsTab(vm: WorkoutViewModel, onOpenCatalog: () -> Unit) {
    val state by vm.state.collectAsStateWithLifecycle()
    val detail = state.detail
    val draft = state.draft
    when {
        detail != null -> WorkoutDetailView(vm, detail, state.latestWeightKg)
        draft != null -> WorkoutEditor(vm, draft)
        else -> WorkoutsHome(vm, onOpenCatalog)
    }
}

@Composable
private fun WorkoutsHome(vm: WorkoutViewModel, onOpenCatalog: () -> Unit) {
    val state by vm.state.collectAsStateWithLifecycle()
    LazyColumn(
        modifier = Modifier.fillMaxSize().statusBarsPadding(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            Column {
                Text("Тренировки", style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold)
                Text("Подходы, тоннаж и личные рекорды", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
        item {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                MetricCard("Тренировок", state.totalWorkouts.toString(), modifier = Modifier.weight(1f))
                MetricCard("Тоннаж", "${formatKcal(state.totalTonnage)} кг", subtitle = "без разминки", modifier = Modifier.weight(1f))
            }
        }
        item {
            Card(
                Modifier.fillMaxWidth(),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.primaryContainer)
            ) {
                Column(Modifier.padding(14.dp)) {
                    Text("За последние 7 дней", style = MaterialTheme.typography.labelMedium)
                    Text(
                        "${workoutsLabel(state.weekCount)} · ${state.weekMinutes} мин" +
                            if (state.latestWeightKg != null) " · ≈ ${formatKcal(state.weekKcal)} ккал" else "",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold
                    )
                    if (state.latestWeightKg == null) {
                        Text(
                            "Укажите текущий вес в профиле, чтобы считать калории тренировок.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }
        }
        item {
            Button(onClick = { vm.startDraft() }, modifier = Modifier.fillMaxWidth()) {
                Icon(Icons.Default.Add, contentDescription = null, modifier = Modifier.height(18.dp))
                Spacer(Modifier.width(6.dp))
                Text("Новая тренировка")
            }
        }
        item {
            OutlinedButton(onClick = onOpenCatalog, modifier = Modifier.fillMaxWidth()) {
                Text("Справочник упражнений")
            }
        }
        if (state.records.isNotEmpty()) {
            item { SectionTitle("Личные рекорды") }
            items(state.records.take(8), key = { it.exerciseName }) { record ->
                Card(Modifier.fillMaxWidth()) {
                    Row(Modifier.padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f)) {
                            Text(record.exerciseName, style = MaterialTheme.typography.bodyLarge, fontWeight = FontWeight.Medium)
                            Text("лучший вес ${formatKg(record.bestWeightKg)} кг", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                        Text("1ПМ ≈ ${formatKg(record.best1Rm)} кг", style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.SemiBold)
                    }
                }
            }
        }
        item { SectionTitle("История") }
        if (state.history.isEmpty()) {
            item { EmptyHint("Пока нет тренировок. Начните первую.") }
        }
        items(state.history, key = { it.id }) { w ->
            Card(Modifier.fillMaxWidth().clickable { vm.openDetail(w.id) }) {
                Column(Modifier.padding(12.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            w.title.ifBlank { "Тренировка" },
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.SemiBold,
                            modifier = Modifier.weight(1f)
                        )
                        Text(formatDate(w.date), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    val burn = state.latestWeightKg?.let { weight ->
                        if ((w.durationMin ?: 0) > 0) DailyEnergyCalculator.workoutKcal(w.type, w.durationMin, weight) else null
                    }
                    Text(
                        "${workoutTypeLabel(w.type)} · упражнений: ${w.exerciseCount} · " +
                            (w.durationMin?.let { "$it мин" } ?: "длительность не указана") +
                            if (burn != null) " · ≈ ${formatKcal(burn)} ккал" else "",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Text("Тоннаж: ${formatKcal(w.volumeKg)} кг", style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Medium)
                }
            }
        }
    }
}

@Composable
private fun WorkoutEditor(vm: WorkoutViewModel, draft: WorkoutDraftState) {
    val scope = rememberCoroutineScope()
    var pickerOpen by remember { mutableStateOf(false) }
    var confirmCancel by remember { mutableStateOf(false) }

    LazyColumn(
        modifier = Modifier.fillMaxSize().statusBarsPadding(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text("Новая тренировка", style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold)
                    Text("Дата: ${formatDate(draft.date)}", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                TextButton(onClick = { confirmCancel = true }) { Text("Отмена") }
            }
        }
        item {
            LabeledField(
                value = draft.title,
                onValueChange = { v -> vm.updateDraft { it.copy(title = v) } },
                label = "Название (например, Push A)",
                modifier = Modifier.fillMaxWidth()
            )
        }
        item {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                LabeledField(
                    value = draft.durationText,
                    onValueChange = { v -> vm.updateDraft { it.copy(durationText = v.filter { ch -> ch.isDigit() }) } },
                    label = "Длительность, мин",
                    keyboardType = KeyboardType.Number,
                    modifier = Modifier.weight(1f)
                )
                DropdownField(
                    label = "Тип",
                    selectedLabel = workoutTypeLabel(draft.type),
                    options = workoutTypes.map { workoutTypeLabel(it) },
                    onSelect = { i -> vm.updateDraft { it.copy(type = workoutTypes[i]) } },
                    modifier = Modifier.weight(1f)
                )
            }
        }
        item {
            Text(
                "Калории тренировки считаются по типу и длительности: силовая 5 MET, кардио/бег 8 MET, смешанная 6.5 MET. Укажите длительность в минутах.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        item {
            LabeledField(
                value = draft.notes,
                onValueChange = { v -> vm.updateDraft { it.copy(notes = v) } },
                label = "Заметка",
                modifier = Modifier.fillMaxWidth()
            )
        }
        item {
            Row(verticalAlignment = Alignment.CenterVertically) {
                SectionTitle("Упражнения", Modifier.weight(1f))
                TextButton(onClick = { pickerOpen = true }) {
                    Icon(Icons.Default.Add, contentDescription = null, modifier = Modifier.height(18.dp))
                    Spacer(Modifier.width(4.dp))
                    Text("Добавить")
                }
            }
        }
        if (draft.exercises.isEmpty()) {
            item { EmptyHint("Добавьте упражнения из справочника или создайте своё.") }
        }
        itemsIndexed(draft.exercises) { exIndex, ex ->
            ExerciseDraftCard(
                exercise = ex,
                onRemove = { vm.removeExercise(exIndex) },
                onAddSet = { vm.addSet(exIndex) },
                onRemoveSet = { setIndex -> vm.removeSet(exIndex, setIndex) },
                onUpdateSet = { setIndex, transform -> vm.updateSet(exIndex, setIndex, transform) }
            )
        }
        item {
            Button(
                onClick = { scope.launch { vm.saveDraft() } },
                modifier = Modifier.fillMaxWidth()
            ) { Text("Сохранить тренировку") }
        }
    }

    if (pickerOpen) {
        ExercisePickerDialog(vm, onDismiss = { pickerOpen = false }, onPick = { ex ->
            vm.addExercise(ex)
            pickerOpen = false
        })
    }
    if (confirmCancel) {
        ConfirmDialog(
            title = "Отменить тренировку?",
            text = "Введённые упражнения и подходы не сохранятся.",
            confirmLabel = "Отменить тренировку",
            onConfirm = {
                confirmCancel = false
                vm.cancelDraft()
            },
            onDismiss = { confirmCancel = false }
        )
    }
}

@Composable
private fun ExerciseDraftCard(
    exercise: DraftExercise,
    onRemove: () -> Unit,
    onAddSet: () -> Unit,
    onRemoveSet: (Int) -> Unit,
    onUpdateSet: (Int, (DraftSet) -> DraftSet) -> Unit
) {
    Card(Modifier.fillMaxWidth()) {
        Column(Modifier.padding(12.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text(exercise.name, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
                    Text(exercise.muscleGroup, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                TextButton(onClick = onRemove) { Text("Убрать", color = MaterialTheme.colorScheme.error) }
            }
            exercise.sets.forEachIndexed { setIndex, s ->
                Column(Modifier.padding(top = 6.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        Text("${setIndex + 1}", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        LabeledField(
                            value = s.weightText,
                            onValueChange = { v ->
                                onUpdateSet(setIndex) { it.copy(weightText = v.filter { ch -> ch.isDigit() || ch == ',' || ch == '.' }) }
                            },
                            label = "Вес, кг",
                            keyboardType = KeyboardType.Decimal,
                            modifier = Modifier.weight(1f)
                        )
                        LabeledField(
                            value = s.repsText,
                            onValueChange = { v ->
                                onUpdateSet(setIndex) { it.copy(repsText = v.filter { ch -> ch.isDigit() }) }
                            },
                            label = "Повторы",
                            keyboardType = KeyboardType.Number,
                            modifier = Modifier.weight(1f)
                        )
                        IconButton(onClick = { onRemoveSet(setIndex) }) {
                            Icon(Icons.Default.Delete, contentDescription = "Удалить подход")
                        }
                    }
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Checkbox(
                            checked = s.isWarmup,
                            onCheckedChange = { checked -> onUpdateSet(setIndex) { it.copy(isWarmup = checked) } }
                        )
                        Text("Разминочный (не входит в тоннаж и рекорды)", style = MaterialTheme.typography.bodySmall)
                    }
                }
            }
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                TextButton(onClick = onAddSet) {
                    Icon(Icons.Default.Add, contentDescription = null, modifier = Modifier.height(18.dp))
                    Spacer(Modifier.width(4.dp))
                    Text("Подход")
                }
            }
        }
    }
}

@Composable
private fun ExercisePickerDialog(
    vm: WorkoutViewModel,
    onDismiss: () -> Unit,
    onPick: (Exercise) -> Unit
) {
    val state by vm.state.collectAsStateWithLifecycle()
    val scope = rememberCoroutineScope()
    var query by remember { mutableStateOf("") }
    var customOpen by remember { mutableStateOf(false) }
    var newName by remember { mutableStateOf("") }
    var newGroup by remember { mutableStateOf("") }
    var newEquipment by remember { mutableStateOf("") }
    var creating by remember { mutableStateOf(false) }
    val filtered = state.exercises.filter {
        query.isBlank() || it.name.contains(query.trim(), ignoreCase = true) || it.muscleGroup.contains(query.trim(), ignoreCase = true)
    }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Выбрать упражнение") },
        text = {
            Column {
                OutlinedTextField(
                    value = query,
                    onValueChange = { query = it },
                    label = { Text("Поиск") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                Spacer(Modifier.height(6.dp))
                LazyColumn(Modifier.heightIn(max = 280.dp)) {
                    items(filtered, key = { it.id }) { ex ->
                        Column(
                            Modifier.fillMaxWidth().clickable { onPick(ex) }.padding(vertical = 8.dp)
                        ) {
                            Text(ex.name, style = MaterialTheme.typography.bodyLarge, fontWeight = FontWeight.Medium)
                            Text(
                                "${ex.muscleGroup} · ${ex.equipment}",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                    item {
                        TextButton(onClick = { customOpen = !customOpen }) {
                            Text(if (customOpen) "Скрыть своё упражнение" else "Своё упражнение")
                        }
                    }
                    if (customOpen) {
                        item {
                            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                OutlinedTextField(
                                    value = newName,
                                    onValueChange = { newName = it },
                                    label = { Text("Название") },
                                    singleLine = true,
                                    modifier = Modifier.fillMaxWidth()
                                )
                                OutlinedTextField(
                                    value = newGroup,
                                    onValueChange = { newGroup = it },
                                    label = { Text("Группа мышц") },
                                    singleLine = true,
                                    modifier = Modifier.fillMaxWidth()
                                )
                                OutlinedTextField(
                                    value = newEquipment,
                                    onValueChange = { newEquipment = it },
                                    label = { Text("Снаряд") },
                                    singleLine = true,
                                    modifier = Modifier.fillMaxWidth()
                                )
                                Button(
                                    onClick = {
                                        if (!creating) {
                                            creating = true
                                            scope.launch {
                                                val ex = vm.createExercise(newName, newGroup, newEquipment)
                                                creating = false
                                                if (ex != null) onPick(ex)
                                            }
                                        }
                                    },
                                    enabled = !creating,
                                    modifier = Modifier.fillMaxWidth()
                                ) { Text("Добавить своё") }
                            }
                        }
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) { Text("Закрыть") }
        }
    )
}

@Composable
private fun WorkoutDetailView(vm: WorkoutViewModel, detail: WorkoutDetail, latestWeightKg: Double?) {
    val scope = rememberCoroutineScope()
    var confirmDelete by remember { mutableStateOf(false) }
    val volume = detail.exercises.sumOf { ex ->
        ex.sets.filter { !it.isWarmup }.sumOf { it.weightKg * it.reps }
    }
    LazyColumn(
        modifier = Modifier.fillMaxSize().statusBarsPadding(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            Column {
                TextButton(onClick = { vm.closeDetail() }) { Text("← Назад к истории") }
                Text(detail.workout.title.ifBlank { "Тренировка" }, style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold)
                Text(
                    "${formatDateTime(detail.workout.date)} · ${workoutTypeLabel(detail.workout.type)} · " +
                        (detail.workout.durationMin?.let { "$it мин" } ?: "длительность не указана"),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
        items(detail.exercises, key = { it.exercise.id }) { ex ->
            Card(Modifier.fillMaxWidth()) {
                Column(Modifier.padding(12.dp)) {
                    Text(ex.exercise.name, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
                    Text(ex.exercise.muscleGroup, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    ex.sets.forEach { s ->
                        Text(
                            "${s.setNumber}. ${formatGrams(s.weightKg)} кг × ${s.reps}" + if (s.isWarmup) " (разминка)" else "",
                            style = MaterialTheme.typography.bodyMedium,
                            modifier = Modifier.padding(top = 2.dp)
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
                    Text("Тоннаж без разминки", style = MaterialTheme.typography.labelMedium)
                    Text("${formatKcal(volume)} кг", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
                    val duration = detail.workout.durationMin
                    if (latestWeightKg != null && duration != null && duration > 0) {
                        Spacer(Modifier.height(6.dp))
                        Text("Сожжено на тренировке", style = MaterialTheme.typography.labelMedium)
                        Text(
                            "≈ ${formatKcal(DailyEnergyCalculator.workoutKcal(detail.workout.type, duration, latestWeightKg))} ккал",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.SemiBold
                        )
                        Text(
                            "Оценка по типу «${workoutTypeLabel(detail.workout.type)}», $duration мин, вес ${formatKg(latestWeightKg)} кг",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    } else {
                        Spacer(Modifier.height(4.dp))
                        Text(
                            "Укажите длительность в минутах и текущий вес в профиле, чтобы рассчитать калории тренировки.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }
        }
        if (detail.workout.notes.isNotBlank()) {
            item { Text(detail.workout.notes, style = MaterialTheme.typography.bodyMedium) }
        }
        item {
            OutlinedButton(onClick = { confirmDelete = true }, modifier = Modifier.fillMaxWidth()) {
                Text("Удалить тренировку", color = MaterialTheme.colorScheme.error)
            }
        }
    }
    if (confirmDelete) {
        ConfirmDialog(
            title = "Удалить тренировку?",
            text = "«${detail.workout.title.ifBlank { "Тренировка" }}» и все её подходы будут удалены.",
            onConfirm = {
                confirmDelete = false
                scope.launch { vm.deleteWorkout(detail.workout.id) }
            },
            onDismiss = { confirmDelete = false }
        )
    }
}

@Composable
fun ExerciseCatalogScreen(vm: WorkoutViewModel, onBack: () -> Unit) {
    val state by vm.state.collectAsStateWithLifecycle()
    val scope = rememberCoroutineScope()
    var name by remember { mutableStateOf("") }
    var group by remember { mutableStateOf("") }
    var equipment by remember { mutableStateOf("") }
    var deleting by remember { mutableStateOf<Exercise?>(null) }
    var creating by remember { mutableStateOf(false) }

    BackScaffold(title = "Справочник упражнений", onBack = onBack) { padding ->
        LazyColumn(
            modifier = Modifier.padding(padding).fillMaxSize(),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            item {
                Card(Modifier.fillMaxWidth()) {
                    Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        SectionTitle("Своё упражнение")
                        LabeledField(name, { name = it }, "Название", Modifier.fillMaxWidth())
                        LabeledField(group, { group = it }, "Группа мышц", Modifier.fillMaxWidth())
                        LabeledField(equipment, { equipment = it }, "Снаряд", Modifier.fillMaxWidth())
                        Button(
                            onClick = {
                                if (!creating) {
                                    creating = true
                                    scope.launch {
                                        vm.createExercise(name, group, equipment)
                                        creating = false
                                        name = ""
                                        group = ""
                                        equipment = ""
                                    }
                                }
                            },
                            enabled = !creating,
                            modifier = Modifier.fillMaxWidth()
                        ) { Text("Добавить упражнение") }
                    }
                }
            }
            items(state.exercises, key = { it.id }) { ex ->
                Card(Modifier.fillMaxWidth()) {
                    Row(Modifier.padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f)) {
                            Text(ex.name, style = MaterialTheme.typography.bodyLarge, fontWeight = FontWeight.Medium)
                            Text(
                                "${ex.muscleGroup} · ${ex.equipment} · ${if (ex.isDefault) "встроенное" else "своё"}",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        IconButton(onClick = { deleting = ex }) {
                            Icon(Icons.Default.Delete, contentDescription = "Удалить упражнение")
                        }
                    }
                }
            }
        }
    }

    deleting?.let { ex ->
        ConfirmDialog(
            title = "Удалить упражнение?",
            text = "«${ex.name}» можно удалить, только если оно ещё не используется в тренировках.",
            onConfirm = {
                deleting = null
                scope.launch { vm.deleteExercise(ex.id) }
            },
            onDismiss = { deleting = null }
        )
    }
}
