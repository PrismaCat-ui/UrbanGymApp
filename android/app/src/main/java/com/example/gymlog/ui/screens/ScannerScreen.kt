package com.example.gymlog.ui.screens

import android.Manifest
import android.content.pm.PackageManager
import android.os.SystemClock
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.camera.core.CameraControl
import androidx.camera.core.CameraSelector
import androidx.camera.core.ImageAnalysis
import androidx.camera.core.Preview
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.camera.view.PreviewView
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.example.gymlog.data.model.Meal
import com.example.gymlog.domain.calculations.InputParser
import com.example.gymlog.domain.calculations.PortionCalculator
import com.example.gymlog.domain.calculations.PortionNutrition
import com.example.gymlog.domain.code.Gtin
import com.example.gymlog.scanner.BarcodeAnalyzer
import com.example.gymlog.scanner.ImageCodeDecoder
import com.example.gymlog.ui.components.BackScaffold
import com.example.gymlog.ui.components.LabeledField
import com.example.gymlog.ui.components.MacroInline
import com.example.gymlog.ui.components.SectionTitle
import com.example.gymlog.ui.util.formatGrams
import com.example.gymlog.ui.util.formatKcal
import com.example.gymlog.ui.viewmodel.CodeResult
import com.example.gymlog.ui.viewmodel.DiaryViewModel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.time.LocalDate
import java.util.concurrent.Executors

