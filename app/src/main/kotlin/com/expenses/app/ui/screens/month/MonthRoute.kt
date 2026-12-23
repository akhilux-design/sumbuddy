package com.expenses.app.ui.screens.month

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.createSavedStateHandle
import androidx.navigation.toRoute
import com.expenses.app.di.appViewModel
import com.expenses.app.ui.nav.MonthView
import com.expenses.app.ui.screens.activity.ActivityItemId
import java.time.YearMonth
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map

/**
 * Month view with its ViewModel, for the [MonthView] destination.
 *
 * @param onBack leaves the screen.
 * @param onOpenExpense opens Expense detail for the expense with this id.
 * @param onOpenStatistics opens Statistics for the person on this month.
 * @param onAddIncome 1.0.0 part I: opens Add expense on Income, on the day given as an epoch day, or today for null.
 */
@Composable
fun MonthRoute(
    onBack: () -> Unit,
    onOpenExpense: (Long) -> Unit,
    onOpenStatistics: (YearMonth) -> Unit,
    onAddIncome: (Long?) -> Unit,
) {
    val viewModel = appViewModel { app ->
        val handle = createSavedStateHandle()
        MonthViewModel(
            savedState = handle,
            openedMonth = handle.toRoute<MonthView>().month,
            expenses = app.expenses,
            clock = app.clock,
            splitLabels = app.groups.observeSplitLabels(),
            trackingStart = app.settings.settings.map { it.trackingStartAt }.distinctUntilChanged(),
            lendLabels = app.loans.observePaymentLabels(),
            openCurrency = app.settings.openCurrency,
        )
    }
    val state by viewModel.state.collectAsStateWithLifecycle()
    val beside by viewModel.beside.collectAsStateWithLifecycle()
    state?.let { shown ->
        MonthScreen(
            state = shown,
            beside = beside,
            onEvent = { event ->
                when (event) {
                    MonthEvent.Back -> onBack()
                    is MonthEvent.ItemClicked -> {
                        (event.id as? ActivityItemId.Expense)?.let { onOpenExpense(it.expenseId) }
                    }
                    MonthEvent.OpenStatistics -> onOpenStatistics(shown.month)
                    MonthEvent.AddIncome -> onAddIncome(viewModel.dayToAddIncome(shown.month))
                    MonthEvent.PreviousMonth, MonthEvent.NextMonth -> viewModel.onEvent(event)
                }
            },
        )
    }
}
