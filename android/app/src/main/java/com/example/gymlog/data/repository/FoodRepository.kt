package com.example.gymlog.data.repository

import android.content.ContentValues
import android.database.Cursor
import android.database.sqlite.SQLiteConstraintException
import com.example.gymlog.data.db.DbContract
import com.example.gymlog.data.db.GymDbHelper
import com.example.gymlog.data.model.DayTotals
import com.example.gymlog.data.model.DiaryEntry
import com.example.gymlog.data.model.DiaryEntryDraft
import com.example.gymlog.data.model.Food
import com.example.gymlog.data.model.FoodPortion
import com.example.gymlog.data.model.Meal
import com.example.gymlog.data.model.Recipe
import com.example.gymlog.data.model.RecipeDetails
import com.example.gymlog.data.model.RecipeIngredient
import com.example.gymlog.domain.calculations.RecipeCalculator
import com.example.gymlog.domain.calculations.RecipeIngredientInput
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

class FoodRepository(private val helper: GymDbHelper) {

    private val foodColumns = arrayOf(
        DbContract.Foods.ID, DbContract.Foods.NAME, DbContract.Foods.BRAND, DbContract.Foods.BARCODE,
        DbContract.Foods.KCAL, DbContract.Foods.PROTEIN, DbContract.Foods.FAT, DbContract.Foods.CARBS,
        DbContract.Foods.FIBER, DbContract.Foods.SUGAR, DbContract.Foods.SALT,
        DbContract.Foods.ORIGIN, DbContract.Foods.INGREDIENTS, DbContract.Foods.BASIS,
        DbContract.Foods.DENSITY, DbContract.Foods.SOURCE, DbContract.Foods.IS_VERIFIED,
        DbContract.Foods.IS_ARCHIVED, DbContract.Foods.CREATED_AT
    )

    private fun Cursor.toFood(): Food = Food(
        id = lng(DbContract.Foods.ID),
        name = str(DbContract.Foods.NAME),
        brand = str(DbContract.Foods.BRAND),
        barcode = strOrNull(DbContract.Foods.BARCODE),
        kcalPer100g = dbl(DbContract.Foods.KCAL),
        proteinPer100g = dbl(DbContract.Foods.PROTEIN),
        fatPer100g = dbl(DbContract.Foods.FAT),
        carbsPer100g = dbl(DbContract.Foods.CARBS),
        fiberPer100g = dbl(DbContract.Foods.FIBER),
        sugarPer100g = dbl(DbContract.Foods.SUGAR),
        saltPer100g = dbl(DbContract.Foods.SALT),
        origin = str(DbContract.Foods.ORIGIN),
        ingredientsText = str(DbContract.Foods.INGREDIENTS),
        basis = str(DbContract.Foods.BASIS),
        densityGPerMl = dblOrNull(DbContract.Foods.DENSITY),
        source = str(DbContract.Foods.SOURCE),
        isVerified = int(DbContract.Foods.IS_VERIFIED) == 1,
        isArchived = int(DbContract.Foods.IS_ARCHIVED) == 1,
        createdAt = lng(DbContract.Foods.CREATED_AT)
    )

    suspend fun allFoods(): List<Food> = withContext(Dispatchers.IO) {
        val db = helper.readableDatabase
        val result = mutableListOf<Food>()
        db.query(
            DbContract.Foods.TABLE, foodColumns,
            "${DbContract.Foods.IS_ARCHIVED} = 0", null, null, null,
            "${DbContract.Foods.NAME} COLLATE NOCASE ASC"
        ).use { c ->
            while (c.moveToNext()) result.add(c.toFood())
        }
        result
    }

    suspend fun getFood(id: Long): Food? = withContext(Dispatchers.IO) {
        val db = helper.readableDatabase
        db.query(
            DbContract.Foods.TABLE, foodColumns,
            "${DbContract.Foods.ID} = ?", arrayOf(id.toString()), null, null, null
        ).use { c -> if (c.moveToFirst()) c.toFood() else null }
    }

    suspend fun findByBarcode(gtin14: String): Food? = withContext(Dispatchers.IO) {
        val db = helper.readableDatabase
        db.query(
            DbContract.Foods.TABLE, foodColumns,
            "${DbContract.Foods.BARCODE} = ? AND ${DbContract.Foods.IS_ARCHIVED} = 0",
            arrayOf(gtin14), null, null, null
        ).use { c -> if (c.moveToFirst()) c.toFood() else null }
    }

