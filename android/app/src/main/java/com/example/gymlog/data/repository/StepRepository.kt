package com.example.gymlog.data.repository

import android.content.ContentValues
import android.database.sqlite.SQLiteDatabase
import com.example.gymlog.data.db.DbContract
import com.example.gymlog.data.db.GymDbHelper
import com.example.gymlog.data.model.DailySteps
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

class StepRepository(private val helper: GymDbHelper) {

    private fun read(db: SQLiteDatabase, date: String): DailySteps? {
        db.query(
            DbContract.DailySteps.TABLE, null,
            "${DbContract.DailySteps.DATE} = ?", arrayOf(date), null, null, null
        ).use { c ->
            if (!c.moveToFirst()) return null
            return DailySteps(
                date = c.str(DbContract.DailySteps.DATE),
                steps = c.int(DbContract.DailySteps.STEPS),
                source = c.str(DbContract.DailySteps.SOURCE),
                updatedAt = c.lng(DbContract.DailySteps.UPDATED_AT)
            )
        }
    }

    private fun write(db: SQLiteDatabase, date: String, steps: Int, source: String) {
        val values = ContentValues().apply {
            put(DbContract.DailySteps.DATE, date)
            put(DbContract.DailySteps.STEPS, steps.coerceIn(0, 100_000))
            put(DbContract.DailySteps.SOURCE, source)
            put(DbContract.DailySteps.UPDATED_AT, System.currentTimeMillis())
        }
        val updated = db.update(
            DbContract.DailySteps.TABLE, values,
            "${DbContract.DailySteps.DATE} = ?", arrayOf(date)
        )
        if (updated == 0) db.insertOrThrow(DbContract.DailySteps.TABLE, null, values)
    }

    suspend fun stepsForDate(date: String): DailySteps? = withContext(Dispatchers.IO) {
        read(helper.readableDatabase, date)
    }

    suspend fun saveSteps(date: String, steps: Int, source: String = "manual") = withContext(Dispatchers.IO) {
        write(helper.writableDatabase, date, steps, source)
        Unit
    }

    /**
     * Обновляет шаги от датчика, не затирая ручную правку за эту дату.
     * Значение датчика — абсолютное за день, поэтому оно может и уменьшаться
     * (например, после изменения поправки шагов или сброса счётчика).
     */
    suspend fun syncSensorSteps(date: String, steps: Int) = withContext(Dispatchers.IO) {
        val db = helper.writableDatabase
        val existing = read(db, date)
        if (existing?.source == "manual") return@withContext
        write(db, date, steps.coerceIn(0, 100_000), "sensor")
        Unit
    }
}
