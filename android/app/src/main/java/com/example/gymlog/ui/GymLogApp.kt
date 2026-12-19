package com.example.gymlog.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.FitnessCenter
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.Restaurant
import androidx.compose.material.icons.filled.ShowChart
import androidx.compose.material3.Icon
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.example.gymlog.ui.screens.AddFoodScreen
import com.example.gymlog.ui.screens.AmountScreen
import com.example.gymlog.ui.screens.DiaryTab
import com.example.gymlog.ui.screens.ExerciseCatalogScreen
import com.example.gymlog.ui.screens.FoodEditScreen
import com.example.gymlog.ui.screens.MeasurementScreen
import com.example.gymlog.ui.screens.ProfileTab
import com.example.gymlog.ui.screens.ProgressTab
import com.example.gymlog.ui.screens.RecipeEditScreen
import com.example.gymlog.ui.screens.RecipesScreen
import com.example.gymlog.ui.screens.ScannerScreen
import com.example.gymlog.ui.screens.WorkoutsTab
import com.example.gymlog.ui.viewmodel.AppTab
import com.example.gymlog.ui.viewmodel.AppViewModel
import com.example.gymlog.ui.viewmodel.BackupViewModel
import com.example.gymlog.ui.viewmodel.DiaryViewModel
import com.example.gymlog.ui.viewmodel.ProfileViewModel
import com.example.gymlog.ui.viewmodel.Route
import com.example.gymlog.ui.viewmodel.WorkoutViewModel

private fun tabIcon(tab: AppTab): ImageVector = when (tab) {
    AppTab.DIARY -> Icons.Default.Restaurant
    AppTab.WORKOUTS -> Icons.Default.FitnessCenter
    AppTab.PROGRESS -> Icons.Default.ShowChart
    AppTab.PROFILE -> Icons.Default.Person
}

