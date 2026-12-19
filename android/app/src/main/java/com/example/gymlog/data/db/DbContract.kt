package com.example.gymlog.data.db

object DbContract {
    const val DB_NAME = "gymlog.db"
    const val DB_VERSION = 3

    object Exercises {
        const val TABLE = "exercises"
        const val ID = "_id"
        const val NAME = "name"
        const val MUSCLE_GROUP = "muscle_group"
        const val EQUIPMENT = "equipment"
        const val IS_DEFAULT = "is_default"
    }

    object Profile {
        const val TABLE = "user_profile"
        const val ID = "_id"
        const val SEX = "sex"
        const val BIRTH_DATE = "birth_date"
        const val HEIGHT_CM = "height_cm"
        const val ACTIVITY = "activity_level"
        const val GOAL = "goal"
        const val TARGET_WEIGHT = "target_weight_kg"
        const val UPDATED_AT = "updated_at"
        const val WEIGHT = "weight_kg"
    }

    object DailySteps {
        const val TABLE = "daily_steps"
        const val ID = "_id"
        const val DATE = "date"
        const val STEPS = "steps"
        const val SOURCE = "source"
        const val UPDATED_AT = "updated_at"
    }

    object Workouts {
        const val TABLE = "workouts"
        const val ID = "_id"
        const val DATE = "date"
        const val TITLE = "title"
        const val TYPE = "type"
        const val DURATION = "duration_min"
        const val NOTES = "notes"
        const val CREATED_AT = "created_at"
        const val UPDATED_AT = "updated_at"
    }

    object WorkoutExercises {
        const val TABLE = "workout_exercises"
        const val ID = "_id"
        const val WORKOUT_ID = "workout_id"
        const val EXERCISE_ID = "exercise_id"
        const val POSITION = "position"
        const val NOTES = "notes"
    }

    object Sets {
        const val TABLE = "workout_sets"
        const val ID = "_id"
        const val WORKOUT_EXERCISE_ID = "workout_exercise_id"
        const val SET_NUMBER = "set_number"
        const val WEIGHT_KG = "weight_kg"
        const val REPS = "reps"
        const val RPE = "rpe"
        const val IS_WARMUP = "is_warmup"
        const val COMPLETED = "completed"
    }

    object Measurements {
        const val TABLE = "body_measurements"
        const val ID = "_id"
        const val MEASURED_AT = "measured_at"
        const val WEIGHT_KG = "weight_kg"
        const val BODY_FAT_PCT = "body_fat_pct"
        const val MUSCLE_MASS_KG = "muscle_mass_kg"
        const val WATER_PCT = "water_pct"
        const val VISCERAL_FAT = "visceral_fat"
        const val BONE_MASS_KG = "bone_mass_kg"
        const val DEVICE_BMR = "device_bmr_kcal"
        const val WAIST_CM = "waist_cm"
        const val NECK_CM = "neck_cm"
        const val HIP_CM = "hip_cm"
        const val CHEST_CM = "chest_cm"
        const val ARM_CM = "arm_cm"
        const val THIGH_CM = "thigh_cm"
        const val SOURCE = "source"
        const val NOTE = "note"
        const val CREATED_AT = "created_at"
    }

    object Foods {
        const val TABLE = "foods"
        const val ID = "_id"
        const val NAME = "name"
        const val BRAND = "brand"
        const val BARCODE = "barcode"
        const val KCAL = "kcal_per_100g"
        const val PROTEIN = "protein_per_100g"
        const val FAT = "fat_per_100g"
        const val CARBS = "carbs_per_100g"
        const val FIBER = "fiber_per_100g"
        const val SUGAR = "sugar_per_100g"
        const val SALT = "salt_per_100g"
        const val ORIGIN = "origin"
        const val INGREDIENTS = "ingredients_text"
        const val BASIS = "basis"
        const val DENSITY = "density_g_per_ml"
        const val SOURCE = "source"
        const val IS_VERIFIED = "is_verified"
        const val IS_ARCHIVED = "is_archived"
        const val CREATED_AT = "created_at"
    }

    object Portions {
        const val TABLE = "food_portions"
        const val ID = "_id"
        const val FOOD_ID = "food_id"
        const val LABEL = "label"
        const val GRAMS = "grams"
        const val IS_DEFAULT = "is_default"
    }

    object Recipes {
        const val TABLE = "recipes"
        const val ID = "_id"
        const val NAME = "name"
        const val NOTES = "notes"
        const val TOTAL_RAW_G = "total_raw_g"
        const val COOKED_WEIGHT_G = "cooked_weight_g"
        const val SERVINGS = "servings"
        const val CREATED_AT = "created_at"
        const val UPDATED_AT = "updated_at"
    }

    object RecipeItems {
        const val TABLE = "recipe_items"
        const val ID = "_id"
        const val RECIPE_ID = "recipe_id"
        const val FOOD_ID = "food_id"
        const val WEIGHT_G = "weight_g"
        const val NOTE = "note"
    }

    object Diary {
        const val TABLE = "diary_entries"
        const val ID = "_id"
        const val DATE = "date"
        const val MEAL = "meal"
        const val FOOD_ID = "food_id"
        const val RECIPE_ID = "recipe_id"
        const val AMOUNT_G = "amount_g"
        const val KCAL_SNAP = "kcal_per_100g_snap"
        const val PROTEIN_SNAP = "protein_per_100g_snap"
        const val FAT_SNAP = "fat_per_100g_snap"
        const val CARBS_SNAP = "carbs_per_100g_snap"
        const val FIBER_SNAP = "fiber_per_100g_snap"
        const val ENTRY_METHOD = "entry_method"
        const val CONFIDENCE = "confidence"
        const val NOTE = "note"
        const val CREATED_AT = "created_at"
    }
}
