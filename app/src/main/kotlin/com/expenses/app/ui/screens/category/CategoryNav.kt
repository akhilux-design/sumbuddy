package com.expenses.app.ui.screens.category

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.createSavedStateHandle
import androidx.navigation.NavBackStackEntry
import androidx.navigation.NavController
import androidx.navigation.NavGraphBuilder
import androidx.navigation.compose.composable
import androidx.navigation.toRoute
import com.expenses.app.di.appViewModel
import com.expenses.app.ui.nav.Categories
import com.expenses.app.ui.nav.EditCategory
import com.expenses.app.ui.nav.NEW_CATEGORY_KEY
import com.expenses.app.ui.nav.NewCategory
import com.expenses.app.ui.nav.isCurrent
import com.expenses.app.ui.nav.leave
import com.expenses.app.ui.nav.rememberNavigateOnce
import com.expenses.app.ui.theme.LocalAppHaptics

/**
 * Registers Categories, New category and Edit category (v0.3.3 group 05). Categories opens from You; New category also
 * from the "New category" row of Choose category ([NewCategory.pick]).
 */
fun NavGraphBuilder.categoryDestinations(navController: NavController) {
    composable<Categories> { entry ->
        val once = rememberNavigateOnce()
        val viewModel = appViewModel { app -> CategoriesViewModel(app.customCategories) }
        val state by viewModel.state.collectAsStateWithLifecycle()
        state?.let { shown ->
            CategoriesScreen(
                state = shown,
                onEvent = { event ->
                    when (event) {
                        CategoriesEvent.Back -> navController.leave(entry)
                        CategoriesEvent.New -> once { navController.navigate(NewCategory()) { launchSingleTop = true } }
                        is CategoriesEvent.Edit -> once {
                            navController.navigate(EditCategory(event.id)) { launchSingleTop = true }
                        }
                    }
                },
            )
        }
    }
    composable<NewCategory> { entry -> CategoryFormRoute(navController, entry, categoryId = null) }
    composable<EditCategory> { entry ->
        CategoryFormRoute(navController, entry, categoryId = entry.toRoute<EditCategory>().categoryId)
    }
}

/**
 * New category or Edit category with its ViewModel. Saved and Deleted play `haptic/confirm` and go back; a New category
 * opened from Choose category hands the new id back to it first ([NEW_CATEGORY_KEY]). A category deleted elsewhere
 * closes Edit without a sound.
 */
@Composable
private fun CategoryFormRoute(navController: NavController, entry: NavBackStackEntry, categoryId: Long?) {
    val viewModel = appViewModel { app -> CategoryFormViewModel(categoryId, app.customCategories, createSavedStateHandle()) }
    val state by viewModel.state.collectAsStateWithLifecycle()
    val haptics = LocalAppHaptics.current
    val pick = categoryId == null && entry.toRoute<NewCategory>().pick
    LaunchedEffect(state.result) {
        val result = state.result ?: return@LaunchedEffect
        if (!navController.isCurrent(entry)) return@LaunchedEffect
        when (result) {
            is CategoryFormResult.Saved -> {
                haptics.confirm()
                if (pick) navController.previousBackStackEntry?.savedStateHandle?.set(NEW_CATEGORY_KEY, result.id)
            }
            CategoryFormResult.Deleted -> haptics.confirm()
            CategoryFormResult.Gone -> Unit
        }
        navController.leave(entry)
    }
    CategoryFormScreen(
        state = state,
        onEvent = { event ->
            if (event == CategoryFormEvent.Back) navController.leave(entry) else viewModel.onEvent(event)
        },
    )
}
