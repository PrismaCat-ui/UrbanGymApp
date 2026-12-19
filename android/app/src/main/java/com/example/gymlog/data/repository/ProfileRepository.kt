package com.example.gymlog.data.repository

import android.content.ContentValues
import android.database.Cursor
import com.example.gymlog.data.db.DbContract
import com.example.gymlog.data.db.GymDbHelper
import com.example.gymlog.data.model.ActivityLevel
import com.example.gymlog.data.model.BodyMeasurement
import com.example.gymlog.data.model.Goal
import com.example.gymlog.data.model.Sex
import com.example.gymlog.data.model.UserProfile
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

class ProfileRepository(private val helper: GymDbHelper) {

    private fun Cursor.toProfile(): UserProfile = UserProfile(
        sex = Sex.fromKey(str(DbContract.Profile.SEX)),
        birthDate = lng(DbContract.Profile.BIRTH_DATE),
        heightCm = dbl(DbContract.Profile.HEIGHT_CM),
        activity = ActivityLevel.fromKey(str(DbContract.Profile.ACTIVITY)),
        goal = Goal.fromKey(str(DbContract.Profile.GOAL)),
        targetWeightKg = dblOrNull(DbContract.Profile.TARGET_WEIGHT),
        updatedAt = lng(DbContract.Profile.UPDATED_AT),
        weightKg = dblOrNull(DbContract.Profile.WEIGHT)
    )

    suspend fun getProfile(): UserProfile? = withContext(Dispatchers.IO) {
        helper.readableDatabase.query(
            DbContract.Profile.TABLE, null,
            "${DbContract.Profile.ID} = 1", null, null, null, null
        ).use { c -> if (c.moveToFirst()) c.toProfile() else null }
    }

    suspend fun saveProfile(profile: UserProfile) = withContext(Dispatchers.IO) {
        val values = ContentValues().apply {
            put(DbContract.Profile.ID, 1)
            put(DbContract.Profile.SEX, profile.sex.key)
            put(DbContract.Profile.BIRTH_DATE, profile.birthDate)
            put(DbContract.Profile.HEIGHT_CM, profile.heightCm)
            put(DbContract.Profile.ACTIVITY, profile.activity.key)
            put(DbContract.Profile.GOAL, profile.goal.key)
            if (profile.targetWeightKg != null) put(DbContract.Profile.TARGET_WEIGHT, profile.targetWeightKg)
            else putNull(DbContract.Profile.TARGET_WEIGHT)
            if (profile.weightKg != null) put(DbContract.Profile.WEIGHT, profile.weightKg)
            else putNull(DbContract.Profile.WEIGHT)
            put(DbContract.Profile.UPDATED_AT, System.currentTimeMillis())
        }
        helper.writableDatabase.insertWithOnConflict(
            DbContract.Profile.TABLE, null, values,
            android.database.sqlite.SQLiteDatabase.CONFLICT_REPLACE
        )
        Unit
    }

    private fun Cursor.toMeasurement(): BodyMeasurement = BodyMeasurement(
        id = lng(DbContract.Measurements.ID),
        measuredAt = lng(DbContract.Measurements.MEASURED_AT),
        weightKg = dbl(DbContract.Measurements.WEIGHT_KG),
        bodyFatPct = dblOrNull(DbContract.Measurements.BODY_FAT_PCT),
        muscleMassKg = dblOrNull(DbContract.Measurements.MUSCLE_MASS_KG),
        waterPct = dblOrNull(DbContract.Measurements.WATER_PCT),
        visceralFat = dblOrNull(DbContract.Measurements.VISCERAL_FAT),
        boneMassKg = dblOrNull(DbContract.Measurements.BONE_MASS_KG),
        deviceBmrKcal = intOrNull(DbContract.Measurements.DEVICE_BMR),
        waistCm = dblOrNull(DbContract.Measurements.WAIST_CM),
        neckCm = dblOrNull(DbContract.Measurements.NECK_CM),
        hipCm = dblOrNull(DbContract.Measurements.HIP_CM),
        chestCm = dblOrNull(DbContract.Measurements.CHEST_CM),
        armCm = dblOrNull(DbContract.Measurements.ARM_CM),
        thighCm = dblOrNull(DbContract.Measurements.THIGH_CM),
        source = str(DbContract.Measurements.SOURCE),
        note = str(DbContract.Measurements.NOTE),
        createdAt = lng(DbContract.Measurements.CREATED_AT)
    )

