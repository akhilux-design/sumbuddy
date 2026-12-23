package com.expenses.app.ui.screens.review

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.createSavedStateHandle
import androidx.navigation.NavBackStackEntry
import androidx.navigation.NavController
import androidx.navigation.NavGraphBuilder
import androidx.navigation.compose.composable
import com.expenses.app.data.category.CategoryChoice
import com.expenses.app.di.appViewModel
import com.expenses.app.ui.format.LocalOpenCurrency
import com.expenses.app.ui.nav.CHOSEN_CATEGORY_KEY
import com.expenses.app.ui.nav.ChooseCategory
import com.expenses.app.ui.nav.Home
import com.expenses.app.ui.nav.LendPayment
import com.expenses.app.ui.nav.PayBack
import com.expenses.app.ui.nav.ReviewPayments
import com.expenses.app.ui.nav.SplitPayment
import com.expenses.app.ui.nav.isCurrent
import com.expenses.app.ui.nav.leave
import com.expenses.app.ui.nav.rememberNavigateOnce

/** Registers Review payments. Owned by the review feature. */
fun NavGraphBuilder.reviewDestinations(navController: NavController) {
    composable<ReviewPayments> { entry -> ReviewPaymentsRoute(navController, entry) }
}

/**
 * Review payments with its ViewModel. The category chip opens Choose category, which stores the choice on the
 * payment without adding it, so the card shows it on return. "More" in the Edit payment sheet opens Choose category
 * with the sheet's choice as a draft: nothing is stored, and the category chosen comes back to the sheet. "Split it
 * instead" puts the payment in the run's splits and opens Split it (Sign in first when signed out); Done on Split.
 * Sorted. comes back here, and the split counts as added. "Lent" (design/spec/screens/02-everyday 34) puts the payment
 * in the run's lent payments and opens Lent to a friend; Done or Undo on Lent (result) comes back here, the payment
 * then counted as lent or a card again. Done on All sorted ends the run and goes back to Home; when
 * nothing waits from the start, the screen leaves.
 *
 * @param viewModel the ViewModel of [entry]; tests give one on their own database.
 */
@Composable
internal fun ReviewPaymentsRoute(
    navController: NavController,
    entry: NavBackStackEntry,
    viewModel: ReviewPaymentsViewModel = reviewPaymentsViewModel(),
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val currency by viewModel.currency.collectAsStateWithLifecycle()
    val once = rememberNavigateOnce()
    LaunchedEffect(state) {
        if (state == ReviewPaymentsUiState.NothingWaiting) navController.leave(entry)
    }
    // A category chosen on Choose category for the Edit payment sheet comes back here, not to the database.
    val chosenCategory by entry.savedStateHandle.getStateFlow<String?>(CHOSEN_CATEGORY_KEY, null)
        .collectAsStateWithLifecycle()
    LaunchedEffect(chosenCategory) {
        val text = chosenCategory ?: return@LaunchedEffect
        CategoryChoice.decode(text)?.let { viewModel.onEvent(ReviewPaymentsEvent.EditCategory(it.category, it.customId)) }
        entry.savedStateHandle[CHOSEN_CATEGORY_KEY] = null
    }
    ReviewPaymentsScreen(
        state = state,
        currency = currency,
        onEvent = { event ->
            when (event) {
                ReviewPaymentsEvent.Back -> navController.leave(entry)
                ReviewPaymentsEvent.Done -> if (navController.isCurrent(entry)) {
                    viewModel.onEvent(event)
                    if (!navController.popBackStack<Home>(inclusive = false)) navController.popBackStack()
                }
                is ReviewPaymentsEvent.ChangeCategory -> once {
                    navController.navigate(ChooseCategory(event.paymentId)) { launchSingleTop = true }
                }
                ReviewPaymentsEvent.EditMoreCategories -> {
                    val edit = (state as? ReviewPaymentsUiState.Reviewing)?.edit
                    if (edit != null) {
                        once {
                            navController.navigate(ChooseCategory(edit.card.id, edit.choice.encode())) { launchSingleTop = true }
                        }
                    }
                }
                is ReviewPaymentsEvent.Split -> once {
                    viewModel.onEvent(event)
                    navController.navigate(SplitPayment(event.paymentId)) { launchSingleTop = true }
                }
                is ReviewPaymentsEvent.Lend -> once {
                    viewModel.onEvent(event)
                    navController.navigate(LendPayment(event.paymentId)) { launchSingleTop = true }
                }
                // 1.0.0 part E2 (S12, E 113): Lent or paid back rises as a modal; Done comes back to the stack.
                is ReviewPaymentsEvent.PayBack -> once {
                    viewModel.onEvent(event)
                    navController.navigate(PayBack(event.paymentId)) { launchSingleTop = true }
                }
                else -> viewModel.onEvent(event)
            }
        },
    )
}

/** Review payments' ViewModel on the app's own data. */
@Composable
private fun reviewPaymentsViewModel(): ReviewPaymentsViewModel {
    val open = LocalOpenCurrency.current
    return appViewModel { app ->
        ReviewPaymentsViewModel(
            app.expenses, app.clock, app.reviewSession, app.appScope, createSavedStateHandle(),
            customCategories = app.customCategories.observeAll(),
            loans = app.loans,
            openCurrency = app.settings.openCurrency,
            initialCurrency = open,
        )
    }
}
