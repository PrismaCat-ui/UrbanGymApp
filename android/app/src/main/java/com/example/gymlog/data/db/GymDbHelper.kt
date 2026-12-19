package com.example.gymlog.data.db

import android.content.ContentValues
import android.content.Context
import android.database.sqlite.SQLiteDatabase
import android.database.sqlite.SQLiteOpenHelper

class GymDbHelper private constructor(context: Context) :
    SQLiteOpenHelper(context, DbContract.DB_NAME, null, DbContract.DB_VERSION) {

    override fun onConfigure(db: SQLiteDatabase) {
        super.onConfigure(db)
        db.setForeignKeyConstraintsEnabled(true)
    }

    override fun onCreate(db: SQLiteDatabase) {
        db.execSQL(CREATE_EXERCISES)
        db.execSQL(CREATE_EXERCISES_NAME_INDEX)
        db.execSQL(CREATE_PROFILE)
        db.execSQL(CREATE_WORKOUTS)
        db.execSQL(CREATE_WORKOUTS_DATE_INDEX)
        db.execSQL(CREATE_WORKOUT_EXERCISES)
        db.execSQL(CREATE_WE_WORKOUT_INDEX)
        db.execSQL(CREATE_WE_EXERCISE_INDEX)
        db.execSQL(CREATE_WORKOUT_SETS)
        db.execSQL(CREATE_SETS_WE_INDEX)
        db.execSQL(CREATE_MEASUREMENTS)
        db.execSQL(CREATE_MEASUREMENTS_DATE_INDEX)
        db.execSQL(CREATE_FOODS)
        db.execSQL(CREATE_FOODS_BARCODE_INDEX)
        db.execSQL(CREATE_PORTIONS)
        db.execSQL(CREATE_RECIPES)
        db.execSQL(CREATE_RECIPE_ITEMS)
        db.execSQL(CREATE_RECIPE_ITEMS_INDEX)
        db.execSQL(CREATE_DIARY)
        db.execSQL(CREATE_DIARY_DATE_INDEX)
        db.execSQL(CREATE_DAILY_STEPS)
        db.execSQL(CREATE_DAILY_STEPS_DATE_INDEX)
        seedExercises(db)
        seedFoods(db)
    }

    override fun onUpgrade(db: SQLiteDatabase, oldVersion: Int, newVersion: Int) {
        if (oldVersion < 2) {
            db.execSQL("ALTER TABLE foods ADD COLUMN origin TEXT NOT NULL DEFAULT ''")
            db.execSQL("ALTER TABLE foods ADD COLUMN ingredients_text TEXT NOT NULL DEFAULT ''")
        }
        if (oldVersion < 3) {
            db.execSQL("ALTER TABLE user_profile ADD COLUMN weight_kg REAL CHECK (weight_kg IS NULL OR (weight_kg BETWEEN 20 AND 350))")
            db.execSQL(
                "UPDATE user_profile SET weight_kg = " +
                    "(SELECT weight_kg FROM body_measurements ORDER BY measured_at DESC, _id DESC LIMIT 1) " +
                    "WHERE _id = 1"
            )
            db.execSQL(CREATE_DAILY_STEPS)
            db.execSQL(CREATE_DAILY_STEPS_DATE_INDEX)
        }
    }

    private fun seedExercises(db: SQLiteDatabase) {
        SeedData.exercises.forEach { item ->
            val values = ContentValues().apply {
                put(DbContract.Exercises.NAME, item.name)
                put(DbContract.Exercises.MUSCLE_GROUP, item.muscleGroup)
                put(DbContract.Exercises.EQUIPMENT, item.equipment)
                put(DbContract.Exercises.IS_DEFAULT, 1)
            }
            db.insertWithOnConflict(
                DbContract.Exercises.TABLE, null, values, SQLiteDatabase.CONFLICT_IGNORE
            )
        }
    }

    private fun seedFoods(db: SQLiteDatabase) {
        val now = System.currentTimeMillis()
        SeedData.foods.forEach { item ->
            val values = ContentValues().apply {
                put(DbContract.Foods.NAME, item.name)
                put(DbContract.Foods.BRAND, item.brand)
                if (item.barcode != null) put(DbContract.Foods.BARCODE, item.barcode) else putNull(DbContract.Foods.BARCODE)
                put(DbContract.Foods.KCAL, item.kcal)
                put(DbContract.Foods.PROTEIN, item.protein)
                put(DbContract.Foods.FAT, item.fat)
                put(DbContract.Foods.CARBS, item.carbs)
                put(DbContract.Foods.FIBER, item.fiber)
                put(DbContract.Foods.SUGAR, 0.0)
                put(DbContract.Foods.SALT, 0.0)
                put(DbContract.Foods.BASIS, item.basis)
                if (item.density != null) put(DbContract.Foods.DENSITY, item.density) else putNull(DbContract.Foods.DENSITY)
                put(DbContract.Foods.SOURCE, item.source)
                put(DbContract.Foods.IS_VERIFIED, 1)
                put(DbContract.Foods.IS_ARCHIVED, 0)
                put(DbContract.Foods.CREATED_AT, now)
            }
            db.insertWithOnConflict(DbContract.Foods.TABLE, null, values, SQLiteDatabase.CONFLICT_IGNORE)
        }
        SeedData.portions.forEach { portion ->
            db.execSQL(
                "INSERT INTO ${DbContract.Portions.TABLE} " +
                    "(${DbContract.Portions.FOOD_ID}, ${DbContract.Portions.LABEL}, ${DbContract.Portions.GRAMS}, ${DbContract.Portions.IS_DEFAULT}) " +
                    "SELECT ${DbContract.Foods.ID}, ?, ?, 1 FROM ${DbContract.Foods.TABLE} WHERE ${DbContract.Foods.NAME} = ?",
                arrayOf(portion.label, portion.grams, portion.foodName)
            )
        }
    }

    companion object {
        @Volatile
        private var instance: GymDbHelper? = null

        fun get(context: Context): GymDbHelper =
            instance ?: synchronized(this) {
                instance ?: GymDbHelper(context.applicationContext).also { instance = it }
            }

        private const val CREATE_EXERCISES = """
            CREATE TABLE exercises (
                _id          INTEGER PRIMARY KEY AUTOINCREMENT,
                name         TEXT    NOT NULL,
                muscle_group TEXT    NOT NULL,
                equipment    TEXT    NOT NULL DEFAULT '',
                is_default   INTEGER NOT NULL DEFAULT 0 CHECK (is_default IN (0, 1))
            )
        """

        private const val CREATE_EXERCISES_NAME_INDEX =
            "CREATE UNIQUE INDEX ux_exercises_name ON exercises (name COLLATE NOCASE)"

        private const val CREATE_PROFILE = """
            CREATE TABLE user_profile (
                _id               INTEGER PRIMARY KEY CHECK (_id = 1),
                sex               TEXT    NOT NULL CHECK (sex IN ('male', 'female')),
                birth_date        INTEGER NOT NULL,
                height_cm         REAL    NOT NULL CHECK (height_cm BETWEEN 100 AND 250),
                activity_level    TEXT    NOT NULL DEFAULT 'moderate'
                                  CHECK (activity_level IN ('sedentary', 'light', 'moderate', 'high', 'very_high')),
                goal              TEXT    NOT NULL DEFAULT 'maintain'
                                  CHECK (goal IN ('cut', 'maintain', 'bulk')),
                target_weight_kg  REAL    CHECK (target_weight_kg IS NULL OR (target_weight_kg BETWEEN 20 AND 350)),
                updated_at        INTEGER NOT NULL,
                weight_kg         REAL    CHECK (weight_kg IS NULL OR (weight_kg BETWEEN 20 AND 350))
            )
        """

        private const val CREATE_WORKOUTS = """
            CREATE TABLE workouts (
                _id          INTEGER PRIMARY KEY AUTOINCREMENT,
                date         INTEGER NOT NULL,
                title        TEXT    NOT NULL DEFAULT '',
                type         TEXT    NOT NULL DEFAULT 'strength'
                             CHECK (type IN ('strength', 'cardio', 'mixed')),
                duration_min INTEGER CHECK (duration_min IS NULL OR duration_min >= 0),
                notes        TEXT    NOT NULL DEFAULT '',
                created_at   INTEGER NOT NULL,
                updated_at   INTEGER NOT NULL
            )
        """

        private const val CREATE_WORKOUTS_DATE_INDEX =
            "CREATE INDEX ix_workouts_date ON workouts (date DESC)"

        private const val CREATE_WORKOUT_EXERCISES = """
            CREATE TABLE workout_exercises (
                _id          INTEGER PRIMARY KEY AUTOINCREMENT,
                workout_id   INTEGER NOT NULL REFERENCES workouts (_id) ON DELETE CASCADE,
                exercise_id  INTEGER NOT NULL REFERENCES exercises (_id) ON DELETE RESTRICT,
                position     INTEGER NOT NULL DEFAULT 0,
                notes        TEXT    NOT NULL DEFAULT ''
            )
        """

        private const val CREATE_WE_WORKOUT_INDEX =
            "CREATE INDEX ix_we_workout ON workout_exercises (workout_id)"

        private const val CREATE_WE_EXERCISE_INDEX =
            "CREATE INDEX ix_we_exercise ON workout_exercises (exercise_id)"

        private const val CREATE_WORKOUT_SETS = """
            CREATE TABLE workout_sets (
                _id                 INTEGER PRIMARY KEY AUTOINCREMENT,
                workout_exercise_id INTEGER NOT NULL REFERENCES workout_exercises (_id) ON DELETE CASCADE,
                set_number          INTEGER NOT NULL,
                weight_kg           REAL    NOT NULL DEFAULT 0 CHECK (weight_kg >= 0),
                reps                INTEGER NOT NULL CHECK (reps > 0),
                rpe                 REAL    CHECK (rpe IS NULL OR (rpe BETWEEN 1 AND 10)),
                is_warmup           INTEGER NOT NULL DEFAULT 0 CHECK (is_warmup IN (0, 1)),
                completed           INTEGER NOT NULL DEFAULT 1 CHECK (completed IN (0, 1))
            )
        """

        private const val CREATE_SETS_WE_INDEX =
            "CREATE INDEX ix_sets_we ON workout_sets (workout_exercise_id)"

        private const val CREATE_MEASUREMENTS = """
            CREATE TABLE body_measurements (
                _id              INTEGER PRIMARY KEY AUTOINCREMENT,
                measured_at      INTEGER NOT NULL,
                weight_kg        REAL    NOT NULL CHECK (weight_kg BETWEEN 20 AND 350),
                body_fat_pct     REAL    CHECK (body_fat_pct IS NULL OR (body_fat_pct BETWEEN 2 AND 70)),
                muscle_mass_kg   REAL    CHECK (muscle_mass_kg IS NULL OR muscle_mass_kg > 0),
                water_pct        REAL    CHECK (water_pct IS NULL OR (water_pct BETWEEN 20 AND 75)),
                visceral_fat     REAL    CHECK (visceral_fat IS NULL OR (visceral_fat BETWEEN 1 AND 60)),
                bone_mass_kg     REAL    CHECK (bone_mass_kg IS NULL OR bone_mass_kg > 0),
                device_bmr_kcal  INTEGER CHECK (device_bmr_kcal IS NULL OR device_bmr_kcal > 0),
                waist_cm         REAL    CHECK (waist_cm IS NULL OR (waist_cm BETWEEN 30 AND 200)),
                neck_cm          REAL    CHECK (neck_cm IS NULL OR (neck_cm BETWEEN 20 AND 80)),
                hip_cm           REAL    CHECK (hip_cm IS NULL OR (hip_cm BETWEEN 50 AND 200)),
                chest_cm         REAL    CHECK (chest_cm IS NULL OR (chest_cm BETWEEN 50 AND 200)),
                arm_cm           REAL    CHECK (arm_cm IS NULL OR (arm_cm BETWEEN 15 AND 80)),
                thigh_cm         REAL    CHECK (thigh_cm IS NULL OR (thigh_cm BETWEEN 25 AND 100)),
                source           TEXT    NOT NULL DEFAULT 'manual'
                                 CHECK (source IN ('manual', 'scale', 'health_connect')),
                note             TEXT    NOT NULL DEFAULT '',
                created_at       INTEGER NOT NULL
            )
        """

        private const val CREATE_MEASUREMENTS_DATE_INDEX =
            "CREATE INDEX ix_measurements_date ON body_measurements (measured_at DESC)"

        private const val CREATE_FOODS = """
            CREATE TABLE foods (
                _id              INTEGER PRIMARY KEY AUTOINCREMENT,
                name             TEXT    NOT NULL,
                brand            TEXT    NOT NULL DEFAULT '',
                barcode          TEXT    UNIQUE,
                kcal_per_100g    REAL    NOT NULL CHECK (kcal_per_100g >= 0),
                protein_per_100g REAL    NOT NULL DEFAULT 0 CHECK (protein_per_100g >= 0),
                fat_per_100g     REAL    NOT NULL DEFAULT 0 CHECK (fat_per_100g >= 0),
                carbs_per_100g   REAL    NOT NULL DEFAULT 0 CHECK (carbs_per_100g >= 0),
                fiber_per_100g   REAL    NOT NULL DEFAULT 0 CHECK (fiber_per_100g >= 0),
                sugar_per_100g   REAL    NOT NULL DEFAULT 0 CHECK (sugar_per_100g >= 0),
                salt_per_100g    REAL    NOT NULL DEFAULT 0 CHECK (salt_per_100g >= 0),
                origin           TEXT    NOT NULL DEFAULT '',
                ingredients_text TEXT    NOT NULL DEFAULT '',
                basis            TEXT    NOT NULL DEFAULT 'g' CHECK (basis IN ('g', 'ml')),
                density_g_per_ml REAL    CHECK (density_g_per_ml IS NULL OR density_g_per_ml > 0),
                source           TEXT    NOT NULL DEFAULT 'custom'
                                 CHECK (source IN ('label', 'usda', 'open_food_facts', 'restaurant', 'custom')),
                is_verified      INTEGER NOT NULL DEFAULT 0 CHECK (is_verified IN (0, 1)),
                is_archived      INTEGER NOT NULL DEFAULT 0 CHECK (is_archived IN (0, 1)),
                created_at       INTEGER NOT NULL
            )
        """

        private const val CREATE_FOODS_BARCODE_INDEX =
            "CREATE UNIQUE INDEX ux_foods_barcode ON foods (barcode) WHERE barcode IS NOT NULL"

        private const val CREATE_PORTIONS = """
            CREATE TABLE food_portions (
                _id        INTEGER PRIMARY KEY AUTOINCREMENT,
                food_id    INTEGER NOT NULL REFERENCES foods (_id) ON DELETE CASCADE,
                label      TEXT    NOT NULL,
                grams      REAL    NOT NULL CHECK (grams > 0),
                is_default INTEGER NOT NULL DEFAULT 0 CHECK (is_default IN (0, 1))
            )
        """

        private const val CREATE_RECIPES = """
            CREATE TABLE recipes (
                _id             INTEGER PRIMARY KEY AUTOINCREMENT,
                name            TEXT    NOT NULL,
                notes           TEXT    NOT NULL DEFAULT '',
                total_raw_g     REAL    NOT NULL DEFAULT 0,
                cooked_weight_g REAL    CHECK (cooked_weight_g IS NULL OR cooked_weight_g > 0),
                servings        INTEGER CHECK (servings IS NULL OR servings > 0),
                created_at      INTEGER NOT NULL,
                updated_at      INTEGER NOT NULL
            )
        """

        private const val CREATE_RECIPE_ITEMS = """
            CREATE TABLE recipe_items (
                _id       INTEGER PRIMARY KEY AUTOINCREMENT,
                recipe_id INTEGER NOT NULL REFERENCES recipes (_id) ON DELETE CASCADE,
                food_id   INTEGER NOT NULL REFERENCES foods (_id) ON DELETE RESTRICT,
                weight_g  REAL    NOT NULL CHECK (weight_g > 0),
                note      TEXT    NOT NULL DEFAULT ''
            )
        """

        private const val CREATE_RECIPE_ITEMS_INDEX =
            "CREATE INDEX ix_recipe_items_recipe ON recipe_items (recipe_id)"

        private const val CREATE_DIARY = """
            CREATE TABLE diary_entries (
                _id                   INTEGER PRIMARY KEY AUTOINCREMENT,
                date                  TEXT    NOT NULL,
                meal                  TEXT    NOT NULL CHECK (meal IN ('breakfast', 'lunch', 'dinner', 'snack')),
                food_id               INTEGER REFERENCES foods (_id) ON DELETE RESTRICT,
                recipe_id             INTEGER REFERENCES recipes (_id) ON DELETE RESTRICT,
                amount_g              REAL    NOT NULL CHECK (amount_g > 0),
                kcal_per_100g_snap    REAL    NOT NULL,
                protein_per_100g_snap REAL    NOT NULL DEFAULT 0,
                fat_per_100g_snap     REAL    NOT NULL DEFAULT 0,
                carbs_per_100g_snap   REAL    NOT NULL DEFAULT 0,
                fiber_per_100g_snap   REAL    NOT NULL DEFAULT 0,
                entry_method          TEXT    NOT NULL DEFAULT 'food'
                                      CHECK (entry_method IN ('food', 'recipe', 'quick', 'ai', 'barcode')),
                confidence            TEXT    NOT NULL DEFAULT 'high'
                                      CHECK (confidence IN ('high', 'medium', 'low')),
                note                  TEXT    NOT NULL DEFAULT '',
                created_at            INTEGER NOT NULL,
                CHECK ((food_id IS NOT NULL) + (recipe_id IS NOT NULL) = 1)
            )
        """

        private const val CREATE_DIARY_DATE_INDEX =
            "CREATE INDEX ix_diary_date ON diary_entries (date)"

        private const val CREATE_DAILY_STEPS = """
            CREATE TABLE daily_steps (
                _id        INTEGER PRIMARY KEY AUTOINCREMENT,
                date       TEXT    NOT NULL UNIQUE,
                steps      INTEGER NOT NULL DEFAULT 0 CHECK (steps BETWEEN 0 AND 100000),
                source     TEXT    NOT NULL DEFAULT 'manual'
                           CHECK (source IN ('sensor', 'manual', 'health_connect')),
                updated_at INTEGER NOT NULL
            )
        """

        private const val CREATE_DAILY_STEPS_DATE_INDEX =
            "CREATE UNIQUE INDEX ux_daily_steps_date ON daily_steps (date)"
    }
}