@Composable
fun ScannerScreen(
    vm: DiaryViewModel,
    date: String,
    meal: Meal,
    onBack: () -> Unit,
    onLabel: (String) -> Unit,
    onLogged: () -> Unit
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val scope = rememberCoroutineScope()
    val executor = remember { Executors.newSingleThreadExecutor() }

    var hasPermission by remember {
        mutableStateOf(
            ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED
        )
    }
    var requested by rememberSaveable { mutableStateOf(false) }
    val permissionLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        hasPermission = granted
        if (!granted) vm.postMessage("Камера не разрешена — введите код вручную")
    }
    LaunchedEffect(Unit) {
        if (!hasPermission && !requested) {
            requested = true
            permissionLauncher.launch(Manifest.permission.CAMERA)
        }
    }

    var cameraProvider by remember { mutableStateOf<ProcessCameraProvider?>(null) }
    var cameraControl by remember { mutableStateOf<CameraControl?>(null) }
    var torchOn by remember { mutableStateOf(false) }
    var detected by remember { mutableStateOf<String?>(null) }
    var processing by remember { mutableStateOf(false) }
    var lookupInProgress by remember { mutableStateOf(false) }
    var lastCode by remember { mutableStateOf("") }
    var lastTime by remember { mutableStateOf(0L) }
    var result by remember { mutableStateOf<CodeResult?>(null) }
    var manualOpen by rememberSaveable { mutableStateOf(false) }
    var manualText by rememberSaveable { mutableStateOf("") }
    var amountText by rememberSaveable { mutableStateOf("100") }
    var mealKey by rememberSaveable { mutableStateOf(meal.key) }
    var saving by remember { mutableStateOf(false) }
    val today = LocalDate.parse(date)

    DisposableEffect(Unit) {
        onDispose {
            cameraProvider?.unbindAll()
            executor.shutdown()
        }
    }

    fun submit(raw: String) {
        val now = SystemClock.elapsedRealtime()
        if (processing) return
        if (raw == lastCode && now - lastTime < 2000L) return
        lastCode = raw
        lastTime = now
        processing = true
        lookupInProgress = true
        scope.launch {
            val res = try {
                vm.resolveCode(raw)
            } catch (e: Exception) {
                CodeResult.Error("Не удалось проверить код. Попробуйте ещё раз или введите КБЖУ с этикетки.")
            }
            when (res) {
                is CodeResult.Error -> vm.postMessage(res.message)
                is CodeResult.Found -> {
                    result = res
                    amountText = "100"
                }
                is CodeResult.NotFound -> result = res
                is CodeResult.NetworkError -> result = res
            }
            processing = false
            lookupInProgress = false
        }
    }

    val imagePicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) {
            scope.launch {
                val text = withContext(Dispatchers.IO) { ImageCodeDecoder.decode(context, uri) }
                if (text.isNullOrBlank()) {
                    vm.postMessage("На изображении не найден QR-код или штрихкод")
                } else {
                    result = null
                    manualOpen = false
                    submit(text)
                }
            }
        }
    }

    LaunchedEffect(detected) {
        val code = detected
        if (code != null) {
            if (result == null) submit(code)
            detected = null
        }
    }

    LaunchedEffect(result, manualOpen) {
        if (result != null || manualOpen) {
            cameraProvider?.unbindAll()
            cameraControl = null
            torchOn = false
        }
    }

    LaunchedEffect(torchOn, cameraControl) {
        cameraControl?.enableTorch(torchOn)
    }

    BackScaffold(title = "Сканер кода", onBack = onBack) { padding ->
        Column(Modifier.padding(padding).fillMaxSize()) {
            val res = result
            if (res == null && manualOpen) {
                Column(
                    Modifier.fillMaxWidth().weight(1f).verticalScroll(rememberScrollState()).padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Text("Ввод кода вручную", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
                    Text(
                        "Введите 8–14 цифр штрихкода или GTIN из QR-кода. Код проверяется по контрольной цифре, ищется в локальной базе, а при отсутствии — в Open Food Facts в интернете.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    LabeledField(
                        value = manualText,
                        onValueChange = { manualText = it.filter { ch -> ch.isDigit() || ch.isWhitespace() } },
                        label = "Код товара",
                        keyboardType = KeyboardType.Number,
                        modifier = Modifier.fillMaxWidth()
                    )
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Button(
                            onClick = {
                                val code = manualText.trim()
                                if (code.isNotBlank()) {
                                    manualOpen = false
                                    result = null
                                    submit(code)
                                } else {
                                    vm.postMessage("Введите код товара")
                                }
                            },
                            modifier = Modifier.weight(1f)
                        ) { Text("Проверить") }
                        OutlinedButton(onClick = { manualOpen = false }, modifier = Modifier.weight(1f)) {
                            Text("Отмена")
                        }
                    }
                }
            } else if (res == null) {
                Box(
                    Modifier.fillMaxWidth().weight(1f).background(Color.Black),
                    contentAlignment = Alignment.Center
                ) {
                    if (hasPermission) {
                        AndroidView(
                            modifier = Modifier.fillMaxSize(),
                            factory = { ctx ->
                                val previewView = PreviewView(ctx).apply {
                                    scaleType = PreviewView.ScaleType.FILL_CENTER
                                }
                                val future = ProcessCameraProvider.getInstance(ctx)
                                future.addListener({
                                    try {
                                        val provider = future.get()
                                        cameraProvider = provider
                                        val preview = Preview.Builder().build()
                                        preview.setSurfaceProvider(previewView.surfaceProvider)
                                        val analysis = ImageAnalysis.Builder()
                                            .setBackpressureStrategy(ImageAnalysis.STRATEGY_KEEP_ONLY_LATEST)
                                            .build()
                                        analysis.setAnalyzer(executor, BarcodeAnalyzer { text ->
                                            previewView.post { detected = text }
                                        })
                                        provider.unbindAll()
                                        val camera = provider.bindToLifecycle(
                                            lifecycleOwner,
                                            CameraSelector.DEFAULT_BACK_CAMERA,
                                            preview,
                                            analysis
                                        )
                                        cameraControl = camera.cameraControl
                                    } catch (e: Exception) {
                                        vm.postMessage("Камера недоступна: введите код вручную")
                                    }
                                }, ContextCompat.getMainExecutor(ctx))
                                previewView
                            }
                        )
                        Box(
                            Modifier
                                .align(Alignment.Center)
                                .width(270.dp)
                                .height(180.dp)
                                .border(2.dp, Color.White, RoundedCornerShape(16.dp))
                        )
                        Text(
                            "Наведите на штрихкод или QR-код",
                            color = Color.White,
                            modifier = Modifier.align(Alignment.BottomCenter).padding(16.dp),
                            textAlign = TextAlign.Center
                        )
                    } else {
                        Column(
                            Modifier.padding(24.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Text(
                                "Камера не разрешена",
                                color = Color.White,
                                style = MaterialTheme.typography.titleMedium
                            )
                            Text(
                                "Камера нужна только чтобы прочитать штрихкод или QR-код. Кадры никуда не отправляются и не сохраняются.",
                                color = Color.White,
                                style = MaterialTheme.typography.bodySmall,
                                textAlign = TextAlign.Center
                            )
                            Button(onClick = { permissionLauncher.launch(Manifest.permission.CAMERA) }) {
                                Text("Разрешить камеру")
                            }
                        }
                    }
                    if (lookupInProgress) {
                        Box(
                            Modifier.fillMaxSize().background(Color.Black.copy(alpha = 0.6f)),
                            contentAlignment = Alignment.Center
                        ) {
                            Column(
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                CircularProgressIndicator(color = Color.White)
                                Text(
                                    "Ищем товар в локальной базе и в интернете…",
                                    color = Color.White,
                                    style = MaterialTheme.typography.bodyMedium,
                                    textAlign = TextAlign.Center,
                                    modifier = Modifier.padding(horizontal = 24.dp)
                                )
                            }
                        }
                    }
                }
                Row(
                    Modifier.fillMaxWidth().padding(start = 16.dp, end = 16.dp, top = 12.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    OutlinedButton(onClick = { manualOpen = true }, modifier = Modifier.weight(1f)) {
                        Text("Вручную")
                    }
                    OutlinedButton(
                        onClick = { imagePicker.launch(arrayOf("image/*")) },
                        modifier = Modifier.weight(1f)
                    ) {
                        Text("QR из файла")
                    }
                }
                if (hasPermission) {
                    Row(
                        Modifier.fillMaxWidth().padding(start = 16.dp, end = 16.dp, top = 4.dp),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        // Фонарик доступен только при активном превью.
                        OutlinedButton(onClick = { torchOn = !torchOn }, modifier = Modifier.weight(1f)) {
                            Text(if (torchOn) "Выключить фонарик" else "Фонарик")
                        }
                    }
                }
                Text(
                    "Поддерживаются EAN-13, EAN-8, UPC-A, UPC-E, Code 128, ITF-14 и QR-код. Можно навести камеру, ввести код вручную или выбрать QR/штрихкод из изображения. Незнакомый код ищется в Open Food Facts в интернете.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp)
                )
            } else {
                Column(
                    Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    when (res) {
                        is CodeResult.Found -> {
                            val food = res.food
                            Card(Modifier.fillMaxWidth()) {
                                Column(Modifier.padding(14.dp)) {
                                    Text(
                                        if (res.fromInternet) "Товар найден в интернете" else "Товар найден",
                                        style = MaterialTheme.typography.labelMedium,
                                        color = MaterialTheme.colorScheme.primary
                                    )
                                    Text(food.name, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
                                    val sub = buildString {
                                        if (food.brand.isNotBlank()) append(food.brand).append(" · ")
                                        append("код ${res.gtin14}")
                                    }
                                    Text(sub, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                    Spacer(Modifier.height(6.dp))
                                    Text(
                                        "На 100 ${if (food.basis == "ml") "мл" else "г"}: ≈ ${formatKcal(food.kcalPer100g)} ккал",
                                        style = MaterialTheme.typography.titleSmall,
                                        fontWeight = FontWeight.SemiBold
                                    )
                                    MacroInline(
                                        kcal = formatKcal(food.kcalPer100g),
                                        protein = formatGrams(food.proteinPer100g),
                                        fat = formatGrams(food.fatPer100g),
                                        carbs = formatGrams(food.carbsPer100g)
                                    )
                                    val gs1Country = Gtin.registrationCountry(food.barcode ?: res.gtin14)
                                    if (gs1Country != null) {
                                        Spacer(Modifier.height(4.dp))
                                        Text(
                                            "Штрихкод зарегистрирован (GS1): $gs1Country",
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                    if (food.origin.isNotBlank()) {
                                        Text(
                                            "Происхождение: ${food.origin}",
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurface
                                        )
                                    }
                                    if (food.ingredientsText.isNotBlank()) {
                                        Spacer(Modifier.height(4.dp))
                                        Text(
                                            "Состав: ${food.ingredientsText}",
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurface
                                        )
                                    }
                                    Spacer(Modifier.height(4.dp))
                                    Text(
                                        "Источник: ${food.sourceLabel()}" + if (food.isVerified) " · проверено" else "",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                    if (res.fromInternet) {
                                        Text(
                                            "Данные сохранены в локальную базу и будут доступны офлайн.",
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                }
                            }
                            val unit = if (food.basis == "ml") "мл" else "г"
                            val parsed = InputParser.parseDecimal(amountText)
                            val factor = if (food.basis == "ml") (food.densityGPerMl ?: 1.0) else 1.0
                            val grams = parsed?.times(factor)
                            val preview: PortionNutrition? = if (grams != null && grams > 0.0) {
                                runCatching { PortionCalculator.forGrams(grams, food.nutrientsPerGram()) }.getOrNull()
                            } else null
                            LabeledField(
                                value = amountText,
                                onValueChange = { amountText = it.filter { ch -> ch.isDigit() || ch == ',' || ch == '.' } },
                                label = "Съедено, $unit",
                                keyboardType = KeyboardType.Decimal,
                                modifier = Modifier.fillMaxWidth()
                            )
                            SectionTitle("Приём пищи")
                            Row(
                                Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Meal.entries.forEach { m ->
                                    FilterChip(selected = m.key == mealKey, onClick = { mealKey = m.key }, label = { Text(m.label) })
                                }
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
                                            "Белки ${formatGrams(preview.proteinG)} г · Жиры ${formatGrams(preview.fatG)} г · Углеводы ${formatGrams(preview.carbsG)} г",
                                            style = MaterialTheme.typography.bodyMedium
                                        )
                                    } else {
                                        Text("Введите количество больше 0", color = MaterialTheme.colorScheme.error)
                                    }
                                }
                            }
                            if (food.basis == "ml" && food.densityGPerMl == null) {
                                Text("Плотность не указана: 1 мл ≈ 1 г, точность средняя.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                            Button(
                                onClick = {
                                    val amount = InputParser.parseDecimal(amountText) ?: return@Button
                                    saving = true
                                    scope.launch {
                                        val ok = vm.logFood(food, amount, Meal.fromKey(mealKey), today, "barcode", "high")
                                        saving = false
                                        if (ok) onLogged()
                                    }
                                },
                                enabled = preview != null && !saving,
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Text(if (saving) "Сохранение..." else "Записать в дневник")
                            }
                            OutlinedButton(
                                onClick = {
                                    result = null
                                    amountText = "100"
                                    detected = null
                                },
                                modifier = Modifier.fillMaxWidth()
                            ) { Text("Сканировать снова") }
                        }
                        is CodeResult.NotFound -> {
                            Card(
                                Modifier.fillMaxWidth(),
                                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.secondaryContainer)
                            ) {
                                Column(Modifier.padding(14.dp)) {
                                    Text("Товар не найден", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
                                    Text(
                                        "Код ${res.gtin14} не найден ни в локальной базе, ни в Open Food Facts. Введите КБЖУ с этикетки — продукт сохранится вместе с кодом и сразу откроется ввод граммов.",
                                        style = MaterialTheme.typography.bodySmall
                                    )
                                }
                            }
                            Button(onClick = { onLabel(res.gtin14) }, modifier = Modifier.fillMaxWidth()) {
                                Text("Ввести КБЖУ с этикетки")
                            }
                            OutlinedButton(
                                onClick = {
                                    result = null
                                    manualOpen = true
                                },
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Text("Ввести код вручную")
                            }
                            OutlinedButton(
                                onClick = {
                                    result = null
                                    detected = null
                                },
                                modifier = Modifier.fillMaxWidth()
                            ) { Text("Сканировать снова") }
                        }
                        is CodeResult.NetworkError -> {
                            Card(
                                Modifier.fillMaxWidth(),
                                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.secondaryContainer)
                            ) {
                                Column(Modifier.padding(14.dp)) {
                                    Text("Не удалось проверить товар онлайн", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
                                    Text(res.message, style = MaterialTheme.typography.bodySmall)
                                    if (res.gtin14.isNotBlank()) {
                                        Text(
                                            "Код: ${res.gtin14}. Можно повторить поиск, ввести КБЖУ с этикетки или работать офлайн.",
                                            style = MaterialTheme.typography.bodySmall
                                        )
                                    }
                                }
                            }
                            Button(
                                onClick = {
                                    lastCode = ""
                                    result = null
                                    submit(res.retryRaw)
                                },
                                modifier = Modifier.fillMaxWidth()
                            ) { Text("Повторить поиск") }
                            if (res.gtin14.isNotBlank()) {
                                OutlinedButton(onClick = { onLabel(res.gtin14) }, modifier = Modifier.fillMaxWidth()) {
                                    Text("Ввести КБЖУ с этикетки")
                                }
                            }
                            OutlinedButton(
                                onClick = {
                                    result = null
                                    manualOpen = true
                                },
                                modifier = Modifier.fillMaxWidth()
                            ) { Text("Ввести код вручную") }
                            OutlinedButton(
                                onClick = {
                                    result = null
                                    detected = null
                                },
                                modifier = Modifier.fillMaxWidth()
                            ) { Text("Сканировать снова") }
                        }
                        is CodeResult.Error -> {
                            Text(res.message, style = MaterialTheme.typography.bodyMedium)
                            Button(onClick = { result = null }, modifier = Modifier.fillMaxWidth()) { Text("Сканировать снова") }
                        }
                    }
                }
            }
        }
    }
}
