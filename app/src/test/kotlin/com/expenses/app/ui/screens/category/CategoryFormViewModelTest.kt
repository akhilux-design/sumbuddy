package com.expenses.app.ui.screens.category

import androidx.lifecycle.SavedStateHandle
import com.expenses.app.data.category.Category
import com.expenses.app.data.category.CustomCategory
import com.expenses.app.data.model.Expense
import com.expenses.app.data.model.ExpenseSource
import com.expenses.app.data.model.ExpenseStatus
import com.expenses.app.data.repository.CustomCategorySave
import com.expenses.app.data.repository.TestDatabase
import com.expenses.app.data.repository.nov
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
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

/** New category and Edit category (v0.3.3 22 to 25, 29, 30) and Categories (27, 28). */
@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(RobolectricTestRunner::class)
class CategoryFormViewModelTest {
    private val test = TestDatabase()
    private val categories = test.customCategories

    /** One thread, as a phone's Main is: the test's own, so a tap's change is on the page before the next line reads it. */
    private val main = StandardTestDispatcher()

    @Before fun setUp() = Dispatchers.setMain(main)

    @After fun tearDown() {
        test.close()
        Dispatchers.resetMain()
    }

    /** Does [event], and lets Main show what it changed before the next. */
    private fun CategoryFormViewModel.does(event: CategoryFormEvent) {
        onEvent(event)
        main.scheduler.runCurrent()
    }

    private fun TestScope.form(id: Long? = null, saved: SavedStateHandle = SavedStateHandle()): CategoryFormViewModel {
        val vm = CategoryFormViewModel(id, categories, saved)
        backgroundScope.launch { vm.state.collect {} }
        return vm
    }

    private suspend fun pets(): Long = (categories.save(null, "Pets", "heart") as CustomCategorySave.Saved).id

    @Test fun aNewCategoryStartsWithTheFirstIconAndSaves() = runTest {
        val vm = form()
        assertEquals(CategoryFormUiState(editing = false, name = "", icon = "sparkle"), vm.state.value)

        vm.does(CategoryFormEvent.NameChanged("Pets"))
        vm.does(CategoryFormEvent.IconChosen("heart"))
        vm.does(CategoryFormEvent.Save)

        val result = vm.state.first { it.result != null }.result as CategoryFormResult.Saved
        assertEquals(CustomCategory(result.id, "Pets", "heart"), categories.get(result.id))
    }

    @Test fun theFourNewIconsAreChosenAndSaved() = runTest {
        // Suggestion 10 (v0.3.3 94, 95): Pets with the paw, then edited to each of the other three.
        val vm = form()
        vm.does(CategoryFormEvent.NameChanged("Pets"))
        vm.does(CategoryFormEvent.IconChosen("pet"))
        assertEquals("pet", vm.state.first { it.name == "Pets" }.icon)
        vm.does(CategoryFormEvent.Save)
        val id = (vm.state.first { it.result != null }.result as CategoryFormResult.Saved).id
        assertEquals(CustomCategory(id, "Pets", "pet"), categories.get(id))

        for (key in listOf("gift", "fuel", "school")) {
            val edit = form(id)
            edit.state.first { it.name == "Pets" }
            edit.does(CategoryFormEvent.IconChosen(key))
            assertEquals(key, edit.state.first { it.icon == key }.icon)
            edit.does(CategoryFormEvent.Save)
            assertEquals(CategoryFormResult.Saved(id), edit.state.first { it.result != null }.result)
            assertEquals(CustomCategory(id, "Pets", key), categories.get(id))
        }
    }

    @Test fun aBlankOrUsedNameSaysSoAndShakesUntilTypedAgain() = runTest {
        pets()
        val vm = form()

        vm.does(CategoryFormEvent.Save)
        var state = vm.state.first { it.error != null }
        assertEquals(CategoryNameError.Blank, state.error)
        assertEquals(1, state.refusedSaves)

        vm.does(CategoryFormEvent.NameChanged("food"))
        assertNull(vm.state.first { it.name == "food" }.error)
        vm.does(CategoryFormEvent.Save)
        state = vm.state.first { it.error != null }
        assertEquals(CategoryNameError.Used("Food"), state.error)
        assertEquals(2, state.refusedSaves)

        vm.does(CategoryFormEvent.NameChanged("pets "))
        vm.does(CategoryFormEvent.Save)
        assertEquals(CategoryNameError.Used("Pets"), vm.state.first { it.error != null }.error)
        assertNull(vm.state.value.result)
        assertEquals(1, categories.observeAll().first().size)
    }

