package com.expenses.app.ui.screens.month

import androidx.lifecycle.SavedStateHandle
import com.expenses.app.data.category.Category
import com.expenses.app.data.repository.TestClock
import com.expenses.app.data.repository.TestDatabase
import com.expenses.app.data.repository.TestZone
import com.expenses.app.data.repository.nov
import com.expenses.app.ui.screens.stats.StatsBuilder
import java.time.Instant
import java.time.LocalDateTime
import java.time.YearMonth
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

/**
 * Month view's numbers after 0.3.3 items 4 and 5: the month shown is read alone (no total of the month before beside
 * it), the month before is reached with Previous, and the month card knows its hint and where Previous and Next stop
 * (the first month with data, the current month).
 */
@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(RobolectricTestRunner::class)
class MonthViewModelTest {
    private val db = TestDatabase()
    private val november = YearMonth.of(2026, 11)
    private val october = YearMonth.of(2026, 10)

    @Before fun setUp() = Dispatchers.setMain(UnconfinedTestDispatcher())

    @After fun tearDown() {
        db.close()
        Dispatchers.resetMain()
    }

    /** November: food ₹1,000 and groceries ₹500. October: travel ₹3,000 on its last evening (India time). */
    private suspend fun TestScope.viewModel(
        savedState: SavedStateHandle = SavedStateHandle(),
        trackingStart: Instant? = null,
    ): MonthViewModel {
        db.expenses.addManual(100_000, "Swiggy", Category.FOOD, occurredAt = nov(12))
        db.expenses.addManual(50_000, "BigBasket", Category.GROCERIES, occurredAt = nov(1, hour = 0, minute = 5))
        db.expenses.addManual(
            300_000, "Uber", Category.TRAVEL,
            occurredAt = LocalDateTime.of(2026, 10, 31, 23, 55).atZone(TestZone).toInstant(),
        )
        val vm = MonthViewModel(savedState, november, db.expenses, TestClock, trackingStart = flowOf(trackingStart))
        backgroundScope.launch { vm.state.collect {} }
        return vm
    }

    @Test fun theMonthShownIsSpentAloneWithItsOwnCategoriesAndDays() = runTest {
        val vm = viewModel()
        val state = vm.state.first { it != null && it.spentMinor > 0 }!!
        assertEquals(november, state.month)
        assertEquals(150_000L, state.spentMinor)
        assertEquals(listOf(Category.FOOD, Category.GROCERIES), state.categories.map { it.category })
        assertEquals(listOf(67, 33), state.categories.map { it.percent })
        assertEquals(2, state.days.sumOf { it.items.size })
        // The month card: "This month", "2 expenses", Next a flat ring, Previous leads to October.
        assertEquals(MonthHint.ThisMonth, state.hint)
        assertEquals(2, state.count)
        assertEquals(false, state.canGoNext)
        assertEquals(true, state.canGoPrevious)
    }

    @Test fun previousMonthShowsTheMonthBeforeAndNextComesBack() = runTest {
        val vm = viewModel()
        vm.state.first { it?.month == november && it.spentMinor > 0 }
        vm.onEvent(MonthEvent.PreviousMonth)
        val before = vm.state.first { it?.month == october }!!
        assertEquals(300_000L, before.spentMinor)
        assertEquals(listOf(Category.TRAVEL), before.categories.map { it.category })
        assertEquals(true, before.canGoNext)
        assertEquals(MonthHint.LastMonth, before.hint)
        vm.onEvent(MonthEvent.NextMonth)
        assertEquals(150_000L, vm.state.first { it?.month == november }!!.spentMinor)
    }

