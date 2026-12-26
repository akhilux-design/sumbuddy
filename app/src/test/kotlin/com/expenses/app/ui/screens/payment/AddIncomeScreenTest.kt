package com.expenses.app.ui.screens.payment

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assert
import androidx.compose.ui.test.assertHeightIsAtLeast
import androidx.compose.ui.test.assertIsFocused
import androidx.compose.ui.test.assertIsNotSelected
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.hasAnyAncestor
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.requestFocus
import androidx.compose.ui.unit.dp
import androidx.navigation.NavHostController
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import androidx.navigation.toRoute
import com.expenses.app.data.category.Category
import com.expenses.app.data.model.Expense
import com.expenses.app.data.model.ExpenseScope
import com.expenses.app.data.model.PaidWith
import com.expenses.app.ui.nav.AddExpense
import com.expenses.app.ui.nav.Home
import com.expenses.app.ui.theme.AppTheme
import java.time.LocalDate
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * Add income as the person sees and hears it (1.0.0 part I, S22; design/spec/README.md I 266 to I 273): the switch, what is
 * on each side, the line about an income counted already, and the words of Split this with a photo in (F 175).
 */
@RunWith(RobolectricTestRunner::class)
@Config(qualifiers = "w360dp-h2400dp")
class AddIncomeScreenTest {
    @get:Rule
    val compose = createComposeRule()

    private val events = mutableListOf<AddExpenseEvent>()
    private val today = LocalDate.of(2026, 11, 16)
    private val expense = AddExpenseUiState.empty(today).copy(canTakePhoto = true)
    private val income = expense.copy(income = true)
    private var state by mutableStateOf(expense)

    private fun show(first: AddExpenseUiState) {
        state = first
        compose.setContent {
            AppTheme(dark = false, reducedMotion = true) {
                AddExpenseScreen(state = state, onEvent = { events += it }, focusAmount = false)
            }
        }
    }

    private fun shows(vararg texts: String) = texts.forEach { compose.onNodeWithText(it, useUnmergedTree = true).assertExists() }

    private fun hides(vararg texts: String) = texts.forEach { compose.onNodeWithText(it, useUnmergedTree = true).assertDoesNotExist() }

    private fun side(name: String) = compose.onNode(
        hasText(name) and hasClickAction() and hasAnyAncestor(hasContentDescription("Expense or income")),
    )

    private fun chip(name: String) = compose.onNode(hasText(name) and hasClickAction())

    /** I 266: first in the form, two radio buttons in a named group, each at least 48dp high. */
    @Test fun theSwitchIsFirstAndSpeaksAsTwoRadioButtons() {
        show(expense)
        val radio = SemanticsMatcher.expectValue(SemanticsProperties.Role, Role.RadioButton)
        side("Expense").assert(radio).assertIsSelected().assertHeightIsAtLeast(48.dp)
        side("Income").assert(radio).assertIsNotSelected().assertHeightIsAtLeast(48.dp)
        val photoRow = compose.onNodeWithText("Fill in from a photo", useUnmergedTree = true).getUnclippedBoundsInRoot()
        assertTrue(side("Expense").getUnclippedBoundsInRoot().bottom < photoRow.top)

        side("Income").performClick()
        assertEquals(listOf<AddExpenseEvent>(AddExpenseEvent.SideChosen(income = true)), events)
    }

    @Test fun theSwitchIsThereWithFamilyChosenAndNotInAGroup() {
        show(expense.copy(scope = ExpenseScope.FAMILY))
        side("Income").assertExists()
        state = expense.copy(fromGroup = true, splitThis = true)
        compose.waitForIdle()
        side("Income").assertDoesNotExist()
        compose.onNode(hasContentDescription("Expense or income")).assertDoesNotExist()
    }

    /** I 266 and I 267: what is on each side, and nothing of the other. */
    @Test fun eachSideShowsItsOwnFields() {
        show(expense)
        val expenseOnly = arrayOf(
            "Add expense", "Fill in from a photo", "What was it for?", "PAID BY", "PAID WITH", "Split this", "COUNT IT IN", "Food",
            "Add to November",
        )
        val incomeOnly = arrayOf(
            "Where did it come from?", "CAME IN AS", "Bank", "Salary", "Pocket money", "Gift", "Interest", "Other income",
        )
        shows(*expenseOnly)
        hides(*incomeOnly)

        state = income
        compose.waitForIdle()
        shows(*incomeOnly)
        hides(*expenseOnly)
        // The title and the button.
        assertEquals(2, compose.onAllNodes(hasText("Add income"), useUnmergedTree = true).fetchSemanticsNodes().size)
        chip("Other income").assertIsSelected()
        chip("Cash").assertIsSelected()

        chip("Pocket money").performClick()
        chip("UPI").performClick()
        compose.onNode(hasText("Add income") and hasClickAction()).performClick()
        assertEquals(
            listOf(
                AddExpenseEvent.CategoryChosen(Category.POCKET_MONEY),
                AddExpenseEvent.CameInAsChosen(PaidWith.UPI),
                AddExpenseEvent.Add,
            ),
            events,
        )
    }

