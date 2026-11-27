package com.expenses.app.ui.screens.month

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.assertWidthIsEqualTo
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithContentDescription
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.unit.dp
import com.expenses.app.ui.theme.AppTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * Month view (02-everyday/18-month-view) after 0.3.3 item 5: what was spent in one full-width tile and no "Last month"
 * beside it (Previous month shows that month), checked in both themes.
 */
@RunWith(RobolectricTestRunner::class)
@Config(qualifiers = "w360dp-h2400dp")
class MonthScreenTest {
    @get:Rule
    val compose = createComposeRule()

    private var dark by mutableStateOf(false)
    private val events = mutableListOf<MonthEvent>()

    private fun show(state: MonthUiState) {
        compose.setContent { AppTheme(dark = dark) { MonthScreen(state = state, onEvent = { events += it }) } }
    }

    private fun exists(vararg texts: String) = texts.forEach {
        assertTrue("\"$it\" is not shown", compose.onAllNodesWithText(it, useUnmergedTree = true).fetchSemanticsNodes().isNotEmpty())
    }

    private fun absent(vararg texts: String) = texts.forEach {
        compose.onAllNodesWithText(it, substring = true, ignoreCase = true, useUnmergedTree = true).assertCountEquals(0)
    }

    /** In the light theme, then the dark one: [check] and every text at least 14sp. */
    private fun inBothThemes(check: () -> Unit) {
        for (theme in listOf(false, true)) {
            dark = theme
            compose.waitForIdle()
            check()
            val nodes = compose.onAllNodes(SemanticsMatcher.keyIsDefined(SemanticsActions.GetTextLayoutResult), useUnmergedTree = true)
                .fetchSemanticsNodes()
            assertTrue(nodes.isNotEmpty())
            for (node in nodes) {
                val layouts = mutableListOf<TextLayoutResult>()
                node.config.getOrNull(SemanticsActions.GetTextLayoutResult)?.action?.invoke(layouts)
                layouts.forEach { assertTrue("${it.layoutInput.text}", it.layoutInput.style.fontSize.value >= MIN_TEXT_SP) }
            }
        }
    }

    @Test fun spentStandsAloneAcrossTheFullWidth() {
        show(MonthSamples.default)
        inBothThemes {
            exists("November 2026", "SPENT", "₹18,240", "Previous month", "Next month", "BY CATEGORY", "Rent and bills", "44%")
            absent("Last month", "₹21,900")
            compose.onAllNodesWithContentDescription("Last month", useUnmergedTree = true).assertCountEquals(0)
            // 360 wide less the list's 16dp on each side.
            compose.onNode(hasContentDescription("Spent")).assertWidthIsEqualTo(328.dp)
        }
        compose.onNodeWithText("Next month").assertIsNotEnabled()
        compose.onNodeWithText("Previous month").performClick()
        assertEquals(listOf<MonthEvent>(MonthEvent.PreviousMonth), events)
    }

    @Test fun anEmptyMonthStillHasNoLastMonth() {
        show(MonthSamples.empty)
        inBothThemes {
            exists("September 2026", "SPENT", "₹0", "Nothing added")
            absent("Last month")
            compose.onNode(hasContentDescription("Spent")).assertWidthIsEqualTo(328.dp)
        }
    }

    @Test fun cardBillIsListedApartAsNotCountedInWords() {
        show(MonthSamples.cardBill)
        inBothThemes {
            exists("Medical", "3 expenses", "NOT COUNTED IN SPENDING", "Card bill", "1 payment", "₹24,300", "Not counted")
            exists("Left out of the month's total: what the card bought is already counted.")
        }
    }

    @Test fun noNotCountedHeadingWithoutACardBillPayment() {
        show(MonthSamples.default)
        absent("Not counted")
    }

    private companion object {
        const val MIN_TEXT_SP = 14f
    }
}
