package com.expenses.app.ui.screens.month

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.expenses.app.data.model.CategoryTotal
import com.expenses.app.data.model.ExpenseStatus
import com.expenses.app.data.model.OpenCurrency
import com.expenses.app.data.repository.ExpenseRepository
import com.expenses.app.data.repository.listedOnce
import com.expenses.app.groups.data.SplitLabel
import com.expenses.app.lend.LendLabel
import com.expenses.app.ui.screens.activity.groupByDay
import com.expenses.app.ui.screens.activity.toActivityItem
import com.expenses.app.ui.screens.currency.keptInItsCurrency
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
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.filter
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
 * @param lendLabels what lending says about each payment (`LendRepository.observePaymentLabels`): the month's payments
 * marked as lent are listed in its days ("Lent to Priya · UPI") and summed on the "Lent" line under "Not counted in
 * spending" (design/spec/screens/02-everyday 275); they never count. 1.0.0 (plan-1.0.md 1.4): payments paying back
 * money borrowed or moved to another currency are listed in the days too and never count; their own lines come with
 * their screens, so the "Lent" line still sums lent payments only; 1.0.0 part E2 (S12, E 127): payments paying back money
 * borrowed have their own "Paid back" line, summed whole, after it.
 * @param openCurrency 1.0.0: the open currency (`SettingsRepository.openCurrency`; rupees until part G): the month's
 * lists and totals are in it. 1.0.0 part I: so is its income (`ExpenseRepository.observeIncomeTotals`), one read for the
 * month card's line and the INCOME section, so the two always agree.
 */
