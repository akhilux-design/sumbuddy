package com.expenses.app.ui.screens.payment

import androidx.lifecycle.SavedStateHandle
import com.expenses.app.data.category.Category
import com.expenses.app.data.model.Expense
import com.expenses.app.data.model.ExpenseSource
import com.expenses.app.data.model.ExpenseStatus
import com.expenses.app.data.model.PaidWith
import com.expenses.app.data.repository.nov
import com.expenses.app.groups.G1
import com.expenses.app.groups.GroupsTestEnv
import com.expenses.app.groups.M_ME
import com.expenses.app.groups.M_PRIYA
import com.expenses.app.groups.M_RAHUL
import com.expenses.app.lend.LendRepository
import com.expenses.app.lend.LoanStatus
import com.expenses.app.lend.PersonChoice
import com.expenses.app.ui.screens.family.ClearedViewModels
import com.expenses.parser.Direction
import com.expenses.splits.SplitMethod
import java.time.LocalDate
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
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

/**
 * Expense detail and lending (design/spec/screens/02-everyday 08, 62, 263, 266): who gets "Lent to a friend", what a
 * lent payment shows, and "Not lent" putting the payment back as it was.
 */
@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(RobolectricTestRunner::class)
class ExpenseDetailLentTest {
    private val env = GroupsTestEnv()
    private val loans = LendRepository(env.db.lendDao(), env.expenses, env.transactions, env.clock)
    private val viewModels = ClearedViewModels()

    @Before fun setUp() = Dispatchers.setMain(UnconfinedTestDispatcher())

    @After fun tearDown() {
        viewModels.clear()
        Dispatchers.resetMain()
        env.close()
    }

    private fun TestScope.detail(expenseId: Long): ExpenseDetailViewModel {
        val vm = viewModels.keep { ExpenseDetailViewModel(expenseId, env.expenses, env.groups, env.clock, SavedStateHandle(), loans = loans) }
        backgroundScope.launch { vm.state.collect {} }
        return vm
    }

    private suspend fun ExpenseDetailViewModel.shown(check: (ExpenseDetailUiState.Shown) -> Boolean = { true }) =
        state.first { it is ExpenseDetailUiState.Shown && check(it) } as ExpenseDetailUiState.Shown

    @Test fun anAddedOrIgnoredPaymentOfTheirOwnCanBeLent() = runTest {
        assertTrue(detail(env.smsPayment(45_000, "Swiggy", status = ExpenseStatus.ADDED)).shown().lendable)
        assertTrue(detail(env.smsPayment(46_000, "Zomato", status = ExpenseStatus.IGNORED)).shown().lendable)
        // A waiting one is lent from Home, Review or Add to expenses; its page offers Review.
        assertFalse(detail(env.smsPayment(47_000, "Uber")).shown().lendable)
    }

    @Test fun aSplitACardBillMoneyInAndAFriendsExpenseCannotBeLent() = runTest {
        env.seedGroup()
        val split = env.smsPayment(45_000, "Swiggy")
        val everyone = mapOf<String, Long?>(M_ME to null, M_RAHUL to null, M_PRIYA to null)
        env.groups.splitPayment(split, G1, SplitMethod.EQUAL, everyone, rememberRule = false, auto = false)
        assertFalse(detail(split).shown { it.split != null }.lendable)

        val bill = env.expenses.insert(
            Expense(
                amountMinor = 2_430_000, direction = Direction.DEBIT, counterparty = "HDFC Millennia", category = Category.CARD_BILL,
                occurredAt = nov(10), source = ExpenseSource.SMS, status = ExpenseStatus.ADDED, paidWith = PaidWith.BANK_TRANSFER,
            ),
        )
        assertFalse(detail(bill).shown().lendable)

        val moneyIn = env.expenses.insert(
            Expense(
                amountMinor = 200_000, direction = Direction.CREDIT, counterparty = "Rahul Menon", category = Category.OTHER,
                occurredAt = nov(10), source = ExpenseSource.SMS, status = ExpenseStatus.ADDED, paidWith = PaidWith.UPI,
            ),
        )
        assertFalse(detail(moneyIn).shown().lendable)

        val mirror = env.expenses.insert(
            Expense(
                amountMinor = 60_000, direction = Direction.DEBIT, counterparty = "Dinner", category = Category.FOOD, occurredAt = nov(10),
                source = ExpenseSource.GROUP, status = ExpenseStatus.ADDED, paidWith = PaidWith.OTHER, myShareMinor = 20_000,
            ),
        )
        assertFalse(detail(mirror).shown().lendable)
    }

    @Test fun aLentPaymentShowsItsLoanAndNotLentPutsItBackAsAdded() = runTest {
        val payment = env.smsPayment(500_000, "Rahul Menon", status = ExpenseStatus.ADDED)
        val loanId = loans.lendPayment(payment, PersonChoice.Typed("Rahul Menon"), "Bike repair")!!
        loans.addRepayment(loanId, 200_000, LocalDate.of(2026, 11, 16))
        val vm = detail(payment)

        val lent = vm.shown { it.lent?.status == LoanStatus.PART_REPAID }
        assertEquals(ExpenseStatus.LENT, lent.details.status)
        assertFalse(lent.lendable)
        assertFalse(lent.canSplit)
        assertEquals(
            LentInfo(
                loanId = loanId, friend = "Rahul", status = LoanStatus.PART_REPAID, amountMinor = 500_000, outMinor = 300_000,
                before = ExpenseStatus.ADDED, repayments = 1,
            ),
            lent.lent,
        )

        vm.onEvent(ExpenseDetailEvent.NotLent)
        assertTrue(vm.shown { it.confirmingNotLent }.confirmingNotLent)
        vm.onEvent(ExpenseDetailEvent.DismissNotLent)
        assertFalse(vm.shown { !it.confirmingNotLent }.confirmingNotLent)
        assertEquals(ExpenseStatus.LENT, env.expenses.get(payment)!!.status)

        vm.onEvent(ExpenseDetailEvent.NotLent)
        vm.onEvent(ExpenseDetailEvent.ConfirmNotLent)
        val back = vm.shown { it.details.status == ExpenseStatus.ADDED }
        assertNull(back.lent)
        assertTrue(back.lendable)
        assertNull(loans.observeLoan(loanId).first())
    }

    @Test fun notLentPutsAWaitingPaymentBackToWaitingAndAnIgnoredOneToIgnored() = runTest {
        for (before in listOf(ExpenseStatus.DETECTED, ExpenseStatus.IGNORED)) {
            val payment = env.smsPayment(250_000 + before.ordinal.toLong(), "Priya Nair", status = before)
            loans.lendPayment(payment, PersonChoice.Typed("Priya"), null)
            val vm = detail(payment)
            assertEquals(before, vm.shown { it.lent != null }.lent!!.before)
            vm.onEvent(ExpenseDetailEvent.NotLent)
            vm.onEvent(ExpenseDetailEvent.ConfirmNotLent)
            vm.shown { it.details.status == before }
        }
    }
}
