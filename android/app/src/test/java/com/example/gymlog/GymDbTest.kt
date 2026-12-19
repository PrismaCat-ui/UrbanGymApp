package com.example.gymlog

import android.content.Context
import android.net.Uri
import androidx.test.core.app.ApplicationProvider
import com.example.gymlog.data.db.GymDbHelper
import com.example.gymlog.data.model.ActivityLevel
import com.example.gymlog.data.model.BodyMeasurement
import com.example.gymlog.data.model.DiaryEntryDraft
import com.example.gymlog.data.model.Food
import com.example.gymlog.data.model.Goal
import com.example.gymlog.data.model.Meal
import com.example.gymlog.data.model.Recipe
import com.example.gymlog.data.model.Sex
import com.example.gymlog.data.model.UserProfile
import com.example.gymlog.data.model.WorkoutDraft
import com.example.gymlog.data.model.WorkoutExerciseDraft
import com.example.gymlog.data.model.WorkoutSetDraft
import com.example.gymlog.data.repository.BackupRepository
import com.example.gymlog.data.repository.ExportResult
import com.example.gymlog.data.repository.FoodRepository
import com.example.gymlog.data.repository.ImportPrepareResult
import com.example.gymlog.data.repository.ImportResult
import com.example.gymlog.data.repository.ProfileRepository
import com.example.gymlog.data.repository.StepRepository
import com.example.gymlog.data.repository.WorkoutRepository
import kotlinx.coroutines.runBlocking
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.File

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class GymDbTest {

    private lateinit var context: Context
    private lateinit var helper: GymDbHelper
    private lateinit var foods: FoodRepository
    private lateinit var profiles: ProfileRepository
    private lateinit var workouts: WorkoutRepository
    private lateinit var steps: StepRepository

    @Before
    fun setUp() {
        context = ApplicationProvider.getApplicationContext()
        helper = GymDbHelper.get(context)
        foods = FoodRepository(helper)
        profiles = ProfileRepository(helper)
        workouts = WorkoutRepository(helper)
        steps = StepRepository(helper)
        runBlocking { clearUserData() }
    }

    private fun clearUserData() {
        val db = helper.writableDatabase
        db.beginTransaction()
        try {
            db.execSQL("DELETE FROM diary_entries")
            db.execSQL("DELETE FROM recipe_items")
            db.execSQL("DELETE FROM recipes")
            db.execSQL("DELETE FROM foods WHERE is_verified = 0")
            db.execSQL("DELETE FROM workout_sets")
            db.execSQL("DELETE FROM workout_exercises")
            db.execSQL("DELETE FROM workouts")
            db.execSQL("DELETE FROM body_measurements")
            db.execSQL("DELETE FROM user_profile")
            db.execSQL("DELETE FROM daily_steps")
            db.execSQL("DELETE FROM exercises WHERE is_default = 0")
            db.setTransactionSuccessful()
        } finally {
            db.endTransaction()
        }
    }

    @Test
    fun seedCreatesBase() = runBlocking {
        val ex = workouts.exercises()
        assertTrue(ex.size >= 8)
        val allFoods = foods.allFoods()
        assertTrue(allFoods.size >= 60)
        val cottage = foods.findByBarcode("04601234567893")
        assertNotNull(cottage)
        assertEquals("Творог 5% «Демо»", cottage!!.name)
        assertEquals(121.0, cottage.kcalPer100g, 0.001)
        assertEquals(16.0, cottage.proteinPer100g, 0.001)
        val egg = allFoods.first { it.name == "Яйцо куриное" }
        val portions = foods.portionsForFood(egg.id)
        assertEquals(1, portions.size)
        assertEquals(55.0, portions.first().grams, 0.001)
    }

    @Test
    fun barcodeDiaryFlow() = runBlocking {
        val food = foods.findByBarcode("04601234567893")!!
        val date = "2026-12-15"
        foods.insertDiaryEntry(
            DiaryEntryDraft(
                date = date, meal = Meal.LUNCH, foodId = food.id,
                amountG = 150.0, kcalPer100g = food.kcalPer100g,
                proteinPer100g = food.proteinPer100g, fatPer100g = food.fatPer100g,
                carbsPer100g = food.carbsPer100g, fiberPer100g = food.fiberPer100g,
                entryMethod = "barcode", confidence = "high"
            )
        )
        assertEquals(181.5, foods.dayTotals(date).kcal, 0.001)
        assertEquals(24.0, foods.dayTotals(date).proteinG, 0.001)
        val entries = foods.diaryForDate(date)
        assertEquals(1, entries.size)
        assertEquals("Творог 5% «Демо»", entries.first().name)
        assertEquals("barcode", entries.first().entryMethod)
        foods.updateDiaryAmount(entries.first().id, 200.0)
        assertEquals(242.0, foods.dayTotals(date).kcal, 0.001)

        // Снимок не меняется при изменении продукта в базе.
        foods.insertFood(
            food.copy(id = 0, barcode = null, name = "Творог 5% изменённый", kcalPer100g = 200.0)
        )
        assertEquals(242.0, foods.dayTotals(date).kcal, 0.001)

        foods.deleteDiaryEntry(entries.first().id)
        assertEquals(0.0, foods.dayTotals(date).kcal, 0.001)
    }

    @Test
    fun customFoodBarcodeConflictReturnsExisting() = runBlocking {
        val a = foods.insertFood(Food(name = "Мой продукт", barcode = "04601234567909", kcalPer100g = 50.0))
        val b = foods.insertFood(Food(name = "Другой продукт", barcode = "04601234567909", kcalPer100g = 60.0))
        assertEquals(a, b)
        assertNull(foods.findByBarcode("00000000000000"))
    }

    @Test
    fun recipeFlow() = runBlocking {
        val cottage = foods.findByBarcode("04601234567893")!!
        val egg = foods.allFoods().first { it.name == "Яйцо куриное" }
        val recipeId = foods.saveRecipe(
            Recipe(name = "Запеканка", cookedWeightG = 300.0, servings = 2),
            listOf(cottage.id to 200.0, egg.id to 55.0)
        )
        val details = foods.recipeDetails(recipeId)!!
        assertTrue(details.per100 != null)
        assertTrue(details.per100!!.usesCookedWeight)
        assertTrue(details.ingredients.size == 2)
        val per100 = details.per100!!
        val date = "2026-12-15"
        foods.insertDiaryEntry(
            DiaryEntryDraft(
                date = date, meal = Meal.BREAKFAST, recipeId = recipeId, amountG = 150.0,
                kcalPer100g = per100.kcal, proteinPer100g = per100.proteinG,
                fatPer100g = per100.fatG, carbsPer100g = per100.carbsG,
                fiberPer100g = per100.fiberG, entryMethod = "recipe",
                confidence = "high"
            )
        )
        val entries = foods.diaryForDate(date)
        assertEquals("Запеканка", entries.first().name)
        assertEquals(per100.kcal * 1.5, foods.dayTotals(date).kcal, 0.01)
        // Используемое блюдо удалить нельзя.
        assertFalse(foods.deleteRecipe(recipeId))
        foods.deleteDiaryEntry(entries.first().id)
        assertTrue(foods.deleteRecipe(recipeId))
        assertNull(foods.recipeDetails(recipeId))
    }

    @Test
    fun profileAndMeasurements() = runBlocking {
        val profile = UserProfile(
            sex = Sex.MALE,
            birthDate = 822830400000L,
            heightCm = 180.0,
            activity = ActivityLevel.MODERATE,
            goal = Goal.CUT,
            targetWeightKg = 78.0,
            updatedAt = 1L
        )
        profiles.saveProfile(profile)
        val loaded = profiles.getProfile()!!
        assertEquals(Sex.MALE, loaded.sex)
        assertEquals(180.0, loaded.heightCm, 0.001)
        assertEquals(Goal.CUT, loaded.goal)
        assertEquals(78.0, loaded.targetWeightKg!!, 0.001)

        val id = profiles.insertMeasurement(
            BodyMeasurement(
                measuredAt = 1_800_000_000_000L, weightKg = 85.0, bodyFatPct = 20.0,
                waistCm = 90.0, source = "scale", note = "утро, натощак"
            )
        )
        val latest = profiles.latestMeasurement()!!
        assertEquals(id, latest.id)
        assertEquals(85.0, latest.weightKg, 0.001)
        assertEquals(20.0, latest.bodyFatPct!!, 0.001)
        profiles.deleteMeasurement(id)
        assertNull(profiles.latestMeasurement())
    }

    @Test
    fun workoutsFlow() = runBlocking {
        val bench = workouts.exercises().first { it.name == "Жим лёжа" }
        val created = workouts.insertExercise("ЖИМ ЛЁЖА", "Грудь", "Штанга")
        assertEquals(bench.id, created)
        assertTrue(workouts.exercises().size == 8)

        val workoutId = workouts.saveWorkout(
            WorkoutDraft(
                date = 1_800_000_000_000L,
                title = "Push A",
                type = "strength",
                durationMin = 60,
                notes = "",
                exercises = listOf(
                    WorkoutExerciseDraft(
                        bench.id,
                        listOf(
                            WorkoutSetDraft(40.0, 10, isWarmup = true),
                            WorkoutSetDraft(80.0, 8),
                            WorkoutSetDraft(85.0, 5)
                        )
                    )
                )
            )
        )
        val history = workouts.history()
        assertEquals(1, history.size)
        assertEquals(80.0 * 8 + 85.0 * 5, history.first().volumeKg, 0.001)
        val detail = workouts.detail(workoutId)!!
        assertEquals(3, detail.exercises.first().sets.size)
        val records = workouts.personalRecords()
        assertEquals(1, records.size)
        assertEquals(85.0, records.first().bestWeightKg, 0.001)
        assertEquals(1, workouts.totalWorkouts())
        assertEquals(80.0 * 8 + 85.0 * 5, workouts.totalTonnage(), 0.001)
        assertFalse(workouts.deleteExerciseIfUnused(bench.id))
        val customId = workouts.insertExercise("Моё упражнение", "Руки", "Гантели")
        assertTrue(customId > 0)
        workouts.deleteWorkout(workoutId)
        assertTrue(workouts.history().isEmpty())
        assertTrue(workouts.deleteExerciseIfUnused(customId))
    }

    @Test
    fun backupRoundTripAndValidation() = runBlocking {
        profiles.saveProfile(
            UserProfile(Sex.FEMALE, 822830400000L, 165.0, ActivityLevel.LIGHT, Goal.MAINTAIN, null, 1L)
        )
        profiles.insertMeasurement(BodyMeasurement(measuredAt = 1_800_000_000_000L, weightKg = 60.0, bodyFatPct = 25.0))
        val cottage = foods.findByBarcode("04601234567893")!!
        foods.insertDiaryEntry(
            DiaryEntryDraft(
                date = "2026-12-15", meal = Meal.DINNER, foodId = cottage.id, amountG = 150.0,
                kcalPer100g = cottage.kcalPer100g, proteinPer100g = cottage.proteinPer100g,
                fatPer100g = cottage.fatPer100g, carbsPer100g = cottage.carbsPer100g,
                fiberPer100g = cottage.fiberPer100g, entryMethod = "barcode", confidence = "high"
            )
        )
        foods.insertFood(
            Food(
                name = "Продукт с составом", kcalPer100g = 100.0,
                origin = "Россия", ingredientsText = "Мука, вода, соль"
            )
        )
        val bench = workouts.exercises().first { it.name == "Жим лёжа" }
        workouts.saveWorkout(
            WorkoutDraft(
                1_800_000_000_000L, "Тест", "strength", 30, "",
                listOf(WorkoutExerciseDraft(bench.id, listOf(WorkoutSetDraft(60.0, 10))))
            )
        )
        steps.saveSteps("2026-12-15", 7000, "manual")

        val backup = BackupRepository(context, helper)
        val file = File(context.cacheDir, "test_backup.gymlog.zip")
        val export = backup.export(Uri.fromFile(file))
        assertTrue("export failed: $export", export is ExportResult.Success)
        assertEquals(1, (export as ExportResult.Success).summary.counts["diary_entries"])
        assertEquals(1, export.summary.counts["workouts"])
        assertTrue(file.length() > 0)

        // Меняем данные после экспорта.
        foods.deleteDiaryEntry(foods.diaryForDate("2026-12-15").first().id)
        profiles.saveProfile(
            UserProfile(Sex.FEMALE, 822830400000L, 170.0, ActivityLevel.HIGH, Goal.BULK, null, 2L)
        )
        workouts.deleteWorkout(workouts.history().first().id)
        steps.saveSteps("2026-12-15", 1000, "manual")
        assertTrue(foods.diaryForDate("2026-12-15").isEmpty())
        assertEquals(170.0, profiles.getProfile()!!.heightCm, 0.001)

        val prepared = backup.prepareImport(Uri.fromFile(file), "test_backup.gymlog.zip")
        assertTrue("prepare failed: $prepared", prepared is ImportPrepareResult.Ready)
        val preview = (prepared as ImportPrepareResult.Ready).preview
        assertTrue((preview.counts["foods"] ?: 0) >= 60)
        assertEquals(1, preview.counts["diary_entries"])
        val imported = backup.confirmImport()
        assertTrue("import failed: $imported", imported is ImportResult.Success)

        assertEquals(165.0, profiles.getProfile()!!.heightCm, 0.001)
        assertEquals(Goal.MAINTAIN, profiles.getProfile()!!.goal)
        assertEquals(60.0, profiles.latestMeasurement()!!.weightKg, 0.001)
        assertEquals(1, foods.diaryForDate("2026-12-15").size)
        assertEquals(181.5, foods.dayTotals("2026-12-15").kcal, 0.001)
        assertEquals(1, workouts.history().size)
        assertEquals(600.0, workouts.history().first().volumeKg, 0.001)
        val restored = foods.allFoods().first { it.name == "Продукт с составом" }
        assertEquals("Россия", restored.origin)
        assertEquals("Мука, вода, соль", restored.ingredientsText)
        assertEquals(60.0, profiles.getProfile()!!.weightKg!!, 0.001)
        val restoredSteps = steps.stepsForDate("2026-12-15")!!
        assertEquals(7000, restoredSteps.steps)
        assertEquals("manual", restoredSteps.source)

        // Повторный импорт того же файла не создаёт дублей.
        val again = backup.prepareImport(Uri.fromFile(file), "test_backup.gymlog.zip") as ImportPrepareResult.Ready
        assertEquals(1, again.preview.counts["diary_entries"])
        assertTrue(backup.confirmImport() is ImportResult.Success)
        assertEquals(1, foods.diaryForDate("2026-12-15").size)
        assertEquals(1, workouts.history().size)

        // Мусорный файл отклоняется, данные остаются на месте.
        val bad = File(context.cacheDir, "bad.zip")
        bad.writeText("not a zip")
        val badResult = backup.prepareImport(Uri.fromFile(bad), "bad.zip")
        assertTrue(badResult is ImportPrepareResult.Error)
        assertEquals(1, foods.diaryForDate("2026-12-15").size)

        // Подмена data.json ломает SHA-256.
        val tampered = File(context.cacheDir, "tampered.zip")
        val entries = java.util.zip.ZipInputStream(file.inputStream()).use { zin ->
            val map = mutableMapOf<String, ByteArray>()
            while (true) {
                val e = zin.nextEntry ?: break
                map[e.name] = zin.readBytes()
            }
            map
        }
        java.util.zip.ZipOutputStream(tampered.outputStream()).use { zout ->
            entries.forEach { (name, bytes) ->
                zout.putNextEntry(java.util.zip.ZipEntry(name))
                zout.write(bytes)
                if (name == "data.json") zout.write(' '.code)
                zout.closeEntry()
            }
        }
        val tamperedResult = backup.prepareImport(Uri.fromFile(tampered), "tampered.zip")
        assertTrue(tamperedResult is ImportPrepareResult.Error)
        assertTrue((tamperedResult as ImportPrepareResult.Error).message.contains("повреждён"))
        assertEquals(1, foods.diaryForDate("2026-12-15").size)
    }

    @Test
    fun stepRepositoryAndProfileWeightSync() = runBlocking {
        steps.saveSteps("2026-12-15", 7000, "manual")
        assertEquals(7000, steps.stepsForDate("2026-12-15")!!.steps)
        assertEquals("manual", steps.stepsForDate("2026-12-15")!!.source)

        // Датчик не затирает ручную правку за этот день.
        steps.syncSensorSteps("2026-12-15", 3000)
        assertEquals(7000, steps.stepsForDate("2026-12-15")!!.steps)
        assertEquals("manual", steps.stepsForDate("2026-12-15")!!.source)

        // Для другого дня создаётся запись от датчика; значение абсолютное и может уменьшаться (поправка/сброс счётчика).
        steps.syncSensorSteps("2026-12-16", 1500)
        assertEquals(1500, steps.stepsForDate("2026-12-16")!!.steps)
        steps.syncSensorSteps("2026-12-16", 1200)
        assertEquals(1200, steps.stepsForDate("2026-12-16")!!.steps)
        assertEquals("sensor", steps.stepsForDate("2026-12-16")!!.source)
        steps.syncSensorSteps("2026-12-16", 1800)
        assertEquals(1800, steps.stepsForDate("2026-12-16")!!.steps)

        steps.saveSteps("2026-12-17", 250_000, "manual")
        assertEquals(100_000, steps.stepsForDate("2026-12-17")!!.steps)

        val profile = UserProfile(Sex.MALE, 822830400000L, 180.0, ActivityLevel.MODERATE, Goal.MAINTAIN, null, 1L, weightKg = 85.0)
        profiles.saveProfile(profile)
        assertEquals(85.0, profiles.getProfile()!!.weightKg!!, 0.001)

        val m1 = profiles.insertMeasurement(BodyMeasurement(measuredAt = 1_800_000_000_000L, weightKg = 86.5))
        assertEquals(86.5, profiles.getProfile()!!.weightKg!!, 0.001)
        val m2 = profiles.insertMeasurement(BodyMeasurement(measuredAt = 1_800_000_100_000L, weightKg = 84.0))
        assertEquals(84.0, profiles.getProfile()!!.weightKg!!, 0.001)
        profiles.deleteMeasurement(m2)
        assertEquals(86.5, profiles.getProfile()!!.weightKg!!, 0.001)
        profiles.deleteMeasurement(m1)
        assertNull(profiles.getProfile()!!.weightKg)
    }

    @Test
    fun legacyBackupWithoutDailyStepsAndWeightImports() = runBlocking {
        profiles.saveProfile(
            UserProfile(Sex.FEMALE, 822830400000L, 165.0, ActivityLevel.LIGHT, Goal.MAINTAIN, null, 1L, weightKg = 65.0)
        )
        val measurementId = profiles.insertMeasurement(BodyMeasurement(measuredAt = 1_800_000_000_000L, weightKg = 65.0))
        steps.saveSteps("2026-12-15", 5000, "sensor")
        val backup = BackupRepository(context, helper)
        val original = File(context.cacheDir, "v3_backup.zip")
        assertTrue(backup.export(Uri.fromFile(original)) is ExportResult.Success)

        // Превращаем архив в «старый» бэкап схемы v2: без daily_steps и без user_profile.weight_kg.
        val entries = java.util.zip.ZipInputStream(original.inputStream()).use { zin ->
            val map = mutableMapOf<String, ByteArray>()
            while (true) {
                val e = zin.nextEntry ?: break
                map[e.name] = zin.readBytes()
            }
            map
        }
        val data = JSONObject(String(entries.getValue("data.json"), Charsets.UTF_8))
        val tables = data.getJSONObject("tables")
        tables.remove("daily_steps")
        val profileRows = tables.getJSONArray("user_profile")
        for (i in 0 until profileRows.length()) profileRows.getJSONObject(i).remove("weight_kg")
        val newDataBytes = data.toString().toByteArray(Charsets.UTF_8)
        val manifest = JSONObject(String(entries.getValue("manifest.json"), Charsets.UTF_8))
        manifest.put("schemaVersion", 2)
        manifest.getJSONObject("counts").remove("daily_steps")
        manifest.put("dataSha256", BackupRepository.sha256Hex(newDataBytes))
        val legacy = File(context.cacheDir, "legacy_v2.zip")
        java.util.zip.ZipOutputStream(legacy.outputStream()).use { zout ->
            zout.putNextEntry(java.util.zip.ZipEntry("manifest.json"))
            zout.write(manifest.toString().toByteArray(Charsets.UTF_8))
            zout.closeEntry()
            zout.putNextEntry(java.util.zip.ZipEntry("data.json"))
            zout.write(newDataBytes)
            zout.closeEntry()
        }

        // Меняем текущие данные.
        profiles.deleteMeasurement(measurementId)
        profiles.saveProfile(
            UserProfile(Sex.MALE, 822830400000L, 150.0, ActivityLevel.SEDENTARY, Goal.CUT, null, 9L, weightKg = 70.0)
        )
        helper.writableDatabase.execSQL("DELETE FROM daily_steps")
        assertNull(steps.stepsForDate("2026-12-15"))

        val prepared = backup.prepareImport(Uri.fromFile(legacy), "legacy_v2.zip")
        assertTrue("prepare failed: $prepared", prepared is ImportPrepareResult.Ready)
        val preview = (prepared as ImportPrepareResult.Ready).preview
        assertEquals(0, preview.counts["daily_steps"])
        val imported = backup.confirmImport()
        assertTrue("import failed: $imported", imported is ImportResult.Success)

        val restoredProfile = profiles.getProfile()!!
        assertEquals(165.0, restoredProfile.heightCm, 0.001)
        assertEquals(65.0, restoredProfile.weightKg!!, 0.001)
        assertEquals(65.0, profiles.latestMeasurement()!!.weightKg, 0.001)
        assertNull(steps.stepsForDate("2026-12-15"))
    }
}
