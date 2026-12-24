package com.expenses.app.ui.screens.payment

import androidx.lifecycle.SavedStateHandle
import com.expenses.app.data.category.Category
import com.expenses.app.data.model.Expense
import com.expenses.app.data.model.ExpenseSource
import com.expenses.app.data.model.ExpenseStatus
import com.expenses.app.data.model.OpenCurrency
import com.expenses.app.data.model.PaidWith
import com.expenses.app.data.repository.nov
import com.expenses.app.groups.GroupsTestEnv
import com.expenses.app.lend.LendRepository
import com.expenses.app.lend.LoanDirection
import com.expenses.app.lend.PersonChoice
import com.expenses.app.ui.screens.family.ClearedViewModels
import com.expenses.parser.Direction
import java.time.LocalDate
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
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
 * Expense detail of money in and loans (design/spec/screens/02-everyday 269 to 272): "Mark as repaid" only while a loan
 * is open, what a repayment shows, and "Not a repayment" making it plain money in again after a question.
 */
@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(RobolectricTestRunner::class)
class ExpenseDetailRepaidTest {
    private val env = GroupsTestEnv()
    private val loans = LendRepository(env.db.lendDao(), env.expenses, env.transactions, env.clock)
    private val viewModels = ClearedViewModels()
    private val nov12 = LocalDate.of(2026, 11, 12)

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
        direction: Direction = Direction.CREDIT,
        status: ExpenseStatus = ExpenseStatus.ADDED,
        currency: String = Expense.INR,
        smsId: Long = amount,
    ): Long =
        env.expenses.insert(
            Expense(
                amountMinor = amount, direction = direction, counterparty = "Rahul Menon", category = Category.OTHER,
                occurredAt = nov(16, 9, 12), source = ExpenseSource.SMS, status = status, paidWith = PaidWith.UPI, smsId = smsId,
                currency = currency,
                smsReceivedAt = nov(16, 9, 12), smsSender = "VM-HDFCBK", originalMessage = "Rs credited",
            ),
        )

    private fun TestScope.detail(expenseId: Long, lending: LendRepository = loans): ExpenseDetailViewModel {
        val vm = viewModels.keep { ExpenseDetailViewModel(expenseId, env.expenses, env.groups, env.clock, SavedStateHandle(), loans = lending) }
        backgroundScope.launch { vm.state.collect {} }
        return vm
    }

    private suspend fun ExpenseDetailViewModel.shown(check: (ExpenseDetailUiState.Shown) -> Boolean = { true }) =
        state.first { it is ExpenseDetailUiState.Shown && check(it) } as ExpenseDetailUiState.Shown

    @Test fun markAsRepaidOnlyOnListedMoneyInWhileALoanIsOpen() = runTest {
        val credit = money(200_000)
        assertFalse(detail(credit).shown().canMarkRepaid)

        loans.addLoan(PersonChoice.Typed("Rahul Menon"), 500_000, nov12, null)
        assertTrue(detail(credit).shown().canMarkRepaid)
        // A payment, and money in the person deleted, do not get it.
        assertFalse(detail(money(200_001, Direction.DEBIT)).shown().canMarkRepaid)
        assertFalse(detail(money(200_002, status = ExpenseStatus.IGNORED)).shown().canMarkRepaid)
    }

    /**
     * W8 review (BW8-3; plan-1.0.md 2.4, spec-G.md R3): with US dollars added and $50 lent, dollar money in offers "Mark
     * as repaid"; rupee money in does not (no rupee loan open: ₹50 never matches the dollar loan), nor dollar money in
     * while dollars are not added. Before, only rupee money in could offer it.
     */
    @Test fun markAsRepaidOnMoneyInOfAnAddedCurrencyWhileALoanIsOpenInIt() = runTest {
        val open = MutableStateFlow(OpenCurrency(Expense.INR, setOf(Expense.INR, "USD")))
        val lending = LendRepository(env.db.lendDao(), env.expenses, env.transactions, env.clock, openCurrency = { open })
        lending.addLoan(PersonChoice.Typed("Sam Carter"), 5_000, nov12, null, LoanDirection.LENT, "USD")
        val dollars = money(5_000, currency = "USD", smsId = 1)
        val rupees = money(5_000, smsId = 2)

        assertTrue(detail(dollars, lending).shown().canMarkRepaid)
        assertFalse(detail(rupees, lending).shown().canMarkRepaid)

        val vm = detail(dollars, lending)
        vm.shown { it.canMarkRepaid }
        open.value = OpenCurrency.Rupees
        assertFalse(vm.shown { !it.canMarkRepaid }.canMarkRepaid)
    }

    @Test fun aRepaymentSaysWhoPaidAndWhichLoan() = runTest {
        val loan = loans.addLoan(PersonChoice.Typed("Rahul Menon"), 500_000, nov12, null)!!
        val credit = money(200_000)
        loans.repayFromCredit(credit, loan)

        val shown = detail(credit).shown { it.paidBack != null }
        val person = loans.observeLoan(loan).first()!!.person.id
        assertEquals(PaidBackInfo("Rahul", person, 200_000, 1, loan, 500_000, nov12), shown.paidBack)
        assertFalse(shown.canMarkRepaid)
    }

    @Test fun moneyThatRepaidTwoLoansSaysSo() = runTest {
        val first = loans.addLoan(PersonChoice.Typed("Rahul Menon"), 500_000, nov12, null)!!
        loans.addLoan(PersonChoice.Typed("Rahul Menon"), 150_000, LocalDate.of(2026, 11, 14), null)
        val credit = money(600_000)
        loans.repayFromCredit(credit, first)

        val paidBack = detail(credit).shown { it.paidBack != null }.paidBack!!
        assertEquals(2, paidBack.loans)
        assertEquals(600_000L, paidBack.placedMinor)
        assertEquals(first, paidBack.loanId)
    }

    @Test fun notARepaymentAsksFirstThenMakesItPlainMoneyIn() = runTest {
        val loan = loans.addLoan(PersonChoice.Typed("Rahul Menon"), 500_000, nov12, null)!!
        val credit = money(200_000)
        loans.repayFromCredit(credit, loan)
        val vm = detail(credit)
        vm.shown { it.paidBack != null }

        vm.does(ExpenseDetailEvent.NotRepayment)
        assertTrue(vm.shown().confirmingNotRepayment)
        vm.does(ExpenseDetailEvent.DismissNotRepayment)
        assertFalse(vm.shown().confirmingNotRepayment)
        assertTrue(env.db.lendDao().repaymentsOfCredit(credit).isNotEmpty())

        vm.does(ExpenseDetailEvent.NotRepayment)
        vm.does(ExpenseDetailEvent.ConfirmNotRepayment)
        val after = vm.shown { it.paidBack == null }
        assertNull(after.paidBack)
        assertTrue(after.canMarkRepaid)
        assertTrue(env.db.lendDao().repaymentsOfCredit(credit).isEmpty())
        assertEquals(ExpenseStatus.ADDED, env.expenses.get(credit)!!.status)
    }
}
