package com.expenses.app.ui.screens.lend

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.createSavedStateHandle
import androidx.navigation.NavBackStackEntry
import androidx.navigation.NavController
import androidx.navigation.NavDestination.Companion.hasRoute
import androidx.navigation.NavGraphBuilder
import androidx.navigation.compose.composable
import androidx.navigation.toRoute
import com.expenses.app.di.appViewModel
import com.expenses.app.ui.nav.AddToExpenses
import com.expenses.app.ui.nav.LendPayment
import com.expenses.app.ui.nav.Lent
import com.expenses.app.ui.nav.LoanAdded
import com.expenses.app.ui.nav.isCurrent
import com.expenses.app.ui.nav.leave
import com.expenses.app.ui.nav.rememberNavigateOnce
import com.expenses.app.ui.theme.LocalAppHaptics

/**
 * Registers the screens of money lent to friends (0.4.0, build/keep/v0.4.0/spec.md (e)): Lent to a friend, a modal,
 * and Lent (result). Owned by the lend feature.
 */
fun NavGraphBuilder.lendDestinations(navController: NavController) {
    composable<LendPayment> { entry -> LendPaymentRoute(navController, entry) }
    composable<LoanAdded> { entry -> LoanAddedRoute(navController, entry) }
}

/**
 * Lent to a friend with its ViewModel. "Mark as lent" plays `haptic/confirm` (as Add does) and replaces the screen
 * with Lent (result). Opened from Add to expenses, that screen goes too: the payment is sorted, so Done and Undo go
 * back to where the person was before it (Home, or the notification's way in).
 */
@Composable
private fun LendPaymentRoute(navController: NavController, entry: NavBackStackEntry) {
    val viewModel = appViewModel { app ->
        val savedState = createSavedStateHandle()
        LendPaymentViewModel(
            expenseId = savedState.toRoute<LendPayment>().expenseId,
            expenses = app.expenses,
            loans = app.loans,
            clock = app.clock,
            savedState = savedState,
            groupColors = app.groups.observeAvatarColors(),
        )
    }
    val state by viewModel.state.collectAsStateWithLifecycle()
    val haptics = LocalAppHaptics.current
    val lent = state as? LendPaymentUiState.Lent
    LaunchedEffect(lent) {
        if (lent == null || !navController.isCurrent(entry)) return@LaunchedEffect
        haptics.confirm()
        val fromAddToExpenses = navController.previousBackStackEntry?.destination?.hasRoute<AddToExpenses>() == true
        navController.navigate(LoanAdded(lent.loanId)) {
            if (fromAddToExpenses) popUpTo<AddToExpenses> { inclusive = true } else popUpTo<LendPayment> { inclusive = true }
        }
    }
    val refused = (state as? LendPaymentUiState.Form)?.refusedSubmits ?: 0
    LaunchedEffect(refused) { if (refused > 0) haptics.reject() }
    LendPaymentScreen(
        state = state,
        onEvent = { event ->
            when (event) {
                LendPaymentEvent.Back -> navController.leave(entry)
                else -> viewModel.onEvent(event)
            }
        },
    )
}

/**
 * Lent (result) with its ViewModel. Done goes back to where lending started (Home, Activity, Expense detail or the
 * Review stack, which shows its next card); Undo does the same once the payment is put back (`haptic/confirm`). "See
 * everything you lent" opens the Lent section in the result's place, once that section is in the app.
 */
@Composable
private fun LoanAddedRoute(navController: NavController, entry: NavBackStackEntry) {
    val viewModel = appViewModel { app ->
        LoanAddedViewModel(createSavedStateHandle().toRoute<LoanAdded>().loanId, app.loans, app.groups.observeAvatarColors())
    }
    val state by viewModel.state.collectAsStateWithLifecycle()
    val haptics = LocalAppHaptics.current
    val once = rememberNavigateOnce()
    val canSeeLent = remember(navController) { navController.graph.findNode<Lent>() != null }
    LaunchedEffect(state) {
        if (state == LoanAddedUiState.Undone) navController.leave(entry)
    }
    LoanAddedScreen(
        state = state,
        canSeeLent = canSeeLent,
        onEvent = { event ->
            when (event) {
                LoanAddedEvent.Done -> navController.leave(entry)
                LoanAddedEvent.Undo -> {
                    haptics.confirm()
                    viewModel.onEvent(event)
                }
                LoanAddedEvent.SeeLent -> if (canSeeLent) {
                    once {
                        navController.navigate(Lent) {
                            popUpTo<LoanAdded> { inclusive = true }
                            launchSingleTop = true
                        }
                    }
                }
            }
        },
    )
}
