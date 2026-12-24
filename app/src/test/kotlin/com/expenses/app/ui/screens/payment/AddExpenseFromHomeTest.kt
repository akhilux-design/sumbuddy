package com.expenses.app.ui.screens.payment

import androidx.lifecycle.SavedStateHandle
import com.expenses.app.data.category.Category
import com.expenses.app.data.model.Expense
import com.expenses.app.data.model.ExpenseScope
import com.expenses.app.groups.GroupsTestEnv
import com.expenses.app.ui.components.MainTab
import com.expenses.app.ui.nav.AddRequest
import com.expenses.app.ui.screens.family.ClearedViewModels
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
 * The Add tab opened from a Home starts in that Home's context (build/keep/v1.0.0/spec-F.md b1, the owner's Q5; design
 * F 159; spec-J.md R20): from the Family side Count it in starts on Family, in rupees only (spec-G.md R5); from anywhere else, and
 * outside rupees, it starts on Just me. What the person chose stays theirs when Android brings the form back.
 */
@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(RobolectricTestRunner::class)
class AddExpenseFromHomeTest {
    private val env = GroupsTestEnv()
    private val viewModels = ClearedViewModels()

    @Before fun setUp() = Dispatchers.setMain(UnconfinedTestDispatcher())

    @After fun tearDown() {
        viewModels.clear()
        Dispatchers.resetMain()
        env.close()
    }

    private fun TestScope.addExpense(
        family: Boolean,
        openCurrency: String = Expense.INR,
        savedState: SavedStateHandle = SavedStateHandle(),
    ): AddExpenseViewModel {
        val vm = viewModels.keep {
            AddExpenseViewModel(null, env.expenses, env.groups, env.clock, savedState, openCurrency = openCurrency)
        }
        vm.shown(AddRequest(number = 1, from = MainTab.Home, family = family))
        backgroundScope.launch { vm.state.collect {} }
        return vm
    }

    /** The form once it is ready for this opening. */
    private suspend fun AddExpenseViewModel.opened(): AddExpenseUiState = state.first { it.opened == 1 }

    @Test fun fromTheFamilySideItStartsInFamilyAndAddsAFamilyExpense() = runTest {
        val vm = addExpense(family = true)
        assertEquals(ExpenseScope.FAMILY, vm.opened().scope)

        vm.onEvent(AddExpenseEvent.AmountChanged("450"))
        vm.onEvent(AddExpenseEvent.CategoryChosen(Category.GROCERIES))
        vm.onEvent(AddExpenseEvent.WhatForChanged("BigBasket"))
        vm.onEvent(AddExpenseEvent.Add)
        val added = vm.state.first { it.addedId != null }.addedId!!
        assertEquals(ExpenseScope.FAMILY, env.expenses.get(added)!!.scope)
    }

    @Test fun theFamilySideStillLetsThePersonChooseJustMe() = runTest {
        val vm = addExpense(family = true)
        vm.onEvent(AddExpenseEvent.ScopeChosen(ExpenseScope.ME))
        vm.onEvent(AddExpenseEvent.AmountChanged("120"))
        vm.onEvent(AddExpenseEvent.Add)
        val added = vm.state.first { it.addedId != null }.addedId!!
        assertEquals(ExpenseScope.ME, env.expenses.get(added)!!.scope)
    }

    @Test fun fromTheMeSideItStartsInJustMe() = runTest {
        assertEquals(ExpenseScope.ME, addExpense(family = false).opened().scope)
    }

    /** Family is rupees only: with dollars open the flag is ignored. */
    @Test fun outsideRupeesTheFamilyFlagIsIgnored() = runTest {
        assertEquals(ExpenseScope.ME, addExpense(family = true, openCurrency = "USD").opened().scope)
    }

    /** Android stopped the app with Just me chosen: it comes back as Just me, not Family again. */
    @Test fun aKeptChoiceWinsOverTheFamilySide() = runTest {
        val saved = SavedStateHandle()
        addExpense(family = true, savedState = saved).also { it.opened() }.onEvent(AddExpenseEvent.ScopeChosen(ExpenseScope.ME))
        val stopped = SavedStateHandle(saved.keys().associateWith { saved.get<Any?>(it) })
        assertEquals(ExpenseScope.ME, addExpense(family = true, savedState = stopped).opened().scope)
    }
}
