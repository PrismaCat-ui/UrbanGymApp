package com.example.gymlog

import android.app.Application
import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.junit4.createEmptyComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipeUp
import androidx.test.core.app.ActivityScenario
import androidx.test.core.app.ApplicationProvider
import com.example.gymlog.data.db.GymDbHelper
import com.example.gymlog.data.model.ActivityLevel
import com.example.gymlog.data.model.BodyMeasurement
import com.example.gymlog.data.model.DiaryEntryDraft
import com.example.gymlog.data.model.Goal
import com.example.gymlog.data.model.Meal
import com.example.gymlog.data.model.Sex
import com.example.gymlog.data.model.UserProfile
import com.example.gymlog.data.model.WorkoutDraft
import com.example.gymlog.data.model.WorkoutExerciseDraft
import com.example.gymlog.data.model.WorkoutSetDraft
import com.example.gymlog.data.remote.OpenFoodFactsClient
import com.example.gymlog.data.repository.FoodRepository
import com.example.gymlog.data.repository.ProfileRepository
import com.example.gymlog.data.repository.StepRepository
import com.example.gymlog.data.repository.WorkoutRepository
import com.example.gymlog.ui.util.toEpochMillis
import com.example.gymlog.ui.viewmodel.DiaryViewModel
import com.sun.net.httpserver.HttpServer
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File
import java.io.FileOutputStream
import java.net.InetSocketAddress
import java.time.LocalDate

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], qualifiers = "w360dp-h800dp-xxhdpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class DemoScreenshotsTest {

    @get:Rule
    val rule = createEmptyComposeRule()

    private var server: HttpServer? = null
    private var scenario: ActivityScenario<MainActivity>? = null

    private val outputDir = File(System.getProperty("user.home"), "gymlog_demo_screens")

    @After
    fun tearDown() {
        scenario?.close()
        server?.stop(0)
        DiaryViewModel.onlineClient = OpenFoodFactsClient()
        try {
            val app = ApplicationProvider.getApplicationContext<Application>()
            clearUserData(GymDbHelper.get(app))
            app.getSharedPreferences("step_counter_prefs", Context.MODE_PRIVATE).edit().clear().commit()
        } catch (e: Exception) {
            // очистка не критична для упавшего теста
        }
    }

    private fun waitText(text: String, substring: Boolean = false) {
        rule.waitUntil(20_000) {
            rule.onAllNodesWithText(text, substring = substring).fetchSemanticsNodes().isNotEmpty()
        }
    }

    private fun capture(name: String) {
        rule.waitForIdle()
        scenario?.onActivity { activity ->
            val view = activity.window.decorView
            val bitmap = Bitmap.createBitmap(view.width, view.height, Bitmap.Config.ARGB_8888)
            val canvas = Canvas(bitmap)
            view.draw(canvas)
            outputDir.mkdirs()
            FileOutputStream(File(outputDir, name)).use { bitmap.compress(Bitmap.CompressFormat.PNG, 100, it) }
            bitmap.recycle()
        }
    }

    @Test
    fun captureDemoScreens() = runBlocking {
        val app = ApplicationProvider.getApplicationContext<Application>()
        val context: Context = app
        val helper = GymDbHelper.get(context)
        val profiles = ProfileRepository(helper)
        val steps = StepRepository(helper)
        val workouts = WorkoutRepository(helper)
        val foods = FoodRepository(helper)

        clearUserData(helper)
        val now = System.currentTimeMillis()
        profiles.saveProfile(
            UserProfile(
                Sex.MALE, LocalDate.of(1995, 1, 1).toEpochMillis(), 180.0,
                ActivityLevel.MODERATE, Goal.CUT, 80.0, now, weightKg = 85.0
            )
        )
        profiles.insertMeasurement(
            BodyMeasurement(
                measuredAt = now, weightKg = 85.0, bodyFatPct = 20.0,
                waistCm = 90.0, source = "manual", note = "демо-профиль"
            )
        )
        steps.saveSteps(LocalDate.now().toString(), 7000, "manual")
        val cottage = foods.findByBarcode("04601234567893")!!
        foods.insertDiaryEntry(
            DiaryEntryDraft(
                date = LocalDate.now().toString(), meal = Meal.LUNCH, foodId = cottage.id,
                amountG = 150.0, kcalPer100g = cottage.kcalPer100g,
                proteinPer100g = cottage.proteinPer100g, fatPer100g = cottage.fatPer100g,
                carbsPer100g = cottage.carbsPer100g, fiberPer100g = cottage.fiberPer100g,
                entryMethod = "barcode", confidence = "high"
            )
        )
        val bench = workouts.exercises().first { it.name == "Жим лёжа" }
        workouts.saveWorkout(
            WorkoutDraft(
                now, "Кардио", "cardio", 30, "демо",
                listOf(WorkoutExerciseDraft(bench.id, listOf(WorkoutSetDraft(0.0, 1))))
            )
        )

        startOffServer()
        org.robolectric.Shadows.shadowOf(app).grantPermissions(android.Manifest.permission.CAMERA)
        scenario = ActivityScenario.launch(MainActivity::class.java)
        waitText("Дневник питания")
        capture("01_diary.png")

        rule.onNodeWithText("Сканировать").performScrollTo().performClick()
        waitText("Сканер кода")
        rule.mainClock.advanceTimeBy(8_000L)
        rule.waitForIdle()
        capture("02_scanner.png")

        rule.onNodeWithText("Вручную").performClick()
        waitText("Ввод кода вручную")
        rule.onAllNodes(hasSetTextAction())[0].performTextInput("5449000000996")
        rule.onNodeWithText("Проверить").performClick()
        waitText("Товар найден в интернете")
        waitText("Coca-Cola Original")
        rule.mainClock.advanceTimeBy(8_000L)
        rule.waitForIdle()
        capture("03_found.png")

        rule.onNodeWithText("Записать в дневник").performScrollTo().performClick()
        waitText("Дневник питания")
        capture("04_diary_after.png")

        rule.onNodeWithText("Прогресс").performClick()
        waitText("Прогресс")
        rule.mainClock.advanceTimeBy(10_000L)
        rule.waitForIdle()
        repeat(2) {
            rule.onRoot().performTouchInput { swipeUp() }
            rule.waitForIdle()
        }
        waitText("Расход энергии за сегодня")
        capture("05_progress.png")

        rule.onNodeWithText("Тренировки").performClick()
        waitText("За последние 7 дней")
        rule.mainClock.advanceTimeBy(10_000L)
        rule.waitForIdle()
        capture("06_workouts.png")

        assertTrue(outputDir.listFiles()!!.isNotEmpty())
    }

    private fun startOffServer() {
        val json = """
            {"code":"5449000000996","status":1,"product":{
            "product_name":"Coca-Cola Original","brands":"COCA-COLA",
            "countries_tags":["en:germany"],"countries":"Germany",
            "ingredients_text_ru":"Вода, сахар, краситель карамель, ортофосфорная кислота, ароматизаторы, кофеин.",
            "nutrition_data_per":"100ml",
            "nutriments":{"energy-kcal_100g":44,"proteins_100g":0,"fat_100g":0,
            "carbohydrates_100g":10.6,"fiber_100g":0,"sugars_100g":10.6,"salt_100g":0.01}}}
        """.trimIndent()
        val s = HttpServer.create(InetSocketAddress("127.0.0.1", 0), 0)
        s.createContext("/") { exchange ->
            try {
                val bytes = json.toByteArray(Charsets.UTF_8)
                exchange.responseHeaders.add("Content-Type", "application/json")
                exchange.sendResponseHeaders(200, bytes.size.toLong())
                exchange.responseBody.use { it.write(bytes) }
            } finally {
                exchange.close()
            }
        }
        s.start()
        server = s
        DiaryViewModel.onlineClient = OpenFoodFactsClient(baseUrl = "http://127.0.0.1:${s.address.port}")
    }

    private fun clearUserData(helper: GymDbHelper) {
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
}
