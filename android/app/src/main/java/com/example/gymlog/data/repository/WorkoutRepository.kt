package com.example.gymlog.data.repository

import android.content.ContentValues
import android.database.sqlite.SQLiteConstraintException
import android.database.sqlite.SQLiteDatabase
import com.example.gymlog.data.db.DbContract
import com.example.gymlog.data.db.GymDbHelper
import com.example.gymlog.data.model.Exercise
import com.example.gymlog.data.model.PersonalRecord
import com.example.gymlog.data.model.Workout
import com.example.gymlog.data.model.WorkoutDetail
import com.example.gymlog.data.model.WorkoutDraft
import com.example.gymlog.data.model.WorkoutExercise
import com.example.gymlog.data.model.WorkoutExerciseWithSets
import com.example.gymlog.data.model.WorkoutSet
import com.example.gymlog.data.model.WorkoutSummary
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

class WorkoutRepository(private val helper: GymDbHelper) {

    suspend fun exercises(): List<Exercise> = withContext(Dispatchers.IO) {
        val result = mutableListOf<Exercise>()
        helper.readableDatabase.query(
            DbContract.Exercises.TABLE, null, null, null, null, null,
            "${DbContract.Exercises.NAME} COLLATE NOCASE ASC"
        ).use { c ->
            while (c.moveToNext()) {
                result.add(
                    Exercise(
                        id = c.lng(DbContract.Exercises.ID),
                        name = c.str(DbContract.Exercises.NAME),
                        muscleGroup = c.str(DbContract.Exercises.MUSCLE_GROUP),
                        equipment = c.str(DbContract.Exercises.EQUIPMENT),
                        isDefault = c.int(DbContract.Exercises.IS_DEFAULT) == 1
                    )
                )
            }
        }
        result
    }

    suspend fun insertExercise(name: String, muscleGroup: String, equipment: String): Long = withContext(Dispatchers.IO) {
        val db = helper.writableDatabase
        val cleanName = name.trim()
        val existingId = db.query(
            DbContract.Exercises.TABLE,
            arrayOf(DbContract.Exercises.ID, DbContract.Exercises.NAME),
            null, null, null, null, null
        ).use { c ->
            var found: Long? = null
            while (c.moveToNext()) {
                if (c.getString(1).trim().equals(cleanName, ignoreCase = true)) {
                    found = c.getLong(0)
                    break
                }
            }
            found
        }
        if (existingId != null) return@withContext existingId
        val values = ContentValues().apply {
            put(DbContract.Exercises.NAME, cleanName)
            put(DbContract.Exercises.MUSCLE_GROUP, muscleGroup.trim())
            put(DbContract.Exercises.EQUIPMENT, equipment.trim())
            put(DbContract.Exercises.IS_DEFAULT, 0)
        }
        val id = db.insertWithOnConflict(
            DbContract.Exercises.TABLE, null, values, SQLiteDatabase.CONFLICT_IGNORE
        )
        if (id != -1L) id else throw SQLiteConstraintException("exercise_insert_failed")
    }

    suspend fun deleteExerciseIfUnused(id: Long): Boolean = withContext(Dispatchers.IO) {
        val db = helper.writableDatabase
        val used = db.rawQuery(
            "SELECT COUNT(*) FROM ${DbContract.WorkoutExercises.TABLE} WHERE ${DbContract.WorkoutExercises.EXERCISE_ID} = ?",
            arrayOf(id.toString())
        ).use { c -> if (c.moveToFirst()) c.getInt(0) else 0 }
        if (used > 0) return@withContext false
        try {
            db.delete(DbContract.Exercises.TABLE, "${DbContract.Exercises.ID} = ?", arrayOf(id.toString()))
            true
        } catch (e: SQLiteConstraintException) {
            false
        }
    }

