package com.expenses.app.ui.screens.payment

import androidx.lifecycle.SavedStateHandle
import com.expenses.app.data.category.Category
import com.expenses.app.data.model.Expense
import com.expenses.app.data.model.ExpenseScope
import com.expenses.app.data.model.ExpenseSource
import com.expenses.app.data.model.ExpenseStatus
import com.expenses.app.data.model.PaidWith
import com.expenses.app.data.repository.TestDatabase
import com.expenses.app.data.repository.nov
import com.expenses.parser.Direction
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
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
 * App follow-up 2: Add to expenses offers no Count it in for a card bill payment, so it adds it Just me, and "Do this
 * every time" keeps no Family for it either ([countedScope]). Spending keeps the Family the person chose.
 */
@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(RobolectricTestRunner::class)
class CardBillScopeTest {
    private val test = TestDatabase()
    private val repo = test.expenses

    @Before fun setUp() = Dispatchers.setMain(UnconfinedTestDispatcher())

    @After fun tearDown() {
        Dispatchers.resetMain()
        test.close()
    }

    /** A payment waiting in [category] as Family, as a "Do this every time" rule with Family leaves one. */
    private suspend fun waiting(category: Category, payee: String): Long = repo.insert(
        Expense(
            amountMinor = 2_430_000,
            direction = Direction.DEBIT,
            counterparty = payee,
            category = category,
            scope = ExpenseScope.FAMILY,
            occurredAt = nov(18),
            source = ExpenseSource.SMS,
            status = ExpenseStatus.DETECTED,
            paidWith = PaidWith.BANK_TRANSFER,
            smsReceivedAt = nov(18),
        ),
    )

    @Test fun countedScopeKeepsFamilyOnlyForSpending() {
        assertEquals(ExpenseScope.FAMILY, countedScope(Category.FOOD, ExpenseScope.FAMILY))
        assertEquals(ExpenseScope.ME, countedScope(Category.CARD_BILL, ExpenseScope.FAMILY))
        assertEquals(ExpenseScope.ME, countedScope(Category.CARD_BILL, ExpenseScope.ME))
    }

    @Test fun addToExpensesAddsACardBillPaymentJustMe() = runTest {
        val id = waiting(Category.CARD_BILL, "HDFC Millennia ••2217")
        val vm = AddToExpensesViewModel(id, repo, test.clock, SavedStateHandle())
        backgroundScope.launch { vm.state.collect {} }
        vm.state.first { it is AddToExpensesUiState.Form }

        vm.onEvent(AddToExpensesEvent.AlwaysThisCategoryChanged(true))
        vm.onEvent(AddToExpensesEvent.Add)
        vm.state.first { it is AddToExpensesUiState.Added }

        val row = repo.get(id)!!
        assertEquals(ExpenseStatus.ADDED, row.status)
        assertEquals(ExpenseScope.ME, row.scope)
        assertEquals(Category.CARD_BILL, repo.guessCategory("HDFC Millennia ••2217"))
        assertEquals(ExpenseScope.ME, repo.guessScope("HDFC Millennia ••2217"))
    }

    @Test fun addToExpensesKeepsFamilyForSpending() = runTest {
        val id = waiting(Category.FOOD, "Swiggy")
        val vm = AddToExpensesViewModel(id, repo, test.clock, SavedStateHandle())
        backgroundScope.launch { vm.state.collect {} }
        vm.state.first { it is AddToExpensesUiState.Form }

        vm.onEvent(AddToExpensesEvent.AlwaysThisCategoryChanged(true))
        vm.onEvent(AddToExpensesEvent.Add)
        vm.state.first { it is AddToExpensesUiState.Added }

        assertEquals(ExpenseScope.FAMILY, repo.get(id)!!.scope)
        assertEquals(ExpenseScope.FAMILY, repo.guessScope("Swiggy"))
    }
}
