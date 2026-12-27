package com.expenses.app.ui.screens.payment

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import com.expenses.app.ui.theme.AppTheme
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** "Change the others too?" and "5 payments moved" on Expense detail (v0.3.3 76 to 78): the words follow the count. */
@RunWith(RobolectricTestRunner::class)
@Config(qualifiers = "w360dp-h800dp")
class SamePayeeQuestionScreenTest {
    @get:Rule
    val compose = createComposeRule()

    private val events = mutableListOf<ExpenseDetailEvent>()

    private fun show(state: ExpenseDetailUiState) {
        compose.setContent { AppTheme(dark = false) { ExpenseDetailScreen(state = state, onEvent = { events += it }) } }
        // Its buttons work half a second after a page or a question opens (DoubleTapAsksFirstTest).
        compose.mainClock.advanceTimeBy(600)
    }

    @Test fun fiveStillInOther() {
        show(PaymentSamples.expenseDetailSamePayee)

        compose.onNodeWithText("Change the others too?").assertIsDisplayed()
        compose.onNodeWithText("5 older payments to Apollo Pharmacy are still in Other.").assertIsDisplayed()
        compose.onNodeWithText("Move all 5 to Medical").performClick()

        assertEquals(listOf<ExpenseDetailEvent>(ExpenseDetailEvent.MoveOthers), events)
    }

    @Test fun oneInAnotherCategory() {
        show(PaymentSamples.expenseDetailSamePayeeOne)

        compose.onNodeWithText("Change the other one too?").assertIsDisplayed()
        compose.onNodeWithText("1 older payment to Apollo Pharmacy is in Shopping.").assertIsDisplayed()
        compose.onNodeWithText("Move it to Medical").assertIsDisplayed()
        compose.onNodeWithText("Only this one").performClick()

        assertEquals(listOf<ExpenseDetailEvent>(ExpenseDetailEvent.OnlyThisOne), events)
    }

    @Test fun severalCategories() {
        show(PaymentSamples.expenseDetailSamePayeeSeveral)

        compose.onNodeWithText("3 older payments to Apollo Pharmacy are in other categories.").assertIsDisplayed()
        compose.onNodeWithText("Move all 3 to Medical").assertIsDisplayed()
    }

    @Test fun theBarNamesTheCategoryAndUndoTakesItBack() {
        show(PaymentSamples.expenseDetailOthersMoved)

        compose.onNodeWithText("5 payments moved").assertIsDisplayed()
        compose.onNodeWithText("Now in Medical").assertIsDisplayed()
        compose.onNodeWithText("Undo").performClick()

        assertEquals(listOf<ExpenseDetailEvent>(ExpenseDetailEvent.UndoMove), events)
    }

    @Test fun oneMoved() {
        show(PaymentSamples.expenseDetailOneMoved)

        compose.onNodeWithText("1 payment moved").assertIsDisplayed()
    }

    @Test fun noQuestionAndNoBarOtherwise() {
        show(PaymentSamples.expenseDetail)

        assertEquals(0, compose.onAllNodesWithText("Change the others too?").fetchSemanticsNodes().size)
        assertEquals(0, compose.onAllNodesWithText("Undo").fetchSemanticsNodes().size)
    }
}
