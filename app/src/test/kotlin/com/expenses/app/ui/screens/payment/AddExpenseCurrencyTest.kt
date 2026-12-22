package com.expenses.app.ui.screens.payment

import androidx.lifecycle.SavedStateHandle
import com.expenses.app.data.category.Category
import com.expenses.app.data.model.Expense
import com.expenses.app.data.model.ExpenseScope
import com.expenses.app.data.model.OpenCurrency
import com.expenses.app.data.model.PaidWith
import com.expenses.app.groups.G1
import com.expenses.app.groups.GroupsTestEnv
import com.expenses.app.ui.screens.family.ClearedViewModels
import java.time.LocalDate
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flowOf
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
 * 1.0.0 part G (S18; build/keep/v1.0.0/spec-G.md b5, b7, R2, R12, R14; design/spec/v1.0.0 G 216, G 217): the currency
 * chips of Add expense. They show with two or more added currencies, start on the open one, change this payment only,
 * keep what was typed (cutting decimals the currency does not have), and outside rupees leave only Cash and Card, no
 * Split this, no Paid by and no Family. The payment is stored in the chosen currency.
 */
@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(RobolectricTestRunner::class)
class AddExpenseCurrencyTest {
    private val env = GroupsTestEnv()
    private val viewModels = ClearedViewModels()
    private val today = LocalDate.of(2026, 11, 16)

    @Before fun setUp() = Dispatchers.setMain(UnconfinedTestDispatcher())

    @After fun tearDown() {
        viewModels.clear()
        Dispatchers.resetMain()
        env.close()
    }

    private fun TestScope.addExpense(
        open: String = Expense.INR,
        added: Set<String> = setOf(Expense.INR, "USD"),
        groupId: String? = null,
        savedState: SavedStateHandle = SavedStateHandle(),
        family: Boolean = false,
    ): AddExpenseViewModel {
        val vm = viewModels.keep {
            AddExpenseViewModel(
                groupId, env.expenses, env.groups, env.clock, savedState,
                family = family,
                openCurrency = open,
                currencies = flowOf(OpenCurrency.of(open, added)),
            )
        }
        backgroundScope.launch { vm.state.collect {} }
        return vm
    }

    @Test fun theChipsShowWithTwoCurrenciesAndStartOnTheOpenOne() = runTest {
        val vm = addExpense(open = "USD", added = setOf(Expense.INR, "USD", "EUR"))
        val state = vm.state.first { it.currencies.isNotEmpty() }
        // Rupees first, then the Currency sheet's order (SUGGESTED, then A to Z).
        assertEquals(listOf(Expense.INR, "USD", "EUR"), state.currencies)
        assertEquals("USD", state.currency)
        assertTrue(state.showsCurrencies)

        val one = addExpense(added = setOf(Expense.INR))
        assertFalse(one.state.first { it.currencies.isNotEmpty() }.showsCurrencies)
    }

    @Test fun fromAGroupThereAreNoChipsAndItIsRupees() = runTest {
        env.seedGroup()
        val vm = addExpense(open = "USD", groupId = G1)
        val state = vm.state.first { it.payers.isNotEmpty() }
        assertTrue(state.currencies.isEmpty())
        assertEquals(Expense.INR, state.currency)
        vm.onEvent(AddExpenseEvent.CurrencyChosen("USD"))
        assertEquals(Expense.INR, vm.state.value.currency)
    }

    @Test fun aChipChangesThisPaymentAndKeepsTheDigits() = runTest {
        val vm = addExpense()
        vm.state.first { it.showsCurrencies }
        vm.onEvent(AddExpenseEvent.AmountChanged("25"))
        vm.onEvent(AddExpenseEvent.CurrencyChosen("USD"))
        val state = vm.state.first { it.currency == "USD" }
        assertEquals("25", state.amountText)
        assertFalse(state.decimalsCut)
        assertFalse(state.inRupees)
        // A currency that is not a chip is refused.
        vm.onEvent(AddExpenseEvent.CurrencyChosen("EUR"))
        assertEquals("USD", vm.state.value.currency)
    }

