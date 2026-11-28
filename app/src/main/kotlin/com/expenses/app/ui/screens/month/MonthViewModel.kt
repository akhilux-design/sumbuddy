package com.expenses.app.ui.screens.month

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.expenses.app.data.model.CategoryTotal
import com.expenses.app.data.repository.ExpenseRepository
import com.expenses.app.groups.data.SplitLabel
import com.expenses.app.ui.screens.activity.groupByDay
import com.expenses.app.ui.screens.activity.toActivityItem
import java.time.Clock
import java.time.Instant
import java.time.LocalDate
import java.time.YearMonth
import kotlin.math.roundToInt
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn

/**
 * Holds Month view: the shown month's spending, the totals per category (card bill payments apart, not counted) and the
 * payments by day, and where the month stands for the month card (its hint, and whether Previous and Next lead
 * anywhere). The person moves to the month before or after, between the first month with data and the current month;
 * the month shown survives the process being recreated.
 *
 * @param savedState keeps the month shown.
 * @param openedMonth the month the screen was opened for.
 * @param expenses the expenses.
 * @param clock gives the current month and the time zone that decides days.
 * @param splitLabels what each split payment is part of (`GroupsRepository.observeSplitLabels()`), so split rows read
 * as they do on Activity ("Travel · your share of ₹558", the group's name).
 * @param trackingStart when the app started reading bank SMS (`AppSettings.trackingStartAt`), or null before it was
 * chosen: Previous reaches its month even when nothing was added in it.
 */
@OptIn(ExperimentalCoroutinesApi::class)
class MonthViewModel(
    private val savedState: SavedStateHandle,
    openedMonth: YearMonth,
    private val expenses: ExpenseRepository,
    private val clock: Clock,
    private val splitLabels: Flow<Map<String, SplitLabel>> = flowOf(emptyMap()),
    trackingStart: Flow<Instant?> = flowOf(null),
) : ViewModel() {
    private val shownMonth = savedState.getStateFlow(KEY_MONTH, openedMonth.toString()).map(YearMonth::parse)

    /** The first month Previous reaches (see [firstMonthOf]); null until read. */
    private val firstMonth: StateFlow<YearMonth?> = combine(expenses.observeFirstAddedMonth(), trackingStart) { first, start ->
        firstMonthOf(YearMonth.now(clock), first, start?.let { YearMonth.from(it.atZone(clock.zone)) })
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS), null)

    /** What the screen shows; null until the first read from the database. */
    val state: StateFlow<MonthUiState?> = shownMonth.flatMapLatest(::observe)
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS), null)

    /**
     * The months on either side of the one shown, read ahead for a swipe (v0.3.3 83): the month before while Previous
     * leads there, the month after while Next does.
     */
    val beside: StateFlow<MonthsBeside<MonthUiState>> = combine(shownMonth, firstMonth.filterNotNull(), ::Pair)
        .flatMapLatest { (month, first) ->
            combine(
                if (month > first) observe(month.minusMonths(1)) else flowOf(null),
                if (month < YearMonth.now(clock)) observe(month.plusMonths(1)) else flowOf(null),
            ) { before, after -> MonthsBeside(before, after) }
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS), MonthsBeside())

    /** One month as the screen shows it, read again whenever its expenses change. */
    private fun observe(month: YearMonth): Flow<MonthUiState> {
        val days = combine(expenses.observeMonth(month), splitLabels) { added, labels ->
            groupByDay(
                items = added.map { it.toActivityItem(labels) to it.expense.occurredAt },
                zone = clock.zone,
                today = LocalDate.now(clock),
            )
        }
        return combine(
            expenses.observeMonthTotal(month),
            expenses.observeCategoryTotals(month),
            expenses.observeNotCountedTotals(month),
            days,
            firstMonth.filterNotNull(),
        ) { spent, categories, notCounted, byDay, first ->
            val now = YearMonth.now(clock)
            MonthUiState(
                month = month,
                spentMinor = spent,
                categories = categories.map { it.toMonthCategory(spent) },
                notCounted = notCounted.map { MonthCategory(it.category, it.count, it.totalMinor, percent = 0) },
                days = byDay,
                canGoPrevious = month > first,
                canGoNext = month < now,
                hint = MonthHint.of(month, now),
            )
        }
    }

    /**
     * Handles Previous and Next. Previous does nothing at the first month with data (or while that is not read yet),
     * Next nothing at the current month. Back and row taps are handled by the caller.
     */
    fun onEvent(event: MonthEvent) {
        val current = YearMonth.parse(savedState.get<String>(KEY_MONTH) ?: return)
        when (event) {
            MonthEvent.PreviousMonth -> {
                val first = firstMonth.value ?: return
                if (current > first) savedState[KEY_MONTH] = current.minusMonths(1).toString()
            }
            MonthEvent.NextMonth -> if (current < YearMonth.now(clock)) {
                savedState[KEY_MONTH] = current.plusMonths(1).toString()
            }
            MonthEvent.Back, is MonthEvent.ItemClicked, MonthEvent.OpenStatistics -> Unit
        }
    }

    private fun CategoryTotal.toMonthCategory(spent: Long): MonthCategory = MonthCategory(
        category = category,
        count = count,
        totalMinor = totalMinor,
        percent = if (spent > 0) (totalMinor * PERCENT / spent.toDouble()).roundToInt() else 0,
        custom = custom,
    )

    private companion object {
        const val KEY_MONTH = "month_view_month"
        const val PERCENT = 100.0
        const val STOP_TIMEOUT_MILLIS = 5_000L
    }
}
