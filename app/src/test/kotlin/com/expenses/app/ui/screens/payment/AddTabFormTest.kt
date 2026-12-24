package com.expenses.app.ui.screens.payment

import android.view.View
import androidx.compose.foundation.ScrollState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assert
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.click
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.unit.dp
import androidx.core.graphics.Insets
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import com.expenses.app.data.model.ExpenseScope
import com.expenses.app.ui.components.MainTab
import com.expenses.app.ui.shell.MainScaffold
import com.expenses.app.ui.theme.AppTheme
import java.time.LocalDate
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * The form in the Add tab (1.0.0 part J, S26; build/keep/v1.0.0/spec-J.md R14 to R19, R24, R25, 3.1; design/spec/v1.0.0
 * J 300, J 301, F 160): a title alone, the button right above the bottom navigation or the keyboard, the photo sheet over
 * the bar, and Family said with the title. At mdpi one px is one dp; the phone has a status bar 46 and a gesture bar 24
 * high, as the frames are drawn.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(qualifiers = "w360dp-h800dp-mdpi")
class AddTabFormTest {
    @get:Rule
    val compose = createComposeRule()

    private lateinit var view: View
    private val events = mutableListOf<AddExpenseEvent>()
    private val tapped = mutableListOf<MainTab>()
    private val empty = AddExpenseUiState.empty(LocalDate.of(2026, 11, 16)).copy(canTakePhoto = true)
    private var state by mutableStateOf(empty)
    private var scroll = ScrollState(0)

    private fun show(first: AddExpenseUiState = empty, moving: Boolean = false) {
        state = first
        compose.setContent {
            AppTheme(dark = false, reducedMotion = !moving) {
                view = LocalView.current
                MainScaffold(active = MainTab.Add, onSelect = { tapped += it }) { padding ->
                    AddExpenseScreen(state = state, onEvent = { events += it }, focusAmount = false, tab = padding, scrollState = scroll)
                }
            }
        }
        insets(keyboard = 0)
    }

    /** The phone reports its bars, and the keyboard [keyboard] high from the screen's bottom edge. */
    private fun insets(keyboard: Int) {
        compose.waitForIdle()
        compose.runOnUiThread {
            val insets = WindowInsetsCompat.Builder()
                .setInsets(WindowInsetsCompat.Type.statusBars(), Insets.of(0, STATUS, 0, 0))
                .setInsets(WindowInsetsCompat.Type.navigationBars(), Insets.of(0, 0, 0, GESTURE))
                .setInsets(WindowInsetsCompat.Type.ime(), Insets.of(0, 0, 0, keyboard))
                .build()
            ViewCompat.dispatchApplyWindowInsets(view, insets)
        }
        compose.waitForIdle()
    }

    private fun title(text: String) = compose.onNode(SemanticsMatcher.keyIsDefined(SemanticsProperties.Heading) and hasText(text))

    private fun button(label: String) = compose.onNode(hasText(label) and hasClickAction())

    /** R15, R16: "Add expense" alone in a bar 48 high under the status bar, and "Add income" on the other side. */
    @Test fun theTopBarHoldsTheTitleAlone() {
        show()
        compose.onAllNodesWithContentDescription("Back").assertCountEquals(0)
        val title = title("Add expense").getUnclippedBoundsInRoot()
        assertEquals("12 under the status bar", (STATUS + 12).dp, title.top)
        assertEquals("16 from the left", 16.dp, title.left)
        // The bar ends 12 under its title, 48 high in all, and the switch is first in the form, 8 under the bar.
        val switch = compose.onNode(hasContentDescription("Expense or income")).getUnclippedBoundsInRoot()
        assertEquals((STATUS + 48 + 8).toFloat(), switch.top.value, 1f)

        state = empty.copy(income = true)
        compose.waitForIdle()
        title("Add income").assertExists()
        compose.onAllNodesWithContentDescription("Back").assertCountEquals(0)
    }

    /** R18: 8 under the button, then the bar; with the keyboard up, 8 under the button, then the keyboard. */
    @Test fun theButtonSitsRightAboveTheBarOrTheKeyboard() {
        show()
        // The button's face ends 5 above its box, where its edge is.
        val bar = SCREEN - GESTURE - BAR
        assertEquals("above the bar", (bar - 8 - EDGE).toFloat(), button("Add to November").getUnclippedBoundsInRoot().bottom.value, 1f)

        insets(keyboard = KEYBOARD)
        val up = button("Add to November").getUnclippedBoundsInRoot().bottom.value
        assertEquals("above the keyboard, which covers the bar", (SCREEN - KEYBOARD - 8 - EDGE).toFloat(), up, 1f)

        insets(keyboard = 0)
        assertEquals("above the bar again", (bar - 8 - EDGE).toFloat(), button("Add to November").getUnclippedBoundsInRoot().bottom.value, 1f)
    }

    /** The amount is as tall with its first digit as with the "₹0" before it (J 300, J 302), so nothing under it jumps. */
    @Test fun typingTheFirstDigitMovesNothing() {
        show()
        val before = compose.onNodeWithText("What was it for?", useUnmergedTree = true).getUnclippedBoundsInRoot().top
        state = empty.copy(amountText = "4")
        compose.waitForIdle()
        assertEquals(before, compose.onNodeWithText("What was it for?", useUnmergedTree = true).getUnclippedBoundsInRoot().top)
    }

