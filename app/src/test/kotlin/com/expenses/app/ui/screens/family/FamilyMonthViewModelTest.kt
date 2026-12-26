package com.expenses.app.ui.screens.family

import androidx.lifecycle.SavedStateHandle
import com.expenses.app.data.category.Category
import com.expenses.app.data.repository.TestClock
import com.expenses.app.groups.FAMILY
import com.expenses.app.groups.GroupsTestEnv
import com.expenses.app.groups.M_FME
import com.expenses.app.groups.M_MEERA
import com.expenses.app.groups.data.GroupExpenseEntity
import com.expenses.app.groups.data.SyncState
import com.expenses.app.ui.screens.month.MonthHint
import com.expenses.splits.SplitMethod
import java.time.Instant
import java.time.LocalDate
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
 * Month view (Family)'s month card (0.3.3 item 4): the hint, the count, and Previous and Next stopping at the month of
 * the family's first expense and at the current month (November 2026 in the test clock).
 */
@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(RobolectricTestRunner::class)
class FamilyMonthViewModelTest {
    private val env = GroupsTestEnv(TestClock)
    private val november = YearMonth.of(2026, 11)
    private val october = YearMonth.of(2026, 10)

    @Before fun setUp() = Dispatchers.setMain(UnconfinedTestDispatcher())

    /** The database first: its last reads go on into Main, which must not be taken back meanwhile. */
    @After fun tearDown() {
        env.close()
        Dispatchers.resetMain()
    }

    private fun TestScope.viewModel(): FamilyMonthViewModel {
        val vm = FamilyMonthViewModel(SavedStateHandle(), november, env.family, TestClock)
        backgroundScope.launch { vm.state.collect {} }
        return vm
    }

    private suspend fun FamilyMonthViewModel.shown(month: YearMonth): FamilyMonthUiState =
        (state.first { (it as? FamilyMonthScreenState.Shown)?.month?.month == month } as FamilyMonthScreenState.Shown).month

    @Test fun previousStopsAtTheMonthOfTheFamilysFirstExpense() = runTest {
        env.seedFamily()
        store("f0000000-0000-4000-8000-000000000701", M_FME, 300_000, LocalDate.of(2026, 11, 2))
        store("f0000000-0000-4000-8000-000000000702", M_MEERA, 100_000, LocalDate.of(2026, 11, 14))
        store("f0000000-0000-4000-8000-000000000703", M_MEERA, 70_000, LocalDate.of(2026, 10, 31))
        val vm = viewModel()

        val now = vm.shown(november)
        assertEquals(MonthHint.ThisMonth, now.hint)
        assertEquals(2, now.count)
        assertEquals(400_000L, now.totalMinor)
        assertEquals(true, now.canGoPrevious)
        assertEquals(false, now.canGoNext)
        vm.onEvent(FamilyMonthEvent.NextMonth)

        vm.onEvent(FamilyMonthEvent.PreviousMonth)
        val first = vm.shown(october)
        assertEquals(MonthHint.LastMonth, first.hint)
        assertEquals(1, first.count)
        assertEquals(false, first.canGoPrevious)
        assertEquals(true, first.canGoNext)
        // A flat ring does nothing.
        vm.onEvent(FamilyMonthEvent.PreviousMonth)
        assertEquals(october, vm.shown(october).month)
        vm.onEvent(FamilyMonthEvent.NextMonth)
        assertEquals(november, vm.shown(november).month)
    }

    /** Suggestion 6 (v0.3.3 83): the family's months beside the one shown are read ahead for a swipe. */
    @Test fun theMonthsBesideAreReadAheadForASwipe() = runTest {
        env.seedFamily()
        store("f0000000-0000-4000-8000-000000000711", M_FME, 300_000, LocalDate.of(2026, 11, 2))
        store("f0000000-0000-4000-8000-000000000712", M_MEERA, 70_000, LocalDate.of(2026, 10, 31))
        val vm = viewModel()
        backgroundScope.launch { vm.beside.collect {} }
        vm.shown(november)
        val now = vm.beside.first { it.before != null }
        assertEquals(october, now.before!!.month)
        assertEquals(70_000L, now.before.totalMinor)
        assertEquals(MonthHint.LastMonth, now.before.hint)
        assertEquals(null, now.after)
        vm.onEvent(FamilyMonthEvent.PreviousMonth)
        vm.shown(october)
        val first = vm.beside.first { it.after != null }
        assertEquals(null, first.before)
        assertEquals(november, first.after!!.month)
        assertEquals(300_000L, first.after.totalMinor)
    }

    /** As in Statistics: percentages that add up to 100 (rounded one by one, these are 90, 4, 3 and 2). */
    @Test fun thePercentagesAddUpTo100() = runTest {
        env.seedFamily()
        store("f0000000-0000-4000-8000-000000000721", M_FME, 1_845_800, LocalDate.of(2026, 11, 2), Category.RENT_AND_BILLS)
        store("f0000000-0000-4000-8000-000000000722", M_MEERA, 89_050, LocalDate.of(2026, 11, 3), Category.FOOD)
        store("f0000000-0000-4000-8000-000000000723", M_FME, 61_240, LocalDate.of(2026, 11, 4), Category.MEDICAL)
        store("f0000000-0000-4000-8000-000000000724", M_MEERA, 49_950, LocalDate.of(2026, 11, 5), Category.FUN)

        assertEquals(listOf(90, 4, 3, 3), viewModel().shown(november).categories.map { it.percent })
    }

    @Test fun aFamilyWithNothingYetHasOnlyThisMonth() = runTest {
        env.seedFamily()
        val vm = viewModel()
        val only = vm.shown(november)
        assertEquals(0, only.count)
        assertEquals(false, only.canGoPrevious)
        assertEquals(false, only.canGoNext)
        vm.onEvent(FamilyMonthEvent.PreviousMonth)
        assertEquals(november, vm.shown(november).month)
    }

    /** Stores a family expense as a pull would. */
    private suspend fun store(id: String, paidBy: String, amount: Long, on: LocalDate, category: Category = Category.GROCERIES) = env.transactions.run {
        env.db.groupDao().upsertExpense(
            GroupExpenseEntity(
                id, FAMILY, "Expense", category, amount, on, paidBy, SplitMethod.EQUAL, auto = false,
                createdByMemberId = paidBy, updatedByMemberId = paidBy, updatedAt = Instant.ofEpochSecond(on.toEpochDay()),
                deleted = false, version = 3, syncState = SyncState.SYNCED,
            ),
        )
        env.mirrors.sync(id)
    }
}
