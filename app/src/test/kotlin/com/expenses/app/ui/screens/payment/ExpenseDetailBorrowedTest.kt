package com.expenses.app.ui.screens.payment

import androidx.lifecycle.SavedStateHandle
import com.expenses.app.data.category.Category
import com.expenses.app.data.model.Expense
import com.expenses.app.data.model.ExpenseSource
import com.expenses.app.data.model.ExpenseStatus
import com.expenses.app.data.model.PaidWith
import com.expenses.app.data.repository.nov
import com.expenses.app.groups.GroupsTestEnv
import com.expenses.app.lend.LendRepository
import com.expenses.app.lend.LoanStatus
import com.expenses.app.lend.PayBackResult
import com.expenses.app.lend.PersonChoice
import com.expenses.app.ui.screens.family.ClearedViewModels
import com.expenses.parser.Direction
import java.time.LocalDate
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

/**
 * Expense detail of money in borrowed from a friend (1.0.0, build/keep/v1.0.0/spec-E.md b3, b4, b11, E 100, E 101,
 * E 109, E 110): "Borrowed from a friend" only on money in that can be marked, beside "Mark as repaid" while a lent loan
 * is open; the borrowed loan's row and never "Mark as repaid" once marked; "Not borrowed" asking first, then deleting
 * the loan while the money in stays.
 */
@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(RobolectricTestRunner::class)
class ExpenseDetailBorrowedTest {
    private val env = GroupsTestEnv()
    private val loans = LendRepository(env.db.lendDao(), env.expenses, env.transactions, env.clock)
    private val viewModels = ClearedViewModels()
    private var nextSms = 900L

    /** One thread, as a phone's Main is: the test's own, so a tap's change is on the page before the next line reads it. */
    private val main = StandardTestDispatcher()

    @Before fun setUp() = Dispatchers.setMain(main)

    @After fun tearDown() {
        viewModels.clear(main.scheduler)
        Dispatchers.resetMain()
        env.close()
    }

    /** Does [event], and lets Main show what it changed before the next. */
    private fun ExpenseDetailViewModel.does(event: ExpenseDetailEvent) {
        onEvent(event)
        main.scheduler.runCurrent()
    }

    private suspend fun money(
        amount: Long,
        from: String = "Sneha Rao",
        direction: Direction = Direction.CREDIT,
        status: ExpenseStatus = ExpenseStatus.ADDED,
        paidWith: PaidWith = PaidWith.UPI,
    ): Long = env.expenses.insert(
        Expense(
            amountMinor = amount, direction = direction, counterparty = from, category = Category.OTHER, occurredAt = nov(2, 18, 30),
            source = ExpenseSource.SMS, status = status, paidWith = paidWith, smsId = nextSms++, smsReceivedAt = nov(2, 18, 30),
            smsSender = "VM-HDFCBK", originalMessage = "Rs credited",
        ),
    )

    private fun TestScope.detail(expenseId: Long): ExpenseDetailViewModel {
        val vm = viewModels.keep { ExpenseDetailViewModel(expenseId, env.expenses, env.groups, env.clock, SavedStateHandle(), loans = loans) }
        backgroundScope.launch { vm.state.collect {} }
        return vm
    }

    private suspend fun ExpenseDetailViewModel.shown(check: (ExpenseDetailUiState.Shown) -> Boolean = { true }) =
        state.first { it is ExpenseDetailUiState.Shown && check(it) } as ExpenseDetailUiState.Shown

