package com.expenses.app.ui.screens.activity

import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavController
import androidx.navigation.NavGraphBuilder
import androidx.navigation.compose.composable
import com.expenses.app.di.appViewModel
import com.expenses.app.ui.components.MainTab
import com.expenses.app.ui.nav.Activity
import com.expenses.app.ui.nav.AddExpense
import com.expenses.app.ui.nav.ExpenseDetail
import com.expenses.app.ui.nav.MonthView
import com.expenses.app.ui.nav.NeedsReview
import com.expenses.app.ui.nav.Statistics
import com.expenses.app.ui.nav.leave
import com.expenses.app.ui.nav.mainTab
import com.expenses.app.ui.nav.openAdd
import com.expenses.app.ui.nav.rememberNavigateOnce
import com.expenses.app.ui.screens.currency.BackToTopInANewCurrency
import com.expenses.app.ui.screens.month.MonthRoute
import com.expenses.app.ui.screens.payment.NeedsReviewRoute
import java.time.YearMonth

/** Registers the Activity tab, Month view and Needs review. Owned by the activity feature. */
fun NavGraphBuilder.activityDestinations(navController: NavController) {
    mainTab<Activity>(MainTab.Activity, navController) { padding ->
        val once = rememberNavigateOnce()
        ActivityRoute(
            contentPadding = padding,
            // 1.0.0 part J (S26, spec-J.md R37): the Add tab, which leads back here.
            onAdd = { once { navController.openAdd(MainTab.Activity) } },
            onAddIncome = { once { navController.openAdd(MainTab.Activity, income = true) } },
            onOpenMonth = { month -> once { navController.navigate(MonthView.of(month)) } },
            onOpenItem = { id ->
                once {
                    when (id) {
                        is ActivityItemId.Expense ->
                            navController.navigate(ExpenseDetail(id.expenseId)) { launchSingleTop = true }
                        is ActivityItemId.Review -> navController.navigate(NeedsReview) { launchSingleTop = true }
                    }
                }
            },
        )
    }
    composable<MonthView> { entry ->
        val once = rememberNavigateOnce()
        MonthRoute(
            onBack = { navController.leave(entry) },
            onOpenExpense = { id -> once { navController.navigate(ExpenseDetail(id)) { launchSingleTop = true } } },
            onOpenStatistics = { month -> once { navController.navigate(Statistics.me(month)) { launchSingleTop = true } } },
            // A page over the month, so Done comes back to it (R38).
            onAddIncome = { day -> once { navController.navigate(AddExpense(income = true, day = day)) { launchSingleTop = true } } },
        )
    }
    composable<NeedsReview> { entry ->
        NeedsReviewRoute(onBack = { navController.leave(entry) })
    }
}

/**
 * The Activity tab with its ViewModel.
 *
 * @param contentPadding the space to keep clear of the status bar and the bottom navigation.
 * @param onAdd opens the Add tab.
 * @param onAddIncome 1.0.0 part I: opens the Add tab on Income.
 * @param onOpenMonth opens Month view for the month.
 * @param onOpenItem opens a tapped row: Expense detail, or Needs review for a message that could not be read.
 */
@Composable
private fun ActivityRoute(
    contentPadding: PaddingValues,
    onAdd: () -> Unit,
    onAddIncome: () -> Unit,
    onOpenMonth: (YearMonth) -> Unit,
    onOpenItem: (ActivityItemId) -> Unit,
) {
    val resources = LocalContext.current.applicationContext.resources
    val viewModel = appViewModel { app ->
        ActivityViewModel(
            expenses = app.expenses,
            reviews = app.reviews,
            clock = app.clock,
            splitLabels = app.groups.observeSplitLabels(),
            categoryName = { resources.getString(it.label) },
            compute = app.dispatchers.default,
            lendLabels = app.loans.observePaymentLabels(),
            openCurrency = app.settings.openCurrency,
        )
    }
    val state by viewModel.state.collectAsStateWithLifecycle()
    val openCurrency by viewModel.openCurrencyNow.collectAsStateWithLifecycle()
    val listState = rememberLazyListState()
    ActivityInOpenCurrency(state = state, openCurrency = openCurrency, listState = listState) { shown ->
        ActivityScreen(
            state = shown,
            contentPadding = contentPadding,
            listState = listState,
            onEvent = { event ->
                when (event) {
                    ActivityEvent.AddClicked, ActivityEvent.AddByHandClicked -> onAdd()
                    ActivityEvent.AddIncomeClicked -> onAddIncome()
                    ActivityEvent.MonthClicked -> onOpenMonth(shown.month)
                    is ActivityEvent.ItemClicked -> onOpenItem(event.id)
                    is ActivityEvent.FilterSelected, ActivityEvent.SearchClicked, is ActivityEvent.SearchChanged,
                    ActivityEvent.SearchCleared, ActivityEvent.SearchClosed,
                    -> viewModel.onEvent(event)
                }
            },
        )
    }
}

/**
 * Activity's [state] as it is drawn (1.0.0 part G, W9 review BW9-17): never one read for another currency than
 * [openCurrency], the one open now, and in a currency just opened its list back at its top ([BackToTopInANewCurrency]),
 * as Home's ([com.expenses.app.ui.screens.home.HomeInOpenCurrency]). The tab's state is kept while it is away and stops
 * being read 5 s after it left; drawn after a switch made meanwhile, the tab showed the other currency's month, tiles
 * and rows for a moment.
 *
 * @param state the tab's state as last read, or null before the first read.
 * @param openCurrency the open currency's code as it is now (`ActivityViewModel.openCurrencyNow`), or null before it is read.
 * @param listState the list's scroll position.
 * @param content the tab, given the state to draw.
 */
@Composable
internal fun ActivityInOpenCurrency(
    state: ActivityUiState?,
    openCurrency: String?,
    listState: LazyListState,
    content: @Composable (ActivityUiState) -> Unit,
) {
    val shown = state?.takeUnless { it.readForAnotherCurrency(openCurrency) }
    if (shown != null) {
        BackToTopInANewCurrency(currency = shown.currency, listState = listState)
        content(shown)
    }
}