    @Test fun aCardBillPaymentIsApartAndLeftOutOfTheTotalAndThePercentages() = runTest {
        db.expenses.addManual(2_430_000, "CRED", Category.CARD_BILL, occurredAt = nov(18))
        db.expenses.addManual(50_000, "Apollo Pharmacy", Category.MEDICAL, occurredAt = nov(19))
        val vm = viewModel()
        val state = vm.state.first { it != null && it.notCounted.isNotEmpty() && it.spentMinor == 200_000L }!!
        assertEquals(listOf(Category.FOOD, Category.GROCERIES, Category.MEDICAL), state.categories.map { it.category })
        assertEquals(listOf(50, 25, 25), state.categories.map { it.percent })
        assertEquals(listOf(MonthCategory(Category.CARD_BILL, 1, 2_430_000, 0)), state.notCounted)
        // Listed among the days all the same, but not counted on the month card.
        assertEquals(4, state.days.sumOf { it.items.size })
        assertEquals(3, state.count)
    }

    /** The month's rows and Statistics, one tap away, say the same percentages, and they add up to 100. */
    @Test fun thePercentagesAreTheOnesStatisticsShows() = runTest {
        db.expenses.addManual(1_845_800, null, Category.OTHER, occurredAt = nov(3))
        db.expenses.addManual(89_050, null, Category.FOOD, occurredAt = nov(4))
        db.expenses.addManual(61_240, null, Category.MEDICAL, occurredAt = nov(5))
        db.expenses.addManual(49_950, null, Category.FUN, occurredAt = nov(6))
        val vm = MonthViewModel(SavedStateHandle(), november, db.expenses, TestClock)
        backgroundScope.launch { vm.state.collect {} }

        val rows = vm.state.first { it != null && it.spentMinor == 2_046_040L && it.categories.size == 4 }!!.categories

        assertEquals(listOf(90, 4, 3, 3), rows.map { it.percent })
        assertEquals(statistics(), rows)
    }

    /** Equal amounts too: the same row comes first and has the point that is left over. */
    @Test fun equalAmountsAreInStatisticsOrder() = runTest {
        listOf(Category.SHOPPING, Category.FUN, Category.MEDICAL).forEach { db.expenses.addManual(20_000, null, it, occurredAt = nov(7)) }
        val vm = MonthViewModel(SavedStateHandle(), november, db.expenses, TestClock)
        backgroundScope.launch { vm.state.collect {} }

        val rows = vm.state.first { it?.categories?.size == 3 }!!.categories

        assertEquals(listOf(34, 33, 33), rows.map { it.percent })
        assertEquals(statistics(), rows)
    }

    /** What Statistics lists under Category for November. */
    private suspend fun statistics(): List<MonthCategory> = StatsBuilder.categoriesOf(
        db.expenses.observeAddedBetween(november.atDay(1), november.atEndOfMonth()).first().map { Triple(it.expense.category, it.customCategory, it.expense.myShareMinor) },
    )

    @Test fun nextMonthIsRefusedInTheCurrentMonth() = runTest {
        val vm = viewModel()
        val now = vm.state.first { it?.month == november }!!
        assertEquals(false, now.canGoNext)
        vm.onEvent(MonthEvent.NextMonth)
        assertEquals(november, vm.state.first { it != null }!!.month)
    }

    @Test fun previousStopsAtTheMonthOfTheFirstAddedExpense() = runTest {
        val vm = viewModel()
        vm.state.first { it?.month == november && it.canGoPrevious }
        vm.onEvent(MonthEvent.PreviousMonth)
        val first = vm.state.first { it?.month == october }!!
        // October holds the first expense: Previous is a flat ring there, and a tap does nothing.
        assertEquals(false, first.canGoPrevious)
        assertEquals(true, first.canGoNext)
        vm.onEvent(MonthEvent.PreviousMonth)
        assertEquals(october, vm.state.first { it != null }!!.month)
    }