    @Test fun borrowedFromAFriendOnlyOnMoneyInThatCanBeMarked() = runTest {
        assertTrue(detail(money(300_000)).shown().borrowable)
        // A payment, deleted money in, a card refund and a repayment do not get it.
        assertFalse(detail(money(300_001, direction = Direction.DEBIT)).shown().borrowable)
        assertFalse(detail(money(300_002, status = ExpenseStatus.IGNORED)).shown().borrowable)
        assertFalse(detail(money(300_003, paidWith = PaidWith.CARD)).shown().borrowable)
        val loan = loans.addLoan(PersonChoice.Typed("Rahul Menon"), 500_000, LocalDate.of(2026, 11, 12), null)!!
        val repayment = money(200_000, from = "Rahul Menon")
        loans.repayFromCredit(repayment, loan)
        assertFalse(detail(repayment).shown { it.paidBack != null }.borrowable)
    }

    @Test fun withALentLoanOpenMarkAsRepaidAndBorrowedFromAFriendBothShow() = runTest {
        loans.addLoan(PersonChoice.Typed("Rahul Menon"), 500_000, LocalDate.of(2026, 11, 12), null)
        val shown = detail(money(100_000, from = "Rahul Menon")).shown()
        assertTrue(shown.canMarkRepaid)
        assertTrue(shown.borrowable)
    }

    @Test fun moneyInMarkedAsBorrowedShowsItsLoanAndIsNeverAskedAboutALentOne() = runTest {
        loans.addLoan(PersonChoice.Typed("Sneha Rao"), 250_000, LocalDate.of(2026, 10, 20), null)
        val credit = money(300_000)
        val loanId = loans.borrowPayment(credit, PersonChoice.Typed("Sneha Rao"), null)!!

        val shown = detail(credit).shown { it.borrowed != null }

        assertEquals(
            BorrowedInfo(loanId = loanId, friend = "Sneha", status = LoanStatus.NOT_REPAID, amountMinor = 300_000, outMinor = 300_000),
            shown.borrowed,
        )
        assertFalse(shown.borrowable)
        assertFalse(shown.canMarkRepaid)
        assertNull(shown.lent)
        assertNull(shown.paidBack)
        assertEquals(ExpenseStatus.ADDED, shown.details.status)
    }

    @Test fun notBorrowedAsksFirstThenDeletesTheLoanAndTheMoneyInStays() = runTest {
        val credit = money(300_000)
        val loanId = loans.borrowPayment(credit, PersonChoice.Typed("Sneha Rao"), null)!!
        val vm = detail(credit)
        vm.shown { it.borrowed != null }

        vm.does(ExpenseDetailEvent.NotBorrowed)
        assertTrue(vm.shown().confirmingNotBorrowed)
        vm.does(ExpenseDetailEvent.DismissNotBorrowed)
        assertFalse(vm.shown().confirmingNotBorrowed)
        assertTrue(loans.observeLoan(loanId).first() != null)

        vm.does(ExpenseDetailEvent.NotBorrowed)
        vm.does(ExpenseDetailEvent.ConfirmNotBorrowed)

        val after = vm.shown { it.borrowed == null && it.borrowable }
        assertFalse(after.confirmingNotBorrowed)
        assertNull(loans.observeLoan(loanId).first())
        val credited = env.expenses.get(credit)!!
        assertEquals(ExpenseStatus.ADDED, credited.status)
        assertEquals(300_000L, credited.amountMinor)
    }

    @Test fun theQuestionCountsRepaymentsByHandApartFromPaymentsThatGaveItBack() = runTest {
        val credit = money(300_000)
        val loanId = loans.borrowPayment(credit, PersonChoice.Typed("Sneha Rao"), null)!!
        loans.addRepayment(loanId, 50_000, LocalDate.of(2026, 11, 5))
        val debit = money(100_000, direction = Direction.DEBIT)
        assertTrue(loans.repayFromDebit(debit, loanId, null) is PayBackResult.Done)

        val borrowed = detail(credit).shown { it.borrowed?.payments == 1 }.borrowed!!

        assertEquals(1, borrowed.repayments)
        assertEquals(1, borrowed.payments)
        assertEquals(LoanStatus.PART_REPAID, borrowed.status)
        assertEquals(150_000L, borrowed.outMinor)
    }
}
