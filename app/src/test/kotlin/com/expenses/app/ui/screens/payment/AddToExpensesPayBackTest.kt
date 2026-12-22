package com.expenses.app.ui.screens.payment

import androidx.lifecycle.SavedStateHandle
import com.expenses.app.data.category.Category
import com.expenses.app.data.model.Expense
import com.expenses.app.data.model.ExpenseSource
import com.expenses.app.data.model.ExpenseStatus
import com.expenses.app.data.model.PaidWith
import com.expenses.app.data.repository.TestDatabase
import com.expenses.app.data.repository.nov
import com.expenses.app.lend.LoanDirection
import com.expenses.app.lend.PayBackHint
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
import org.junit.Assert.assertNull
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

/**
 * Add to expenses and money borrowed (1.0.0 part E2, build/keep/v1.0.0/spec-E.md b6, b7; E 114, E 124; step S12): the
 * hint and "Lent or paid back" while something borrowed is open, "Lent or paid back" writing nothing here, and a payment
 * marked as paying back meanwhile already sorted.
 */
@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(RobolectricTestRunner::class)
class AddToExpensesPayBackTest {
    private val test = TestDatabase()
    private val viewModels = ClearedViewModels()

    @Before fun setUp() = Dispatchers.setMain(UnconfinedTestDispatcher())

    @After fun tearDown() {
        viewModels.clear()
        Dispatchers.resetMain()
        test.close()
    }

    private suspend fun waiting(): Long = test.expenses.insert(
        Expense(
            amountMinor = 300_000, direction = Direction.DEBIT, counterparty = "Sneha Rao", category = Category.OTHER,
            occurredAt = nov(16, 9, 12), source = ExpenseSource.SMS, status = ExpenseStatus.DETECTED, paidWith = PaidWith.UPI,
            smsReceivedAt = nov(16, 9, 12),
        ),
    )

    private suspend fun borrowFromSneha(): Long =
        test.loans.addLoan(PersonChoice.Typed("Sneha Rao"), 300_000, LocalDate.of(2026, 11, 2), null, LoanDirection.BORROWED)!!

    private fun TestScope.open(id: Long): AddToExpensesViewModel {
        val vm = viewModels.keep {
            AddToExpensesViewModel(id, test.expenses, test.clock, SavedStateHandle(), borrowedOpen = test.loans::observeBorrowedOpen)
        }
        backgroundScope.launch { vm.state.collect {} }
        return vm
    }

    private suspend fun AddToExpensesViewModel.form(check: (AddToExpensesUiState.Form) -> Boolean = { true }) =
        state.first { it is AddToExpensesUiState.Form && check(it) } as AddToExpensesUiState.Form

    @Test fun theHintAndLentOrPaidBackShowWhileSomethingBorrowedIsOpen() = runTest {
        val payment = waiting()
        val vm = open(payment)
        assertNull(vm.form().payBack)

        val loan = borrowFromSneha()
        val hint = vm.form { it.payBack != null }.payBack!!.hint
        assertEquals(PayBackHint.BorrowedOn(300_000, "Sneha", LocalDate.of(2026, 11, 2), LocalDate.of(2026, 11, 16)), hint)

        // "Lent or paid back" opens the chooser; nothing is written here.
        vm.onEvent(AddToExpensesEvent.PayBack)
        assertEquals(ExpenseStatus.DETECTED, test.expenses.get(payment)!!.status)

        test.loans.deleteLoan(loan)
        assertNull(vm.form { it.payBack == null }.payBack)
    }

    @Test fun aPaymentPaidBackMeanwhileIsAlreadySortedAsPaidBack() = runTest {
        val loan = borrowFromSneha()
        val payment = waiting()
        val vm = open(payment)
        vm.form()
        test.loans.repayFromDebit(payment, loan, null)

        assertEquals(
            AddToExpensesUiState.AlreadySorted(payment, added = false, paidBack = true),
            vm.state.first { it is AddToExpensesUiState.AlreadySorted },
        )
    }
}
