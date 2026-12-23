package com.expenses.app.ui.screens.payment

import androidx.lifecycle.SavedStateHandle
import com.expenses.app.data.category.Category
import com.expenses.app.data.model.Expense
import com.expenses.app.data.model.ExpenseScope
import com.expenses.app.data.model.ExpenseSource
import com.expenses.app.data.model.ExpenseStatus
import com.expenses.app.data.model.PaidWith
import com.expenses.app.data.repository.nov
import com.expenses.app.groups.GroupsTestEnv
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
 * 1.0.0 part G (W9 review, BW9-2; build/keep/v1.0.0/spec-G.md decision 7, R12): Family is rupees only. Add to expenses
 * (Home's dollar card "Add", the notification's Add) and Expense detail's Edit never save a payment in another currency
 * as Family, nor its "Do this every time" rule; the repository keeps it so whatever a screen asks. US dollars are added.
 */
@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(RobolectricTestRunner::class)
class FamilyOutsideRupeesTest {
    private val env = GroupsTestEnv()
    private val viewModels = ClearedViewModels()
    private val added = MutableStateFlow(setOf(Expense.INR, "USD"))

    @Before fun setUp() = Dispatchers.setMain(UnconfinedTestDispatcher())

    @After fun tearDown() {
        viewModels.clear()
        Dispatchers.resetMain()
        env.close()
    }

    private suspend fun payment(
        currency: String,
        status: ExpenseStatus = ExpenseStatus.DETECTED,
        payee: String = "Netflix",
        amountMinor: Long = 1_299,
    ): Long = env.expenses.insert(
        Expense(
            amountMinor = amountMinor, direction = Direction.DEBIT, counterparty = payee, category = Category.FUN,
            occurredAt = nov(16, 9, 12), source = ExpenseSource.SMS, status = status, paidWith = PaidWith.CARD,
            smsReceivedAt = nov(16, 9, 12), currency = currency,
        ),
    )

    private fun TestScope.addToExpenses(id: Long): AddToExpensesViewModel {
        val vm = viewModels.keep { AddToExpensesViewModel(id, env.expenses, env.clock, SavedStateHandle(), added = added) }
        backgroundScope.launch { vm.state.collect {} }
        return vm
    }

    private suspend fun AddToExpensesViewModel.addedWith(scope: ExpenseScope) {
        val form = state.first { it is AddToExpensesUiState.Form } as AddToExpensesUiState.Form
        onEvent(AddToExpensesEvent.ScopeChosen(scope))
        onEvent(AddToExpensesEvent.AlwaysThisCategoryChanged(true))
        state.first { (it as? AddToExpensesUiState.Form)?.scope == scope }
        onEvent(AddToExpensesEvent.Add)
        state.first { it is AddToExpensesUiState.Added }
        check(form.amountMinor > 0)
    }

    @Test fun aDollarPaymentOnAddToExpensesHasNoCountItInAndIsAddedJustMe() = runTest {
        val id = payment("USD")
        val vm = addToExpenses(id)
        val form = vm.state.first { it is AddToExpensesUiState.Form } as AddToExpensesUiState.Form
        assertEquals("USD", form.currency)
        assertFalse(form.choosesScope)

        vm.addedWith(ExpenseScope.FAMILY)
        val row = env.expenses.get(id)!!
        assertEquals(ExpenseStatus.ADDED, row.status)
        assertEquals(ExpenseScope.ME, row.scope)
        // "Do this every time" keeps Just me for the payee too.
        assertEquals(ExpenseScope.ME, env.expenses.guessScope("Netflix"))
    }

    @Test fun aRupeePaymentStillCountsInFamily() = runTest {
        val id = payment(Expense.INR, payee = "Swiggy", amountMinor = 45_000)
        val vm = addToExpenses(id)
        assertTrue((vm.state.first { it is AddToExpensesUiState.Form } as AddToExpensesUiState.Form).choosesScope)
        vm.addedWith(ExpenseScope.FAMILY)
        assertEquals(ExpenseScope.FAMILY, env.expenses.get(id)!!.scope)
        assertEquals(ExpenseScope.FAMILY, env.expenses.guessScope("Swiggy"))
    }

    @Test fun editingADollarRowOnExpenseDetailKeepsItJustMe() = runTest {
        val id = payment("USD", status = ExpenseStatus.ADDED)
        val vm = viewModels.keep {
            ExpenseDetailViewModel(id, env.expenses, env.groups, env.clock, SavedStateHandle(), currencies = added)
        }
        backgroundScope.launch { vm.state.collect {} }
        val shown = vm.state.first { it is ExpenseDetailUiState.Shown } as ExpenseDetailUiState.Shown
        assertFalse(shown.details.choosesScope(shown.details.category))

        vm.onEvent(ExpenseDetailEvent.Edit)
        vm.onEvent(ExpenseDetailEvent.ScopeChosen(ExpenseScope.FAMILY))
        vm.onEvent(ExpenseDetailEvent.NoteChanged("Plan for December"))
        vm.onEvent(ExpenseDetailEvent.SaveEdit)
        vm.state.first { it is ExpenseDetailUiState.Shown && it.edit == null && it.details.note == "Plan for December" }
        assertEquals(ExpenseScope.ME, env.expenses.get(id)!!.scope)
    }

    @Test fun aRupeeRowOnExpenseDetailOffersCountItInButAMovedOneDoesNot() = runTest {
        val id = payment(Expense.INR, status = ExpenseStatus.ADDED, payee = "Forex card", amountMinor = 500_000)
        val vm = viewModels.keep {
            ExpenseDetailViewModel(id, env.expenses, env.groups, env.clock, SavedStateHandle(), currencies = added)
        }
        backgroundScope.launch { vm.state.collect {} }
        val shown = vm.state.first { it is ExpenseDetailUiState.Shown } as ExpenseDetailUiState.Shown
        assertTrue(shown.details.choosesScope(shown.details.category))
        env.expenses.markMoved(id, "USD")
        val moved = vm.state.first { (it as? ExpenseDetailUiState.Shown)?.details?.status == ExpenseStatus.MOVED } as ExpenseDetailUiState.Shown
        assertFalse(moved.details.choosesScope(moved.details.category))
    }

    /** Whatever a screen asks, the repository keeps a payment in another currency Just me. */
    @Test fun theRepositoryNeverStoresFamilyOutsideRupees() = runTest {
        val waiting = payment("USD", payee = "Uber")
        env.expenses.editWaiting(waiting, payee = null, category = Category.TRAVEL, scope = ExpenseScope.FAMILY, note = null, alwaysThisCategory = true)
        assertEquals(ExpenseScope.ME, env.expenses.get(waiting)!!.scope)
        assertEquals(ExpenseScope.ME, env.expenses.guessScope("Uber"))
        env.expenses.add(waiting, Category.TRAVEL, ExpenseScope.FAMILY)
        assertEquals(ExpenseScope.ME, env.expenses.get(waiting)!!.scope)
        env.expenses.update(env.expenses.get(waiting)!!.copy(scope = ExpenseScope.FAMILY))
        assertEquals(ExpenseScope.ME, env.expenses.get(waiting)!!.scope)
    }
}