    @Test fun decimalsTheCurrencyDoesNotHaveAreCutAndSaid() = runTest {
        val vm = addExpense(added = setOf(Expense.INR, "USD", "JPY"))
        vm.state.first { it.showsCurrencies }
        vm.onEvent(AddExpenseEvent.CurrencyChosen("USD"))
        vm.onEvent(AddExpenseEvent.AmountChanged("12.99"))
        vm.onEvent(AddExpenseEvent.CurrencyChosen("JPY"))
        val yen = vm.state.first { it.currency == "JPY" }
        assertEquals("12", yen.amountText)
        assertTrue(yen.decimalsCut)
        // Typing again clears the line.
        vm.onEvent(AddExpenseEvent.AmountChanged("125"))
        assertFalse(vm.state.first { it.amountText == "125" }.decimalsCut)
    }

    @Test fun rupeeDecimalsBeyondTwoAreCutWhenTheChipChanges() {
        assertEquals("12.99", amountTextIn("12.999", "USD"))
        assertEquals("12.99", amountTextIn("12.999", Expense.INR))
        assertEquals("4,500", amountTextIn("4,500.50", "JPY"))
    }

    @Test fun outsideRupeesOnlyCashAndCardAndNoSplitPaidByOrFamily() = runTest {
        val vm = addExpense(family = true)
        vm.state.first { it.showsCurrencies }
        vm.onEvent(AddExpenseEvent.PaidWithChosen(PaidWith.UPI))
        vm.onEvent(AddExpenseEvent.ScopeChosen(ExpenseScope.FAMILY))
        vm.onEvent(AddExpenseEvent.SplitThisChanged(true))
        vm.onEvent(AddExpenseEvent.CurrencyChosen("USD"))
        var state = vm.state.first { it.currency == "USD" }
        assertEquals(PaidWith.CASH, state.paidWith)
        assertEquals(ExpenseScope.ME, state.scope)
        assertFalse(state.splitThis)
        assertNull(state.paidBy)
        assertEquals(listOf(PaidWith.CASH, PaidWith.CARD), manualPaidWith("USD"))

        // None of them can be chosen back while in dollars.
        vm.onEvent(AddExpenseEvent.PaidWithChosen(PaidWith.UPI))
        vm.onEvent(AddExpenseEvent.ScopeChosen(ExpenseScope.FAMILY))
        vm.onEvent(AddExpenseEvent.SplitThisChanged(true))
        state = vm.state.value
        assertEquals(PaidWith.CASH, state.paidWith)
        assertEquals(ExpenseScope.ME, state.scope)
        assertFalse(state.splitThis)
        assertNull(vm.splitDraft())

        vm.onEvent(AddExpenseEvent.PaidWithChosen(PaidWith.CARD))
        assertEquals(PaidWith.CARD, vm.state.first { it.paidWith == PaidWith.CARD }.paidWith)
    }

    @Test fun thePaymentIsStoredInTheChosenCurrency() = runTest {
        val vm = addExpense()
        vm.state.first { it.showsCurrencies }
        vm.onEvent(AddExpenseEvent.CurrencyChosen("USD"))
        vm.onEvent(AddExpenseEvent.AmountChanged("25.50"))
        vm.onEvent(AddExpenseEvent.CategoryChosen(Category.FOOD))
        vm.onEvent(AddExpenseEvent.Add)
        val id = vm.state.first { it.addedId != null }.addedId!!
        val row = env.expenses.get(id)!!
        assertEquals("USD", row.currency)
        assertEquals(2_550L, row.amountMinor)
        assertEquals(ExpenseScope.ME, row.scope)
    }

    @Test fun backInRupeesTheDraftForSplitItIsRupees() = runTest {
        val vm = addExpense(open = "USD")
        vm.state.first { it.showsCurrencies }
        vm.onEvent(AddExpenseEvent.CurrencyChosen(Expense.INR))
        vm.onEvent(AddExpenseEvent.SplitThisChanged(true))
        vm.onEvent(AddExpenseEvent.AmountChanged("600"))
        val draft = vm.splitDraft()!!
        assertEquals(Expense.INR, draft.currency)
        assertEquals(60_000L, draft.amountMinor)
        assertEquals(today.toEpochDay(), draft.epochDay)
    }

    @Test fun theChosenCurrencyIsKeptWhenAndroidStopsTheApp() = runTest {
        val saved = SavedStateHandle()
        val vm = addExpense(savedState = saved)
        vm.state.first { it.showsCurrencies }
        vm.onEvent(AddExpenseEvent.CurrencyChosen("USD"))
        vm.state.first { it.currency == "USD" }
        val again = addExpense(savedState = saved)
        assertEquals("USD", again.state.first { it.showsCurrencies }.currency)
    }
}