    suspend fun insertFood(food: Food): Long = withContext(Dispatchers.IO) {
        val db = helper.writableDatabase
        val now = if (food.createdAt == 0L) System.currentTimeMillis() else food.createdAt
        val values = ContentValues().apply {
            put(DbContract.Foods.NAME, food.name.trim())
            put(DbContract.Foods.BRAND, food.brand.trim())
            if (food.barcode.isNullOrBlank()) putNull(DbContract.Foods.BARCODE)
            else put(DbContract.Foods.BARCODE, food.barcode)
            put(DbContract.Foods.KCAL, food.kcalPer100g)
            put(DbContract.Foods.PROTEIN, food.proteinPer100g)
            put(DbContract.Foods.FAT, food.fatPer100g)
            put(DbContract.Foods.CARBS, food.carbsPer100g)
            put(DbContract.Foods.FIBER, food.fiberPer100g)
            put(DbContract.Foods.SUGAR, food.sugarPer100g)
            put(DbContract.Foods.SALT, food.saltPer100g)
            put(DbContract.Foods.ORIGIN, food.origin)
            put(DbContract.Foods.INGREDIENTS, food.ingredientsText)
            put(DbContract.Foods.BASIS, food.basis)
            if (food.densityGPerMl != null) put(DbContract.Foods.DENSITY, food.densityGPerMl)
            else putNull(DbContract.Foods.DENSITY)
            put(DbContract.Foods.SOURCE, food.source)
            put(DbContract.Foods.IS_VERIFIED, if (food.isVerified) 1 else 0)
            put(DbContract.Foods.IS_ARCHIVED, 0)
            put(DbContract.Foods.CREATED_AT, now)
        }
        val id = db.insertWithOnConflict(
            DbContract.Foods.TABLE, null, values, android.database.sqlite.SQLiteDatabase.CONFLICT_IGNORE
        )
        if (id != -1L) id
        else if (!food.barcode.isNullOrBlank()) {
            db.query(
                DbContract.Foods.TABLE, arrayOf(DbContract.Foods.ID),
                "${DbContract.Foods.BARCODE} = ?", arrayOf(food.barcode), null, null, null
            ).use { c -> if (c.moveToFirst()) c.lng(DbContract.Foods.ID) else throw SQLiteConstraintException("food_insert_failed") }
        } else throw SQLiteConstraintException("food_insert_failed")
    }

    suspend fun updateFood(food: Food) = withContext(Dispatchers.IO) {
        val values = ContentValues().apply {
            put(DbContract.Foods.NAME, food.name.trim())
            put(DbContract.Foods.BRAND, food.brand.trim())
            if (food.barcode.isNullOrBlank()) putNull(DbContract.Foods.BARCODE)
            else put(DbContract.Foods.BARCODE, food.barcode)
            put(DbContract.Foods.KCAL, food.kcalPer100g)
            put(DbContract.Foods.PROTEIN, food.proteinPer100g)
            put(DbContract.Foods.FAT, food.fatPer100g)
            put(DbContract.Foods.CARBS, food.carbsPer100g)
            put(DbContract.Foods.FIBER, food.fiberPer100g)
            put(DbContract.Foods.SUGAR, food.sugarPer100g)
            put(DbContract.Foods.SALT, food.saltPer100g)
            put(DbContract.Foods.ORIGIN, food.origin)
            put(DbContract.Foods.INGREDIENTS, food.ingredientsText)
            put(DbContract.Foods.BASIS, food.basis)
            if (food.densityGPerMl != null) put(DbContract.Foods.DENSITY, food.densityGPerMl)
            else putNull(DbContract.Foods.DENSITY)
            put(DbContract.Foods.SOURCE, food.source)
        }
        helper.writableDatabase.update(
            DbContract.Foods.TABLE, values, "${DbContract.Foods.ID} = ?", arrayOf(food.id.toString())
        )
        Unit
    }