    suspend fun saveWorkout(draft: WorkoutDraft): Long = withContext(Dispatchers.IO) {
        val db = helper.writableDatabase
        val now = System.currentTimeMillis()
        db.beginTransaction()
        try {
            val workoutId = db.insertOrThrow(
                DbContract.Workouts.TABLE, null,
                ContentValues().apply {
                    put(DbContract.Workouts.DATE, draft.date)
                    put(DbContract.Workouts.TITLE, draft.title)
                    put(DbContract.Workouts.TYPE, draft.type)
                    if (draft.durationMin != null) put(DbContract.Workouts.DURATION, draft.durationMin)
                    else putNull(DbContract.Workouts.DURATION)
                    put(DbContract.Workouts.NOTES, draft.notes)
                    put(DbContract.Workouts.CREATED_AT, now)
                    put(DbContract.Workouts.UPDATED_AT, now)
                }
            )
            draft.exercises.forEachIndexed { index, exercise ->
                val weId = db.insertOrThrow(
                    DbContract.WorkoutExercises.TABLE, null,
                    ContentValues().apply {
                        put(DbContract.WorkoutExercises.WORKOUT_ID, workoutId)
                        put(DbContract.WorkoutExercises.EXERCISE_ID, exercise.exerciseId)
                        put(DbContract.WorkoutExercises.POSITION, index)
                        put(DbContract.WorkoutExercises.NOTES, "")
                    }
                )
                exercise.sets.forEachIndexed { setIndex, set ->
                    db.insertOrThrow(
                        DbContract.Sets.TABLE, null,
                        ContentValues().apply {
                            put(DbContract.Sets.WORKOUT_EXERCISE_ID, weId)
                            put(DbContract.Sets.SET_NUMBER, setIndex + 1)
                            put(DbContract.Sets.WEIGHT_KG, set.weightKg)
                            put(DbContract.Sets.REPS, set.reps)
                            putNull(DbContract.Sets.RPE)
                            put(DbContract.Sets.IS_WARMUP, if (set.isWarmup) 1 else 0)
                            put(DbContract.Sets.COMPLETED, 1)
                        }
                    )
                }
            }
            db.setTransactionSuccessful()
            workoutId
        } finally {
            db.endTransaction()
        }
    }

    suspend fun history(): List<WorkoutSummary> = withContext(Dispatchers.IO) {
        val sql = """
            SELECT w._id AS w_id, w.date AS w_date, w.title AS w_title, w.type AS w_type,
                   w.duration_min AS w_duration,
                   COALESCE(SUM(CASE WHEN s.is_warmup = 0 THEN s.weight_kg * s.reps ELSE 0 END), 0) AS volume_kg,
                   COUNT(DISTINCT we.exercise_id) AS exercise_count
            FROM workouts w
            LEFT JOIN workout_exercises we ON we.workout_id = w._id
            LEFT JOIN workout_sets s ON s.workout_exercise_id = we._id
            GROUP BY w._id
            ORDER BY w.date DESC, w._id DESC
        """.trimIndent()
        val result = mutableListOf<WorkoutSummary>()
        helper.readableDatabase.rawQuery(sql, null).use { c ->
            while (c.moveToNext()) {
                result.add(
                    WorkoutSummary(
                        id = c.lng("w_id"),
                        date = c.lng("w_date"),
                        title = c.str("w_title"),
                        type = c.str("w_type"),
                        durationMin = c.intOrNull("w_duration"),
                        exerciseCount = c.int("exercise_count"),
                        volumeKg = c.dbl("volume_kg")
                    )
                )
            }
        }
        result
    }

    suspend fun detail(id: Long): WorkoutDetail? = withContext(Dispatchers.IO) {
        val db = helper.readableDatabase
        val workout = db.query(
            DbContract.Workouts.TABLE, null,
            "${DbContract.Workouts.ID} = ?", arrayOf(id.toString()), null, null, null
        ).use { c ->
            if (!c.moveToFirst()) return@use null
            Workout(
                id = c.lng(DbContract.Workouts.ID),
                date = c.lng(DbContract.Workouts.DATE),
                title = c.str(DbContract.Workouts.TITLE),
                type = c.str(DbContract.Workouts.TYPE),
                durationMin = c.intOrNull(DbContract.Workouts.DURATION),
                notes = c.str(DbContract.Workouts.NOTES),
                createdAt = c.lng(DbContract.Workouts.CREATED_AT),
                updatedAt = c.lng(DbContract.Workouts.UPDATED_AT)
            )
        } ?: return@withContext null

        val exercises = mutableListOf<WorkoutExercise>()
        db.rawQuery(
            """
            SELECT we._id AS we_id, we.workout_id AS we_workout_id, we.exercise_id AS we_exercise_id,
                   e.name AS e_name, e.muscle_group AS e_group, we.position AS we_position
            FROM workout_exercises we
            JOIN exercises e ON e._id = we.exercise_id
            WHERE we.workout_id = ?
            ORDER BY we.position ASC, we._id ASC
            """.trimIndent(),
            arrayOf(id.toString())
        ).use { c ->
            while (c.moveToNext()) {
                exercises.add(
                    WorkoutExercise(
                        id = c.lng("we_id"),
                        workoutId = c.lng("we_workout_id"),
                        exerciseId = c.lng("we_exercise_id"),
                        name = c.str("e_name"),
                        muscleGroup = c.str("e_group"),
                        position = c.int("we_position")
                    )
                )
            }
        }

        val result = exercises.map { ex ->
            val sets = mutableListOf<WorkoutSet>()
            db.query(
                DbContract.Sets.TABLE, null,
                "${DbContract.Sets.WORKOUT_EXERCISE_ID} = ?", arrayOf(ex.id.toString()),
                null, null, "${DbContract.Sets.SET_NUMBER} ASC"
            ).use { c ->
                while (c.moveToNext()) {
                    sets.add(
                        WorkoutSet(
                            id = c.lng(DbContract.Sets.ID),
                            workoutExerciseId = c.lng(DbContract.Sets.WORKOUT_EXERCISE_ID),
                            setNumber = c.int(DbContract.Sets.SET_NUMBER),
                            weightKg = c.dbl(DbContract.Sets.WEIGHT_KG),
                            reps = c.int(DbContract.Sets.REPS),
                            isWarmup = c.int(DbContract.Sets.IS_WARMUP) == 1,
                            completed = c.int(DbContract.Sets.COMPLETED) == 1
                        )
                    )
                }
            }
            WorkoutExerciseWithSets(ex, sets)
        }
        WorkoutDetail(workout, result)
    }

