package com.expenses.app.ui.screens.payment

import androidx.lifecycle.SavedStateHandle
import com.expenses.app.data.category.Category
import com.expenses.app.data.model.Expense
import com.expenses.app.data.model.ExpenseSource
import com.expenses.app.data.model.ExpenseStatus
import com.expenses.app.data.model.PaidWith
import com.expenses.app.data.repository.TestDatabase
import com.expenses.app.data.repository.nov
import com.expenses.app.ui.screens.family.ClearedViewModels
import com.expenses.parser.Direction
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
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
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

/**
 * 1.0.0 part G (S18; build/keep/v1.0.0/spec-G.md R2, R7; questions.md CL-2) on Add to expenses: "Lent to a friend" only
 * for a payment in rupees or an added currency, "Split it instead" only in rupees, and a payment moved to another
 * currency meanwhile says so.
 */
@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(RobolectricTestRunner::class)
class AddToExpensesCurrencyTest {
    private val test = TestDatabase()
    private val viewModels = ClearedViewModels()
    private val added = MutableStateFlow(setOf(Expense.INR))

    @Before fun setUp() = Dispatchers.setMain(UnconfinedTestDispatcher())

    @After fun tearDown() {
        viewModels.clear()
        Dispatchers.resetMain()
        test.close()
    }

    private suspend fun waiting(currency: String = Expense.INR, amountMinor: Long = 250_000): Long = test.expenses.insert(
        Expense(
            amountMinor = amountMinor, direction = Direction.DEBIT, counterparty = "Amazon", category = Category.SHOPPING,
            occurredAt = nov(16, 9, 12), source = ExpenseSource.SMS, status = ExpenseStatus.DETECTED, paidWith = PaidWith.CARD,
            smsReceivedAt = nov(16, 9, 12), currency = currency,
        ),
    )

    private fun TestScope.open(id: Long): AddToExpensesViewModel {
        val vm = viewModels.keep { AddToExpensesViewModel(id, test.expenses, test.clock, SavedStateHandle(), added = added) }
        backgroundScope.launch { vm.state.collect {} }
        return vm
    }

    private suspend fun AddToExpensesViewModel.form(check: (AddToExpensesUiState.Form) -> Boolean = { true }) =
        state.first { it is AddToExpensesUiState.Form && check(it) } as AddToExpensesUiState.Form

    @Test fun aRupeePaymentCanBeSplitOrLent() = runTest {
        val form = open(waiting()).form()
        assertTrue(form.splittable)
        assertTrue(form.lendable)
    }

    @Test fun aPaymentInACurrencyNotAddedCannotBeLentUntilItIs() = runTest {
        val vm = open(waiting("USD", 2_500))
        var form = vm.form()
        assertFalse(form.lendable)
        assertFalse(form.splittable)

        added.value = setOf(Expense.INR, "USD")
        form = vm.form { it.lendable }
        assertTrue(form.lendable)
        // Groups are in rupees: still no Split.
        assertFalse(form.splittable)
    }

    @Test fun aPaymentMovedMeanwhileSaysWhere() = runTest {
        added.value = setOf(Expense.INR, "USD")
        val payment = waiting()
        val vm = open(payment)
        vm.form()
        test.expenses.markMoved(payment, "USD")
        assertEquals(
            AddToExpensesUiState.AlreadySorted(payment, added = false, movedTo = "USD"),
            vm.state.first { it is AddToExpensesUiState.AlreadySorted },
        )
    }
}
