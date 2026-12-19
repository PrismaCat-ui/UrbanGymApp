package com.example.gymlog

import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.performTextReplacement
import com.example.gymlog.data.db.GymDbHelper
import com.example.gymlog.data.remote.OpenFoodFactsClient
import com.example.gymlog.ui.viewmodel.DiaryViewModel
import com.sun.net.httpserver.HttpServer
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.net.InetSocketAddress

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], qualifiers = "w411dp-h891dp-xhdpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class GymUiTest {

    @get:Rule
    val rule = createAndroidComposeRule<MainActivity>()

    private var server: HttpServer? = null

    @After
    fun tearDown() {
        server?.stop(0)
        server = null
        DiaryViewModel.onlineClient = OpenFoodFactsClient()
        try {
            val appContext = rule.activity.applicationContext
            val db = GymDbHelper.get(appContext).writableDatabase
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
            appContext.getSharedPreferences("step_counter_prefs", android.content.Context.MODE_PRIVATE)
                .edit().clear().commit()
        } catch (e: Exception) {
            // Приложение могло быть уже уничтожено — очистка не критична для упавшего теста.
        }
    }

    private fun startOffServer(
        status: Int = 404,
        body: String = """{"status":0,"status_verbose":"product not found"}"""
    ) {
        val s = HttpServer.create(InetSocketAddress("127.0.0.1", 0), 0)
        s.createContext("/") { exchange ->
            try {
                val bytes = body.toByteArray(Charsets.UTF_8)
                exchange.responseHeaders.add("Content-Type", "application/json")
                exchange.sendResponseHeaders(status, bytes.size.toLong())
                exchange.responseBody.use { it.write(bytes) }
            } finally {
                exchange.close()
            }
        }
        s.start()
        server = s
        DiaryViewModel.onlineClient = OpenFoodFactsClient(
            baseUrl = "http://127.0.0.1:${s.address.port}",
            connectTimeoutMs = 3_000,
            readTimeoutMs = 5_000
        )
    }

    private fun waitText(text: String) {
        rule.waitUntil(15_000) {
            rule.onAllNodesWithText(text).fetchSemanticsNodes().isNotEmpty()
        }
    }

    private fun clickText(text: String) {
        rule.onNodeWithText(text).performScrollTo().performClick()
    }

    private fun grantCamera() {
        org.robolectric.Shadows.shadowOf(rule.activity.application)
            .grantPermissions(android.Manifest.permission.CAMERA)
    }

    private fun waitProfileForm() {
        rule.waitUntil(15_000) {
            rule.onAllNodes(hasSetTextAction()).fetchSemanticsNodes().size >= 2
        }
    }

    private fun openScannerManualInput(code: String) {
        grantCamera()
        waitText("Заполнить профиль")
        rule.onNodeWithText("Дневник").performClick()
        waitText("Дневник питания")
        clickText("Сканировать")
        waitText("Сканер кода")
        rule.onNodeWithText("Вручную").performClick()
        rule.waitUntil(15_000) {
            rule.onAllNodes(hasSetTextAction()).fetchSemanticsNodes().isNotEmpty()
        }
        rule.onAllNodes(hasSetTextAction())[0].performTextInput(code)
        rule.onNodeWithText("Проверить").performClick()
    }

    @Test
    fun onboardingScanAndLogFood() {
        startOffServer(404)
        // Robolectric: разрешение уже выдано, чтобы не запускать системный запрос разрешений.
        grantCamera()
        // Первый запуск: онбординг открывает вкладку «Профиль».
        waitText("Заполнить профиль")
        waitProfileForm()
        val profileFields = rule.onAllNodes(hasSetTextAction())
        profileFields[0].performTextInput("180")
        profileFields[1].performTextInput("85")
        clickText("Сохранить профиль")
        waitText("Мои данные")

        // Дневник → сканер → ручной ввод демо-штрихкода из локальной базы.
        rule.onNodeWithText("Дневник").performClick()
        waitText("Дневник питания")
        clickText("Сканировать")
        waitText("Сканер кода")
        rule.onNodeWithText("Вручную").performClick()
        rule.waitUntil(15_000) {
            rule.onAllNodes(hasSetTextAction()).fetchSemanticsNodes().isNotEmpty()
        }
        rule.onAllNodes(hasSetTextAction())[0].performTextInput("4601234567893")
        rule.onNodeWithText("Проверить").performClick()
        waitText("Товар найден")
        waitText("Творог 5% «Демо»")
        rule.mainClock.advanceTimeBy(8_000L)
        rule.waitForIdle()
        clickText("Записать в дневник")
        waitText("Творог 5% «Демо»")
    }

    @Test
    fun manualStepsUpdateDailyEnergyAndTarget() {
        startOffServer(404)
        grantCamera()
        waitText("Заполнить профиль")
        waitProfileForm()
        val profileFields = rule.onAllNodes(hasSetTextAction())
        profileFields[0].performTextInput("180")
        profileFields[1].performTextInput("85")
        clickText("Сохранить профиль")
        waitText("Мои данные")

        rule.onNodeWithText("Дневник").performClick()
        waitText("Дневник питания")
        waitText("Шаги за сегодня")
        clickText("Ввести шаги")
        waitText("Шаги за день (0–100 000)")
        rule.onAllNodes(hasSetTextAction())[0].performTextReplacement("7000")
        clickText("Сохранить шаги")
        waitText("7000 шагов · +268 ккал")
        waitText("введено вручную")
        rule.waitUntil(15_000) {
            rule.onAllNodesWithText("Расход:", substring = true).fetchSemanticsNodes().isNotEmpty()
        }
        val age = java.time.Period.between(java.time.LocalDate.of(1995, 1, 1), java.time.LocalDate.now()).years
        val bmr = 10.0 * 85 + 6.25 * 180 - 5.0 * age + 5.0
        val stepsKcal = 7000 * 85 * 0.00045
        val low = Math.round(bmr * 0.9 + stepsKcal * 0.85).toInt()
        val high = Math.round(bmr * 1.1 + stepsKcal * 1.15).toInt()
        rule.waitUntil(15_000) {
            rule.onAllNodesWithText("/ $low–$high ккал", substring = true).fetchSemanticsNodes().isNotEmpty()
        }
        // Жиры тоже показываются диапазоном, а не одним числом.
        rule.waitUntil(15_000) {
            rule.onAllNodesWithText("65–81 г", substring = true).fetchSemanticsNodes().isNotEmpty()
        }
    }

    @Test
    fun unknownBarcodeLabelFlow() {
        startOffServer(404)
        // Валидный EAN-13, которого нет ни в локальной базе, ни в (фейковом) Open Food Facts.
        openScannerManualInput("4601234567961")
        waitText("Товар не найден")
        clickText("Ввести КБЖУ с этикетки")
        waitText("Продукт с этикетки")
        val fields = rule.onAllNodes(hasSetTextAction())
        fields[0].performScrollTo().performTextInput("Тестовый йогурт")
        fields[3].performScrollTo().performTextInput("80")
        fields[4].performScrollTo().performTextInput("5")
        fields[5].performScrollTo().performTextInput("2")
        fields[6].performScrollTo().performTextInput("9")
        // Даём snackbar «Камера недоступна…» (артефакт Robolectric/CameraX) скрыться, чтобы он не перекрывал кнопку.
        rule.mainClock.advanceTimeBy(8_000L)
        rule.waitForIdle()
        clickText("Сохранить продукт")
        waitText("Порция продукта")
        waitText("Тестовый йогурт")
        clickText("Записать в дневник")
        waitText("Тестовый йогурт")
    }

    @Test
    fun onlineLookupFindsProductSavesItLocallyAndLogsFood() {
        val body = """
            {"code":"3017620422003","status":1,"status_verbose":"product found","product":{
            "product_name":"Nutella","brands":"Ferrero, Nutella","nutrition_data_per":"100g",
            "countries_tags":["en:france"],"countries":"France",
            "ingredients_text_ru":"Сахар, пальмовое масло, лесной орех 13%, какао",
            "nutriments":{"energy-kcal_100g":539,"proteins_100g":6.3,"fat_100g":30.9,
            "carbohydrates_100g":57.5,"fiber_100g":0,"sugars_100g":56.3,"salt_100g":0.107}}}
        """.trimIndent()
        startOffServer(200, body)
        openScannerManualInput("3017620422003")
        waitText("Товар найден в интернете")
        waitText("Nutella")
        waitText("Источник: Open Food Facts")
        waitText("Происхождение: Франция")
        waitText("Состав: Сахар, пальмовое масло, лесной орех 13%, какао")
        waitText("Штрихкод зарегистрирован (GS1): Франция")
        rule.mainClock.advanceTimeBy(8_000L)
        rule.waitForIdle()
        clickText("Записать в дневник")
        waitText("Nutella")
        waitText("≈ 539 ккал")

        val db = GymDbHelper.get(rule.activity).readableDatabase
        db.rawQuery("SELECT source, kcal_per_100g FROM foods WHERE barcode = ?", arrayOf("03017620422003")).use { c ->
            assertTrue("продукт из интернета должен сохраниться локально", c.moveToFirst())
            assertEquals("open_food_facts", c.getString(0))
            assertEquals(539.0, c.getDouble(1), 0.001)
        }
        db.rawQuery(
            "SELECT entry_method, amount_g FROM diary_entries WHERE food_id = (SELECT _id FROM foods WHERE barcode = ?)",
            arrayOf("03017620422003")
        ).use { c ->
            assertTrue("запись дневника должна быть создана", c.moveToFirst())
            assertEquals("barcode", c.getString(0))
            assertEquals(100.0, c.getDouble(1), 0.001)
        }
    }
}
