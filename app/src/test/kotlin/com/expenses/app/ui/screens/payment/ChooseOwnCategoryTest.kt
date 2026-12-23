package com.expenses.app.ui.screens.payment

import androidx.lifecycle.SavedStateHandle
import com.expenses.app.data.category.Category
import com.expenses.app.data.category.CategoryChoice
import com.expenses.app.data.category.CustomCategory
import com.expenses.app.data.model.Expense
import com.expenses.app.data.model.ExpenseSource
import com.expenses.app.data.model.ExpenseStatus
import com.expenses.app.data.repository.BuiltInNames
import com.expenses.app.data.repository.CustomCategoryRepository
import com.expenses.app.data.repository.CustomCategorySave
import com.expenses.app.data.repository.nov
import com.expenses.app.groups.GroupsTestEnv
import com.expenses.parser.Direction
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope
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

/** Choosing one of the person's own categories (v0.3.3 20, 21): Choose category, Add to expenses and Add expense. */
@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(RobolectricTestRunner::class)
class ChooseOwnCategoryTest {
    private val env = GroupsTestEnv()
    private val categories = CustomCategoryRepository(env.db.customCategoryDao(), env.db.categoryRuleDao(), env.transactions) {
        BuiltInNames
    }

    /**
     * Main is one thread, as on a phone: the test's own. With an unconfined Main, what a database thread answers goes on
     * on that thread, beside the test, so the guess for "Vet" could be written over the category chosen just after it,
     * and the test waited for that choice until its limit.
     */
    @Before fun setUp() = Dispatchers.setMain(StandardTestDispatcher())

    @After fun tearDown() {
        Dispatchers.resetMain()
        env.close()
    }

    private suspend fun own(name: String, icon: String = "heart"): CustomCategory {
        val id = (categories.save(null, name, icon) as CustomCategorySave.Saved).id
        return categories.get(id)!!
    }

    private suspend fun waiting(): Long = env.expenses.insert(
        Expense(
            amountMinor = 54_000, direction = Direction.DEBIT, counterparty = "Supertails", category = Category.FOOD,
            occurredAt = nov(10), source = ExpenseSource.SMS, status = ExpenseStatus.DETECTED, smsReceivedAt = nov(10),
        ),
    )

    private fun TestScope.choose(expenseId: Long, draft: CategoryChoice? = null): ChooseCategoryViewModel {
        val vm = ChooseCategoryViewModel(expenseId, draft, env.expenses, categories.observeAll())
        backgroundScope.launch { vm.state.collect {} }
        return vm
    }

    @Test fun ownCategoriesAreListedAndOneIsStoredWhenChosen() = runTest {
        val pets = own("Pets")
        val gym = own("Gym", "target")
        val id = waiting()
        val vm = choose(id)

        val state = vm.state.first { it.current != null && it.custom.size == 2 }
        assertEquals(listOf(pets, gym), state.custom)
        assertEquals(CategoryChoice(Category.FOOD), state.current)

        vm.onEvent(ChooseCategoryEvent.Chosen(CategoryChoice.custom(pets.id)))

        assertEquals(CategoryChoice.custom(pets.id), vm.state.first { it.done }.chosen)
        assertEquals(CategoryChoice.custom(pets.id), env.expenses.get(id)!!.categoryChoice)
        assertEquals(CategoryChoice.custom(pets.id), vm.state.first { it.current?.isCustom == true }.current)
    }

    @Test fun aSplitLeavesOutCardBillAndSaysWhoSeesYourOwn() = runTest {
        val pets = own("Pets")
        val split = env.expenses.insert(
            Expense(
                amountMinor = 54_000, direction = Direction.DEBIT, counterparty = "Supertails", category = Category.FOOD,
                occurredAt = nov(10), source = ExpenseSource.GROUP, status = ExpenseStatus.ADDED,
            ),
        )
        val state = choose(split).state.first { it.current != null && it.custom.isNotEmpty() }
        assertTrue(state.split)
        assertFalse(Category.CARD_BILL in state.choices)
        // Your own are still offered (app follow-up 6): your row keeps one, the others in the split see Other.
        assertEquals(listOf(pets), state.custom)

        val own = choose(waiting()).state.first { it.current != null && it.custom.isNotEmpty() }
        assertFalse(own.split)
        assertTrue(Category.CARD_BILL in own.choices)
    }

    @Test fun aDraftIsHandedBackNotStored() = runTest {
        val pets = own("Pets")
        val id = waiting()
        val vm = choose(id, draft = CategoryChoice(Category.TRAVEL))
        assertEquals(CategoryChoice(Category.TRAVEL), vm.state.first { it.current != null }.current)

        vm.onEvent(ChooseCategoryEvent.Chosen(CategoryChoice.custom(pets.id)))

        assertEquals(CategoryChoice.custom(pets.id), vm.state.first { it.done }.chosen)
        assertEquals(CategoryChoice(Category.FOOD), env.expenses.get(id)!!.categoryChoice)
    }

    @Test fun anOwnCategoryDeletedMeanwhileShowsAsOther() = runTest {
        val pets = own("Pets")
        val id = waiting()
        val vm = choose(id, draft = CategoryChoice.custom(pets.id))
        categories.delete(pets.id)

        assertEquals(CategoryChoice(Category.OTHER), vm.state.first { it.current != null && it.custom.isEmpty() }.current)
    }

    @Test fun addToExpensesShowsAndAddsTheOwnCategory() = runTest {
        val pets = own("Pets")
        val id = waiting()
        val vm = AddToExpensesViewModel(id, env.expenses, env.clock, SavedStateHandle())
        backgroundScope.launch { vm.state.collect {} }

        vm.onEvent(AddToExpensesEvent.CategoryChosen(Category.OTHER, pets.id))
        val form = vm.state.first { (it as? AddToExpensesUiState.Form)?.custom != null } as AddToExpensesUiState.Form
        assertEquals(pets, form.custom)
        assertEquals(Category.OTHER, form.category)

        vm.onEvent(AddToExpensesEvent.Add)
        vm.state.first { it is AddToExpensesUiState.Added }
        val row = env.expenses.get(id)!!
        assertEquals(ExpenseStatus.ADDED, row.status)
        assertEquals(CategoryChoice.custom(pets.id), row.categoryChoice)
    }

    @Test fun addExpenseOffersOwnCategoriesAndKeepsTheChoice() = runTest {
        val pets = own("Pets")
        val saved = SavedStateHandle()
        val vm = AddExpenseViewModel(
            null, env.expenses, env.groups, env.clock, saved,
            customCategories = categories.observeAll(),
        )
        backgroundScope.launch { vm.state.collect {} }
        assertEquals(listOf(pets), vm.state.first { it.customCategories.isNotEmpty() }.customCategories)

        vm.onEvent(AddExpenseEvent.AmountChanged("540"))
        vm.onEvent(AddExpenseEvent.WhatForChanged("Vet"))
        testScheduler.runCurrent() // the guess for "Vet" is being looked up when the category is chosen
        vm.onEvent(AddExpenseEvent.CategoryChosen(Category.OTHER, pets.id))
        assertEquals(CategoryChoice.custom(pets.id), vm.state.first { it.customCategoryId != null }.choice)
        assertEquals("custom:${pets.id}", saved.get<String>("category"))

        vm.onEvent(AddExpenseEvent.Add)
        val addedId = vm.state.first { it.addedId != null }.addedId!!
        assertEquals(CategoryChoice.custom(pets.id), env.expenses.get(addedId)!!.categoryChoice)
    }
}