    suspend fun deleteWorkout(id: Long) = withContext(Dispatchers.IO) {
        helper.writableDatabase.delete(
            DbContract.Workouts.TABLE, "${DbContract.Workouts.ID} = ?", arrayOf(id.toString())
        )
        Unit
    }

    suspend fun personalRecords(): List<PersonalRecord> = withContext(Dispatchers.IO) {
        val sql = """
            SELECT e.name AS e_name,
                   MAX(s.weight_kg) AS best_weight,
                   MAX(s.weight_kg * (1 + s.reps / 30.0)) AS best_1rm
            FROM workout_sets s
            JOIN workout_exercises we ON we._id = s.workout_exercise_id
            JOIN exercises e ON e._id = we.exercise_id
            WHERE s.is_warmup = 0 AND s.weight_kg > 0
            GROUP BY e._id, e.name
            ORDER BY best_1rm DESC
        """.trimIndent()
        val result = mutableListOf<PersonalRecord>()
        helper.readableDatabase.rawQuery(sql, null).use { c ->
            while (c.moveToNext()) {
                result.add(
                    PersonalRecord(
                        exerciseName = c.str("e_name"),
                        bestWeightKg = c.dbl("best_weight"),
                        best1Rm = c.dbl("best_1rm")
                    )
                )
            }
        }
        result
    }

    suspend fun workoutsBetween(startMs: Long, endMs: Long): List<Workout> = withContext(Dispatchers.IO) {
        val result = mutableListOf<Workout>()
        helper.readableDatabase.query(
            DbContract.Workouts.TABLE, null,
            "${DbContract.Workouts.DATE} >= ? AND ${DbContract.Workouts.DATE} < ?",
            arrayOf(startMs.toString(), endMs.toString()), null, null,
            "${DbContract.Workouts.DATE} ASC"
        ).use { c ->
            while (c.moveToNext()) {
                result.add(
                    Workout(
                        id = c.lng(DbContract.Workouts.ID),
                        date = c.lng(DbContract.Workouts.DATE),
                        title = c.str(DbContract.Workouts.TITLE),
                        type = c.str(DbContract.Workouts.TYPE),
                        durationMin = c.intOrNull(DbContract.Workouts.DURATION),
                        notes = c.str(DbContract.Workouts.NOTES),
                        createdAt = c.lng(DbContract.Workouts.CREATED_AT),
                        updatedAt = c.lng(DbContract.Workouts.UPDATED_AT)
                    )
                )
            }
        }
        result
    }

    suspend fun totalWorkouts(): Int = withContext(Dispatchers.IO) {
        helper.readableDatabase.rawQuery("SELECT COUNT(*) FROM workouts", null).use { c ->
            if (c.moveToFirst()) c.getInt(0) else 0
        }
    }

    suspend fun totalTonnage(): Double = withContext(Dispatchers.IO) {
        val sql = """
            SELECT COALESCE(SUM(s.weight_kg * s.reps), 0)
            FROM workout_sets s
            JOIN workout_exercises we ON we._id = s.workout_exercise_id
            WHERE s.is_warmup = 0
        """.trimIndent()
        helper.readableDatabase.rawQuery(sql, null).use { c ->
            if (c.moveToFirst()) c.getDouble(0) else 0.0
        }
    }
}