@Composable
fun GymLogApp() {
    val appVm: AppViewModel = viewModel()
    val diaryVm: DiaryViewModel = viewModel()
    val profileVm: ProfileViewModel = viewModel()
    val workoutVm: WorkoutViewModel = viewModel()
    val backupVm: BackupViewModel = viewModel()

    val stack by appVm.stack.collectAsStateWithLifecycle()
    val route = stack.last()
    val snackbarHostState = remember { SnackbarHostState() }

    val diaryMsg by diaryVm.message.collectAsStateWithLifecycle()
    val profileMsg by profileVm.message.collectAsStateWithLifecycle()
    val workoutMsg by workoutVm.message.collectAsStateWithLifecycle()
    val backupMsg by backupVm.message.collectAsStateWithLifecycle()

    LaunchedEffect(diaryMsg) {
        diaryMsg?.let {
            snackbarHostState.showSnackbar(it)
            diaryVm.clearMessage()
        }
    }
    LaunchedEffect(profileMsg) {
        profileMsg?.let {
            snackbarHostState.showSnackbar(it)
            profileVm.clearMessage()
        }
    }
    LaunchedEffect(workoutMsg) {
        workoutMsg?.let {
            snackbarHostState.showSnackbar(it)
            workoutVm.clearMessage()
        }
    }
    LaunchedEffect(backupMsg) {
        backupMsg?.let {
            snackbarHostState.showSnackbar(it)
            backupVm.clearMessage()
        }
    }

    val backupState by backupVm.state.collectAsStateWithLifecycle()
    LaunchedEffect(backupState.importCompleted) {
        if (backupState.importCompleted > 0) {
            diaryVm.refresh()
            profileVm.refresh()
            workoutVm.refresh()
        }
    }

    val profileState by profileVm.state.collectAsStateWithLifecycle()
    var onboardingChecked by rememberSaveable { mutableStateOf(false) }
    LaunchedEffect(profileState.loaded) {
        if (!onboardingChecked && profileState.loaded && profileState.profile == null) {
            onboardingChecked = true
            if (appVm.current == Route.Tab(AppTab.DIARY)) {
                appVm.selectTab(AppTab.PROFILE)
            }
        }
    }

    val latestMeasurementId = profileState.measurements.firstOrNull()?.id
    LaunchedEffect(profileState.loaded, profileState.profile?.updatedAt, latestMeasurementId) {
        if (profileState.loaded) {
            diaryVm.refresh()
            workoutVm.refresh()
        }
    }
    val workoutState by workoutVm.state.collectAsStateWithLifecycle()
    LaunchedEffect(workoutState.loaded, workoutState.totalWorkouts, workoutState.totalTonnage) {
        if (workoutState.loaded) {
            diaryVm.refresh()
            profileVm.refresh()
        }
    }

    BackHandler(enabled = stack.size > 1) { appVm.back() }

    Scaffold(
        modifier = Modifier.fillMaxSize(),
        contentWindowInsets = WindowInsets(0, 0, 0, 0),
        snackbarHost = { SnackbarHost(snackbarHostState) },
        bottomBar = {
            val currentTab = (route as? Route.Tab)?.tab
            if (currentTab != null) {
                NavigationBar {
                    AppTab.entries.forEach { tab ->
                        NavigationBarItem(
                            selected = tab == currentTab,
                            onClick = { appVm.selectTab(tab) },
                            icon = { Icon(tabIcon(tab), contentDescription = tab.label) },
                            label = { Text(tab.label) }
                        )
                    }
                }
            }
        }
    ) { padding ->
        Box(Modifier.fillMaxSize().padding(padding)) {
            when (route) {
                is Route.Tab -> when (route.tab) {
                    AppTab.DIARY -> DiaryTab(
                        vm = diaryVm,
                        onAdd = { date, meal -> appVm.navigate(Route.AddFood(date.toString(), meal)) },
                        onScan = { date, meal -> appVm.navigate(Route.Scanner(date.toString(), meal)) },
                        onRecipes = { date, meal -> appVm.navigate(Route.Recipes(date.toString(), meal)) },
                        onGoProfile = { appVm.selectTab(AppTab.PROFILE) }
                    )
                    AppTab.WORKOUTS -> WorkoutsTab(
                        vm = workoutVm,
                        onOpenCatalog = { appVm.navigate(Route.ExerciseCatalog) }
                    )
                    AppTab.PROGRESS -> ProgressTab(
                        vm = profileVm,
                        workoutVm = workoutVm,
                        onAddMeasurement = { appVm.navigate(Route.Measurement()) },
                        onGoProfile = { appVm.selectTab(AppTab.PROFILE) }
                    )
                    AppTab.PROFILE -> ProfileTab(
                        vm = profileVm,
                        backupVm = backupVm,
                        onOpenCatalog = { appVm.navigate(Route.ExerciseCatalog) }
                    )
                }

                is Route.AddFood -> AddFoodScreen(
                    vm = diaryVm,
                    date = route.date,
                    meal = route.meal,
                    onBack = { appVm.back() },
                    onScan = { appVm.navigate(Route.Scanner(route.date, route.meal)) },
                    onPickFood = { food ->
                        appVm.navigate(
                            Route.Amount(
                                date = route.date, meal = route.meal,
                                foodId = food.id, method = "food", confidence = "high"
                            )
                        )
                    },
                    onPickRecipe = { recipe ->
                        appVm.navigate(
                            Route.Amount(
                                date = route.date, meal = route.meal,
                                recipeId = recipe.id, method = "recipe", confidence = "high"
                            )
                        )
                    },
                    onCreateFood = { appVm.navigate(Route.EditFood(date = route.date, meal = route.meal)) },
                    onRecipes = { appVm.navigate(Route.Recipes(route.date, route.meal)) }
                )

                is Route.EditFood -> FoodEditScreen(
                    vm = diaryVm,
                    foodId = route.foodId,
                    initialBarcode = route.barcode,
                    onBack = { appVm.back() },
                    onSaved = { food ->
                        appVm.replace(
                            Route.Amount(
                                date = route.date,
                                meal = route.meal,
                                foodId = food.id,
                                method = if (!route.barcode.isNullOrBlank()) "barcode" else "food",
                                confidence = "high"
                            )
                        )
                    }
                )

                is Route.Scanner -> ScannerScreen(
                    vm = diaryVm,
                    date = route.date,
                    meal = route.meal,
                    onBack = { appVm.back() },
                    onLabel = { gtin ->
                        appVm.navigate(Route.EditFood(barcode = gtin, date = route.date, meal = route.meal))
                    },
                    onLogged = { appVm.selectTab(AppTab.DIARY) }
                )

                is Route.Amount -> AmountScreen(
                    vm = diaryVm,
                    route = route,
                    onBack = { appVm.back() },
                    onSaved = { appVm.selectTab(AppTab.DIARY) }
                )

                is Route.Recipes -> RecipesScreen(
                    vm = diaryVm,
                    date = route.date,
                    meal = route.meal,
                    onBack = { appVm.back() },
                    onEdit = { id -> appVm.navigate(Route.RecipeEdit(id, route.date, route.meal)) },
                    onPick = { id ->
                        appVm.navigate(
                            Route.Amount(
                                date = route.date, meal = route.meal,
                                recipeId = id, method = "recipe", confidence = "high"
                            )
                        )
                    }
                )

                is Route.RecipeEdit -> RecipeEditScreen(
                    vm = diaryVm,
                    recipeId = route.recipeId,
                    onBack = { appVm.back() },
                    onSaved = { appVm.back() }
                )

                is Route.Measurement -> MeasurementScreen(
                    vm = profileVm,
                    onBack = { appVm.back() },
                    onSaved = { appVm.back() }
                )

                Route.ExerciseCatalog -> ExerciseCatalogScreen(
                    vm = workoutVm,
                    onBack = { appVm.back() }
                )
            }
        }
    }
}
