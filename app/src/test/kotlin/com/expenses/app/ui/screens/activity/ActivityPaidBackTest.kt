package com.expenses.app.ui.screens.activity

import com.expenses.app.data.category.Category
import com.expenses.app.data.model.Expense
import com.expenses.app.data.model.ExpenseScope
import com.expenses.app.data.model.ExpenseSource
import com.expenses.app.data.model.ExpenseStatus
import com.expenses.app.data.model.PaidWith
import com.expenses.app.data.repository.ReviewRepository
import com.expenses.app.data.repository.nov
import com.expenses.app.groups.GroupsTestEnv
import com.expenses.app.lend.LendRepository
import com.expenses.app.lend.LoanDirection
import com.expenses.app.lend.PayBackResult
import com.expenses.app.lend.PersonChoice
import com.expenses.app.ui.icons.AppIcon
import com.expenses.app.ui.screens.family.ClearedViewModels
import com.expenses.parser.Direction
import java.time.LocalDate
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestResult
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

/**
 * Activity and paying back money borrowed (1.0.0 part E2, build/keep/v1.0.0/spec-E.md b1, b11, E 126; step S12): the
 * payment is listed under All and Me as "Paid Sneha back", its whole amount, never counted; search finds it by the
 * lender's name and the loan's note.
 */
@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(RobolectricTestRunner::class)
class ActivityPaidBackTest {
    private val env = GroupsTestEnv()
    private val loans = LendRepository(env.db.lendDao(), env.expenses, env.transactions, env.clock)
    private val viewModels = ClearedViewModels()
    private var paid = 0L

    @Before fun setUp() = Dispatchers.setMain(UnconfinedTestDispatcher())

    @After fun tearDown() {
        viewModels.clear()
        Dispatchers.resetMain()
        env.close()
    }

    private fun paidBackTest(body: suspend TestScope.() -> Unit): TestResult = runTest {
        try {
            body()
        } finally {
            viewModels.clearInTest()
        }
    }

    /** ₹200 at Blinkit (added) and ₹3,000 to Sneha Rao, a Family payment before, paying back her ₹3,000 "Rent share". */
    private suspend fun TestScope.viewModel(): ActivityViewModel {
        env.smsPayment(20_000, "Blinkit", status = ExpenseStatus.ADDED)
        val loan = loans.addLoan(PersonChoice.Typed("Sneha Rao"), 300_000, LocalDate.of(2026, 11, 2), "Rent share", LoanDirection.BORROWED)!!
        paid = env.expenses.insert(
            Expense(
                amountMinor = 300_000, direction = Direction.DEBIT, counterparty = "Sneha Rao", category = Category.OTHER,
                occurredAt = nov(16, 9, 12), source = ExpenseSource.SMS, status = ExpenseStatus.ADDED, paidWith = PaidWith.UPI,
                scope = ExpenseScope.FAMILY,
            ),
        )
        assertTrue(loans.repayFromDebit(paid, loan, null) is PayBackResult.Done)
        val vm = viewModels.keep {
            ActivityViewModel(
                expenses = env.expenses,
                reviews = ReviewRepository(env.db.reviewDao()),
                clock = env.clock,
                compute = StandardTestDispatcher(testScheduler),
                lendLabels = loans.observePaymentLabels(),
            )
        }
        backgroundScope.launch { vm.state.collect {} }
        runCurrent()
        vm.state.first { state -> state?.rows()?.any { it.detail is ActivityItemDetail.GaveBack } == true }
        return vm
    }

    private fun ActivityUiState.rows(): List<ActivityItem> = (content as? ActivityContent.Days)?.days?.flatMap { it.items }.orEmpty()

    private fun TestScope.after(vm: ActivityViewModel, event: ActivityEvent): ActivityUiState {
        vm.onEvent(event)
        runCurrent()
        return vm.state.value!!
    }

    @Test fun aPaidBackPaymentIsListedUnderAllAndMeAsPaidBackAndCountsForNothing() = paidBackTest {
        val vm = viewModel()
        val all = vm.state.value!!
        val row = all.rows().first { it.id == ActivityItemId.Expense(paid) }
        assertEquals(AppIcon.Cash, row.icon)
        assertEquals("Sneha Rao", row.title)
        assertEquals(300_000L, row.amountPaise)
        assertEquals(ActivityItemDetail.GaveBack("Sneha", PaidWithLabel.Method(PaidWith.UPI)), row.detail)
        // The tile counts Blinkit only.
        assertEquals(20_000L, all.spentPaise)

        val me = after(vm, ActivityEvent.FilterSelected(ActivityFilter.Me))
        assertTrue(me.rows().any { it.id == ActivityItemId.Expense(paid) })
        for (filter in listOf(ActivityFilter.Family, ActivityFilter.Splits, ActivityFilter.Ignored)) {
            val shown = after(vm, ActivityEvent.FilterSelected(filter))
            assertTrue("$filter lists the paid-back payment", shown.rows().none { it.id == ActivityItemId.Expense(paid) })
        }
    }

    @Test fun searchFindsAPaidBackPaymentByTheLendersNameAndTheLoansNoteAndAddsNothing() = paidBackTest {
        val vm = viewModel()
        vm.onEvent(ActivityEvent.SearchClicked)
        for (query in listOf("sneha", "rent share")) {
            val found = after(vm, ActivityEvent.SearchChanged(query))
            assertEquals(listOf(ActivityItemId.Expense(paid)), found.rows().map { it.id })
            assertEquals(ActivityFound(count = 1, countedPaise = 0), found.search?.found)
        }
    }
}
