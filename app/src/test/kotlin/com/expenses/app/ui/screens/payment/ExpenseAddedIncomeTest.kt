package com.expenses.app.ui.screens.payment

import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assert
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import com.expenses.app.data.category.Category
import com.expenses.app.data.income.IncomeFixtures.income
import com.expenses.app.data.income.IncomeFixtures.moneyIn
import com.expenses.app.data.income.IncomeFixtures.november
import com.expenses.app.data.income.IncomeFixtures.spent
import com.expenses.app.data.model.ExpenseScope
import com.expenses.app.data.model.PaidWith
import com.expenses.app.data.repository.TestDatabase
import com.expenses.app.data.repository.nov
import com.expenses.app.ui.format.LocalOpenCurrency
import com.expenses.app.ui.screens.family.ClearedViewModels
import com.expenses.app.ui.theme.AppTheme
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
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * Expense added after "Add income" (1.0.0 part I, S22, I 274): the month's income and never what is spent, its words, its
 * row for screen readers, Undo, and an income deleted from its page. Today is 16 Nov 2026.
 */
@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(RobolectricTestRunner::class)
@Config(qualifiers = "w360dp-h800dp")
class ExpenseAddedIncomeTest {
    @get:Rule
    val compose = createComposeRule()

    private val test = TestDatabase()
    private val viewModels = ClearedViewModels()

    @Before fun setUp() = Dispatchers.setMain(UnconfinedTestDispatcher())

    @After fun tearDown() {
        viewModels.clear()
        Dispatchers.resetMain()
        test.close()
    }

    private fun TestScope.added(id: Long): ExpenseAddedViewModel {
        val vm = viewModels.keep { ExpenseAddedViewModel(id, test.expenses, test.clock) }
        backgroundScope.launch { vm.state.collect {} }
        return vm
    }

    private suspend fun ExpenseAddedViewModel.shown() =
        state.first { it is ExpenseAddedUiState.Shown } as ExpenseAddedUiState.Shown

    private suspend fun fromMom(currency: String = "INR") = test.expenses.addManual(
        amountMinor = 200_000,
        counterparty = "Mom",
        category = Category.POCKET_MONEY,
        paidWith = PaidWith.UPI.takeIf { currency == "INR" } ?: PaidWith.CASH,
        currency = currency,
        direction = Direction.CREDIT,
    )

    @Test fun theTileIsTheMonthsIncomeInItsOwnCurrency() = runTest {
        test.expenses.spent(45_000)
        test.expenses.moneyIn(8_500_000, category = Category.SALARY)
        test.expenses.moneyIn(50_000, at = nov(1).minusSeconds(86_400), category = Category.GIFT) // October
        val rupees = added(fromMom()).shown()
        assertTrue(rupees.income)
        assertEquals("Mom", rupees.merchant)
        assertEquals(200_000L, rupees.amountMinor)
        assertEquals(8_700_000L, rupees.monthTotalMinor)
        assertEquals(november, rupees.month)

        val dollars = added(fromMom("USD")).shown()
        assertEquals("USD", dollars.currency)
        assertEquals(200_000L, dollars.monthTotalMinor)

        val expense = added(test.expenses.spent(5_000)).shown()
        assertFalse(expense.income)
        assertEquals(50_000L, expense.monthTotalMinor)
    }

    @Test fun undoTakesTheIncomeBack() = runTest {
        val id = fromMom()
        val vm = added(id)
        vm.shown()
        vm.onEvent(ExpenseAddedEvent.Undo)
        val undone = vm.state.first { it is ExpenseAddedUiState.Undone } as ExpenseAddedUiState.Undone
        assertFalse(undone.backToForm)
        assertNull(test.expenses.get(id))
        assertEquals(0L, test.expenses.income())
    }