    /** R24: under the photo sheet no tab can be tapped, and screen readers do not find one. */
    @Test fun thePhotoSheetCoversTheBar() {
        show()
        compose.onRoot().performTouchInput { click(Offset(X_OF_HOME, BAR_MIDDLE)) }
        assertEquals("the bar takes a tap while no sheet is open", listOf(MainTab.Home), tapped)

        state = empty.copy(sheet = PhotoSheetKind.Choose)
        compose.waitForIdle()
        compose.onNodeWithText("Take a photo").assertExists()
        compose.onNodeWithText("Home").assertDoesNotExist()
        compose.onRoot().performTouchInput { click(Offset(X_OF_HOME, BAR_MIDDLE)) }
        compose.waitForIdle()
        assertEquals("the sheet keeps the tap", listOf(MainTab.Home), tapped)

        // A tap on the scrim closes the sheet and nothing else.
        events.clear()
        compose.onRoot().performTouchInput { click(Offset(X_OF_HOME, STATUS + 10f)) }
        compose.waitForIdle()
        assertEquals(listOf<AddExpenseEvent>(AddExpenseEvent.SheetClosed), events)
        assertEquals(listOf(MainTab.Home), tapped)
    }

    /** R25: the title says Family while the expense counts there, and only then. */
    @Test fun screenReadersHearFamilyWithTheTitle() {
        show(empty.copy(scope = ExpenseScope.FAMILY))
        val family = hasContentDescription("Add expense, counts in Family")
        title("Add expense").assert(family)
        listOf(
            empty,
            empty.copy(scope = ExpenseScope.FAMILY, income = true),
            empty.copy(scope = ExpenseScope.FAMILY, splitThis = true),
        ).forEach { other ->
            state = other
            compose.waitForIdle()
            compose.onNode(family).assertDoesNotExist()
        }
    }

    /** R19: the switch shows with Family chosen too. */
    @Test fun theSwitchShowsWithFamilyChosen() {
        show(empty.copy(scope = ExpenseScope.FAMILY))
        compose.onNode(hasText("Income") and hasClickAction()).performClick()
        assertEquals(listOf<AddExpenseEvent>(AddExpenseEvent.SideChosen(income = true)), events)
        assertTrue(tapped.isEmpty())
    }

    /**
     * W12 review, BW12-10: Add with no amount, from the form's end. The amount and its error come into view, between the
     * title and the button, with the animations on and off; also for a second refusal, and for a fresh form after it.
     */
    @Test fun aRefusedAmountComesIntoView() = refusedFromTheEnd(moving = false)

    @Test fun aRefusedAmountComesIntoViewWithItsShake() = refusedFromTheEnd(moving = true)

    private fun refusedFromTheEnd(moving: Boolean) {
        show(empty.copy(whatFor = "Lunch"), moving)
        for (refusal in listOf(1, 2, 0, 1)) {
            scrollToTheEnd()
            state = state.copy(amountError = refusal > 0, refusedSubmits = refusal)
            compose.waitForIdle()
            if (refusal == 0) continue // a fresh form: nothing was refused in it yet
            val error = compose.onNodeWithText("That does not look right.").getUnclippedBoundsInRoot()
            val amount = compose.onNode(hasContentDescription("Amount") and hasSetTextAction()).getUnclippedBoundsInRoot()
            val under = (STATUS + 48).dp
            assertTrue("refusal $refusal: the amount at ${amount.top} is under the title", amount.top >= under)
            assertTrue("the error at ${error.bottom} is above the button", error.bottom <= button("Add to November").getUnclippedBoundsInRoot().top)
        }
    }

    /** A form that comes back, or is turned, with an amount refused before stays where it was. */
    @Test fun anOldRefusalScrollsNothing() {
        scroll = ScrollState(300)
        show(empty.copy(whatFor = "Lunch", amountError = true, refusedSubmits = 1))
        assertTrue("the form scrolls: ${scroll.maxValue}", scroll.maxValue > 300)
        assertEquals(300, scroll.value)
        // Something else of the form changes.
        state = state.copy(whatFor = "Lunch at work")
        compose.waitForIdle()
        assertEquals(300, scroll.value)
    }

    private fun scrollToTheEnd() {
        compose.runOnIdle { runBlocking { scroll.scrollTo(scroll.maxValue) } }
        val amount = compose.onNode(hasContentDescription("Amount") and hasSetTextAction()).getUnclippedBoundsInRoot()
        assertTrue("the amount is out of view: ${amount.bottom}", amount.bottom < (STATUS + 48).dp)
    }

    private companion object {
        const val SCREEN = 800
        const val STATUS = 46
        const val GESTURE = 24
        const val KEYBOARD = 300

        /** The bar: 16, the dock 72, 8. */
        const val BAR = 96

        /** The 3D edge under a button's face. */
        const val EDGE = 5
        const val X_OF_HOME = 50f
        const val BAR_MIDDLE = (SCREEN - GESTURE - 8 - 36).toFloat()
    }
}