    suspend fun archiveFood(id: Long) = withContext(Dispatchers.IO) {
        val values = ContentValues().apply { put(DbContract.Foods.IS_ARCHIVED, 1) }
        helper.writableDatabase.update(
            DbContract.Foods.TABLE, values, "${DbContract.Foods.ID} = ?", arrayOf(id.toString())
        )
        Unit
    }

    suspend fun portionsForFood(foodId: Long): List<FoodPortion> = withContext(Dispatchers.IO) {
        val db = helper.readableDatabase
        val result = mutableListOf<FoodPortion>()
        db.query(
            DbContract.Portions.TABLE, null,
            "${DbContract.Portions.FOOD_ID} = ?", arrayOf(foodId.toString()), null, null, null
        ).use { c ->
            while (c.moveToNext()) {
                result.add(
                    FoodPortion(
                        id = c.lng(DbContract.Portions.ID),
                        foodId = c.lng(DbContract.Portions.FOOD_ID),
                        label = c.str(DbContract.Portions.LABEL),
                        grams = c.dbl(DbContract.Portions.GRAMS),
                        isDefault = c.int(DbContract.Portions.IS_DEFAULT) == 1
                    )
                )
            }
        }
        result
    }

    private fun Cursor.toDiaryEntry(): DiaryEntry = DiaryEntry(
        id = lng("entry_id"),
        date = str("entry_date"),
        meal = Meal.fromKey(str("entry_meal")),
        foodId = lngOrNull("entry_food_id"),
        recipeId = lngOrNull("entry_recipe_id"),
        name = str("entry_name"),
        amountG = dbl("entry_amount_g"),
        kcalPer100g = dbl("entry_kcal"),
        proteinPer100g = dbl("entry_protein"),
        fatPer100g = dbl("entry_fat"),
        carbsPer100g = dbl("entry_carbs"),
        fiberPer100g = dbl("entry_fiber"),
        entryMethod = str("entry_method"),
        confidence = str("entry_confidence"),
        note = str("entry_note"),
        createdAt = lng("entry_created_at")
    )

    suspend fun diaryForDate(date: String): List<DiaryEntry> = withContext(Dispatchers.IO) {
        val db = helper.readableDatabase
        val sql = """
            SELECT d._id AS entry_id, d.date AS entry_date, d.meal AS entry_meal,
                   d.food_id AS entry_food_id, d.recipe_id AS entry_recipe_id,
                   COALESCE(f.name, r.name, 'Запись') AS entry_name,
                   d.amount_g AS entry_amount_g,
                   d.kcal_per_100g_snap AS entry_kcal,
                   d.protein_per_100g_snap AS entry_protein,
                   d.fat_per_100g_snap AS entry_fat,
                   d.carbs_per_100g_snap AS entry_carbs,
                   d.fiber_per_100g_snap AS entry_fiber,
                   d.entry_method AS entry_method, d.confidence AS entry_confidence,
                   d.note AS entry_note, d.created_at AS entry_created_at
            FROM diary_entries d
            LEFT JOIN foods f ON f._id = d.food_id
            LEFT JOIN recipes r ON r._id = d.recipe_id
            WHERE d.date = ?
            ORDER BY d.created_at ASC, d._id ASC
        """.trimIndent()
        val result = mutableListOf<DiaryEntry>()
        db.rawQuery(sql, arrayOf(date)).use { c ->
            while (c.moveToNext()) result.add(c.toDiaryEntry())
        }
        result
    }

    suspend fun insertDiaryEntry(draft: DiaryEntryDraft): Long = withContext(Dispatchers.IO) {
        val db = helper.writableDatabase
        val values = ContentValues().apply {
            put(DbContract.Diary.DATE, draft.date)
            put(DbContract.Diary.MEAL, draft.meal.key)
            if (draft.foodId != null) put(DbContract.Diary.FOOD_ID, draft.foodId) else putNull(DbContract.Diary.FOOD_ID)
            if (draft.recipeId != null) put(DbContract.Diary.RECIPE_ID, draft.recipeId) else putNull(DbContract.Diary.RECIPE_ID)
            put(DbContract.Diary.AMOUNT_G, draft.amountG)
            put(DbContract.Diary.KCAL_SNAP, draft.kcalPer100g)
            put(DbContract.Diary.PROTEIN_SNAP, draft.proteinPer100g)
            put(DbContract.Diary.FAT_SNAP, draft.fatPer100g)
            put(DbContract.Diary.CARBS_SNAP, draft.carbsPer100g)
            put(DbContract.Diary.FIBER_SNAP, draft.fiberPer100g)
            put(DbContract.Diary.ENTRY_METHOD, draft.entryMethod)
            put(DbContract.Diary.CONFIDENCE, draft.confidence)
            put(DbContract.Diary.NOTE, draft.note)
            put(DbContract.Diary.CREATED_AT, System.currentTimeMillis())
        }
        db.insertOrThrow(DbContract.Diary.TABLE, null, values)
    }

