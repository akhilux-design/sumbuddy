package com.expenses.app.ui.screens.review

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import com.expenses.app.data.category.Category
import com.expenses.app.data.model.ExpenseScope
import com.expenses.app.ui.theme.AppTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * Review payments with Edit details (v0.3.3 design 08 to 11): the card's Count it in and Note rows, the swipe hint left
 * out when both show, the Edit payment sheet's fields and buttons, and the stack hidden from screen readers while the
 * sheet is open.
 */
@RunWith(RobolectricTestRunner::class)
@Config(qualifiers = "w360dp-h2000dp")
class ReviewEditSheetScreenTest {
    @get:Rule
    val compose = createComposeRule()

    private val events = mutableListOf<ReviewPaymentsEvent>()

    private fun show(state: ReviewPaymentsUiState) {
        compose.setContent {
            AppTheme(dark = false) {
                ReviewPaymentsScreen(state = state, onEvent = { events += it }, reduceMotion = true)
            }
        }
    }

    @Test
    fun aPlainCardHasNoCountItInOrNoteRowAndKeepsTheHint() {
        show(ReviewPaymentsSamples.reviewing)
        compose.onNodeWithText("Edit details").assertExists()
        compose.onNodeWithText("Split it instead").assertExists()
        compose.onNodeWithText("Count it in").assertDoesNotExist()
        compose.onNodeWithText("Note").assertDoesNotExist()
        compose.onNodeWithText("Swipe right to add, left to ignore.").assertExists()
    }

    /** 1.0.0 part G5 (G 215, H 249): a card in another currency than rupees has Edit details alone (splits are in rupees). */
    @Test
    fun aCardInAnotherCurrencyHasEditDetailsAloneWithoutSplit() {
        val sample = ReviewPaymentsSamples.reviewing
        show(sample.copy(card = sample.card.copy(currency = "USD")))
        compose.onNodeWithText("Edit details").assertExists()
        compose.onNodeWithText("Split it instead").assertDoesNotExist()
    }

    /** 1.0.0 part G5 (not drawn): its Edit payment sheet has no Count it in either (Family is rupees only). */
    @Test
    fun theSheetOfACardInAnotherCurrencyHasNoCountItIn() {
        val sample = ReviewPaymentsSamples.editPayment
        var state: ReviewPaymentsUiState by mutableStateOf(sample)
        compose.setContent { AppTheme(dark = false) { ReviewPaymentsScreen(state = state, onEvent = {}, reduceMotion = true) } }
        compose.onAllNodesWithContentDescription("Count it in", substring = true).assertCountEquals(1)
        val dollars = sample.card.copy(currency = "USD")
        state = sample.copy(card = dollars, edit = sample.edit!!.copy(card = dollars, scope = ExpenseScope.ME))
        compose.onAllNodesWithContentDescription("Count it in", substring = true).assertCountEquals(0)
    }

    @Test
    fun aFamilyPaymentSaysSoInWordsAndKeepsTheHint() {
        show(ReviewPaymentsSamples.countsInFamily)
        compose.onNodeWithText("Count it in").assertExists()
        compose.onNodeWithText("Family").assertExists()
        compose.onNodeWithText("Note").assertDoesNotExist()
        compose.onNodeWithText("Swipe right to add, left to ignore.").assertExists()
    }

    @Test
    fun withBothRowsTheHintIsLeftOut() {
        show(ReviewPaymentsSamples.detailsSaved)
        compose.onNodeWithText("Count it in").assertExists()
        compose.onNodeWithText("Note").assertExists()
        compose.onNodeWithText("Friday dinner").assertExists()
        compose.onNodeWithText("Swipe right to add, left to ignore.").assertDoesNotExist()
    }

    @Test
    fun editDetailsOpensTheSheet() {
        show(ReviewPaymentsSamples.reviewing)
        compose.onNodeWithText("Edit details").performClick()
        assertEquals(listOf(ReviewPaymentsEvent.OpenEdit(2)), events)
    }

