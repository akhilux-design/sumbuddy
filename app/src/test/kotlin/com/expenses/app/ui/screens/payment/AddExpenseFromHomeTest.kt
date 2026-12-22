package com.expenses.app.ui.screens.payment

import androidx.compose.ui.test.junit4.createComposeRule
import androidx.lifecycle.SavedStateHandle
import androidx.navigation.NavHostController
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import androidx.navigation.toRoute
import com.expenses.app.data.category.Category
import com.expenses.app.data.model.Expense
import com.expenses.app.data.model.ExpenseScope
import com.expenses.app.groups.GroupsTestEnv
import com.expenses.app.ui.nav.AddExpense
import com.expenses.app.ui.nav.Home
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
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

/**
 * Add expense opened from a Home starts in that Home's context (build/keep/v1.0.0/spec-F.md b1, the owner's Q5; design
 * F 159): from the Family side Count it in starts on Family, in rupees only (spec-G.md R5); from anywhere else, and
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
            AddExpenseViewModel(null, env.expenses, env.groups, env.clock, savedState, family = family, openCurrency = openCurrency)
        }
        backgroundScope.launch { vm.state.collect {} }
        return vm
    }

    @Test fun fromTheFamilySideItStartsInFamilyAndAddsAFamilyExpense() = runTest {
        val vm = addExpense(family = true)
        assertEquals(ExpenseScope.FAMILY, vm.state.value.scope)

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
        assertEquals(ExpenseScope.ME, addExpense(family = false).state.value.scope)
    }

    /** Family is rupees only: with dollars open the flag is ignored. */
    @Test fun outsideRupeesTheFamilyFlagIsIgnored() = runTest {
        assertEquals(ExpenseScope.ME, addExpense(family = true, openCurrency = "USD").state.value.scope)
    }

    /** Android stopped the app with Just me chosen: it comes back as Just me, not Family again. */
    @Test fun aKeptChoiceWinsOverTheFamilySide() = runTest {
        val vm = addExpense(family = true, savedState = SavedStateHandle(mapOf("scope" to ExpenseScope.ME.name)))
        assertEquals(ExpenseScope.ME, vm.state.value.scope)
    }
}

/** The route carries the Family side to the form (PaymentNav reads it with `toRoute`). */
@RunWith(RobolectricTestRunner::class)
class AddExpenseRouteFamilyTest {
    @get:Rule
    val compose = createComposeRule()

    private lateinit var nav: NavHostController

    @Test fun theRouteCarriesTheFamilySide() {
        compose.setContent {
            nav = rememberNavController()
            NavHost(navController = nav, startDestination = Home) {
                composable<Home> {}
                composable<AddExpense> {}
            }
        }
        compose.runOnIdle { nav.navigate(AddExpense(family = true)) }
        compose.runOnIdle {
            val route = nav.currentBackStackEntry!!.toRoute<AddExpense>()
            assertTrue(route.family)
            assertEquals(null, route.groupId)
        }
        compose.runOnIdle { nav.popBackStack() }
        compose.runOnIdle { nav.navigate(AddExpense()) }
        compose.runOnIdle { assertFalse(nav.currentBackStackEntry!!.toRoute<AddExpense>().family) }
    }
}
