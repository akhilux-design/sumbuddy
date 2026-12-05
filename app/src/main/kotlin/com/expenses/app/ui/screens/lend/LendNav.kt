package com.expenses.app.ui.screens.lend

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.createSavedStateHandle
import androidx.navigation.NavBackStackEntry
import androidx.navigation.NavController
import androidx.navigation.NavDestination.Companion.hasRoute
import androidx.navigation.NavGraphBuilder
import androidx.navigation.compose.composable
import androidx.navigation.toRoute
import com.expenses.app.di.appViewModel
import com.expenses.app.groups.match.observeGroupDetails
import com.expenses.app.lend.LendNotifications
import com.expenses.app.ui.nav.AddToExpenses
import com.expenses.app.ui.nav.LendPayment
import com.expenses.app.ui.nav.Lent
import com.expenses.app.ui.nav.LoanAdded
import com.expenses.app.ui.nav.LoanRepaid
import com.expenses.app.ui.nav.PaymentMatch
import com.expenses.app.ui.nav.RepaidMatch
import com.expenses.app.ui.nav.isCurrent
import com.expenses.app.ui.nav.leave
import com.expenses.app.ui.nav.rememberNavigateOnce
import com.expenses.app.ui.theme.LocalAppHaptics

/**
 * Registers the screens of money lent to friends (0.4.0, build/keep/v0.4.0/spec.md (e)): Lent to a friend, a modal,
 * and Lent (result); Money received for a loan and Paid back (result). Owned by the lend feature.
 */
fun NavGraphBuilder.lendDestinations(navController: NavController) {
    composable<LendPayment> { entry -> LendPaymentRoute(navController, entry) }
    composable<LoanAdded> { entry -> LoanAddedRoute(navController, entry) }
    composable<RepaidMatch> { entry -> RepaidMatchRoute(navController, entry) }
    composable<LoanRepaid> { entry -> LoanRepaidRoute(navController, entry) }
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

/**
 * Money received for a loan with its ViewModel (design/spec/v0.4.0 B 31 to B 38). Marking plays `haptic/confirm` and
 * replaces the screen with Paid back (result); "Settling up in Flat 302" replaces it with the group's Money received.
 * Either answer, and "No, something else", takes the "Money you lent" notification away (spec b10); Back leaves it.
 */
@Composable
private fun RepaidMatchRoute(navController: NavController, entry: NavBackStackEntry) {
    val viewModel = appViewModel { app ->
        RepaidMatchViewModel(
            creditId = createSavedStateHandle().toRoute<RepaidMatch>().creditExpenseId,
            expenses = app.expenses,
            loans = app.loans,
            clock = app.clock,
            groupDetails = app.groups.observeGroupDetails(),
            groupColors = app.groups.observeAvatarColors(),
        )
    }
    val state by viewModel.state.collectAsStateWithLifecycle()
    val haptics = LocalAppHaptics.current
    val context = LocalContext.current
    val creditId = entry.toRoute<RepaidMatch>().creditExpenseId
    LaunchedEffect(state) {
        if (!navController.isCurrent(entry)) return@LaunchedEffect
        when (state) {
            RepaidMatchUiState.Marked -> {
                haptics.confirm()
                LendNotifications.cancel(context, creditId)
                navController.navigate(LoanRepaid(creditId)) { popUpTo<RepaidMatch> { inclusive = true } }
            }
            RepaidMatchUiState.OpenGroup -> {
                LendNotifications.cancel(context, creditId)
                navController.navigate(PaymentMatch(creditId)) { popUpTo<RepaidMatch> { inclusive = true } }
            }
            else -> Unit
        }
    }
    val refused = (state as? RepaidMatchUiState.Shown)?.refusedSubmits ?: 0
    LaunchedEffect(refused) { if (refused > 0) haptics.reject() }
    RepaidMatchScreen(
        state = state,
        onEvent = { event ->
            when (event) {
                RepaidMatchEvent.Back -> navController.leave(entry)
                RepaidMatchEvent.No -> {
                    LendNotifications.cancel(context, creditId)
                    navController.leave(entry)
                }
                else -> viewModel.onEvent(event)
            }
        },
    )
}

/**
 * Paid back (result) with its ViewModel (B 39, B 40, B 44, B 45). Done goes back to where the person came from (the
 * money in's Expense detail, or Home under the notification's way in); Undo does the same once the money in is plain
 * money in again (`haptic/confirm`). "See everything you lent" opens the Lent section in the result's place, once that
 * section is in the app.
 */
@Composable
private fun LoanRepaidRoute(navController: NavController, entry: NavBackStackEntry) {
    val viewModel = appViewModel { app ->
        LoanRepaidViewModel(
            createSavedStateHandle().toRoute<LoanRepaid>().creditExpenseId,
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
        if (state == LoanRepaidUiState.Undone) navController.leave(entry)
    }
    LoanRepaidScreen(
        state = state,
        canSeeLent = canSeeLent,
        onEvent = { event ->
            when (event) {
                LoanRepaidEvent.Done -> navController.leave(entry)
                LoanRepaidEvent.Undo -> {
                    haptics.confirm()
                    viewModel.onEvent(event)
                }
                LoanRepaidEvent.SeeLent -> if (canSeeLent) {
                    once {
                        navController.navigate(Lent) {
                            popUpTo<LoanRepaid> { inclusive = true }
                            launchSingleTop = true
                        }
                    }
                }
            }
        },
    )
}
