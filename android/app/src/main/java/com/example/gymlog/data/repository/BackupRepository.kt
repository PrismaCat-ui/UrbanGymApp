package com.example.gymlog.data.repository

import android.content.ContentValues
import android.content.Context
import android.database.Cursor
import android.net.Uri
import com.example.gymlog.data.db.DbContract
import com.example.gymlog.data.db.GymDbHelper
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONException
import org.json.JSONObject
import java.io.BufferedInputStream
import java.io.BufferedOutputStream
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.security.MessageDigest
import java.time.Instant
import java.time.LocalDateTime
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.TimeZone
import java.util.zip.ZipEntry
import java.util.zip.ZipInputStream
import java.util.zip.ZipOutputStream

data class ExportSummary(val counts: Map<String, Int>, val bytes: Long)

data class ImportPreview(
    val fileName: String,
    val exportedAt: String,
    val counts: Map<String, Int>,
    val totalEntries: Int
)

sealed interface ExportResult {
    data class Success(val summary: ExportSummary) : ExportResult
    data class Error(val message: String) : ExportResult
}

sealed interface ImportPrepareResult {
    data class Ready(val preview: ImportPreview) : ImportPrepareResult
    data class Error(val message: String) : ImportPrepareResult
}

sealed interface ImportResult {
    data class Success(val counts: Map<String, Int>) : ImportResult
    data class Error(val message: String) : ImportResult
}