    suspend fun measurements(): List<BodyMeasurement> = withContext(Dispatchers.IO) {
        val result = mutableListOf<BodyMeasurement>()
        helper.readableDatabase.query(
            DbContract.Measurements.TABLE, null, null, null, null, null,
            "${DbContract.Measurements.MEASURED_AT} DESC, ${DbContract.Measurements.ID} DESC"
        ).use { c -> while (c.moveToNext()) result.add(c.toMeasurement()) }
        result
    }

    suspend fun latestMeasurement(): BodyMeasurement? = measurements().firstOrNull()

    suspend fun insertMeasurement(m: BodyMeasurement): Long = withContext(Dispatchers.IO) {
        val now = System.currentTimeMillis()
        val values = ContentValues().apply {
            put(DbContract.Measurements.MEASURED_AT, if (m.measuredAt == 0L) now else m.measuredAt)
            put(DbContract.Measurements.WEIGHT_KG, m.weightKg)
            putOrNull(DbContract.Measurements.BODY_FAT_PCT, m.bodyFatPct)
            putOrNull(DbContract.Measurements.MUSCLE_MASS_KG, m.muscleMassKg)
            putOrNull(DbContract.Measurements.WATER_PCT, m.waterPct)
            putOrNull(DbContract.Measurements.VISCERAL_FAT, m.visceralFat)
            putOrNull(DbContract.Measurements.BONE_MASS_KG, m.boneMassKg)
            if (m.deviceBmrKcal != null) put(DbContract.Measurements.DEVICE_BMR, m.deviceBmrKcal)
            else putNull(DbContract.Measurements.DEVICE_BMR)
            putOrNull(DbContract.Measurements.WAIST_CM, m.waistCm)
            putOrNull(DbContract.Measurements.NECK_CM, m.neckCm)
            putOrNull(DbContract.Measurements.HIP_CM, m.hipCm)
            putOrNull(DbContract.Measurements.CHEST_CM, m.chestCm)
            putOrNull(DbContract.Measurements.ARM_CM, m.armCm)
            putOrNull(DbContract.Measurements.THIGH_CM, m.thighCm)
            put(DbContract.Measurements.SOURCE, m.source)
            put(DbContract.Measurements.NOTE, m.note)
            put(DbContract.Measurements.CREATED_AT, if (m.createdAt == 0L) now else m.createdAt)
        }
        val db = helper.writableDatabase
        val id = db.insertOrThrow(DbContract.Measurements.TABLE, null, values)
        syncProfileWeight(db)
        id
    }

    suspend fun deleteMeasurement(id: Long) = withContext(Dispatchers.IO) {
        val db = helper.writableDatabase
        db.delete(DbContract.Measurements.TABLE, "${DbContract.Measurements.ID} = ?", arrayOf(id.toString()))
        syncProfileWeight(db)
        Unit
    }

    private fun syncProfileWeight(db: android.database.sqlite.SQLiteDatabase) {
        db.execSQL(
            "UPDATE user_profile SET weight_kg = " +
                "(SELECT weight_kg FROM body_measurements ORDER BY measured_at DESC, _id DESC LIMIT 1) " +
                "WHERE _id = 1"
        )
    }

    private fun ContentValues.putOrNull(key: String, value: Double?) {
        if (value != null) put(key, value) else putNull(key)
    }
}
