package com.expenses.app.ui.screens.lend

import com.expenses.app.data.category.Category
import com.expenses.app.data.model.Expense
import com.expenses.app.data.model.ExpenseSource
import com.expenses.app.data.model.ExpenseStatus
import com.expenses.app.data.model.PaidWith
import com.expenses.app.data.repository.TestDatabase
import com.expenses.app.data.repository.nov
import com.expenses.app.lend.PersonChoice
import com.expenses.app.ui.components.AvatarColor
import com.expenses.app.ui.screens.family.ClearedViewModels
import com.expenses.parser.Direction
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
import org.junit.Assert.assertNull
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

/**
 * Lent (result) (design/spec/screens/02-everyday 261): what it says, and Undo putting the payment back without asking.
 */
@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(RobolectricTestRunner::class)
class LoanAddedViewModelTest {
    private val test = TestDatabase()
    private val viewModels = ClearedViewModels()

    @Before fun setUp() = Dispatchers.setMain(UnconfinedTestDispatcher())

    @After fun tearDown() {
        viewModels.clear()
        Dispatchers.resetMain()
        test.close()
    }

    private suspend fun waitingPayment(amount: Long, payee: String): Long = test.expenses.insert(
        Expense(
            amountMinor = amount, direction = Direction.DEBIT, counterparty = payee, category = Category.OTHER, occurredAt = nov(16, 9, 12),
            source = ExpenseSource.SMS, status = ExpenseStatus.DETECTED, paidWith = PaidWith.UPI, smsId = amount,
            smsReceivedAt = nov(16, 9, 12), smsSender = "VM-HDFCBK", originalMessage = "Rs debited",
        ),
    )

    private fun TestScope.open(loanId: Long): LoanAddedViewModel {
        val vm = viewModels.keep { LoanAddedViewModel(loanId, test.loans) }
        backgroundScope.launch { vm.state.collect {} }
        return vm
    }

    @Test fun itSaysWhoWasLentToTheMonthLeftOutAndEverythingTheyStillOwe() = runTest {
        // Rahul already owes ₹1,500; lending him ₹2,500 more makes ₹4,000.
        test.loans.addLoan(PersonChoice.Typed("Rahul Menon"), 150_000, LocalDate.of(2026, 11, 14), null)
        val payment = waitingPayment(250_000, "Rahul Menon")
        val loanId = test.loans.lendPayment(payment, PersonChoice.Typed("Rahul Menon"), null)!!

        val shown = open(loanId).state.first { it is LoanAddedUiState.Shown }
        assertEquals(
            LoanAddedUiState.Shown(
                name = "Rahul",
                initial = "R",
                avatarColor = AvatarColor.Green,
                amountMinor = 250_000,
                month = YearMonth.of(2026, 11),
                stillOutMinor = 400_000,
            ),
            shown,
        )
    }

    @Test fun undoTakesTheLoanBackAndThePaymentWaitsAgain() = runTest {
        val payment = waitingPayment(250_000, "Priya Nair")
        val loanId = test.loans.lendPayment(payment, PersonChoice.Typed("Priya"), null)!!
        val vm = open(loanId)
        vm.state.first { it is LoanAddedUiState.Shown }

        vm.onEvent(LoanAddedEvent.Undo)
        vm.state.first { it == LoanAddedUiState.Undone }
        assertEquals(ExpenseStatus.DETECTED, test.expenses.get(payment)!!.status)
        assertNull(test.loans.observeLoan(loanId).first())
    }

    @Test fun aLoanDeletedElsewhereIsGoneNotUndone() = runTest {
        val payment = waitingPayment(250_000, "Priya Nair")
        val loanId = test.loans.lendPayment(payment, PersonChoice.Typed("Priya"), null)!!
        val vm = open(loanId)
        vm.state.first { it is LoanAddedUiState.Shown }
        test.loans.deleteLoan(loanId)
        assertEquals(LoanAddedUiState.Gone, vm.state.first { it !is LoanAddedUiState.Shown })
    }
}
