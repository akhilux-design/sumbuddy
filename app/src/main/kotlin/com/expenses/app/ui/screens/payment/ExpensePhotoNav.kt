package com.expenses.app.ui.screens.payment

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
import com.expenses.app.groups.auth.BitmapPhotoDecoder
import com.expenses.app.photo.PhotoImage
import com.expenses.app.ui.nav.ExpensePhoto
import com.expenses.app.ui.nav.isCurrent
import com.expenses.app.ui.nav.leave
import com.expenses.app.ui.theme.LocalAppHaptics

/**
 * Registers the photo viewer (1.0.0 part F, build/keep/v1.0.0/spec-F.md F 177, F 178; route [ExpensePhoto], a push
 * screen). Removing the photo is the person's dialog action done (`haptic/confirm`), then the viewer goes back to the
 * expense; an expense gone, or one with no photo any more, goes back without it.
 *
 * Nothing opens it yet but its route: Expense detail's Photo section (F 176) opens it in S15 (spec-F.md F4, W7).
 */
fun NavGraphBuilder.expensePhotoDestinations(navController: NavController) {
    composable<ExpensePhoto> { entry -> ExpensePhotoRoute(navController, entry) }
}

@Composable
private fun ExpensePhotoRoute(navController: NavController, entry: NavBackStackEntry) {
    val viewModel = appViewModel { app ->
        ExpensePhotoViewModel(
            expenseId = createSavedStateHandle().toRoute<ExpensePhoto>().expenseId,
            expenses = app.expenses,
            files = app.photoFiles,
            remover = KeptPhotoRemover(app.expenses, app.transactions, app.photoFiles),
            // A kept photo is at most 1,600 on its long side (spec-F.md b9): decoded whole, for zooming in.
            decoder = BitmapPhotoDecoder(shortSidePx = PhotoImage.TEXT_LONG_SIDE),
            io = app.dispatchers.io,
        )
    }
    val state by viewModel.state.collectAsStateWithLifecycle()
    val haptics = LocalAppHaptics.current
    LaunchedEffect(state) {
        // Once: not again when the screen comes back to a state it already acted on, nor from under another screen.
        if (!navController.isCurrent(entry)) return@LaunchedEffect
        when (state) {
            ExpensePhotoUiState.Removed -> {
                haptics.confirm()
                navController.leave(entry)
            }
            ExpensePhotoUiState.Gone -> navController.leave(entry)
            else -> Unit
        }
    }
    ExpensePhotoScreen(
        state = state,
        onEvent = { event ->
            when (event) {
                ExpensePhotoEvent.Back -> navController.leave(entry)
                else -> viewModel.onEvent(event)
            }
        },
    )
}
