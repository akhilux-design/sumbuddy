package com.expenses.app.ui.screens.month

import androidx.lifecycle.SavedStateHandle
import com.expenses.app.data.category.Category
import com.expenses.app.data.repository.TestClock
import com.expenses.app.data.repository.TestDatabase
import com.expenses.app.data.repository.TestZone
import com.expenses.app.data.repository.nov
import java.time.LocalDateTime
import java.time.YearMonth
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.first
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
 * Month view's numbers after 0.3.3 item 5: the month shown is read alone (no total of the month before beside it), and
 * the month before is reached with Previous month.
 */
@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(RobolectricTestRunner::class)
class MonthViewModelTest {
    private val db = TestDatabase()
    private val november = YearMonth.of(2026, 11)
    private val october = YearMonth.of(2026, 10)

    @Before fun setUp() = Dispatchers.setMain(UnconfinedTestDispatcher())

    @After fun tearDown() {
        Dispatchers.resetMain()
        db.close()
    }

    /** November: food ₹1,000 and groceries ₹500. October: travel ₹3,000 on its last evening (India time). */
    private suspend fun TestScope.viewModel(savedState: SavedStateHandle = SavedStateHandle()): MonthViewModel {
        db.expenses.addManual(100_000, "Swiggy", Category.FOOD, occurredAt = nov(12))
        db.expenses.addManual(50_000, "BigBasket", Category.GROCERIES, occurredAt = nov(1, hour = 0, minute = 5))
        db.expenses.addManual(
            300_000, "Uber", Category.TRAVEL,
            occurredAt = LocalDateTime.of(2026, 10, 31, 23, 55).atZone(TestZone).toInstant(),
        )
        val vm = MonthViewModel(savedState, november, db.expenses, TestClock)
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
    }

    @Test fun previousMonthShowsTheMonthBeforeAndNextComesBack() = runTest {
        val vm = viewModel()
        vm.state.first { it?.month == november && it.spentMinor > 0 }
        vm.onEvent(MonthEvent.PreviousMonth)
        val before = vm.state.first { it?.month == october }!!
        assertEquals(300_000L, before.spentMinor)
        assertEquals(listOf(Category.TRAVEL), before.categories.map { it.category })
        assertEquals(true, before.canGoNext)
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
        // Listed among the days all the same.
        assertEquals(4, state.days.sumOf { it.items.size })
    }

    @Test fun nextMonthIsRefusedInTheCurrentMonth() = runTest {
        val vm = viewModel()
        val now = vm.state.first { it?.month == november }!!
        assertEquals(false, now.canGoNext)
        vm.onEvent(MonthEvent.NextMonth)
        assertEquals(november, vm.state.first { it != null }!!.month)
    }
}