    @Test
    fun theSheetShowsThePaymentReadOnlyAndTheFields() {
        show(ReviewPaymentsSamples.editPayment)
        compose.onNodeWithText("Edit payment").assertExists()
        // Amount, when and account in one line: none of them is a field.
        compose.onNode(hasText("₹450 · ", substring = true) and hasText("HDFC card ••4521", substring = true)).assertExists()
        compose.onNodeWithText("Paid to").assertExists()
        compose.onNodeWithText("Note (optional)").assertExists()
        compose.onNodeWithText("Do this every time").assertExists()
        compose.onNodeWithText("Swiggy is always Food · Family").assertExists()
        compose.onNodeWithText("Just me").assertExists()
        compose.onNodeWithText("More").assertExists()
    }

    @Test
    fun theSheetSendsItsEvents() {
        show(ReviewPaymentsSamples.editPayment)
        compose.onNodeWithText("Groceries").performClick()
        compose.onNodeWithText("Just me").performClick()
        compose.onNodeWithText("More").performClick()
        compose.onNodeWithText("Do this every time").performClick()
        compose.onNodeWithText("Save").performClick()
        assertEquals(
            listOf(
                ReviewPaymentsEvent.EditCategory(Category.GROCERIES),
                ReviewPaymentsEvent.EditScope(ExpenseScope.ME),
                ReviewPaymentsEvent.EditMoreCategories,
                ReviewPaymentsEvent.EditAlways(true),
                ReviewPaymentsEvent.SaveEdit,
            ),
            events,
        )
    }

    @Test
    fun cancelCancels() {
        show(ReviewPaymentsSamples.editPayment)
        compose.onNodeWithText("Cancel").performClick()
        assertEquals(listOf(ReviewPaymentsEvent.CancelEdit), events)
    }

    @Test
    fun saveIsOffWhileSaving() {
        show(ReviewPaymentsSamples.editPayment.copy(edit = ReviewPaymentsSamples.editPayment.edit!!.copy(saving = true)))
        compose.onNodeWithText("Save").assertIsNotEnabled()
    }

    @Test
    fun whileTheSheetIsOpenScreenReadersSeeOnlyTheSheet() {
        show(ReviewPaymentsSamples.editPayment)
        // The card's Add and Ignore actions are hidden with the stack.
        val withActions = compose.onAllNodes(SemanticsMatcher.keyIsDefined(SemanticsActions.CustomActions)).fetchSemanticsNodes()
        assertTrue(withActions.isEmpty())
        compose.onNodeWithText("Swipe right to add, left to ignore.").assertDoesNotExist()
    }

    @Test
    fun theCardButtonsFollowTheReadingDirection() {
        var direction by mutableStateOf(LayoutDirection.Ltr)
        compose.setContent {
            AppTheme(dark = false) {
                CompositionLocalProvider(LocalLayoutDirection provides direction) {
                    Box(Modifier.width(328.dp)) {
                        SwipeCard(
                            card = ReviewPaymentsSamples.reviewing.card,
                            stamp = SwipeStamp.None,
                            onChangeCategory = {},
                            onEditDetails = {},
                            onSplit = {},
                        )
                    }
                }
            }
        }
        fun left(label: String) = compose.onNodeWithText(label).fetchSemanticsNode().boundsInRoot.left
        assertTrue("Edit details comes first", left("Edit details") < left("Split it instead"))

        // Right to left (Urdu, Arabic): the row mirrors with the rest of the card.
        direction = LayoutDirection.Rtl
        compose.waitForIdle()
        assertTrue("Edit details comes first, at the right", left("Edit details") > left("Split it instead"))
    }

    @Test
    fun theCardButtonsKeepToOneLineOnANarrowPhone() {
        // The card's inside on a 360dp phone: 328 wide less 20 at each side.
        compose.setContent {
            AppTheme(dark = false) {
                Box(Modifier.width(328.dp)) {
                    SwipeCard(
                        card = ReviewPaymentsSamples.reviewing.card,
                        stamp = SwipeStamp.None,
                        onChangeCategory = {},
                        onEditDetails = {},
                        onSplit = {},
                    )
                }
            }
        }
        listOf("Edit details", "Split it instead").forEach { label ->
            val layouts = mutableListOf<TextLayoutResult>()
            compose.onNodeWithText(label).fetchSemanticsNode().config[SemanticsActions.GetTextLayoutResult].action?.invoke(layouts)
            assertEquals("$label wraps", 1, layouts.single().lineCount)
        }
    }
}
