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
import com.expenses.app.lend.LoanDirection
import com.expenses.app.ui.nav.AddToExpenses
import com.expenses.app.ui.nav.LendPayment
import com.expenses.app.ui.nav.Lent
import com.expenses.app.ui.nav.PaidBack
import com.expenses.app.ui.nav.PayBack
import com.expenses.app.ui.nav.isCurrent
import com.expenses.app.ui.nav.leave
import com.expenses.app.ui.nav.rememberNavigateOnce
import com.expenses.app.ui.theme.LocalAppHaptics

/**
 * Registers the screens of a payment paying back money borrowed (1.0.0, build/keep/v1.0.0/spec-E.md E 115 to E 120):
 * Lent or paid back, a modal, and Paid back (result). Owned by the lend feature. "Lent or paid back" on Home's payment
 * card, Review payments' "Lent", Add to expenses and Expense detail open it (S12, W5).
 */
fun NavGraphBuilder.payBackDestinations(navController: NavController) {
    composable<PayBack> { entry -> PayBackRoute(navController, entry) }
    composable<PaidBack> { entry -> PaidBackRoute(navController, entry) }
}

/**
 * Lent or paid back with its ViewModel (E 115 to E 118). Marking ("Mark as repaid", or Continue that marks) plays
 * `haptic/confirm` and replaces the screen with Paid back (result); Continue with "Lent to …" replaces it with Lent to
 * a friend, writing nothing. Opened from Add to expenses, that screen goes too: the payment is sorted, so Done and Undo
 * go back to where the person was before it. Cancel and Back leave, writing nothing; a refused "Mark as repaid" plays
 * `haptic/reject`.
 */
@Composable
private fun PayBackRoute(navController: NavController, entry: NavBackStackEntry) {
    val viewModel = appViewModel { app ->
        val savedState = createSavedStateHandle()
        PayBackViewModel(
            debitId = savedState.toRoute<PayBack>().debitExpenseId,
            expenses = app.expenses,
            loans = app.loans,
            clock = app.clock,
            savedState = savedState,
        )
    }
    val state by viewModel.state.collectAsStateWithLifecycle()
    val haptics = LocalAppHaptics.current
    val debitId = entry.toRoute<PayBack>().debitExpenseId
    LaunchedEffect(state) {
        if (!navController.isCurrent(entry)) return@LaunchedEffect
        val fromAddToExpenses = navController.previousBackStackEntry?.destination?.hasRoute<AddToExpenses>() == true
        when (val now = state) {
            PayBackUiState.Marked -> {
                haptics.confirm()
                navController.navigate(PaidBack(debitId)) {
                    if (fromAddToExpenses) popUpTo<AddToExpenses> { inclusive = true } else popUpTo<PayBack> { inclusive = true }
                }
            }
            // Lent to a friend decides for itself whether Add to expenses goes, as when it is opened from there. The
            // friend "Lent to Sneha" named is chosen there (W4 review, BW4-6).
            is PayBackUiState.OpenLend -> navController.navigate(LendPayment(debitId, now.personId)) {
                popUpTo<PayBack> { inclusive = true }
            }
            else -> Unit
        }
    }
    val refused = (state as? PayBackUiState.Shown)?.refusedSubmits ?: 0
    LaunchedEffect(refused) { if (refused > 0) haptics.reject() }
    PayBackScreen(
        state = state,
        onEvent = { event ->
            when (event) {
                PayBackEvent.Back, PayBackEvent.Cancel -> navController.leave(entry)
                else -> viewModel.onEvent(event)
            }
        },
    )
}

/**
 * Paid back (result) with its ViewModel (E 119, E 120). Done goes back to where the person started (Home, Activity,
 * Expense detail or the Review stack, which shows its next card); Undo does the same once the payment is put back
 * (`haptic/confirm`). "See everything you lent and borrowed" opens the Lent section in the result's place.
 */
@Composable
private fun PaidBackRoute(navController: NavController, entry: NavBackStackEntry) {
    val viewModel = appViewModel { app ->
        PaidBackViewModel(
            createSavedStateHandle().toRoute<PaidBack>().debitExpenseId,
            app.expenses,
            app.loans,
            app.clock,
            app.groups.observeAvatarColors(),
        )
    }
    val state by viewModel.state.collectAsStateWithLifecycle()
    val haptics = LocalAppHaptics.current
    val once = rememberNavigateOnce()
    val canSeeLent = remember(navController) { navController.graph.findNode<Lent>() != null }
    LaunchedEffect(state) {
        if (state == PaidBackUiState.Undone) navController.leave(entry)
    }
    PaidBackScreen(
        state = state,
        canSeeLent = canSeeLent,
        onEvent = { event ->
            when (event) {
                PaidBackEvent.Done -> navController.leave(entry)
                PaidBackEvent.Undo -> {
                    haptics.confirm()
                    viewModel.onEvent(event)
                }
                PaidBackEvent.SeeLent -> if (canSeeLent) {
                    // 1.0.0 part E3: paying back is about money borrowed: the section opens on its Borrowed side.
                    once {
                        navController.navigate(Lent(LoanDirection.BORROWED)) {
                            popUpTo<PaidBack> { inclusive = true }
                            launchSingleTop = true
                        }
                    }
                }
            }
        },
    )
}
