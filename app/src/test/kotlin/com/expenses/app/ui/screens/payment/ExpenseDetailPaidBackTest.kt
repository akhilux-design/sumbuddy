package com.expenses.app.ui.screens.payment

import androidx.lifecycle.SavedStateHandle
import com.expenses.app.data.category.Category
import com.expenses.app.data.model.Expense
import com.expenses.app.data.model.ExpenseSource
import com.expenses.app.data.model.ExpenseStatus
import com.expenses.app.data.model.PaidWith
import com.expenses.app.data.repository.nov
import com.expenses.app.groups.GroupsTestEnv
import com.expenses.app.lend.ExtraAnswer
import com.expenses.app.lend.LendRepository
import com.expenses.app.lend.LoanDirection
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
 * Expense detail and money borrowed (1.0.0 part E2, build/keep/v1.0.0/spec-E.md b6, b8, b9; E 121, E 122; plan-1.0.md
 * 2.4; step S12): "Lent or paid back" on an added or ignored payment while something borrowed is open; the paid-back
 * page's rows (one loan, the rest left out or lent, the status before); "Not a repayment" asking first, then putting
 * the payment back as it was.
 */
@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(RobolectricTestRunner::class)
class ExpenseDetailPaidBackTest {
    private val env = GroupsTestEnv()
    private val loans = LendRepository(env.db.lendDao(), env.expenses, env.transactions, env.clock)
    private val viewModels = ClearedViewModels()
    private var nextSms = 900L

    @Before fun setUp() = Dispatchers.setMain(UnconfinedTestDispatcher())

    @After fun tearDown() {
        viewModels.clear()
        Dispatchers.resetMain()
        env.close()
    }

    private suspend fun payment(amount: Long, status: ExpenseStatus = ExpenseStatus.ADDED, to: String = "Sneha Rao"): Long =
        env.expenses.insert(
            Expense(
                amountMinor = amount, direction = Direction.DEBIT, counterparty = to, category = Category.OTHER, occurredAt = nov(16, 9, 12),
                source = ExpenseSource.SMS, status = status, paidWith = PaidWith.UPI, smsId = nextSms++, smsReceivedAt = nov(16, 9, 12),
                smsSender = "VM-HDFCBK", originalMessage = "Rs debited",
            ),
        )

    private suspend fun borrowFromSneha(amount: Long = 300_000): Long =
        loans.addLoan(PersonChoice.Typed("Sneha Rao"), amount, LocalDate.of(2026, 11, 2), null, LoanDirection.BORROWED)!!

    private fun TestScope.detail(expenseId: Long): ExpenseDetailViewModel {
        val vm = viewModels.keep { ExpenseDetailViewModel(expenseId, env.expenses, env.groups, env.clock, SavedStateHandle(), loans = loans) }
        backgroundScope.launch { vm.state.collect {} }
        return vm
    }

    private suspend fun ExpenseDetailViewModel.shown(check: (ExpenseDetailUiState.Shown) -> Boolean = { true }) =
        state.first { it is ExpenseDetailUiState.Shown && check(it) } as ExpenseDetailUiState.Shown

    @Test fun lentOrPaidBackOnlyWhileSomethingBorrowedIsOpen() = runTest {
        val added = payment(300_000)
        val ignored = payment(45_000, status = ExpenseStatus.IGNORED, to = "Swiggy")
        val addedVm = detail(added)
        val ignoredVm = detail(ignored)
        assertTrue(addedVm.shown().lendable)
        assertFalse(addedVm.shown().payBackable)

        val loan = borrowFromSneha()
        assertTrue(addedVm.shown { it.payBackable }.lendable)
        // plan-1.0.md 2.4: on any payment that can lend, even one nobody matches.
        assertTrue(ignoredVm.shown { it.payBackable }.payBackable)

        loans.deleteLoan(loan)
        assertTrue(addedVm.shown { !it.payBackable }.lendable)
    }

    @Test fun aPaidBackPaymentSaysWhatItGaveBack() = runTest {
        val loan = borrowFromSneha()
        val id = payment(300_000)
        assertTrue(loans.repayFromDebit(id, loan, null) is PayBackResult.Done)

        val shown = detail(id).shown { it.gaveBack != null }
        val gave = shown.gaveBack!!
        assertEquals("Sneha", gave.friend)
        assertEquals(300_000L, gave.placedMinor)
        assertEquals(1, gave.loans)
        assertEquals(loan, gave.loanId)
        assertEquals(300_000L, gave.loanMinor)
        assertEquals(LocalDate.of(2026, 11, 2), gave.borrowedOn)
        assertEquals(0L, gave.leftOutMinor)
        assertNull(gave.extra)
        assertEquals(ExpenseStatus.ADDED, gave.before)
        // It cannot be lent or paid back again, nor edited.
        assertFalse(shown.lendable)
        assertFalse(shown.payBackable)
    }

    @Test fun theRestIsEitherLeftOutOrLent() = runTest {
        val loan = borrowFromSneha()
        val leftOut = payment(400_000, status = ExpenseStatus.DETECTED)
        loans.repayFromDebit(leftOut, loan, ExtraAnswer.LEAVE_OUT)
        val left = detail(leftOut).shown { it.gaveBack != null }.gaveBack!!
        assertEquals(300_000L, left.placedMinor)
        assertEquals(100_000L, left.leftOutMinor)
        assertNull(left.extra)
        assertEquals(ExpenseStatus.DETECTED, left.before)

        val second = borrowFromSneha(200_000)
        val lent = payment(250_000, status = ExpenseStatus.IGNORED)
        loans.repayFromDebit(lent, second, ExtraAnswer.LEND_IT)
        val gave = detail(lent).shown { it.gaveBack != null }.gaveBack!!
        assertEquals(200_000L, gave.placedMinor)
        assertEquals(0L, gave.leftOutMinor)
        assertEquals(50_000L, gave.extra!!.amountMinor)
        assertEquals(LoanStatus.NOT_REPAID, gave.extra!!.status)
        assertEquals(ExpenseStatus.IGNORED, gave.before)
    }

    @Test fun notARepaymentAsksFirstThenPutsThePaymentBackAsItWas() = runTest {
        val loan = borrowFromSneha()
        val id = payment(400_000)
        loans.repayFromDebit(id, loan, ExtraAnswer.LEND_IT)
        val vm = detail(id)
        vm.shown { it.gaveBack != null }

        vm.onEvent(ExpenseDetailEvent.NotGaveBack)
        assertTrue(vm.shown { it.confirmingNotGaveBack }.confirmingNotGaveBack)
        vm.onEvent(ExpenseDetailEvent.DismissNotGaveBack)
        vm.shown { !it.confirmingNotGaveBack }
        assertEquals(ExpenseStatus.GAVE_BACK, env.expenses.get(id)!!.status)

        vm.onEvent(ExpenseDetailEvent.NotGaveBack)
        vm.shown { it.confirmingNotGaveBack }
        vm.onEvent(ExpenseDetailEvent.ConfirmNotGaveBack)

        val back = vm.shown { it.details.status == ExpenseStatus.ADDED }
        assertNull(back.gaveBack)
        assertFalse(back.confirmingNotGaveBack)
        // b9: the parts and the lent loan made from the rest are gone; the borrowed loan is open again.
        assertTrue(env.db.lendDao().repayments().isEmpty())
        assertEquals(listOf(loan), env.db.lendDao().loans().map { it.id })
        // Sneha's loan is open again, so the payment can pay it back again.
        assertTrue(vm.shown { it.payBackable }.lendable)
    }
}