class BackupRepository(
    private val context: Context,
    private val helper: GymDbHelper
) {

    private class PendingImport(val data: JSONObject)

    @Volatile
    private var pending: PendingImport? = null

    suspend fun export(uri: Uri): ExportResult = withContext(Dispatchers.IO) {
        var temp: File? = null
        try {
            val tables = readSnapshot()
            val counts = tables.mapValues { it.value.length() }
            val dataJson = JSONObject().put("tables", JSONObject(tables as Map<*, *>))
            val dataBytes = dataJson.toString().toByteArray(Charsets.UTF_8)
            val manifest = JSONObject()
                .put("format", "gymlog-backup")
                .put("formatVersion", FORMAT_VERSION)
                .put("appVersion", "1.0")
                .put("schemaVersion", DbContract.DB_VERSION)
                .put("exportedAt", Instant.now().toString())
                .put("timezone", TimeZone.getDefault().id)
                .put("counts", JSONObject(counts as Map<*, *>))
                .put("dataSha256", sha256Hex(dataBytes))
                .put("photosCount", 0)

            temp = File.createTempFile("gymlog_", ".zip", context.cacheDir)
            ZipOutputStream(BufferedOutputStream(FileOutputStream(temp))).use { zip ->
                zip.putNextEntry(ZipEntry("manifest.json"))
                zip.write(manifest.toString().toByteArray(Charsets.UTF_8))
                zip.closeEntry()
                zip.putNextEntry(ZipEntry("data.json"))
                zip.write(dataBytes)
                zip.closeEntry()
                zip.putNextEntry(ZipEntry("README.txt"))
                zip.write(README.toByteArray(Charsets.UTF_8))
                zip.closeEntry()
            }

            val out = context.contentResolver.openOutputStream(uri)
                ?: return@withContext ExportResult.Error("Не удалось открыть файл для записи")
            out.use { stream ->
                FileInputStream(temp).use { input -> input.copyTo(stream) }
            }
            ExportResult.Success(ExportSummary(counts, temp.length()))
        } catch (e: Exception) {
            ExportResult.Error(e.message ?: "Ошибка экспорта")
        } finally {
            temp?.delete()
        }
    }

    private fun readSnapshot(): Map<String, JSONArray> {
        val db = helper.readableDatabase
        val result = linkedMapOf<String, JSONArray>()
        db.beginTransaction()
        try {
            for (table in TABLES_IN_ORDER) {
                val rows = JSONArray()
                db.query(table, null, null, null, null, null, null).use { c ->
                    while (c.moveToNext()) {
                        val row = JSONObject()
                        for (i in 0 until c.columnCount) {
                            val name = c.getColumnName(i)
                            when (c.getType(i)) {
                                Cursor.FIELD_TYPE_NULL -> row.put(name, JSONObject.NULL)
                                Cursor.FIELD_TYPE_INTEGER -> row.put(name, c.getLong(i))
                                Cursor.FIELD_TYPE_FLOAT -> row.put(name, c.getDouble(i))
                                Cursor.FIELD_TYPE_STRING -> row.put(name, c.getString(i))
                                else -> row.put(name, JSONObject.NULL)
                            }
                        }
                        rows.put(row)
                    }
                }
                result[table] = rows
            }
            db.setTransactionSuccessful()
        } finally {
            db.endTransaction()
        }
        return result
    }

    suspend fun prepareImport(uri: Uri, fileName: String): ImportPrepareResult = withContext(Dispatchers.IO) {
        pending = null
        var temp: File? = null
        try {
            temp = File.createTempFile("gymlog_import_", ".zip", context.cacheDir)
            var totalBytes = 0L
            context.contentResolver.openInputStream(uri)?.use { input ->
                FileOutputStream(temp).use { out ->
                    val buffer = ByteArray(64 * 1024)
                    while (true) {
                        val read = input.read(buffer)
                        if (read < 0) break
                        totalBytes += read
                        if (totalBytes > MAX_ARCHIVE_BYTES) throw BackupException("Файл слишком большой для импорта")
                        out.write(buffer, 0, read)
                    }
                }
            } ?: return@withContext ImportPrepareResult.Error("Файл не выбран")

            val (manifestBytes, dataBytes) = readArchive(temp)
            val manifest = try {
                JSONObject(String(manifestBytes, Charsets.UTF_8))
            } catch (e: JSONException) {
                throw BackupException("В файле нет описания резервной копии")
            }
            if (manifest.optString("format") != "gymlog-backup") {
                throw BackupException("Файл повреждён или это не резервная копия GymLog")
            }
            val formatVersion = manifest.optInt("formatVersion", -1)
            if (formatVersion > FORMAT_VERSION) {
                throw BackupException("Файл создан в более новой версии приложения. Обновите GymLog")
            }
            if (formatVersion < 1) throw BackupException("Файл повреждён или это не резервная копия GymLog")
            val schemaVersion = manifest.optInt("schemaVersion", -1)
            if (schemaVersion > DbContract.DB_VERSION) {
                throw BackupException("База в файле новее. Обновите приложение")
            }
            if (schemaVersion < 1) throw BackupException("Файл повреждён или это не резервная копия GymLog")
            val expectedSha = manifest.optString("dataSha256", "")
            if (!expectedSha.equals(sha256Hex(dataBytes), ignoreCase = true)) {
                throw BackupException("Файл повреждён. Импорт отменён, ваши данные не изменены")
            }

            val data = try {
                JSONObject(String(dataBytes, Charsets.UTF_8))
            } catch (e: JSONException) {
                throw BackupException("Файл повреждён. Импорт отменён, ваши данные не изменены")
            }
            val tables = data.optJSONObject("tables")
                ?: throw BackupException("Файл содержит несогласованные данные. Импорт отменён")
            // Таблицы, добавленные в новых версиях, в старых бэкапах отсутствуют — считаем их пустыми.
            for (table in OPTIONAL_TABLES) {
                if (!tables.has(table)) tables.put(table, JSONArray())
            }
            val counts = linkedMapOf<String, Int>()
            val manifestCounts = manifest.optJSONObject("counts")
            for (table in TABLES_IN_ORDER) {
                val arr = tables.optJSONArray(table)
                    ?: throw BackupException("Файл содержит несогласованные данные. Импорт отменён")
                counts[table] = arr.length()
                val expected = when {
                    manifestCounts != null && manifestCounts.has(table) -> manifestCounts.optInt(table, -1)
                    table in OPTIONAL_TABLES -> 0
                    else -> -1
                }
                if (expected != arr.length()) {
                    throw BackupException("Файл повреждён. Импорт отменён, ваши данные не изменены")
                }
            }
            validateTables(tables)
            pending = PendingImport(data)
            ImportPrepareResult.Ready(
                ImportPreview(
                    fileName = fileName,
                    exportedAt = manifest.optString("exportedAt", ""),
                    counts = counts,
                    totalEntries = counts.values.sum()
                )
            )
        } catch (e: BackupException) {
            ImportPrepareResult.Error(e.message ?: "Ошибка импорта")
        } catch (e: Exception) {
            ImportPrepareResult.Error("Файл повреждён или это не резервная копия GymLog")
        } finally {
            temp?.delete()
        }
    }

    private fun readArchive(file: File): Pair<ByteArray, ByteArray> {
        val signature = ByteArray(4)
        FileInputStream(file).use { input ->
            if (input.read(signature) != 4) throw BackupException("Файл повреждён или это не резервная копия GymLog")
        }
        if (!(signature[0] == 'P'.code.toByte() && signature[1] == 'K'.code.toByte() &&
                signature[2] == 3.toByte() && signature[3] == 4.toByte())
        ) {
            throw BackupException("Файл повреждён или это не резервная копия GymLog")
        }
        var manifest: ByteArray? = null
        var data: ByteArray? = null
        var entries = 0
        var totalUncompressed = 0L
        ZipInputStream(BufferedInputStream(FileInputStream(file))).use { zip ->
            while (true) {
                val entry = zip.nextEntry ?: break
                entries++
                if (entries > MAX_ENTRIES) throw BackupException("Файл слишком большой для импорта")
                val name = entry.name
                if (name.startsWith("/") || name.contains("..") || name.contains('\\')) {
                    throw BackupException("Файл содержит недопустимые пути. Импорт отменён")
                }
                if (entry.isDirectory) continue
                if (name != "manifest.json" && name != "data.json" && name != "README.txt") {
                    throw BackupException("Файл содержит недопустимые данные. Импорт отменён")
                }
                val limit = when (name) {
                    "manifest.json" -> MAX_MANIFEST_BYTES
                    "data.json" -> MAX_DATA_BYTES
                    else -> MAX_README_BYTES
                }
                val bytes = readLimited(zip, limit) {
                    totalUncompressed += it
                    if (totalUncompressed > MAX_TOTAL_UNCOMPRESSED) {
                        throw BackupException("Файл слишком большой для импорта")
                    }
                }
                if (name == "manifest.json") manifest = bytes
                if (name == "data.json") data = bytes
            }
        }
        if (manifest == null) throw BackupException("В файле нет описания резервной копии")
        if (data == null) throw BackupException("Файл повреждён или это не резервная копия GymLog")
        return manifest to data
    }

    private fun readLimited(input: ZipInputStream, limit: Long, onBytes: (Int) -> Unit): ByteArray {
        val out = java.io.ByteArrayOutputStream()
        val buffer = ByteArray(32 * 1024)
        var total = 0L
        while (true) {
            val read = input.read(buffer)
            if (read < 0) break
            total += read
            if (total > limit) throw BackupException("Файл слишком большой для импорта")
            onBytes(read)
            out.write(buffer, 0, read)
        }
        return out.toByteArray()
    }

    private fun validateTables(tables: JSONObject) {
        fun ids(table: String): Set<Long> {
            val arr = tables.getJSONArray(table)
            val set = HashSet<Long>()
            for (i in 0 until arr.length()) {
                val row = arr.getJSONObject(i)
                if (!row.has("_id")) throw BackupException("Файл содержит несогласованные данные. Импорт отменён")
                val id = row.getLong("_id")
                if (!set.add(id)) throw BackupException("Файл содержит несогласованные данные. Импорт отменён")
            }
            return set
        }

        val exerciseIds = ids("exercises")
        val workoutIds = ids("workouts")
        val workoutExerciseIds = ids("workout_exercises")
        val foodIds = ids("foods")
        val recipeIds = ids("recipes")
        ids("workout_sets")
        ids("body_measurements")
        ids("food_portions")
        ids("recipe_items")
        ids("diary_entries")
        ids("daily_steps")

        val profile = tables.getJSONArray("user_profile")
        if (profile.length() > 1) throw BackupException("Файл содержит несогласованные данные. Импорт отменён")
        if (profile.length() == 1 && profile.getJSONObject(0).optLong("_id", -1) != 1L) {
            throw BackupException("Файл содержит несогласованные данные. Импорт отменён")
        }

        fun has(table: String, column: String): Boolean {
            val arr = tables.getJSONArray(table)
            for (i in 0 until arr.length()) if (!arr.getJSONObject(i).has(column)) return false
            return true
        }

        fun check(condition: Boolean) {
            if (!condition) throw BackupException("Файл содержит несогласованные данные. Импорт отменён")
        }

        check(has("workout_exercises", "workout_id") && has("workout_exercises", "exercise_id"))
        val we = tables.getJSONArray("workout_exercises")
        for (i in 0 until we.length()) {
            val row = we.getJSONObject(i)
            check(row.getLong("workout_id") in workoutIds && row.getLong("exercise_id") in exerciseIds)
        }
        check(has("workout_sets", "workout_exercise_id"))
        val sets = tables.getJSONArray("workout_sets")
        for (i in 0 until sets.length()) {
            val row = sets.getJSONObject(i)
            check(row.getLong("workout_exercise_id") in workoutExerciseIds)
            check(row.optDouble("weight_kg", -1.0) >= 0.0 && row.optInt("reps", 0) > 0)
            check(row.optInt("is_warmup", 0) in 0..1 && row.optInt("completed", 1) in 0..1)
        }
        check(has("food_portions", "food_id"))
        val portions = tables.getJSONArray("food_portions")
        for (i in 0 until portions.length()) {
            val row = portions.getJSONObject(i)
            check(row.getLong("food_id") in foodIds && row.optDouble("grams", -1.0) > 0.0)
        }
        check(has("recipe_items", "recipe_id") && has("recipe_items", "food_id"))
        val items = tables.getJSONArray("recipe_items")
        for (i in 0 until items.length()) {
            val row = items.getJSONObject(i)
            check(row.getLong("recipe_id") in recipeIds && row.getLong("food_id") in foodIds)
            check(row.optDouble("weight_g", -1.0) > 0.0)
        }

        val barcodes = HashSet<String>()
        val foods = tables.getJSONArray("foods")
        for (i in 0 until foods.length()) {
            val row = foods.getJSONObject(i)
            check(row.optString("name").isNotBlank())
            check(row.optDouble("kcal_per_100g", -1.0) >= 0.0)
            if (!row.isNull("barcode")) {
                val code = row.optString("barcode")
                check(code != null && code.matches(Regex("\\d{14}")) && com.example.gymlog.domain.code.Gtin.isValid(code))
                check(barcodes.add(code))
            }
        }

        check(has("diary_entries", "food_id") && has("diary_entries", "recipe_id"))
        val diary = tables.getJSONArray("diary_entries")
        val meals = setOf("breakfast", "lunch", "dinner", "snack")
        val methods = setOf("food", "recipe", "quick", "ai", "barcode")
        val confidences = setOf("high", "medium", "low")
        for (i in 0 until diary.length()) {
            val row = diary.getJSONObject(i)
            val hasFood = !row.isNull("food_id")
            val hasRecipe = !row.isNull("recipe_id")
            check(hasFood != hasRecipe)
            if (hasFood) check(row.getLong("food_id") in foodIds)
            if (hasRecipe) check(row.getLong("recipe_id") in recipeIds)
            check(row.optDouble("amount_g", -1.0) > 0.0)
            check(row.optString("meal") in meals)
            check(row.optString("entry_method") in methods)
            check(row.optString("confidence") in confidences)
        }

        val dailySteps = tables.getJSONArray("daily_steps")
        val stepSources = setOf("sensor", "manual", "health_connect")
        val stepDates = HashSet<String>()
        val dateRegex = Regex("""\d{4}-\d{2}-\d{2}""")
        for (i in 0 until dailySteps.length()) {
            val row = dailySteps.getJSONObject(i)
            val date = row.optString("date")
            check(dateRegex.matches(date) && stepDates.add(date))
            check(row.optInt("steps", -1) in 0..100_000)
            check(row.optString("source") in stepSources)
        }
    }

    suspend fun confirmImport(): ImportResult = withContext(Dispatchers.IO) {
        val data = pending?.data ?: return@withContext ImportResult.Error("Нет подготовленного импорта")
        val db = helper.writableDatabase
        try {
            val tables = data.getJSONObject("tables")
            db.beginTransaction()
            try {
                for (table in TABLES_IN_ORDER.reversed()) {
                    db.delete(table, null, null)
                }
                for (table in TABLES_IN_ORDER) {
                    val columns = tableColumns(table)
                    val rows = tables.getJSONArray(table)
                    for (i in 0 until rows.length()) {
                        val row = rows.getJSONObject(i)
                        val values = ContentValues()
                        for ((column, type) in columns) {
                            if (!row.has(column)) continue
                            if (row.isNull(column)) {
                                values.putNull(column)
                                continue
                            }
                            val upper = type.uppercase()
                            when {
                                upper.contains("INT") -> values.put(column, row.getLong(column))
                                upper.contains("REAL") || upper.contains("FLOA") || upper.contains("DOUB") ->
                                    values.put(column, row.getDouble(column))
                                else -> values.put(column, row.getString(column))
                            }
                        }
                        db.insertOrThrow(table, null, values)
                    }
                }
                // Бэкапы схемы v1/v2 не содержат user_profile.weight_kg — подтягиваем из последнего замера.
                db.execSQL(
                    "UPDATE user_profile SET weight_kg = " +
                        "(SELECT weight_kg FROM body_measurements ORDER BY measured_at DESC, _id DESC LIMIT 1) " +
                        "WHERE weight_kg IS NULL"
                )
                db.setTransactionSuccessful()
            } finally {
                db.endTransaction()
            }
            val counts = TABLES_IN_ORDER.associateWith { tables.getJSONArray(it).length() }
            pending = null
            ImportResult.Success(counts)
        } catch (e: Exception) {
            ImportResult.Error("Файл содержит несогласованные данные. Импорт отменён")
        }
    }

    fun cancelPending() {
        pending = null
    }

    private fun tableColumns(table: String): List<Pair<String, String>> {
        val result = mutableListOf<Pair<String, String>>()
        helper.readableDatabase.rawQuery("PRAGMA table_info($table)", null).use { c ->
            val nameIdx = c.getColumnIndexOrThrow("name")
            val typeIdx = c.getColumnIndexOrThrow("type")
            while (c.moveToNext()) result.add(c.getString(nameIdx) to c.getString(typeIdx))
        }
        return result
    }

    private class BackupException(message: String) : Exception(message)

    companion object {
        const val FORMAT_VERSION = 1

        val TABLES_IN_ORDER = listOf(
            "user_profile", "exercises", "workouts", "workout_exercises", "workout_sets",
            "body_measurements", "foods", "food_portions", "recipes", "recipe_items",
            "diary_entries", "daily_steps"
        )

        private val OPTIONAL_TABLES = setOf("daily_steps")

        private const val MAX_ARCHIVE_BYTES = 100L * 1024 * 1024
        private const val MAX_MANIFEST_BYTES = 1024L * 1024
        private const val MAX_DATA_BYTES = 100L * 1024 * 1024
        private const val MAX_README_BYTES = 1024L * 1024
        private const val MAX_ENTRIES = 1000
        private const val MAX_TOTAL_UNCOMPRESSED = 500L * 1024 * 1024

        private val README = """
            GymLog — резервная копия данных.
            Файл не зашифрован. Храните его в надёжном месте.
            Восстановление: GymLog → Профиль → Импорт из файла.
            Данные не отправляются в интернет.
        """.trimIndent()

        fun sha256Hex(bytes: ByteArray): String =
            MessageDigest.getInstance("SHA-256").digest(bytes).joinToString("") { "%02x".format(it) }

        fun suggestedFileName(now: LocalDateTime = LocalDateTime.now()): String {
            val fmt = DateTimeFormatter.ofPattern("yyyy-MM-dd_HH-mm")
            return "GymLog_backup_${now.format(fmt)}.gymlog.zip"
        }

        fun formatExportedAt(iso: String): String {
            return try {
                val instant = Instant.parse(iso)
                val fmt = DateTimeFormatter.ofPattern("dd.MM.yyyy HH:mm")
                instant.atZone(ZoneId.systemDefault()).format(fmt)
            } catch (e: Exception) {
                iso
            }
        }
    }
}