    suspend fun updateDiaryAmount(id: Long, amountG: Double) = withContext(Dispatchers.IO) {
        val values = ContentValues().apply { put(DbContract.Diary.AMOUNT_G, amountG) }
        helper.writableDatabase.update(
            DbContract.Diary.TABLE, values, "${DbContract.Diary.ID} = ?", arrayOf(id.toString())
        )
        Unit
    }

    suspend fun deleteDiaryEntry(id: Long) = withContext(Dispatchers.IO) {
        helper.writableDatabase.delete(
            DbContract.Diary.TABLE, "${DbContract.Diary.ID} = ?", arrayOf(id.toString())
        )
        Unit
    }

    suspend fun dayTotals(date: String): DayTotals = withContext(Dispatchers.IO) {
        val db = helper.readableDatabase
        val sql = """
            SELECT COALESCE(SUM(amount_g * kcal_per_100g_snap / 100.0), 0) AS kcal,
                   COALESCE(SUM(amount_g * protein_per_100g_snap / 100.0), 0) AS protein_g,
                   COALESCE(SUM(amount_g * fat_per_100g_snap / 100.0), 0) AS fat_g,
                   COALESCE(SUM(amount_g * carbs_per_100g_snap / 100.0), 0) AS carbs_g,
                   COALESCE(SUM(amount_g * fiber_per_100g_snap / 100.0), 0) AS fiber_g
            FROM diary_entries WHERE date = ?
        """.trimIndent()
        db.rawQuery(sql, arrayOf(date)).use { c ->
            if (c.moveToFirst()) {
                DayTotals(
                    kcal = c.dbl("kcal"),
                    proteinG = c.dbl("protein_g"),
                    fatG = c.dbl("fat_g"),
                    carbsG = c.dbl("carbs_g"),
                    fiberG = c.dbl("fiber_g")
                )
            } else DayTotals()
        }
    }

    private fun Cursor.toRecipe(): Recipe = Recipe(
        id = lng(DbContract.Recipes.ID),
        name = str(DbContract.Recipes.NAME),
        notes = str(DbContract.Recipes.NOTES),
        cookedWeightG = dblOrNull(DbContract.Recipes.COOKED_WEIGHT_G),
        servings = intOrNull(DbContract.Recipes.SERVINGS),
        createdAt = lng(DbContract.Recipes.CREATED_AT),
        updatedAt = lng(DbContract.Recipes.UPDATED_AT)
    )

    suspend fun recipes(): List<Recipe> = withContext(Dispatchers.IO) {
        val db = helper.readableDatabase
        val result = mutableListOf<Recipe>()
        db.query(
            DbContract.Recipes.TABLE, null, null, null, null, null,
            "${DbContract.Recipes.NAME} COLLATE NOCASE ASC"
        ).use { c -> while (c.moveToNext()) result.add(c.toRecipe()) }
        result
    }