    /** "Delete income" on its page keeps the row out of every total: coming back, the page must not say it is there. */
    @Test fun anIncomeDeletedOnItsPageIsGone() = runTest {
        val id = fromMom()
        val vm = added(id)
        vm.shown()
        test.expenses.ignore(id)
        vm.state.first { it is ExpenseAddedUiState.Gone }
    }

    private val mom = ExpenseAddedUiState.Shown(
        expenseId = 1,
        merchant = "Mom",
        amountMinor = 200_000,
        category = Category.POCKET_MONEY,
        account = null,
        paidWith = PaidWith.UPI,
        scope = ExpenseScope.ME,
        month = november,
        monthTotalMinor = 8_700_000,
        income = true,
    )

    private fun show(state: ExpenseAddedUiState, open: String = "INR", onEvent: (ExpenseAddedEvent) -> Unit = {}) {
        compose.setContent {
            CompositionLocalProvider(LocalOpenCurrency provides open) {
                AppTheme(dark = false, reducedMotion = true) { ExpenseAddedScreen(state = state, onEvent = onEvent) }
            }
        }
    }

    @Test fun thePageSpeaksOfIncome() {
        val events = mutableListOf<ExpenseAddedEvent>()
        show(mom, onEvent = { events += it })
        compose.onNodeWithText("Added to November").assertExists()
        compose.onNodeWithText("₹2,000 from Mom is in your income.").assertExists()
        listOf("+₹87,000", "+₹2,000", "Income", "Pocket money · UPI").forEach {
            compose.onNodeWithText(it, useUnmergedTree = true).assertExists()
        }
        listOf("Just me", "Not counted").forEach { compose.onNodeWithText(it, useUnmergedTree = true).assertDoesNotExist() }
        // Heard: the row is one button that says plus; the tile says what it is, without one.
        compose.onNode(hasContentDescription("Mom, pocket money, UPI, plus ₹2,000, income"))
            .assert(SemanticsMatcher.expectValue(SemanticsProperties.Role, Role.Button))
            .performClick()
        assertEquals(listOf<ExpenseAddedEvent>(ExpenseAddedEvent.OpenExpense), events)
        compose.onNode(hasContentDescription("November income so far, ₹87,000")).assertExists()
    }

    @Test fun withoutAPayerItNamesNone() {
        show(mom.copy(merchant = null))
        compose.onNodeWithText("₹2,000 is in your income.").assertExists()
        compose.onNode(hasText("from", substring = true)).assertDoesNotExist()
        // BW11-5: the category is the title and is said once, as on Home and Activity.
        listOf("Pocket money", "UPI").forEach { compose.onNodeWithText(it, useUnmergedTree = true).assertExists() }
        compose.onNodeWithText("Pocket money · UPI", useUnmergedTree = true).assertDoesNotExist()
        compose.onNode(hasContentDescription("Pocket money, UPI, plus ₹2,000, income")).assertExists()
    }

    /** BW11-4: the words say the currency only when it is not the open one (G 218's rule). */
    @Test fun rupeesSavedWithDollarsOpenSaySo() {
        show(mom, open = "USD")
        compose.onNodeWithText("₹2,000 from Mom is in your income in rupees.").assertExists()
    }

    @Test fun rupeesFromNobodySavedWithDollarsOpenSaySo() {
        show(mom.copy(merchant = null), open = "USD")
        compose.onNodeWithText("₹2,000 is in your income in rupees.").assertExists()
    }

    @Test fun dollarsSavedWithRupeesOpenSaySo() {
        show(mom.copy(merchant = "Harbor Labs", currency = "USD", amountMinor = 120_000))
        compose.onNodeWithText("$1,200 from Harbor Labs is in your income in US dollars.").assertExists()
    }

    @Test fun dollarsSavedWithDollarsOpenDoNot() {
        show(mom.copy(merchant = null, currency = "USD", amountMinor = 120_000), open = "USD")
        compose.onNodeWithText("$1,200 is in your income.").assertExists()
        compose.onNodeWithText("Pocket money", useUnmergedTree = true).assertExists()
    }
}
