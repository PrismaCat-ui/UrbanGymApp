package com.example.gymlog.ui.screens

import android.app.DatePickerDialog
import android.content.Context
import android.net.Uri
import android.provider.OpenableColumns
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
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
import com.example.gymlog.data.model.ActivityLevel
import com.example.gymlog.data.model.Goal
import com.example.gymlog.data.model.Sex
import com.example.gymlog.data.model.UserProfile
import com.example.gymlog.data.repository.BackupRepository
import com.example.gymlog.domain.calculations.HealthCalculator
import com.example.gymlog.domain.calculations.InputParser
import com.example.gymlog.ui.components.DropdownField
import com.example.gymlog.ui.components.LabeledField
import com.example.gymlog.ui.components.SectionTitle
import com.example.gymlog.ui.util.formatDate
import com.example.gymlog.ui.util.formatDateTime
import com.example.gymlog.ui.util.formatGrams
import com.example.gymlog.ui.util.toEpochMillis
import com.example.gymlog.ui.util.toLocalDate
import com.example.gymlog.ui.viewmodel.BackupViewModel
import com.example.gymlog.ui.viewmodel.ProfileViewModel
import kotlinx.coroutines.launch
import java.time.LocalDate
import java.util.Calendar

@Composable
fun ProfileTab(
    vm: ProfileViewModel,
    backupVm: BackupViewModel,
    onOpenCatalog: () -> Unit
) {
    val state by vm.state.collectAsStateWithLifecycle()
    val backupState by backupVm.state.collectAsStateWithLifecycle()
    val context = LocalContext.current

    val createLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.CreateDocument("application/zip")
    ) { uri -> if (uri != null) backupVm.export(uri) }
    val openLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.OpenDocument()
    ) { uri -> if (uri != null) backupVm.prepareImport(uri, queryDisplayName(context, uri)) }

    if (!state.loaded) {
        Box(Modifier.fillMaxSize().statusBarsPadding(), contentAlignment = Alignment.Center) {
            CircularProgressIndicator()
        }
        return
    }

    val profile = state.profile

    Column(
        Modifier.fillMaxSize().statusBarsPadding().verticalScroll(rememberScrollState()).padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Column {
            Text("Профиль", style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold)
            Text(
                "Исходные данные для ИМТ, состава тела, BMR, TDEE и целей по БЖУ",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }

        if (profile == null) {
            Card(
                Modifier.fillMaxWidth(),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.secondaryContainer)
            ) {
                Text(
                    "Профиль ещё не заполнен. Заполните поля ниже и нажмите «Сохранить профиль» — без них нормы калорий не считаются.",
                    modifier = Modifier.padding(14.dp),
                    style = MaterialTheme.typography.bodyMedium
                )
            }
        }

        ProfileForm(vm, profile, state.measurements.firstOrNull()?.weightKg ?: profile?.weightKg)

        Card(Modifier.fillMaxWidth()) {
            Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                SectionTitle("Данные и резервные копии")
                Text(
                    "Профиль, замеры, тренировки, продукты и дневник хранятся только на этом устройстве и не отправляются в интернет. При сканировании незнакомого кода в интернет уходит только сам код товара (запрос в Open Food Facts). При удалении приложения данные пропадут, если нет копии. Файл не зашифрован — храните его в надёжном месте.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Text(
                    backupState.lastBackupAt.takeIf { it > 0L }?.let { "Последняя копия: ${formatDateTime(it)}" }
                        ?: "Копия ещё не создавалась",
                    style = MaterialTheme.typography.bodySmall,
                    fontWeight = FontWeight.Medium
                )
                if (backupState.busy) {
                    LinearProgressIndicator(Modifier.fillMaxWidth())
                }
                Button(
                    onClick = { createLauncher.launch(BackupRepository.suggestedFileName()) },
                    enabled = !backupState.busy,
                    modifier = Modifier.fillMaxWidth()
                ) { Text("Экспорт полной резервной копии") }
                OutlinedButton(
                    onClick = { openLauncher.launch(arrayOf("*/*")) },
                    enabled = !backupState.busy,
                    modifier = Modifier.fillMaxWidth()
                ) { Text("Импорт из файла") }
                Text(
                    "Экспорт создаёт ZIP (manifest.json + data.json): профиль, замеры, тренировки, продукты, блюда и дневник. Импорт проверяет контрольную сумму и заменяет текущие данные только после подтверждения.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                OutlinedButton(onClick = onOpenCatalog, modifier = Modifier.fillMaxWidth()) {
                    Text("Справочник упражнений")
                }
            }
        }

        Card(Modifier.fillMaxWidth()) {
            Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                SectionTitle("Сканер кодов: как проверить")
                Text(
                    "Камера используется только для чтения штрихкода или QR-кода, кадры не сохраняются. Если товара нет в локальной базе, приложение запрашивает его КБЖУ в Open Food Facts по коду товара (нужен интернет). Найденный продукт сохраняется локально и дальше доступен офлайн.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Text(
                    "Демо-коды из локальной базы:",
                    style = MaterialTheme.typography.bodySmall
                )
                Text(
                    "4601234567893 — Творог 5% «Демо»\n" +
                        "4601234567909 — Молоко 2.5% «Демо»\n" +
                        "4601234567916 — Овсяные хлопья «Демо»\n" +
                        "4601234567930 — Протеиновый батончик «Демо»",
                    style = MaterialTheme.typography.bodySmall,
                    fontWeight = FontWeight.Medium
                )
                Text(
                    "Пример реального товара для проверки онлайн-поиска (Open Food Facts): 3017620422003 — Nutella. Если кода нет и в интернете, приложение предложит ввести КБЖУ с этикетки.",
                    style = MaterialTheme.typography.bodySmall
                )
                Text(
                    "Формулы: ИМТ = вес / рост²; BMR по Миффлину — Сан Жеору; TDEE = BMR × активность; цель: похудение −15%, поддержание 0, набор +10%. Расчёты носят информационный характер.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }

    val pending = backupState.pending
    if (pending != null) {
        AlertDialog(
            onDismissRequest = { backupVm.cancelImport() },
            title = { Text("Импорт из файла") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Text(pending.fileName, fontWeight = FontWeight.SemiBold)
                    Text("Дата копии: ${BackupRepository.formatExportedAt(pending.exportedAt)}", style = MaterialTheme.typography.bodySmall)
                    Spacer(Modifier.height(6.dp))
                    Text("Профиль: ${pending.counts["user_profile"] ?: 0}")
                    Text("Упражнений: ${pending.counts["exercises"] ?: 0}")
                    Text("Тренировок: ${pending.counts["workouts"] ?: 0}")
                    Text("Замеров тела: ${pending.counts["body_measurements"] ?: 0}")
                    Text("Продуктов: ${pending.counts["foods"] ?: 0}")
                    Text("Блюд: ${pending.counts["recipes"] ?: 0}")
                    Text("Записей дневника: ${pending.counts["diary_entries"] ?: 0}")
                    Spacer(Modifier.height(6.dp))
                    Text("Всего записей: ${pending.totalEntries}", style = MaterialTheme.typography.bodySmall)
                    Spacer(Modifier.height(6.dp))
                    Text(
                        "Текущие данные будут заменены данными из файла. Действие нельзя отменить.",
                        color = MaterialTheme.colorScheme.error,
                        style = MaterialTheme.typography.bodySmall
                    )
                }
            },
            confirmButton = {
                Button(onClick = { backupVm.confirmImport() }) { Text("Импортировать") }
            },
            dismissButton = {
                TextButton(onClick = { backupVm.cancelImport() }) { Text("Отмена") }
            }
        )
    }
}