    suspend fun recipeDetails(id: Long): RecipeDetails? = withContext(Dispatchers.IO) {
        val db = helper.readableDatabase
        val recipe = db.query(
            DbContract.Recipes.TABLE, null,
            "${DbContract.Recipes.ID} = ?", arrayOf(id.toString()), null, null, null
        ).use { c -> if (c.moveToFirst()) c.toRecipe() else null } ?: return@withContext null

        val sql = """
            SELECT ri._id AS item_id, ri.recipe_id AS item_recipe_id, ri.food_id AS item_food_id,
                   f.name AS item_food_name, ri.weight_g AS item_weight_g, ri.note AS item_note,
                   f.kcal_per_100g AS f_kcal, f.protein_per_100g AS f_protein, f.fat_per_100g AS f_fat,
                   f.carbs_per_100g AS f_carbs, f.fiber_per_100g AS f_fiber
            FROM recipe_items ri
            JOIN foods f ON f._id = ri.food_id
            WHERE ri.recipe_id = ?
            ORDER BY ri._id ASC
        """.trimIndent()
        val items = mutableListOf<RecipeIngredient>()
        val inputs = mutableListOf<RecipeIngredientInput>()
        db.rawQuery(sql, arrayOf(id.toString())).use { c ->
            while (c.moveToNext()) {
                val weight = c.dbl("item_weight_g")
                items.add(
                    RecipeIngredient(
                        id = c.lng("item_id"),
                        recipeId = c.lng("item_recipe_id"),
                        foodId = c.lng("item_food_id"),
                        foodName = c.str("item_food_name"),
                        weightG = weight,
                        note = c.str("item_note")
                    )
                )
                inputs.add(
                    RecipeIngredientInput(
                        weightG = weight,
                        per100 = com.example.gymlog.domain.calculations.NutrientsPer100g(
                            kcal = c.dbl("f_kcal"),
                            proteinG = c.dbl("f_protein"),
                            fatG = c.dbl("f_fat"),
                            carbsG = c.dbl("f_carbs"),
                            fiberG = c.dbl("f_fiber")
                        )
                    )
                )
            }
        }
        val per100 = RecipeCalculator.calculate(inputs, recipe.cookedWeightG)
        RecipeDetails(recipe, items, per100)
    }

    suspend fun saveRecipe(recipe: Recipe, items: List<Pair<Long, Double>>): Long = withContext(Dispatchers.IO) {
        require(recipe.name.isNotBlank()) { "recipe_name" }
        require(items.isNotEmpty() && items.all { it.second > 0.0 }) { "recipe_items" }
        val db = helper.writableDatabase
        val now = System.currentTimeMillis()
        val totalRaw = items.sumOf { it.second }
        db.beginTransaction()
        try {
            val values = ContentValues().apply {
                put(DbContract.Recipes.NAME, recipe.name.trim())
                put(DbContract.Recipes.NOTES, recipe.notes.trim())
                put(DbContract.Recipes.TOTAL_RAW_G, totalRaw)
                if (recipe.cookedWeightG != null) put(DbContract.Recipes.COOKED_WEIGHT_G, recipe.cookedWeightG)
                else putNull(DbContract.Recipes.COOKED_WEIGHT_G)
                if (recipe.servings != null) put(DbContract.Recipes.SERVINGS, recipe.servings)
                else putNull(DbContract.Recipes.SERVINGS)
                put(DbContract.Recipes.UPDATED_AT, now)
            }
            val recipeId: Long
            if (recipe.id == 0L) {
                values.put(DbContract.Recipes.CREATED_AT, now)
                recipeId = db.insertOrThrow(DbContract.Recipes.TABLE, null, values)
            } else {
                recipeId = recipe.id
                db.update(DbContract.Recipes.TABLE, values, "${DbContract.Recipes.ID} = ?", arrayOf(recipeId.toString()))
                db.delete(DbContract.RecipeItems.TABLE, "${DbContract.RecipeItems.RECIPE_ID} = ?", arrayOf(recipeId.toString()))
            }
            items.forEach { (foodId, weight) ->
                val itemValues = ContentValues().apply {
                    put(DbContract.RecipeItems.RECIPE_ID, recipeId)
                    put(DbContract.RecipeItems.FOOD_ID, foodId)
                    put(DbContract.RecipeItems.WEIGHT_G, weight)
                    put(DbContract.RecipeItems.NOTE, "")
                }
                db.insertOrThrow(DbContract.RecipeItems.TABLE, null, itemValues)
            }
            db.setTransactionSuccessful()
            recipeId
        } finally {
            db.endTransaction()
        }
    }

    suspend fun deleteRecipe(id: Long): Boolean = withContext(Dispatchers.IO) {
        try {
            helper.writableDatabase.delete(DbContract.Recipes.TABLE, "${DbContract.Recipes.ID} = ?", arrayOf(id.toString()))
            true
        } catch (e: SQLiteConstraintException) {
            false
        }
    }
}
