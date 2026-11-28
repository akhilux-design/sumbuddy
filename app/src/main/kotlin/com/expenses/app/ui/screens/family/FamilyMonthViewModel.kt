package com.expenses.app.ui.screens.family

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.expenses.app.data.model.CategoryTotal
import com.expenses.app.groups.data.FamilyMonth
import com.expenses.app.groups.data.FamilyRepository
import com.expenses.app.ui.screens.activity.activityDateOf
import com.expenses.app.ui.screens.month.MonthCategory
import com.expenses.app.ui.screens.month.MonthHint
import com.expenses.app.ui.screens.month.MonthsBeside
import com.expenses.app.ui.screens.month.firstMonthOf
import java.time.Clock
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

/** What Month view (Family) shows: the month, or that the family is no longer on this phone. */
sealed interface FamilyMonthScreenState {
    /** Being read. */
    data object Loading : FamilyMonthScreenState

    /** The family left this phone: the screen leaves. */
    data object Gone : FamilyMonthScreenState

    /** The month. */
    data class Shown(val month: FamilyMonthUiState) : FamilyMonthScreenState
}

/**
 * Month view (Family) (v0.3.3 03-month-view-family; docs/family.md 1.5): every family expense of one month, at its full
 * amount and by its India date; the person moves to the month before or after, between the month of the family's first
 * expense and the current month. The month shown survives the process being recreated.
 *
 * @param savedState keeps the month shown.
 * @param openedMonth the month the screen was opened for.
 * @param family the family on this phone.
 * @param clock gives the current month and today (India time in the app).
 */
@OptIn(ExperimentalCoroutinesApi::class)
class FamilyMonthViewModel(
    private val savedState: SavedStateHandle,
    openedMonth: YearMonth,
    private val family: FamilyRepository,
    private val clock: Clock,
) : ViewModel() {
    private val shownMonth = savedState.getStateFlow(KEY_MONTH, openedMonth.toString()).map(YearMonth::parse)

    /** The first month Previous reaches: the month of the family's first expense ([firstMonthOf]); null until read. */
    private val firstMonth: StateFlow<YearMonth?> = family.observeFirstMonth()
        .map { first -> firstMonthOf(YearMonth.now(clock), first) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS), null)

    /** What the screen shows. */
    val state: StateFlow<FamilyMonthScreenState> = shownMonth.flatMapLatest { month ->
        observe(month).map { shown -> if (shown == null) FamilyMonthScreenState.Gone else FamilyMonthScreenState.Shown(shown) }
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS), FamilyMonthScreenState.Loading)

    /**
     * The months on either side of the one shown, read ahead for a swipe (v0.3.3 83): the month before while Previous
     * leads there, the month after while Next does.
     */
    val beside: StateFlow<MonthsBeside<FamilyMonthUiState>> = combine(shownMonth, firstMonth.filterNotNull(), ::Pair)
        .flatMapLatest { (month, first) ->
            combine(
                if (month > first) observe(month.minusMonths(1)) else flowOf(null),
                if (month < YearMonth.now(clock)) observe(month.plusMonths(1)) else flowOf(null),
            ) { before, after -> MonthsBeside(before, after) }
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS), MonthsBeside())

    /** One month as the screen shows it, or null when the family is no longer on this phone. */
    private fun observe(month: YearMonth): Flow<FamilyMonthUiState?> =
        combine(family.observeMonth(month), firstMonth.filterNotNull()) { data, first -> data?.let { uiState(it, first) } }

    /**
     * Handles Previous and Next: Previous does nothing at the month of the family's first expense (or while that is not
     * read yet), Next nothing at the current month. Back and row taps are the caller's.
     */
    fun onEvent(event: FamilyMonthEvent) {
        val current = YearMonth.parse(savedState.get<String>(KEY_MONTH) ?: return)
        when (event) {
            FamilyMonthEvent.PreviousMonth -> {
                val first = firstMonth.value ?: return
                if (current > first) savedState[KEY_MONTH] = current.minusMonths(1).toString()
            }
            FamilyMonthEvent.NextMonth -> if (current < YearMonth.now(clock)) savedState[KEY_MONTH] = current.plusMonths(1).toString()
            FamilyMonthEvent.Back, is FamilyMonthEvent.RowTapped, FamilyMonthEvent.OpenStatistics -> Unit
        }
    }

    private fun uiState(data: FamilyMonth, firstMonth: YearMonth): FamilyMonthUiState {
        val today = LocalDate.now(clock)
        val now = YearMonth.now(clock)
        return FamilyMonthUiState(
            month = data.month,
            familyName = data.familyName,
            totalMinor = data.totalMinor,
            count = data.count,
            people = data.people,
            categories = data.categories.map { it.toMonthCategory(data.totalMinor) },
            days = data.expenses
                .groupBy { it.occurredOn }
                .toSortedMap(compareByDescending { it })
                .map { (date, rows) -> FamilyDay(activityDateOf(date, today), rows) },
            canGoPrevious = data.month > firstMonth,
            canGoNext = data.month < now,
            hint = MonthHint.of(data.month, now),
        )
    }

    private fun CategoryTotal.toMonthCategory(total: Long): MonthCategory = MonthCategory(
        category = category,
        count = count,
        totalMinor = totalMinor,
        percent = if (total > 0) (totalMinor * PERCENT / total.toDouble()).roundToInt() else 0,
    )

    private companion object {
        const val KEY_MONTH = "family_month_view_month"
        const val PERCENT = 100.0
        const val STOP_TIMEOUT_MILLIS = 5_000L
    }
}