@Composable
private fun ProfileForm(vm: ProfileViewModel, profile: UserProfile?, initialWeightKg: Double?) {
    val scope = rememberCoroutineScope()
    val context = LocalContext.current
    val key = profile?.updatedAt ?: 0L
    var sexKey by rememberSaveable(key) { mutableStateOf(profile?.sex?.key ?: "male") }
    var birthMillis by rememberSaveable(key) { mutableStateOf(profile?.birthDate ?: LocalDate.of(1995, 1, 1).toEpochMillis()) }
    var heightText by rememberSaveable(key) { mutableStateOf(profile?.heightCm?.let { formatGrams(it) } ?: "") }
    var weightText by rememberSaveable(key) {
        mutableStateOf(
            (initialWeightKg ?: profile?.weightKg)?.let { formatGrams(it) } ?: ""
        )
    }
    var activityKey by rememberSaveable(key) { mutableStateOf(profile?.activity?.key ?: "moderate") }
    var goalKey by rememberSaveable(key) { mutableStateOf(profile?.goal?.key ?: "maintain") }
    var targetText by rememberSaveable(key) { mutableStateOf(profile?.targetWeightKg?.let { formatGrams(it) } ?: "") }
    var saving by remember { mutableStateOf(false) }

    Card(Modifier.fillMaxWidth()) {
        Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            SectionTitle(if (profile == null) "Заполнить профиль" else "Мои данные")
            Text("Пол для расчётов", style = MaterialTheme.typography.bodyMedium)
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                FilterChip(selected = sexKey == "male", onClick = { sexKey = "male" }, label = { Text("Мужской") })
                FilterChip(selected = sexKey == "female", onClick = { sexKey = "female" }, label = { Text("Женский") })
            }
            OutlinedButton(
                onClick = {
                    val cal = Calendar.getInstance().apply { timeInMillis = birthMillis }
                    DatePickerDialog(
                        context,
                        { _, year, month, day -> birthMillis = LocalDate.of(year, month + 1, day).toEpochMillis() },
                        cal.get(Calendar.YEAR),
                        cal.get(Calendar.MONTH),
                        cal.get(Calendar.DAY_OF_MONTH)
                    ).show()
                },
                modifier = Modifier.fillMaxWidth()
            ) { Text("Дата рождения: ${formatDate(birthMillis)}") }

            LabeledField(
                value = heightText,
                onValueChange = { heightText = it.filter { ch -> ch.isDigit() || ch == ',' || ch == '.' } },
                label = "Рост, см *",
                keyboardType = KeyboardType.Decimal,
                modifier = Modifier.fillMaxWidth()
            )
            LabeledField(
                value = weightText,
                onValueChange = { weightText = it.filter { ch -> ch.isDigit() || ch == ',' || ch == '.' } },
                label = "Текущий вес, кг *",
                keyboardType = KeyboardType.Decimal,
                supportingText = "Используется для расчёта BMR, шагов и калорий тренировок; сохраняется как замер веса",
                modifier = Modifier.fillMaxWidth()
            )
            val activities = ActivityLevel.entries
            DropdownField(
                label = "Уровень активности",
                selectedLabel = ActivityLevel.fromKey(activityKey).label,
                options = activities.map { it.label },
                onSelect = { i -> activityKey = activities[i].key },
                modifier = Modifier.fillMaxWidth()
            )
            val goals = Goal.entries
            DropdownField(
                label = "Цель",
                selectedLabel = Goal.fromKey(goalKey).label,
                options = goals.map { it.label },
                onSelect = { i -> goalKey = goals[i].key },
                modifier = Modifier.fillMaxWidth()
            )
            LabeledField(
                value = targetText,
                onValueChange = { targetText = it.filter { ch -> ch.isDigit() || ch == ',' || ch == '.' } },
                label = "Целевой вес, кг (необязательно)",
                keyboardType = KeyboardType.Decimal,
                modifier = Modifier.fillMaxWidth()
            )
            Button(
                onClick = {
                    val height = InputParser.parseDecimal(heightText)
                    if (height == null || height !in 100.0..250.0) {
                        vm.postMessage("Рост: допустимо 100–250 см")
                        return@Button
                    }
                    val birth = birthMillis.toLocalDate()
                    val today = LocalDate.now()
                    if (birth.isAfter(today) || HealthCalculator.ageOn(birth, today) > 120) {
                        vm.postMessage("Проверьте дату рождения")
                        return@Button
                    }
                    val weight = InputParser.parseDecimal(weightText)
                    if (weight == null || weight !in 20.0..350.0) {
                        vm.postMessage("Текущий вес: допустимо 20–350 кг")
                        return@Button
                    }
                    val target = if (targetText.isBlank()) null else InputParser.parseDecimal(targetText)
                    if (targetText.isNotBlank() && (target == null || target !in 20.0..350.0)) {
                        vm.postMessage("Целевой вес: допустимо 20–350 кг")
                        return@Button
                    }
                    saving = true
                    scope.launch {
                        vm.saveProfile(
                            UserProfile(
                                sex = Sex.fromKey(sexKey),
                                birthDate = birthMillis,
                                heightCm = height,
                                activity = ActivityLevel.fromKey(activityKey),
                                goal = Goal.fromKey(goalKey),
                                targetWeightKg = target,
                                updatedAt = System.currentTimeMillis(),
                                weightKg = weight
                            ),
                            weightKg = weight
                        )
                        saving = false
                    }
                },
                enabled = !saving,
                modifier = Modifier.fillMaxWidth()
            ) { Text(if (saving) "Сохранение..." else "Сохранить профиль") }
        }
    }
}

private fun queryDisplayName(context: Context, uri: Uri): String {
    return try {
        context.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { c ->
            if (c.moveToFirst()) c.getString(0) else null
        } ?: uri.lastPathSegment ?: "backup.gymlog.zip"
    } catch (e: Exception) {
        uri.lastPathSegment ?: "backup.gymlog.zip"
    }
}