    @Test fun theNameStopsAtTheLongestKept() = runTest {
        val vm = form()
        vm.does(CategoryFormEvent.NameChanged("x".repeat(40)))
        assertEquals(24, vm.state.first { it.name.isNotEmpty() }.name.length)
    }

    @Test fun anEmojiAcrossTheLimitIsLeftOutWhole() = runTest {
        val vm = form()
        vm.does(CategoryFormEvent.NameChanged("Weekend trips with dogs\uD83D\uDC15"))
        assertEquals("Weekend trips with dogs", vm.state.first { it.name.isNotEmpty() }.name)
    }

    @Test fun anUnknownIconIsNotChosen() = runTest {
        val vm = form()
        vm.does(CategoryFormEvent.IconChosen("unicorn"))
        vm.does(CategoryFormEvent.NameChanged("Pets"))
        assertEquals("sparkle", vm.state.first { it.name == "Pets" }.icon)
    }

    @Test fun editLoadsTheCategoryAndSavesTheChange() = runTest {
        val id = pets()
        val vm = form(id)
        val loaded = vm.state.first { it.name == "Pets" }
        assertTrue(loaded.editing)
        assertEquals("heart", loaded.icon)

        vm.does(CategoryFormEvent.NameChanged("Pet care"))
        vm.does(CategoryFormEvent.IconChosen("sprout"))
        vm.does(CategoryFormEvent.Save)

        assertEquals(CategoryFormResult.Saved(id), vm.state.first { it.result != null }.result)
        assertEquals(CustomCategory(id, "Pet care", "sprout"), categories.get(id))
    }

    @Test fun deleteAsksWithTheCountThenMovesTheExpensesToOther() = runTest {
        val id = pets()
        val expense = test.expenses.insert(
            Expense(
                amountMinor = 54_000, direction = Direction.DEBIT, counterparty = "Supertails", category = Category.OTHER,
                occurredAt = nov(10), source = ExpenseSource.MANUAL, status = ExpenseStatus.ADDED, customCategoryId = id,
            ),
        )
        val vm = form(id)
        vm.state.first { it.name == "Pets" }

        vm.does(CategoryFormEvent.Delete)
        assertEquals(CategoryDeleteQuestion("Pets", 1), vm.state.first { it.deleting != null }.deleting)
        vm.does(CategoryFormEvent.DismissDelete)
        assertNull(vm.state.first { it.deleting == null }.deleting)
        assertEquals(id, categories.get(id)?.id)

        vm.does(CategoryFormEvent.Delete)
        vm.state.first { it.deleting != null }
        vm.does(CategoryFormEvent.ConfirmDelete)

        assertEquals(CategoryFormResult.Deleted, vm.state.first { it.result != null }.result)
        assertNull(categories.get(id))
        assertNull(test.expenses.get(expense)!!.customCategoryId)
    }

    @Test fun anEditedCategoryDeletedElsewhereClosesTheForm() = runTest {
        val id = pets()
        val vm = form(id)
        vm.state.first { it.name == "Pets" }

        categories.delete(id)

        assertEquals(CategoryFormResult.Gone, vm.state.first { it.result != null }.result)
    }

    @Test fun whatWasTypedSurvivesTheAppBeingStopped() = runTest {
        val id = pets()
        val saved = SavedStateHandle()
        val vm = form(id, saved)
        vm.state.first { it.name == "Pets" }
        vm.does(CategoryFormEvent.NameChanged("Pet c"))
        vm.does(CategoryFormEvent.IconChosen("box"))

        // A new ViewModel on the same saved state keeps the typing, not the stored name.
        val again = form(id, saved)
        val state = again.state.first { it.name.isNotEmpty() }
        assertEquals("Pet c", state.name)
        assertEquals("box", state.icon)
    }

    @Test fun categoriesListsOwnWithTheirCountsThenTheBuiltIns() = runTest {
        val id = pets()
        test.expenses.insert(
            Expense(
                amountMinor = 54_000, direction = Direction.DEBIT, counterparty = "Supertails", category = Category.OTHER,
                occurredAt = nov(10), source = ExpenseSource.MANUAL, status = ExpenseStatus.ADDED, customCategoryId = id,
            ),
        )
        val vm = CategoriesViewModel(categories)
        backgroundScope.launch { vm.state.collect {} }

        val state = vm.state.first { it != null }!!
        assertEquals(listOf(OwnCategoryRow(CustomCategory(id, "Pets", "heart"), 1)), state.own)
        // 1.0.0 part I: the categories a payment can have; an income category is never listed here.
        assertEquals(Category.spending, state.builtIn)
    }
}