@OptIn(ExperimentalCoroutinesApi::class)
class MonthViewModel(
    private val savedState: SavedStateHandle,
    openedMonth: YearMonth,
    private val expenses: ExpenseRepository,
    private val clock: Clock,
    private val splitLabels: Flow<Map<String, SplitLabel>> = flowOf(emptyMap()),
    trackingStart: Flow<Instant?> = flowOf(null),
    private val lendLabels: Flow<Map<Long, LendLabel>> = flowOf(emptyMap()),
    openCurrency: Flow<OpenCurrency> = flowOf(OpenCurrency.Rupees),
) : ViewModel() {
    /** The open currency, read once per change. */
    private val open = openCurrency.distinctUntilChanged()

    private val shownMonth = savedState.getStateFlow(KEY_MONTH, openedMonth.toString()).map(YearMonth::parse)

    /** The first month Previous reaches (see [firstMonthOf]) with the currency it is of; null until read. */
    private val firstMonth: StateFlow<FirstMonth?> = open.flatMapLatest { currency ->
        combine(expenses.observeFirstAddedMonth(currency), trackingStart) { first, start ->
            FirstMonth(currency, firstMonthOf(YearMonth.now(clock), first, start?.let { YearMonth.from(it.atZone(clock.zone)) }))
        }
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS), null)

    /** What the screen shows; null until the first read from the database, and again until the first read of another currency. */
    val state: StateFlow<MonthUiState?> = shownMonth.flatMapLatest(::observe)
        .stateIn(viewModelScope, keptInItsCurrency(open, STOP_TIMEOUT_MILLIS) { state.value?.currency }, null)

    /**
     * The months on either side of the one shown, read ahead for a swipe (v0.3.3 83): the month before while Previous
     * leads there, the month after while Next does. Both are in one currency; for a moment after a switch it can be the
     * one before's, and then the screen draws neither.
     */
    val beside: StateFlow<MonthsBeside<MonthUiState>> = combine(shownMonth, firstMonth.filterNotNull(), ::Pair)
        .flatMapLatest { (month, first) ->
            combine(
                if (month > first.month) observe(month.minusMonths(1), first.currency) else flowOf(null),
                if (month < YearMonth.now(clock)) observe(month.plusMonths(1), first.currency) else flowOf(null),
            ) { before, after -> MonthsBeside(before, after) }
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS), MonthsBeside())

    /** One month as the screen shows it in the open currency, read again whenever its expenses or the currency change. */
    private fun observe(month: YearMonth): Flow<MonthUiState> = open.flatMapLatest { observe(month, it) }

    private fun observe(month: YearMonth, currency: OpenCurrency): Flow<MonthUiState> {
        // Each payment once, as it is now, while it moves between the two reads (lent, paid back, moved, or undone): the
        // lines below then count what the days list (questions.md CL-9).
        val listed = listedOnce(expenses.observeMonth(month, currency), expenses.observeSetAsideMonth(month, currency))
        val days = combine(listed, splitLabels, lendLabels) { (added, asideRows), labels, lend ->
            val lentRows = asideRows.filter { it.expense.status == ExpenseStatus.LENT }
            val lentLine = if (lentRows.isEmpty()) null else MonthLent(lentRows.size, lentRows.sumOf { it.expense.amountMinor })
            val paidBackRows = asideRows.filter { it.expense.status == ExpenseStatus.GAVE_BACK }
            val paidBackLine = paidBackRows.takeIf { it.isNotEmpty() }
                ?.let { rows -> MonthLent(rows.size, rows.sumOf { it.expense.amountMinor }) }
            // 1.0.0 part G5 (G 226): payments moved to another currency, one line after "Paid back".
            val movedLine = asideRows.filter { it.expense.status == ExpenseStatus.MOVED }.takeIf { it.isNotEmpty() }
                ?.let { rows -> MonthLent(rows.size, rows.sumOf { it.expense.amountMinor }) }
            groupByDay(
                items = (added + asideRows).map { it.toActivityItem(labels, lend, openCurrency = currency.code) to it.expense.occurredAt },
                zone = clock.zone,
                today = LocalDate.now(clock),
            ) to Triple(lentLine, paidBackLine, movedLine)
        }
        val listedDays = combine(days, expenses.observeIncomeTotals(month, currency)) { (byDay, lines), income ->
            Triple(byDay, lines, income.map { MonthIncome(it.category, it.count, it.totalMinor) })
        }
        return combine(
            expenses.observeMonthTotal(month, currency),
            expenses.observeCategoryTotals(month, currency),
            expenses.observeNotCountedTotals(month, currency),
            listedDays,
            firstMonth.filterNotNull().filter { it.currency == currency },
        ) { spent, categories, notCounted, (byDay, lines, income), first ->
            val (lentLine, paidBackLine, movedLine) = lines
            val now = YearMonth.now(clock)
            MonthUiState(
                month = month,
                spentMinor = spent,
                categories = categories.map { it.toMonthCategory(spent) },
                notCounted = notCounted.map { MonthCategory(it.category, it.count, it.totalMinor, percent = 0) },
                lent = lentLine,
                paidBack = paidBackLine,
                moved = movedLine,
                days = byDay,
                canGoPrevious = month > first.month,
                canGoNext = month < now,
                hint = MonthHint.of(month, now),
                currency = currency.code,
                income = income,
            )
        }
    }

    /** 1.0.0 part I: the day "+ Add income" starts the form on while [month] shows: [incomeDayIn] as of this moment. */
    fun dayToAddIncome(month: YearMonth): Long? = incomeDayIn(month, today = LocalDate.now(clock))

    /**
     * Handles Previous and Next. Previous does nothing at the first month with data (or while that is not read yet),
     * Next nothing at the current month. Back and row taps are handled by the caller.
     */
    fun onEvent(event: MonthEvent) {
        val current = YearMonth.parse(savedState.get<String>(KEY_MONTH) ?: return)
        when (event) {
            MonthEvent.PreviousMonth -> {
                val first = firstMonth.value?.month ?: return
                if (current > first) savedState[KEY_MONTH] = current.minusMonths(1).toString()
            }
            MonthEvent.NextMonth -> if (current < YearMonth.now(clock)) {
                savedState[KEY_MONTH] = current.plusMonths(1).toString()
            }
            MonthEvent.Back, is MonthEvent.ItemClicked, MonthEvent.OpenStatistics, MonthEvent.AddIncome -> Unit
        }
    }

    private fun CategoryTotal.toMonthCategory(spent: Long): MonthCategory = MonthCategory(
        category = category,
        count = count,
        totalMinor = totalMinor,
        percent = if (spent > 0) (totalMinor * PERCENT / spent.toDouble()).roundToInt() else 0,
        custom = custom,
    )

    /** The first month Previous reaches with [currency] open. */
    private data class FirstMonth(val currency: OpenCurrency, val month: YearMonth)

    private companion object {
        const val KEY_MONTH = "month_view_month"
        const val PERCENT = 100.0
        const val STOP_TIMEOUT_MILLIS = 5_000L
    }
}

/**
 * 1.0.0 part I (build/keep/v1.0.0/spec-I.md b5, I 273): the day Add expense on Income starts on when it is opened from
 * [month], as `AddExpense.day` takes it: the last day of a month before [today]'s, as an epoch day ("31 Oct" from October),
 * or null, today, from the current one. The income then counts in the month the person was looking at.
 */
internal fun incomeDayIn(month: YearMonth, today: LocalDate): Long? =
    if (month < YearMonth.from(today)) month.atEndOfMonth().toEpochDay() else null