    @Test fun theTrackingStartReachesFurtherBackThanTheFirstExpense() = runTest {
        // Reading SMS from 20 Aug (India time): August and the empty September can be shown, not July.
        val start = LocalDateTime.of(2026, 8, 20, 9, 0).atZone(TestZone).toInstant()
        val vm = viewModel(savedState = SavedStateHandle(mapOf(KEY to "2026-09")), trackingStart = start)
        val september = vm.state.first { it?.month == YearMonth.of(2026, 9) }!!
        assertEquals(0L, september.spentMinor)
        assertEquals(0, september.count)
        assertEquals(MonthHint.None, september.hint)
        assertEquals(true, september.canGoPrevious)
        vm.onEvent(MonthEvent.PreviousMonth)
        val august = vm.state.first { it?.month == YearMonth.of(2026, 8) }!!
        assertEquals(false, august.canGoPrevious)
        vm.onEvent(MonthEvent.PreviousMonth)
        assertEquals(YearMonth.of(2026, 8), vm.state.first { it != null }!!.month)
    }

    @Test fun withNothingAddedTheCurrentMonthIsTheOnlyMonth() = runTest {
        val vm = MonthViewModel(SavedStateHandle(), november, db.expenses, TestClock)
        backgroundScope.launch { vm.state.collect {} }
        val only = vm.state.first { it != null }!!
        assertEquals(false, only.canGoPrevious)
        assertEquals(false, only.canGoNext)
        assertEquals(0, only.count)
        vm.onEvent(MonthEvent.PreviousMonth)
        assertEquals(november, vm.state.first { it != null }!!.month)
    }

    /** Suggestion 6 (v0.3.3 83): the months beside the one shown are read ahead, so a swipe brings in their numbers. */
    @Test fun theMonthsBesideAreReadAheadForASwipe() = runTest {
        val vm = viewModel()
        backgroundScope.launch { vm.beside.collect {} }
        // November, the newest month: October beside it, nothing after.
        val now = vm.beside.first { it.before != null }
        assertEquals(october, now.before!!.month)
        assertEquals(300_000L, now.before.spentMinor)
        assertEquals(listOf(Category.TRAVEL), now.before.categories.map { it.category })
        assertEquals(MonthHint.LastMonth, now.before.hint)
        assertEquals(null, now.after)
        // October, the first month: November after it, nothing before.
        vm.onEvent(MonthEvent.PreviousMonth)
        val first = vm.beside.first { it.after != null }
        assertEquals(null, first.before)
        assertEquals(november, first.after!!.month)
        assertEquals(150_000L, first.after.spentMinor)
        assertEquals(false, first.after.canGoNext)
    }

    @Test fun withNothingAddedNoMonthIsBeside() = runTest {
        val vm = MonthViewModel(SavedStateHandle(), november, db.expenses, TestClock)
        backgroundScope.launch { vm.state.collect {} }
        backgroundScope.launch { vm.beside.collect {} }
        vm.state.first { it != null }
        assertEquals(MonthsBeside<MonthUiState>(), vm.beside.value)
    }

    @Test fun theHintNamesOnlyThisMonthAndLastMonth() {
        assertEquals(MonthHint.ThisMonth, MonthHint.of(november, now = november))
        assertEquals(MonthHint.LastMonth, MonthHint.of(october, now = november))
        assertEquals(MonthHint.None, MonthHint.of(YearMonth.of(2026, 9), now = november))
        // Across a new year.
        assertEquals(MonthHint.LastMonth, MonthHint.of(YearMonth.of(2025, 12), now = YearMonth.of(2026, 1)))
    }

    @Test fun theFirstMonthIsTheEarliestKnownAndNeverLaterThanNow() {
        assertEquals(november, firstMonthOf(november))
        assertEquals(november, firstMonthOf(november, null, null))
        assertEquals(YearMonth.of(2026, 8), firstMonthOf(november, october, YearMonth.of(2026, 8)))
        assertEquals(october, firstMonthOf(november, october, null))
        // A payment dated after today does not move the first month past the current one.
        assertEquals(november, firstMonthOf(november, YearMonth.of(2026, 12)))
    }

    private companion object {
        /** The key MonthViewModel keeps the shown month under. */
        const val KEY = "month_view_month"
    }
}
