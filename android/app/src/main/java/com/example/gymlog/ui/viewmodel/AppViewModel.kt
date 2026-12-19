package com.example.gymlog.ui.viewmodel

import androidx.lifecycle.ViewModel
import com.example.gymlog.data.model.Meal
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

enum class AppTab(val label: String) {
    DIARY("Дневник"),
    WORKOUTS("Тренировки"),
    PROGRESS("Прогресс"),
    PROFILE("Профиль")
}

sealed interface Route {
    data class Tab(val tab: AppTab) : Route
    data class AddFood(val date: String, val meal: Meal) : Route
    data class EditFood(
        val foodId: Long? = null,
        val barcode: String? = null,
        val date: String,
        val meal: Meal
    ) : Route

    data class Scanner(val date: String, val meal: Meal) : Route
    data class Amount(
        val date: String,
        val meal: Meal,
        val foodId: Long? = null,
        val recipeId: Long? = null,
        val method: String = "food",
        val confidence: String = "high"
    ) : Route

    data class Recipes(val date: String, val meal: Meal) : Route
    data class RecipeEdit(val recipeId: Long? = null, val date: String, val meal: Meal) : Route
    data class Measurement(val measurementId: Long? = null) : Route
    data object ExerciseCatalog : Route
}

class AppViewModel : ViewModel() {

    private val _stack = MutableStateFlow<List<Route>>(listOf(Route.Tab(AppTab.DIARY)))
    val stack: StateFlow<List<Route>> = _stack.asStateFlow()

    val current: Route get() = _stack.value.last()

    fun navigate(route: Route) {
        _stack.value = _stack.value + route
    }

    fun replace(route: Route) {
        val s = _stack.value
        _stack.value = if (s.isEmpty()) listOf(route) else s.dropLast(1) + route
    }

    fun back(): Boolean {
        val s = _stack.value
        if (s.size <= 1) return false
        _stack.value = s.dropLast(1)
        return true
    }

    fun selectTab(tab: AppTab) {
        _stack.value = listOf(Route.Tab(tab))
    }
}