    /** I 266, I 267: Add income with Split this on before still ends in "Add income", never in "Next". */
    @Test fun splitThisOnTheOtherSideNeverChangesTheButton() {
        show(income.copy(splitThis = true))
        hides("Next", "Split this")
        compose.onNode(hasText("Add income") and hasClickAction()).assertExists()
    }

    /** I 271: outside rupees Came in as has no UPI. */
    @Test fun outsideRupeesThereIsNoUpi() {
        show(income.copy(currency = "USD", currencies = listOf(Expense.INR, "USD")))
        shows("Cash", "Bank", "AMOUNT IN US DOLLARS")
        hides("UPI")
    }

    /** The switch changes the page in place: the amount keeps the keyboard. */
    @Test fun theAmountKeepsItsFocusWhenTheSideChanges() {
        show(expense)
        val amount = hasContentDescription("Amount") and hasSetTextAction()
        compose.onNode(amount).requestFocus()
        compose.onNode(amount).assertIsFocused()
        state = income
        compose.waitForIdle()
        compose.onNode(amount).assertIsFocused()
    }

    /** I 270: said once, politely, with who, how much and when; without a payer it names none. */
    @Test fun anIncomeCountedAlreadyIsToldPolitely() {
        val already = AlreadyIncome(8_500_000, Expense.INR, "Bluepeak Software Pvt Ltd", LocalDate.of(2026, 11, 1))
        show(income.copy(amountText = "85000", alreadyIncome = already))
        val words = "₹85,000 from Bluepeak Software Pvt Ltd on 1 Nov is already in your income."
        compose.onNode(hasText(words))
            .assert(SemanticsMatcher.expectValue(SemanticsProperties.LiveRegion, LiveRegionMode.Polite))
        state = income.copy(amountText = "85000", alreadyIncome = already.copy(payer = null))
        compose.waitForIdle()
        shows("₹85,000 on 1 Nov is already in your income.")
        state = income
        compose.waitForIdle()
        compose.onNode(hasText("already in your income", substring = true)).assertDoesNotExist()
    }

    /** BW11-11: read by the income's own currency's name while another currency is open (spec-G "Accessibility names"). */
    @Test fun anIncomeCountedAlreadyIsReadInItsOwnCurrency() {
        val already = AlreadyIncome(124_000, "AED", "Harbor Labs", LocalDate.of(2026, 11, 1))
        show(income.copy(amountText = "1240", currency = "AED", currencies = listOf(Expense.INR, "AED"), alreadyIncome = already))
        val spoken = "1,240 UAE dirhams from Harbor Labs on 1 Nov is already in your income."
        compose.onNode(hasContentDescription(spoken), useUnmergedTree = true).assertExists()
        compose.onNode(hasContentDescription(spoken))
            .assert(SemanticsMatcher.expectValue(SemanticsProperties.LiveRegion, LiveRegionMode.Polite))
    }

    // ---- F 175: Split this with a photo in ----

    private val plain = "Pick who shares it on the next step"
    private val notKept = "Pick who shares it on the next step. The photo is not kept."

    /** The words, read with the row (one switch), and no other. */
    private fun assertSplitRowSays(split: Boolean, photo: Boolean, words: String, not: String) {
        show(
            expense.copy(
                splitThis = split,
                photoName = "a.jpg".takeIf { photo },
                photo = if (photo) PhotoUi.Filled(FilledNote.ALL) else PhotoUi.Idle,
            ),
        )
        compose.onNode(hasText("Split this") and hasClickAction()).assert(hasText(words))
        compose.onNodeWithText(not, useUnmergedTree = true).assertDoesNotExist()
    }

    @Test fun splitOnWithAPhotoSaysThePhotoIsNotKept() = assertSplitRowSays(split = true, photo = true, notKept, not = plain)

    @Test fun splitOnWithoutAPhotoSaysTheStep() = assertSplitRowSays(split = true, photo = false, plain, not = notKept)

    @Test fun splitOffWithAPhotoSaysTheStep() = assertSplitRowSays(split = false, photo = true, plain, not = notKept)

    @Test fun splitOffWithoutAPhotoSaysTheStep() = assertSplitRowSays(split = false, photo = false, plain, not = notKept)
}

/** The route carries "Add income" and the day it starts on to the form (I 273; PaymentNav reads both with `toRoute`). */
@RunWith(RobolectricTestRunner::class)
class AddIncomeRouteTest {
    @get:Rule
    val compose = createComposeRule()

    private lateinit var nav: NavHostController

    @Test fun theRouteCarriesTheIncomeSideAndItsDay() {
        compose.setContent {
            nav = rememberNavController()
            NavHost(navController = nav, startDestination = Home) {
                composable<Home> {}
                composable<AddExpense> {}
            }
        }
        val day = LocalDate.of(2026, 10, 31).toEpochDay()
        compose.runOnIdle { nav.navigate(AddExpense(income = true, day = day)) }
        compose.runOnIdle { assertEquals(AddExpense(income = true, day = day), nav.currentBackStackEntry!!.toRoute<AddExpense>()) }
        compose.runOnIdle { nav.popBackStack() }
        compose.runOnIdle { nav.navigate(AddExpense()) }
        compose.runOnIdle { assertEquals(AddExpense(), nav.currentBackStackEntry!!.toRoute<AddExpense>()) }
    }
}
