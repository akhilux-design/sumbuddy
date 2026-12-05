package com.expenses.app.ui.screens.payment

import androidx.lifecycle.SavedStateHandle
import com.expenses.app.data.category.Category
import com.expenses.app.data.model.Expense
import com.expenses.app.data.model.ExpenseSource
import com.expenses.app.data.model.ExpenseStatus
import com.expenses.app.data.model.PaidWith
import com.expenses.app.data.repository.TestDatabase
import com.expenses.app.data.repository.nov
import com.expenses.app.lend.PersonChoice
import com.expenses.app.ui.screens.family.ClearedViewModels
import com.expenses.parser.Direction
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
 * Add to expenses and lending (design/spec/screens/02-everyday 05, 253): "Lent to a friend" changes nothing here (the
 * caller opens Lent to a friend), and a payment lent meanwhile, for example from an old notification, says it is
 * already sorted.
 */
@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(RobolectricTestRunner::class)
class AddToExpensesViewModelTest {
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
            amountMinor = 250_000, direction = Direction.DEBIT, counterparty = "Priya Nair", category = Category.OTHER,
            occurredAt = nov(16, 9, 12), source = ExpenseSource.SMS, status = ExpenseStatus.DETECTED, paidWith = PaidWith.UPI,
            smsReceivedAt = nov(16, 9, 12),
        ),
    )

    private fun TestScope.open(id: Long): AddToExpensesViewModel {
        val vm = viewModels.keep { AddToExpensesViewModel(id, test.expenses, test.clock, SavedStateHandle()) }
        backgroundScope.launch { vm.state.collect {} }
        return vm
    }

    @Test fun lentToAFriendWritesNothingHere() = runTest {
        val payment = waiting()
        val vm = open(payment)
        vm.state.first { it is AddToExpensesUiState.Form }
        vm.onEvent(AddToExpensesEvent.Lend)
        assertEquals(ExpenseStatus.DETECTED, test.expenses.get(payment)!!.status)
    }

    @Test fun aPaymentLentMeanwhileIsAlreadySortedAsLent() = runTest {
        val payment = waiting()
        val vm = open(payment)
        vm.state.first { it is AddToExpensesUiState.Form }
        test.loans.lendPayment(payment, PersonChoice.Typed("Priya"), null)

        assertEquals(
            AddToExpensesUiState.AlreadySorted(payment, added = false, lent = true),
            vm.state.first { it is AddToExpensesUiState.AlreadySorted },
        )
    }
}
