package com.expenses.app.ui.screens.payment

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsNotDisplayed
import androidx.compose.ui.test.assertIsOff
import androidx.compose.ui.test.hasScrollAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextReplacement
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipeUp
import com.expenses.app.data.model.ExpenseStatus
import com.expenses.app.ui.screens.income.IncomeSamples
import com.expenses.app.ui.theme.AppTheme
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * The words and buttons of an income's page (1.0.0 part I, build/keep/v1.0.0/spec-I.md; I 283, I 288 to I 294): a plus
 * that is said "plus", one way back to plain money in for a read income and none for a typed one, no "Just me", and a
 * deleted income that can be counted again.
 */
@RunWith(RobolectricTestRunner::class)
@Config(qualifiers = "w360dp-h1400dp-mdpi")
class IncomePageScreenTest {
    @get:Rule
    val compose = createComposeRule()

    private val events = ArrayList<ExpenseDetailEvent>()

    private fun show(state: ExpenseDetailUiState) = compose.setContent {
        AppTheme(dark = false) { ExpenseDetailScreen(state = state, onEvent = { events += it }) }
    }

    private fun shown(money: IncomeSamples.MoneyIn, status: ExpenseStatus = ExpenseStatus.ADDED, income: IncomeInfo? = null, countable: Boolean = false) =
        ExpenseDetailUiState.Shown(details = money.details(status), edit = null, confirmingDelete = false, income = income, countable = countable)

    @Test fun aReadIncomeSaysWhyItCountsAndOffersNotIncome() {
        show(shown(IncomeSamples.bluepeak, income = IncomeInfo(IncomeReason.SALARY_WORDS, canStop = true)))

        compose.onNodeWithText("INCOME").assertExists()
        // Seen with a plus, said "plus ₹85,000".
        compose.onNodeWithContentDescription("plus ₹85,000").assertExists()
        compose.onNodeWithText("Counted in November's income").assertExists()
        compose.onNodeWithText("Just me").assertDoesNotExist()
        compose.onNodeWithText("Count as income").assertDoesNotExist()
        compose.onNodeWithText("Not income").performClick()
        compose.onNodeWithText("Delete income").performClick()
        assertEquals(listOf(ExpenseDetailEvent.NotIncome, ExpenseDetailEvent.Delete), events)
    }

    @Test fun plainMoneyInOffersCountAsIncome() {
        show(shown(IncomeSamples.lumen, countable = true))

        compose.onNodeWithText("Income").assertDoesNotExist()
        // I 283: a plus here too, said "plus ₹12,000".
        compose.onNodeWithContentDescription("plus ₹12,000").assertExists()
        compose.onNodeWithText("Salary, pocket money or a gift? Count it in November's income.").assertExists()
        compose.onNodeWithText("Count as income").performScrollTo().performClick()
        assertEquals(listOf<ExpenseDetailEvent>(ExpenseDetailEvent.CountAsIncome), events)
    }

    @Test fun moneyInThatCannotCountHasNoPlusAndNoCard() {
        show(shown(IncomeSamples.lumen))

        compose.onNodeWithText("₹12,000").assertExists()
        compose.onNodeWithContentDescription("plus ₹12,000").assertDoesNotExist()
        compose.onNodeWithText("Count as income").assertDoesNotExist()
    }

    @Test fun aDeletedIncomeCanBeCountedAgain() {
        show(shown(IncomeSamples.bluepeak, status = ExpenseStatus.IGNORED))

        compose.onNodeWithText("Not counted").assertExists()
        compose.onNodeWithText("Deleted. It is listed under Ignored in Activity.").assertExists()
        compose.onNodeWithText("Count it again").performClick()
        assertEquals(listOf<ExpenseDetailEvent>(ExpenseDetailEvent.CountAgain), events)
    }

    /**
     * "Not income" sits under everything else, and what it did is told at the top with Undo: the page goes back up, or
     * Undo's time runs out unseen (W10 review, BW10-12).
     */
    @Test
    @Config(qualifiers = "w360dp-h420dp-mdpi")
    fun theIncomeBarIsSeenWhereverThePageWasScrolledTo() {
        val income = IncomeInfo(IncomeReason.SALARY_WORDS, canStop = true)
        val counted = shown(IncomeSamples.bluepeak, income = income)
        val plain = shown(IncomeSamples.bluepeak, countable = true)
        var state by mutableStateOf<ExpenseDetailUiState>(counted)
        compose.setContent { AppTheme(dark = false) { ExpenseDetailScreen(state = state, onEvent = { events += it }) } }

        fun toTheEnd() {
            compose.onNode(hasScrollAction()).performTouchInput { repeat(4) { swipeUp() } }
            compose.waitForIdle()
            compose.onNodeWithContentDescription("plus ₹85,000").assertIsNotDisplayed()
        }

        toTheEnd()
        state = counted.copy(incomeBar = IncomeBar(counted = true))
        compose.onNodeWithText("Undo").assertIsDisplayed()

        state = counted
        compose.waitForIdle()
        toTheEnd()
        state = plain.copy(incomeBar = IncomeBar(counted = false))
        compose.onNodeWithText("Undo").assertIsDisplayed()
    }

    /** I 293: an income's amount in Edit is drawn with its mark and grouped; neither is part of what is typed (BW11-10). */
    @Test fun editDrawsATypedIncomesAmountWithItsMarkAndGrouped() {
        assertEquals("2000", IncomeSamples.detailEditTyped.edit?.amountText)
        show(IncomeSamples.detailEditTyped)
        compose.onNodeWithText("₹2,000").performTextReplacement("2,500")
        assertEquals(listOf<ExpenseDetailEvent>(ExpenseDetailEvent.AmountChanged("2,500")), events)
    }

    /** I 296's line is about a button of the page: gone when the page has none (BW10-8). */
    @Test fun theLineAboutNotIncomeShowsOnlyWithItsButton() {
        var state by mutableStateOf(IncomeSamples.chooseCategory)
        compose.setContent { AppTheme(dark = false) { ChooseCategoryScreen(state = state, onEvent = {}) } }
        compose.onNodeWithText("To make it plain money in, tap Not income on its page.").assertExists()
        compose.onNodeWithText("New category").assertDoesNotExist()

        state = IncomeSamples.chooseCategoryTyped
        compose.onNodeWithText("To make it plain money in, tap Not income on its page.").assertDoesNotExist()
        compose.onNodeWithText("Pocket money").assertExists()
        compose.onNodeWithText("New category").assertDoesNotExist()
    }

    @Test fun notIncomesSwitchIsOneSwitchWithItsWords() {
        val income = IncomeInfo(IncomeReason.SALARY_WORDS, canStop = true)
        show(shown(IncomeSamples.bluepeak, income = income).copy(notIncome = NotIncomeAsk(canStop = true)))

        val switch = SemanticsMatcher.expectValue(SemanticsProperties.Role, Role.Switch)
        compose.onNode(switch and hasText("Don't count money from Bluepeak Software Pvt Ltd by itself")).assertIsOff().performClick()
        assertEquals(listOf<ExpenseDetailEvent>(ExpenseDetailEvent.NotIncomeStop(true)), events)
    }
}
