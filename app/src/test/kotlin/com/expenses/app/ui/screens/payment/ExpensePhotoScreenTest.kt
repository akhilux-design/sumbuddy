package com.expenses.app.ui.screens.payment

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import com.expenses.app.ui.theme.AppTheme
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.GraphicsMode
import org.robolectric.annotation.Config

/**
 * The photo viewer's screen (1.0.0 part F, spec-F.md F 177, F 178): the photo read with its payee and
 * amount, "Remove photo" and its question, the photo that cannot be shown, and a screen on its way out ignoring taps.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(qualifiers = "w360dp-h800dp")
class ExpensePhotoScreenTest {
    @get:Rule
    val compose = createComposeRule()

    private val events = mutableListOf<ExpensePhotoEvent>()
    private val apollo = ExpensePhotoUiState.Shown(photo = ImageBitmap(3, 4), payee = "Apollo Pharmacy", amountMinor = 61_240)
    private var state by mutableStateOf<ExpensePhotoUiState>(apollo)

    private fun show(shown: ExpensePhotoUiState) {
        state = shown
        compose.setContent { AppTheme(dark = false, reducedMotion = true) { ExpensePhotoScreen(state = state, onEvent = { events += it }) } }
        // Its buttons work half a second after a page or a question opens (DoubleTapAsksFirstTest).
        compose.mainClock.advanceTimeBy(600)
    }

    private fun button(label: String) = compose.onNode(hasText(label) and hasClickAction())

    /** F 177. */
    @Test fun thePhotoIsReadWithWhatItWasForAndTheAmount() {
        show(apollo)
        compose.onNodeWithText("Photo").assertExists()
        compose.onNodeWithContentDescription("Photo of Apollo Pharmacy, ₹612.40").assertExists()
        compose.onNodeWithText("This photo cannot be shown.").assertDoesNotExist()
    }

    @Test fun withoutAPayeeThePhotoIsReadAsThisExpenses() {
        show(apollo.copy(payee = null))
        compose.onNodeWithContentDescription("Photo of this expense, ₹612.40").assertExists()
    }

    @Test fun removePhotoAsks() {
        show(apollo)
        button("Remove photo").performClick()
        assertEquals(listOf<ExpensePhotoEvent>(ExpensePhotoEvent.Remove), events)
        compose.onNodeWithText("Remove this photo?").assertDoesNotExist()
    }

    /** F 178. */
    @Test fun theQuestionRemovesOrKeepsIt() {
        show(apollo.copy(confirmingRemove = true))
        compose.onNodeWithText("Remove this photo?").assertExists()
        compose.onNodeWithText("It is deleted from this phone. The expense stays as it is.").assertExists()
        compose.onNodeWithText("Keep it").performClick()
        assertEquals(listOf<ExpensePhotoEvent>(ExpensePhotoEvent.KeepPhoto), events)

        events.clear()
        // The dialog's "Remove photo" is the last of the two on screen (the footer's is under the scrim).
        compose.onAllNodesWithText("Remove photo").let { it[it.fetchSemanticsNodes().size - 1] }.performClick()
        assertEquals(listOf<ExpensePhotoEvent>(ExpensePhotoEvent.ConfirmRemove), events)
    }

    /** Not drawn: the kept file is gone or cannot be decoded; Remove photo still clears it. */
    @Test fun aPhotoThatCannotBeShownSaysSoAndCanStillBeRemoved() {
        show(apollo.copy(photo = null))
        compose.onNodeWithText("This photo cannot be shown.").assertExists()
        compose.onNodeWithContentDescription("Photo of Apollo Pharmacy, ₹612.40").assertDoesNotExist()
        button("Remove photo").performClick()
        assertEquals(listOf<ExpensePhotoEvent>(ExpensePhotoEvent.Remove), events)
    }

    @Test fun aScreenOnItsWayOutKeepsThePhotoAndIgnoresTaps() {
        show(apollo)
        state = ExpensePhotoUiState.Removed
        compose.waitForIdle()
        compose.onNodeWithContentDescription("Photo of Apollo Pharmacy, ₹612.40").assertExists()
        button("Remove photo").performClick()
        assertEquals(emptyList<ExpensePhotoEvent>(), events)
    }
}
